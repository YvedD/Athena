package be.npmiddenkust.athena.platform

import be.npmiddenkust.athena.GeoCoordinate
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.ObjCSignatureOverride
import kotlinx.cinterop.useContents
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import platform.CoreLocation.CLHeading
import platform.CoreLocation.CLLocation
import platform.CoreLocation.CLLocationManager
import platform.CoreLocation.CLLocationManagerDelegateProtocol
import platform.CoreLocation.kCLAuthorizationStatusAuthorizedAlways
import platform.CoreLocation.kCLAuthorizationStatusAuthorizedWhenInUse
import platform.CoreLocation.kCLAuthorizationStatusNotDetermined
import platform.CoreLocation.kCLLocationAccuracyBest
import platform.Foundation.NSError
import platform.Foundation.NSProcessInfo
import platform.Foundation.NSThread
import platform.Foundation.timeIntervalSince1970
import platform.darwin.NSObject
import platform.darwin.dispatch_async
import platform.darwin.dispatch_get_main_queue
import kotlin.coroutines.Continuation
import kotlin.coroutines.resume
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

/**
 * iOS-implementatie van [LocationAndCompassProvider] op basis van Apple CoreLocation
 * (`CLLocationManager`) voor live GPS-coördinaten (`startUpdatingLocation`) en ware-noorden
 * kompasrichting (`startUpdatingHeading`).
 */
@OptIn(ExperimentalForeignApi::class)
class IosLocationAndCompassProvider : LocationAndCompassProvider {

    private val locationManager: CLLocationManager = CLLocationManager()

    private val _location = MutableStateFlow<DeviceLocationSnapshot?>(null)
    override val location: StateFlow<DeviceLocationSnapshot?> = _location.asStateFlow()

    private val _headingDegrees = MutableStateFlow(0f)
    override val headingDegrees: StateFlow<Float> = _headingDegrees.asStateFlow()

    private var updatesRunning: Boolean = false
    private val pendingSingleFixContinuations = mutableListOf<Continuation<DeviceLocationSnapshot?>>()

    // Kompas-filtering (identiek aan AndroidLocationAndCompassProvider)
    private var sinAvg = 0.0
    private var cosAvg = 1.0
    private var hasSmoothedHeading = false
    private var hasPublishedHeading = false
    private var lastPublishedHeading = 0f
    private var lastPublishedUptimeSec = 0.0

    // Sterke referentie op de delegate (CLLocationManager.delegate is weak in Obj-C)
    private val delegate = object : NSObject(), CLLocationManagerDelegateProtocol {

        @ObjCSignatureOverride
        override fun locationManager(manager: CLLocationManager, didUpdateLocations: List<*>) {
            val latest = didUpdateLocations.lastOrNull() as? CLLocation ?: return
            val snapshot = latest.toSnapshot() ?: return
            _location.value = snapshot
            resolvePendingSingleFixes(snapshot)
        }

        @ObjCSignatureOverride
        override fun locationManager(manager: CLLocationManager, didUpdateHeading: CLHeading) {
            // CoreLocation berekent automatisch het ware noorden (incl. magnetische declinatie)
            // zodra een locatie bekend is (`trueHeading >= 0.0`). Val anders terug op `magneticHeading`.
            val rawHeading = when {
                didUpdateHeading.trueHeading >= 0.0 -> didUpdateHeading.trueHeading
                didUpdateHeading.magneticHeading >= 0.0 -> didUpdateHeading.magneticHeading
                else -> return
            }
            if (!rawHeading.isFinite()) return

            val rad = rawHeading * PI / 180.0
            if (!hasSmoothedHeading) {
                sinAvg = sin(rad)
                cosAvg = cos(rad)
                hasSmoothedHeading = true
            } else {
                sinAvg += HEADING_EMA_ALPHA * (sin(rad) - sinAvg)
                cosAvg += HEADING_EMA_ALPHA * (cos(rad) - cosAvg)
            }
            val smooth = (((atan2(sinAvg, cosAvg) * 180.0 / PI) + 360.0) % 360.0).toFloat()
            val nowSec = NSProcessInfo.processInfo.systemUptime
            val delta = angularDeltaDegrees(smooth, lastPublishedHeading)
            if (!hasPublishedHeading ||
                (delta >= HEADING_DEADBAND_DEGREES &&
                    (nowSec - lastPublishedUptimeSec) >= HEADING_MIN_UPDATE_INTERVAL_SEC)
            ) {
                hasPublishedHeading = true
                lastPublishedHeading = smooth
                lastPublishedUptimeSec = nowSec
                _headingDegrees.value = smooth
            }
        }

        @ObjCSignatureOverride
        override fun locationManager(manager: CLLocationManager, didFailWithError: NSError) {
            // Laat bij tijdelijke GPS-fout een eenmalige fetch-aanvraag netjes terugvallen op laatste fix
            val fallback = getLastKnownLocation()
            if (pendingSingleFixContinuations.isNotEmpty() && fallback != null) {
                resolvePendingSingleFixes(fallback)
            }
        }

        override fun locationManagerDidChangeAuthorization(manager: CLLocationManager) {
            if (updatesRunning && hasLocationPermission()) {
                startCoreLocationOnMain()
            }
        }
    }

    init {
        runOnMain {
            locationManager.delegate = delegate
            locationManager.desiredAccuracy = kCLLocationAccuracyBest
            locationManager.distanceFilter = LOCATION_MIN_DISTANCE_M
            locationManager.headingFilter = 1.0
        }
    }

    override fun hasLocationPermission(): Boolean {
        val status = locationManager.authorizationStatus
        return status == kCLAuthorizationStatusAuthorizedWhenInUse ||
            status == kCLAuthorizationStatusAuthorizedAlways
    }

    /**
     * Vraagt iOS-locatietoestemming (`WhenInUse`) aan wanneer de gebruiker nog niet koos.
     */
    fun requestLocationPermission() {
        runOnMain {
            val status = locationManager.authorizationStatus
            if (status == kCLAuthorizationStatusNotDetermined) {
                locationManager.requestWhenInUseAuthorization()
            }
        }
    }

    override fun getLastKnownLocation(): DeviceLocationSnapshot? {
        if (!hasLocationPermission()) return null
        val cached = _location.value
        val managerFix = locationManager.location?.toSnapshot()
        val best = when {
            managerFix == null -> cached
            cached == null -> managerFix
            managerFix.timestampMillis >= cached.timestampMillis -> managerFix
            else -> cached
        }
        if (best != null) {
            _location.value = best
        }
        return best
    }

    override suspend fun fetchCurrentLocation(timeoutMillis: Long): DeviceLocationSnapshot? {
        if (!hasLocationPermission()) return null
        val lastKnown = getLastKnownLocation()
        val nowMillis = currentWallTimeMillis()
        if (lastKnown != null &&
            (nowMillis - lastKnown.timestampMillis) in 0L..FRESH_FIX_MAX_AGE_MS &&
            (lastKnown.accuracyMeters == null || lastKnown.accuracyMeters <= 100f)
        ) {
            return lastKnown
        }

        val fresh = withTimeoutOrNull(timeoutMillis) {
            suspendCancellableCoroutine<DeviceLocationSnapshot?> { cont ->
                runOnMain {
                    pendingSingleFixContinuations.add(cont)
                    if (!updatesRunning) {
                        locationManager.requestLocation()
                    }
                }
                cont.invokeOnCancellation {
                    runOnMain {
                        pendingSingleFixContinuations.remove(cont)
                    }
                }
            }
        }
        return fresh ?: getLastKnownLocation()
    }

    override fun startUpdates() {
        updatesRunning = true
        runOnMain {
            if (!hasLocationPermission()) {
                if (locationManager.authorizationStatus == kCLAuthorizationStatusNotDetermined) {
                    locationManager.requestWhenInUseAuthorization()
                }
                return@runOnMain
            }
            startCoreLocationOnMain()
        }
    }

    override fun stopUpdates() {
        updatesRunning = false
        runOnMain {
            locationManager.stopUpdatingLocation()
            if (CLLocationManager.headingAvailable()) {
                locationManager.stopUpdatingHeading()
            }
        }
    }

    private fun startCoreLocationOnMain() {
        locationManager.location?.toSnapshot()?.let { _location.value = it }
        locationManager.startUpdatingLocation()
        if (CLLocationManager.headingAvailable()) {
            locationManager.startUpdatingHeading()
        }
    }

    private fun resolvePendingSingleFixes(snapshot: DeviceLocationSnapshot) {
        if (pendingSingleFixContinuations.isEmpty()) return
        val copy = pendingSingleFixContinuations.toList()
        pendingSingleFixContinuations.clear()
        copy.forEach { cont ->
            runCatching { cont.resume(snapshot) }
        }
    }

    private fun CLLocation.toSnapshot(): DeviceLocationSnapshot? {
        val (lat, lon) = coordinate.useContents { latitude to longitude }
        if (!lat.isFinite() || !lon.isFinite() || (lat == 0.0 && lon == 0.0)) return null
        val acc = horizontalAccuracy.takeIf { it.isFinite() && it >= 0.0 }?.toFloat()
        val timeMs = (timestamp.timeIntervalSince1970 * 1_000.0).toLong()
        return DeviceLocationSnapshot(
            coordinate = GeoCoordinate(lat, lon),
            accuracyMeters = acc,
            timestampMillis = timeMs,
            provider = "corelocation",
        )
    }

    private fun runOnMain(block: () -> Unit) {
        if (NSThread.isMainThread) {
            block()
        } else {
            dispatch_async(dispatch_get_main_queue()) { block() }
        }
    }

    private fun currentWallTimeMillis(): Long =
        (platform.Foundation.NSDate().timeIntervalSince1970 * 1_000.0).toLong()

    private fun angularDeltaDegrees(a: Float, b: Float): Float {
        val diff = (((a - b) % 360f + 540f) % 360f) - 180f
        return abs(diff)
    }

    companion object {
        private const val FRESH_FIX_MAX_AGE_MS = 2 * 60 * 1000L
        private const val LOCATION_MIN_DISTANCE_M = 2.0
        private const val HEADING_EMA_ALPHA = 0.15
        private const val HEADING_DEADBAND_DEGREES = 1.2f
        private const val HEADING_MIN_UPDATE_INTERVAL_SEC = 0.035
    }
}

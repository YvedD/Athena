package be.npmiddenkust.athena.platform

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.hardware.GeomagneticField
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.location.Location
import android.location.LocationManager
import android.os.Build
import android.os.CancellationSignal
import android.os.Looper
import android.os.SystemClock
import androidx.core.content.ContextCompat
import androidx.core.location.LocationListenerCompat
import androidx.core.location.LocationManagerCompat
import be.npmiddenkust.athena.GeoCoordinate
import be.npmiddenkust.athena.GeoMath
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

/**
 * Android-implementatie van [LocationAndCompassProvider] op basis van `LocationManager`
 * (zonder Google Play Services) en `SensorManager` (`TYPE_ROTATION_VECTOR` + magnetische declinatie).
 */
class AndroidLocationAndCompassProvider(
    context: Context
) : LocationAndCompassProvider {

    private val appContext: Context = context.applicationContext ?: context
    private val locationManager: LocationManager? =
        appContext.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
    private val sensorManager: SensorManager? =
        appContext.getSystemService(Context.SENSOR_SERVICE) as? SensorManager

    private val _location = MutableStateFlow<DeviceLocationSnapshot?>(null)
    override val location: StateFlow<DeviceLocationSnapshot?> = _location.asStateFlow()

    private val _headingDegrees = MutableStateFlow(0f)
    override val headingDegrees: StateFlow<Float> = _headingDegrees.asStateFlow()

    private var activeLocationListener: LocationListenerCompat? = null
    private var activeSensorListener: SensorEventListener? = null

    private var cachedDeclination: Double = 0.0
    private var cachedDeclinationLocation: GeoCoordinate? = null

    override fun hasLocationPermission(): Boolean {
        val fine = ContextCompat.checkSelfPermission(
            appContext,
            Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        val coarse = ContextCompat.checkSelfPermission(
            appContext,
            Manifest.permission.ACCESS_COARSE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        return fine || coarse
    }

    @SuppressLint("MissingPermission")
    override fun getLastKnownLocation(): DeviceLocationSnapshot? {
        if (!hasLocationPermission()) return null
        val manager = locationManager ?: return null
        val providers = buildList {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                add(LocationManager.FUSED_PROVIDER)
            }
            add(LocationManager.GPS_PROVIDER)
            add(LocationManager.NETWORK_PROVIDER)
            add(LocationManager.PASSIVE_PROVIDER)
        }.distinct()

        var best: Location? = null
        for (provider in providers) {
            val candidate = runCatching { manager.getLastKnownLocation(provider) }.getOrNull() ?: continue
            if (!isValidFix(candidate)) continue
            if (best == null || isBetterLocation(candidate, best)) {
                best = candidate
            }
        }
        return best?.toSnapshot()?.also { _location.value = it }
    }

    @SuppressLint("MissingPermission")
    override suspend fun fetchCurrentLocation(timeoutMillis: Long): DeviceLocationSnapshot? {
        if (!hasLocationPermission()) return null
        val lastKnown = getLastKnownLocation()
        val now = System.currentTimeMillis()
        if (lastKnown != null &&
            (now - lastKnown.timestampMillis) in 0L..FRESH_FIX_MAX_AGE_MS &&
            (lastKnown.accuracyMeters == null || lastKnown.accuracyMeters <= 100f)
        ) {
            return lastKnown
        }

        val manager = locationManager ?: return lastKnown
        val preferredProvider = buildList {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                add(LocationManager.FUSED_PROVIDER)
            }
            add(LocationManager.GPS_PROVIDER)
            add(LocationManager.NETWORK_PROVIDER)
        }.firstOrNull { provider ->
            runCatching { manager.isProviderEnabled(provider) }.getOrDefault(false)
        } ?: return lastKnown

        val fresh = withTimeoutOrNull(timeoutMillis) {
            suspendCancellableCoroutine<Location?> { cont ->
                val signal = CancellationSignal()
                cont.invokeOnCancellation { signal.cancel() }
                try {
                    LocationManagerCompat.getCurrentLocation(
                        manager,
                        preferredProvider,
                        signal,
                        ContextCompat.getMainExecutor(appContext)
                    ) { loc ->
                        if (cont.isActive) cont.resume(loc)
                    }
                } catch (_: Exception) {
                    if (cont.isActive) cont.resume(null)
                }
            }
        }
        return if (fresh != null && isValidFix(fresh)) {
            fresh.toSnapshot().also { _location.value = it }
        } else {
            lastKnown
        }
    }

    @SuppressLint("MissingPermission")
    override fun startUpdates() {
        startLocationUpdates()
        startCompassUpdates()
    }

    override fun stopUpdates() {
        stopLocationUpdates()
        stopCompassUpdates()
    }

    @SuppressLint("MissingPermission")
    private fun startLocationUpdates() {
        if (activeLocationListener != null || !hasLocationPermission()) return
        val manager = locationManager ?: return
        getLastKnownLocation()

        val listener = LocationListenerCompat { loc ->
            if (isValidFix(loc)) {
                _location.value = loc.toSnapshot()
            }
        }
        val providers = buildList {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                add(LocationManager.FUSED_PROVIDER)
            }
            add(LocationManager.GPS_PROVIDER)
            add(LocationManager.NETWORK_PROVIDER)
        }
        var registered = false
        for (provider in providers) {
            val enabled = runCatching { manager.isProviderEnabled(provider) }.getOrDefault(false)
            if (!enabled) continue
            runCatching {
                manager.requestLocationUpdates(
                    provider,
                    LOCATION_MIN_TIME_MS,
                    LOCATION_MIN_DISTANCE_M,
                    listener,
                    Looper.getMainLooper()
                )
                registered = true
            }
        }
        if (registered) {
            activeLocationListener = listener
        }
    }

    private fun stopLocationUpdates() {
        val listener = activeLocationListener ?: return
        activeLocationListener = null
        runCatching { locationManager?.removeUpdates(listener) }
    }

    private fun startCompassUpdates() {
        if (activeSensorListener != null) return
        val sm = sensorManager ?: return
        val sensor = sm.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR) ?: return
        val rotationMatrix = FloatArray(9)
        val remappedMatrix = FloatArray(9)
        val orientation = FloatArray(3)

        val listener = object : SensorEventListener {
            private var sinAvg = 0.0
            private var cosAvg = 1.0
            private var hasSmoothed = false
            private var hasPublished = false
            private var lastPublished = 0f
            private var lastPublishedElapsedMs = 0L

            override fun onSensorChanged(event: SensorEvent) {
                SensorManager.getRotationMatrixFromVector(rotationMatrix, event.values)
                val headingMatrix = if (abs(rotationMatrix[8]) > 0.7f) {
                    rotationMatrix
                } else {
                    if (!SensorManager.remapCoordinateSystem(
                            rotationMatrix,
                            SensorManager.AXIS_X,
                            SensorManager.AXIS_MINUS_Z,
                            remappedMatrix
                        )
                    ) {
                        return
                    }
                    remappedMatrix
                }
                SensorManager.getOrientation(headingMatrix, orientation)
                val rawDegrees = (Math.toDegrees(orientation[0].toDouble()) + 360.0) % 360.0
                val decl = magneticDeclinationFor(_location.value?.coordinate)
                val rad = Math.toRadians(rawDegrees + decl)
                if (!hasSmoothed) {
                    sinAvg = sin(rad)
                    cosAvg = cos(rad)
                    hasSmoothed = true
                } else {
                    sinAvg += 0.15 * (sin(rad) - sinAvg)
                    cosAvg += 0.15 * (cos(rad) - cosAvg)
                }
                val smooth = ((Math.toDegrees(atan2(sinAvg, cosAvg)) + 360.0) % 360.0).toFloat()
                val nowElapsed = SystemClock.elapsedRealtime()
                val delta = angularDeltaDegrees(smooth, lastPublished)
                if (!hasPublished ||
                    (delta >= HEADING_DEADBAND_DEGREES &&
                        nowElapsed - lastPublishedElapsedMs >= HEADING_MIN_UPDATE_INTERVAL_MS)
                ) {
                    hasPublished = true
                    lastPublished = smooth
                    lastPublishedElapsedMs = nowElapsed
                    _headingDegrees.value = smooth
                }
            }

            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
        }
        activeSensorListener = listener
        sm.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_UI)
    }

    private fun stopCompassUpdates() {
        val listener = activeSensorListener ?: return
        activeSensorListener = null
        sensorManager?.unregisterListener(listener)
    }

    private fun magneticDeclinationFor(coord: GeoCoordinate?): Double {
        if (coord == null || !coord.isValid) return cachedDeclination
        val prev = cachedDeclinationLocation
        val needsRecalc = prev == null || GeoMath.distanceMeters(
            prev.latitude,
            prev.longitude,
            coord.latitude,
            coord.longitude
        ) > DECLINATION_RECALC_DISTANCE_METERS
        if (needsRecalc) {
            cachedDeclination = GeomagneticField(
                coord.latitude.toFloat(),
                coord.longitude.toFloat(),
                0f,
                System.currentTimeMillis()
            ).declination.toDouble()
            cachedDeclinationLocation = coord
        }
        return cachedDeclination
    }

    private fun isValidFix(loc: Location): Boolean =
        loc.latitude.isFinite() &&
            loc.longitude.isFinite() &&
            !(loc.latitude == 0.0 && loc.longitude == 0.0)

    private fun isBetterLocation(candidate: Location, currentBest: Location): Boolean {
        val timeDelta = candidate.time - currentBest.time
        if (timeDelta > FRESH_FIX_MAX_AGE_MS) return true
        if (timeDelta < -FRESH_FIX_MAX_AGE_MS) return false
        val isNewer = timeDelta > 0L
        val accuracyDelta = (candidate.accuracy - currentBest.accuracy).toInt()
        return accuracyDelta < 0 || (isNewer && accuracyDelta <= 100)
    }

    private fun Location.toSnapshot(): DeviceLocationSnapshot = DeviceLocationSnapshot(
        coordinate = GeoCoordinate(latitude, longitude),
        accuracyMeters = if (hasAccuracy()) accuracy else null,
        timestampMillis = time,
        provider = provider.orEmpty()
    )

    private fun angularDeltaDegrees(a: Float, b: Float): Float {
        val diff = (((a - b) % 360f + 540f) % 360f) - 180f
        return abs(diff)
    }

    companion object {
        private const val FRESH_FIX_MAX_AGE_MS = 2 * 60 * 1000L
        private const val LOCATION_MIN_TIME_MS = 2_000L
        private const val LOCATION_MIN_DISTANCE_M = 2f
        private const val DECLINATION_RECALC_DISTANCE_METERS = 5_000.0
        private const val HEADING_DEADBAND_DEGREES = 1.2f
        private const val HEADING_MIN_UPDATE_INTERVAL_MS = 35L
    }
}

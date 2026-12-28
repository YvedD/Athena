package be.npmiddenkust.athena

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationManager
import android.os.Build
import android.os.CancellationSignal
import androidx.core.content.ContextCompat
import androidx.core.location.LocationManagerCompat
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume

/**
 * Eenvoudige helper voor het ophalen van de laatst gekende of actuele GPS/netwerklocatie
 * zonder afhankelijkheid van Google Play Services.
 */
internal object DeviceLocationHelper {
    private const val FRESH_FIX_MAX_AGE_MS = 2 * 60 * 1000L

    fun hasLocationPermission(context: Context): Boolean {
        val fine = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        val coarse = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_COARSE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        return fine || coarse
    }

    @SuppressLint("MissingPermission")
    fun getBestLastKnownLocation(context: Context): Location? {
        if (!hasLocationPermission(context)) return null
        val manager = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
            ?: return null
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
            val candidate = runCatching { manager.getLastKnownLocation(provider) }.getOrNull()
                ?: continue
            if (!candidate.latitude.isFinite() || !candidate.longitude.isFinite()) continue
            if (candidate.latitude == 0.0 && candidate.longitude == 0.0) continue
            if (best == null || isBetterLocation(candidate, best)) {
                best = candidate
            }
        }
        return best
    }

    @SuppressLint("MissingPermission")
    suspend fun fetchCurrentLocation(
        context: Context,
        timeoutMillis: Long = 7_000L
    ): Location? {
        if (!hasLocationPermission(context)) return null
        val lastKnown = getBestLastKnownLocation(context)
        val now = System.currentTimeMillis()
        if (lastKnown != null &&
            (now - lastKnown.time) in 0L..FRESH_FIX_MAX_AGE_MS &&
            (!lastKnown.hasAccuracy() || lastKnown.accuracy <= 100f)
        ) {
            return lastKnown
        }

        val manager = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
            ?: return lastKnown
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
                        ContextCompat.getMainExecutor(context)
                    ) { loc ->
                        if (cont.isActive) {
                            cont.resume(loc)
                        }
                    }
                } catch (_: Exception) {
                    if (cont.isActive) {
                        cont.resume(null)
                    }
                }
            }
        }
        return if (fresh != null && fresh.latitude.isFinite() && fresh.longitude.isFinite()) {
            fresh
        } else {
            lastKnown
        }
    }

    private fun isBetterLocation(candidate: Location, currentBest: Location): Boolean {
        val timeDelta = candidate.time - currentBest.time
        val isSignificantlyNewer = timeDelta > FRESH_FIX_MAX_AGE_MS
        val isSignificantlyOlder = timeDelta < -FRESH_FIX_MAX_AGE_MS
        if (isSignificantlyNewer) return true
        if (isSignificantlyOlder) return false

        val isNewer = timeDelta > 0L
        val accuracyDelta = (candidate.accuracy - currentBest.accuracy).toInt()
        return when {
            accuracyDelta < 0 -> true
            isNewer && accuracyDelta <= 0 -> true
            isNewer && accuracyDelta <= 100 -> true
            else -> false
        }
    }
}

package be.npmiddenkust.athena.map

import kotlinx.cinterop.ExperimentalForeignApi
import org.maplibre.compose.map.DefaultMapRuntime
import org.maplibre.compose.network.MapResourceError
import org.maplibre.compose.network.MapResourceLoad
import org.maplibre.compose.network.MapResourceProvider
import org.maplibre.compose.offline.offlineStorage
import platform.UIKit.UIScreen
import platform.darwin.dispatch_async
import platform.darwin.dispatch_get_main_queue

/**
 * Beheert de schermhelderheid op iOS via `UIScreen.mainScreen.brightness` voor de
 * roodlicht-nachtzichtmodus (dimt naar 0.12 en herstelt de oorspronkelijke gebruikershelderheid).
 */
@OptIn(ExperimentalForeignApi::class)
object IosScreenBrightnessController {
    private const val RED_LIGHT_BRIGHTNESS: Double = 0.12

    private var savedNormalBrightness: Double? = null
    private var isRedLightDimmingActive: Boolean = false

    fun setRedLightDimming(enabled: Boolean) {
        dispatch_async(dispatch_get_main_queue()) {
            val screen = UIScreen.mainScreen
            if (enabled) {
                if (!isRedLightDimmingActive) {
                    savedNormalBrightness = screen.brightness
                    isRedLightDimmingActive = true
                }
                if (screen.brightness > RED_LIGHT_BRIGHTNESS) {
                    screen.brightness = RED_LIGHT_BRIGHTNESS
                }
            } else if (isRedLightDimmingActive) {
                isRedLightDimmingActive = false
                savedNormalBrightness?.let { previous ->
                    screen.brightness = previous.coerceIn(0.1, 1.0)
                }
                savedNormalBrightness = null
            }
        }
    }
}

/**
 * iOS-brug tussen lokale tegelcache ([IosLocalTileCache]) en MapLibre's [DefaultMapRuntime],
 * spiegelbeeld van `AthenaMapRuntimeBridge` op Android.
 */
object IosMapRuntimeBridge {
    private var configured: Boolean = false
    val localTileCache: IosLocalTileCache = IosLocalTileCache()

    fun configureDefaultRuntime(
        userAgent: String = IosLocalTileCache.ATHENA_USER_AGENT,
        maximumAmbientCacheBytes: Long = 250L * 1024L * 1024L,
    ) {
        if (configured) return
        runCatching {
            DefaultMapRuntime.configure {
                this.userAgent = userAgent
                this.maximumCacheSizeBytes = maximumAmbientCacheBytes
                this.resourceProvider = MapResourceProvider(
                    accepts = { request -> localTileCache.hasCachedTileByUrl(request.url) },
                    load = { request ->
                        val bytes = localTileCache.readCachedTileByUrl(request.url)
                        if (bytes != null && bytes.isNotEmpty()) {
                            MapResourceLoad.Bytes(bytes)
                        } else {
                            MapResourceLoad.Failed(
                                reason = MapResourceError.NotFound,
                                message = "Tile not found in local iOS Athena cache",
                            )
                        }
                    },
                )
            }
        }
        configured = true
    }

    suspend fun clearAmbientCache() {
        runCatching {
            DefaultMapRuntime.instance.offlineStorage.clearAmbientCache()
        }
        runCatching {
            localTileCache.clearCache()
        }
    }
}

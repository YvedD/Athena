package be.npmiddenkust.athena.map

import org.maplibre.compose.map.DefaultMapRuntime
import org.maplibre.compose.network.MapResourceError
import org.maplibre.compose.network.MapResourceLoad
import org.maplibre.compose.network.MapResourceProvider
import org.maplibre.compose.offline.offlineStorage

/**
 * Android-brug tussen `:app` (`OfflineMapCacheManager`) en MapLibre's [DefaultMapRuntime]:
 * - Registreert een [MapResourceProvider] die vooraf gedownloade NGI/Esri-tegels direct
 *   uit de lokale schijfcache levert wanneer ze aanwezig zijn (100% offline bruikbaar).
 * - Stelt de maximale ambient-cachegrootte (250 MB) en User-Agent éénmalig in vóór het
 *   eerste kaartscherm opent.
 * - Biedt een helper om MapLibre's eigen ambient-cache te wissen vanuit Instellingen.
 */
object AthenaMapRuntimeBridge {
    private val lock = Any()

    @Volatile
    private var configured = false

    fun configureDefaultRuntime(
        userAgent: String,
        maximumAmbientCacheBytes: Long,
        hasCachedTile: (url: String) -> Boolean,
        readCachedTile: (url: String) -> ByteArray?,
    ) {
        if (configured) return
        synchronized(lock) {
            if (configured) return
            runCatching {
                DefaultMapRuntime.configure {
                    this.userAgent = userAgent
                    this.maximumCacheSizeBytes = maximumAmbientCacheBytes
                    this.resourceProvider = MapResourceProvider(
                        accepts = { request -> hasCachedTile(request.url) },
                        load = { request ->
                            val bytes = readCachedTile(request.url)
                            if (bytes != null && bytes.isNotEmpty()) {
                                MapResourceLoad.Bytes(bytes)
                            } else {
                                MapResourceLoad.Failed(
                                    reason = MapResourceError.NotFound,
                                    message = "Tile not found in local Athena cache",
                                )
                            }
                        },
                    )
                }
            }
            configured = true
        }
    }

    suspend fun clearAmbientCache() {
        runCatching {
            DefaultMapRuntime.instance.offlineStorage.clearAmbientCache()
        }
    }
}

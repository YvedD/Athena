package be.npmiddenkust.athena

import android.content.Context
import android.util.Log
import be.npmiddenkust.athena.map.AthenaMapRuntimeBridge
import be.npmiddenkust.athena.map.AthenaMapTileTemplates
import be.npmiddenkust.athena.map.BoundingBoxData
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.IOException
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.tan
import kotlin.time.Duration.Companion.milliseconds

internal data class TileDownloadResult(
    val totalTiles: Int,
    val downloadedTiles: Int,
    val alreadyCachedTiles: Int,
    val failedTiles: Int,
)

/**
 * Beheert de lokale offline kaarttegelcache voor NGI CartoWeb.be (`topo` + `topo_grey`) en
 * Esri World Imagery satellietbeelden, gekoppeld aan MapLibre's [AthenaMapRuntimeBridge],
 * evenals de lokaal gecachete routepolylijn voor offline navigatie.
 */
internal object OfflineMapCacheManager {
    private const val TAG = "OfflineMapCacheManager"
    private const val TILE_CACHE_DIR_NAME = "athena_map_tiles"
    private const val LEGACY_OSMDROID_DIR_NAME = "osmdroid"
    private const val MAPLIBRE_DB_PREFIX = "maplibre-cache.db"
    private const val TILE_CACHE_MAX_BYTES = 250L * 1024L * 1024L
    private const val BLOCK_MARGIN_METERS = 500.0
    private const val METERS_PER_DEGREE_LAT = 111_320.0
    private const val TILE_REQUEST_DELAY_MS = 60L
    private const val CACHED_ROUTE_FILE_NAME = "cached_route_polyline.json"
    private const val CACHED_ROUTE_TEMP_NAME = "cached_route_polyline.tmp"

    private const val NGI_TOPO_PREFIX =
        "https://cartoweb.wmts.ngi.be/1.0.0/topo/default/3857/"
    private const val NGI_TOPO_GREY_PREFIX =
        "https://cartoweb.wmts.ngi.be/1.0.0/topo_grey/default/3857/"
    private const val NGI_CROSSBORDER_PREFIX =
        "https://cartoweb.wmts.ngi.be/1.0.0/crossborder/default/3857/"
    private const val ESRI_SATELLITE_PREFIX =
        "https://server.arcgisonline.com/ArcGIS/rest/services/World_Imagery/MapServer/tile/"

    private data class TileSourceSpec(
        val key: String,
        val urlTemplate: String,
        val minZoom: Int,
        val maxZoom: Int,
    )

    private data class TileCoord(
        val z: Int,
        val x: Int,
        val y: Int,
    )

    private val offlineTileSources: List<TileSourceSpec> = listOf(
        TileSourceSpec(
            key = "ngi_topo",
            urlTemplate = AthenaMapTileTemplates.NGI_TOPO,
            minZoom = AthenaMapTileTemplates.NGI_MIN_TILE_ZOOM,
            maxZoom = AthenaMapTileTemplates.NGI_MAX_TILE_ZOOM,
        ),
        TileSourceSpec(
            key = "ngi_topo_grey",
            urlTemplate = AthenaMapTileTemplates.NGI_TOPO_GREY,
            minZoom = AthenaMapTileTemplates.NGI_MIN_TILE_ZOOM,
            maxZoom = AthenaMapTileTemplates.NGI_MAX_TILE_ZOOM,
        ),
        TileSourceSpec(
            key = "esri_satellite",
            urlTemplate = AthenaMapTileTemplates.ESRI_SATELLITE,
            minZoom = AthenaMapTileTemplates.NGI_MIN_TILE_ZOOM,
            maxZoom = AthenaMapTileTemplates.SATELLITE_MAX_TILE_ZOOM,
        ),
    )

    private val configLock = Any()

    @Volatile
    private var defaultsApplied = false

    @Volatile
    private var dirsConfigured = false

    /**
     * Configureert MapLibre's [AthenaMapRuntimeBridge] vóór het eerste kaartscherm opent,
     * zodat lokaal opgeslagen NGI/Esri-tegels zonder netwerk geleverd worden en de
     * ambient-cachelimiet op 250 MB staat.
     */
    fun applyConfigurationDefaults(context: Context) {
        if (defaultsApplied) return
        val appContext = context.applicationContext ?: context
        synchronized(configLock) {
            if (defaultsApplied) return
            val tileCacheDir = File(appContext.cacheDir, TILE_CACHE_DIR_NAME)
            val userAgent = "${appContext.packageName}/Athena-Android"
            AthenaMapRuntimeBridge.configureDefaultRuntime(
                userAgent = userAgent,
                maximumAmbientCacheBytes = TILE_CACHE_MAX_BYTES,
                hasCachedTile = { url ->
                    val file = cacheFileForUrl(tileCacheDir, url)
                    file != null && file.isFile && file.length() > 0L
                },
                readCachedTile = { url ->
                    val file = cacheFileForUrl(tileCacheDir, url)
                    if (file != null && file.isFile) {
                        runCatching { file.readBytes() }.getOrNull()
                    } else {
                        null
                    }
                },
            )
            defaultsApplied = true
        }
    }

    /**
     * Maakt de lokale kaarttegelcache-map éénmalig aan (bedoeld voor `Dispatchers.IO`).
     */
    fun configure(context: Context) {
        if (dirsConfigured) return
        val appContext = context.applicationContext ?: context
        applyConfigurationDefaults(appContext)
        synchronized(configLock) {
            if (dirsConfigured) return
            val tileCacheDir = File(appContext.cacheDir, TILE_CACHE_DIR_NAME)
            if (!tileCacheDir.exists()) {
                tileCacheDir.mkdirs()
            }
            dirsConfigured = true
        }
    }

    /**
     * Downloadt NGI CartoWeb.be (`topo` en `topo_grey` voor donker/roodlicht) en Esri satelliet-
     * kaarttegels voor een reeks 1 × 1 km UTM-hokcodes met 500 m marge.
     * Rate-limited en volledig annuleerbaar via coroutine-annulering.
     */
    suspend fun downloadTilesForBlockCodes(
        context: Context,
        blockCodes: Set<String>,
        zoomMin: Int = 13,
        zoomMax: Int = 16,
        onProgress: (Int, Int) -> Unit,
    ): TileDownloadResult {
        val blocks = AssignedRouteGeometry.fromCodes(blockCodes)
        return downloadTilesInternal(
            context = context,
            blocks = blocks,
            zoomMin = zoomMin,
            zoomMax = zoomMax,
            onProgress = onProgress,
        )
    }

    /**
     * Berekent de huidige bestandsgrootte (in bytes) van de lokale NGI/MapLibre-tegelcache
     * (inclusief MapLibre ambient-database) en de gecachete routepolylijn op een achtergrondthread.
     */
    suspend fun readCacheSizeBytes(context: Context): Long = withContext(Dispatchers.IO) {
        val appContext = context.applicationContext ?: context
        applyConfigurationDefaults(appContext)

        val tileCacheDir = File(appContext.cacheDir, TILE_CACHE_DIR_NAME)
        val offlineDirBytes = if (tileCacheDir.exists()) {
            tileCacheDir.walkTopDown().filter { it.isFile }.sumOf { it.length() }
        } else {
            0L
        }

        val maplibreDbBytes = appContext.cacheDir.listFiles()
            ?.filter { it.isFile && it.name.startsWith(MAPLIBRE_DB_PREFIX) }
            ?.sumOf { it.length() }
            ?: 0L

        val legacyOsmDir = File(appContext.cacheDir, LEGACY_OSMDROID_DIR_NAME)
        val legacyBytes = if (legacyOsmDir.exists()) {
            legacyOsmDir.walkTopDown().filter { it.isFile }.sumOf { it.length() }
        } else {
            0L
        }

        val routeFile = File(appContext.filesDir, CACHED_ROUTE_FILE_NAME)
        val routeBytes = if (routeFile.exists()) routeFile.length() else 0L
        (offlineDirBytes + maplibreDbBytes + legacyBytes + routeBytes).coerceAtLeast(0L)
    }

    /**
     * Wist de volledige lokale offline kaarttegelcache, MapLibre's ambient-cache,
     * eventuele oude OSMDroid-restanten en de gecachete routepolylijn.
     */
    suspend fun clearCache(context: Context) = withContext(Dispatchers.IO) {
        val appContext = context.applicationContext ?: context
        configure(appContext)

        val tileCacheDir = File(appContext.cacheDir, TILE_CACHE_DIR_NAME)
        if (tileCacheDir.exists()) {
            tileCacheDir.walkBottomUp().forEach { entry ->
                if (entry != tileCacheDir) runCatching { entry.delete() }
            }
        } else {
            tileCacheDir.mkdirs()
        }

        val legacyOsmDir = File(appContext.cacheDir, LEGACY_OSMDROID_DIR_NAME)
        if (legacyOsmDir.exists()) {
            runCatching { legacyOsmDir.deleteRecursively() }
        }

        AthenaMapRuntimeBridge.clearAmbientCache()
        runCatching { File(appContext.filesDir, CACHED_ROUTE_FILE_NAME).delete() }
    }

    /**
     * Slaat de berekende routepolylijn lokaal op zodat `NavigationActivity` offline een
     * fallback-lijn kan tonen.
     */
    fun saveCachedRoutePolyline(
        context: Context,
        points: List<GeoCoordinate>,
        mode: RouteMode? = null,
    ) {
        val appContext = context.applicationContext ?: context
        val validPoints = points.filter { it.isValid }
        val coordinatesArray = JSONArray()
        validPoints.forEach { point ->
            coordinatesArray.put(
                JSONArray()
                    .put(point.latitude)
                    .put(point.longitude),
            )
        }
        val payload = JSONObject()
            .put("savedAtMillis", System.currentTimeMillis())
            .put("mode", mode?.name ?: JSONObject.NULL)
            .put("points", coordinatesArray)
            .toString()

        val targetFile = File(appContext.filesDir, CACHED_ROUTE_FILE_NAME)
        val tempFile = File(appContext.filesDir, CACHED_ROUTE_TEMP_NAME)
        try {
            tempFile.writeText(payload, Charsets.UTF_8)
            if (!tempFile.renameTo(targetFile)) {
                targetFile.writeText(payload, Charsets.UTF_8)
                tempFile.delete()
            }
        } catch (error: IOException) {
            Log.e(TAG, "Routepolylijn lokaal opslaan mislukt", error)
            tempFile.delete()
        }
    }

    /**
     * Laadt de laatst berekende routepolylijn uit lokale app-opslag (of lege lijst indien afwezig).
     */
    fun loadCachedRoutePolyline(context: Context): List<GeoCoordinate> {
        val appContext = context.applicationContext ?: context
        val file = File(appContext.filesDir, CACHED_ROUTE_FILE_NAME)
        if (!file.exists()) return emptyList()
        return try {
            val root = JSONObject(file.readText(Charsets.UTF_8))
            val array = root.optJSONArray("points") ?: return emptyList()
            val result = ArrayList<GeoCoordinate>(array.length())
            for (index in 0 until array.length()) {
                val pair = array.optJSONArray(index) ?: continue
                if (pair.length() < 2) continue
                val lat = pair.optDouble(0, Double.NaN)
                val lon = pair.optDouble(1, Double.NaN)
                val coord = GeoCoordinate(lat, lon)
                if (coord.isValid) {
                    result.add(coord)
                }
            }
            result
        } catch (error: Exception) {
            Log.w(TAG, "Gecachete routepolylijn kon niet worden gelezen", error)
            emptyList()
        }
    }

    private suspend fun downloadTilesInternal(
        context: Context,
        blocks: List<AssignedBlockGeometry>,
        zoomMin: Int,
        zoomMax: Int,
        onProgress: (Int, Int) -> Unit,
    ): TileDownloadResult {
        require(blocks.isNotEmpty()) { "Selecteer minstens één UTM-hok om offline op te slaan." }
        require(zoomMin <= zoomMax) { "Ongeldig zoombereik ($zoomMin..$zoomMax)." }

        val appContext = context.applicationContext ?: context
        return withContext(Dispatchers.IO) {
            configure(appContext)
            val tileCacheDir = File(appContext.cacheDir, TILE_CACHE_DIR_NAME)

            val tileWork = ArrayList<Pair<TileSourceSpec, TileCoord>>()
            offlineTileSources.forEach { source ->
                val effectiveMin = maxOf(zoomMin, source.minZoom)
                val effectiveMax = minOf(zoomMax, source.maxZoom)
                if (effectiveMin <= effectiveMax) {
                    val coords = collectTileCoordsForBlocks(blocks, effectiveMin, effectiveMax)
                    coords.forEach { coord ->
                        tileWork.add(source to coord)
                    }
                }
            }

            val total = tileWork.size
            withContext(Dispatchers.Main) {
                onProgress(0, total)
            }
            if (total == 0) {
                return@withContext TileDownloadResult(0, 0, 0, 0)
            }

            val httpClient = AndroidOkHttpClient.clientFor(
                context = appContext,
                readTimeoutSeconds = 20L,
                callTimeoutSeconds = 25L,
            )
            val userAgent = "${appContext.packageName}/Athena-Android"

            var processed = 0
            var downloaded = 0
            var alreadyCached = 0
            var failed = 0

            for ((source, coord) in tileWork) {
                currentCoroutineContext().ensureActive()

                val url = AthenaMapTileTemplates.formatUrl(source.urlTemplate, coord.z, coord.x, coord.y)
                val targetFile = cacheFileForUrl(tileCacheDir, url)
                val cached = targetFile != null && targetFile.isFile && targetFile.length() > 0L

                var didNetworkCall = false
                if (cached) {
                    alreadyCached++
                } else if (targetFile != null) {
                    didNetworkCall = true
                    val success = downloadAndStoreTile(
                        httpClient = httpClient,
                        url = url,
                        targetFile = targetFile,
                        userAgent = userAgent,
                    )
                    if (success) {
                        downloaded++
                    } else {
                        failed++
                    }
                } else {
                    failed++
                }

                processed++
                withContext(Dispatchers.Main) {
                    onProgress(processed, total)
                }

                if (didNetworkCall && processed < total) {
                    delay(TILE_REQUEST_DELAY_MS.milliseconds)
                }
            }

            TileDownloadResult(
                totalTiles = total,
                downloadedTiles = downloaded,
                alreadyCachedTiles = alreadyCached,
                failedTiles = failed,
            )
        }
    }

    private fun cacheFileForUrl(tileCacheDir: File, url: String): File? {
        val (bucket, rawRelPath) = when {
            url.startsWith(NGI_TOPO_PREFIX) -> "ngi_topo" to url.removePrefix(NGI_TOPO_PREFIX)
            url.startsWith(NGI_TOPO_GREY_PREFIX) -> "ngi_topo_grey" to url.removePrefix(NGI_TOPO_GREY_PREFIX)
            url.startsWith(NGI_CROSSBORDER_PREFIX) -> "ngi_crossborder" to url.removePrefix(NGI_CROSSBORDER_PREFIX)
            url.startsWith(ESRI_SATELLITE_PREFIX) -> "esri_satellite" to "${url.removePrefix(ESRI_SATELLITE_PREFIX)}.jpg"
            else -> return null
        }
        val cleanRel = rawRelPath.substringBefore('?').trimStart('/')
        if (cleanRel.isBlank() || cleanRel.contains("..")) return null
        return File(File(tileCacheDir, bucket), cleanRel)
    }

    private fun collectTileCoordsForBlocks(
        blocks: List<AssignedBlockGeometry>,
        zoomMin: Int,
        zoomMax: Int,
    ): List<TileCoord> {
        val uniqueCoords = LinkedHashSet<TileCoord>()
        val expandedBoxes = blocks.mapNotNull(::expandedBoundingBoxForBlock)

        for (zoom in zoomMin..zoomMax) {
            val maxTileCoord = (1 shl zoom) - 1
            for (box in expandedBoxes) {
                val left = lonToTileX(box.lonWest, zoom).coerceIn(0, maxTileCoord)
                val right = lonToTileX(box.lonEast, zoom).coerceIn(0, maxTileCoord)
                val top = latToTileY(box.latNorth, zoom).coerceIn(0, maxTileCoord)
                val bottom = latToTileY(box.latSouth, zoom).coerceIn(0, maxTileCoord)
                val xStart = minOf(left, right)
                val xEnd = maxOf(left, right)
                val yStart = minOf(top, bottom)
                val yEnd = maxOf(top, bottom)
                for (x in xStart..xEnd) {
                    for (y in yStart..yEnd) {
                        uniqueCoords.add(TileCoord(zoom, x, y))
                    }
                }
            }
        }
        return uniqueCoords.toList()
    }

    private fun expandedBoundingBoxForBlock(block: AssignedBlockGeometry): BoundingBoxData? {
        if (block.corners.isEmpty()) return null
        val latMin = block.corners.minOf { it.latitude }
        val latMax = block.corners.maxOf { it.latitude }
        val lonMin = block.corners.minOf { it.longitude }
        val lonMax = block.corners.maxOf { it.longitude }
        val midLatRad = ((latMin + latMax) / 2.0) * (PI / 180.0)
        val deltaLat = BLOCK_MARGIN_METERS / METERS_PER_DEGREE_LAT
        val deltaLon = BLOCK_MARGIN_METERS / (METERS_PER_DEGREE_LAT * cos(midLatRad).coerceAtLeast(0.1))
        return BoundingBoxData(
            latNorth = (latMax + deltaLat).coerceAtMost(85.0511),
            lonEast = (lonMax + deltaLon).coerceAtMost(180.0),
            latSouth = (latMin - deltaLat).coerceAtLeast(-85.0511),
            lonWest = (lonMin - deltaLon).coerceAtLeast(-180.0),
        )
    }

    private fun lonToTileX(lonDeg: Double, zoom: Int): Int {
        val n = (1 shl zoom).toDouble()
        return floor(((lonDeg + 180.0) / 360.0) * n).toInt()
    }

    private fun latToTileY(latDeg: Double, zoom: Int): Int {
        val clampedLat = latDeg.coerceIn(-85.0511, 85.0511)
        val latRad = clampedLat * (PI / 180.0)
        val n = (1 shl zoom).toDouble()
        return floor((1.0 - ln(tan(latRad) + 1.0 / cos(latRad)) / PI) / 2.0 * n).toInt()
    }

    private suspend fun downloadAndStoreTile(
        httpClient: okhttp3.OkHttpClient,
        url: String,
        targetFile: File,
        userAgent: String,
    ): Boolean {
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", userAgent)
            .build()

        return try {
            val call = httpClient.newCall(request)
            currentCoroutineContext().ensureActive()
            call.execute().use { response ->
                if (!response.isSuccessful) return false
                val bytes = response.body?.bytes()
                if (bytes == null || bytes.isEmpty()) return false
                targetFile.parentFile?.mkdirs()
                val tmp = File(targetFile.parentFile, "${targetFile.name}.tmp")
                tmp.writeBytes(bytes)
                if (!tmp.renameTo(targetFile)) {
                    targetFile.writeBytes(bytes)
                    tmp.delete()
                }
                true
            }
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            Log.w(TAG, "Tegel downloaden mislukt ($url): ${error.message}")
            false
        }
    }
}

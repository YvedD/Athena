package be.npmiddenkust.athena

import android.content.Context
import android.location.Location
import android.util.Log
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import org.osmdroid.config.Configuration
import org.osmdroid.tileprovider.modules.IFilesystemCache
import org.osmdroid.tileprovider.modules.SqlTileWriter
import org.osmdroid.tileprovider.tilesource.OnlineTileSourceBase
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.util.BoundingBox
import org.osmdroid.util.GeoPoint
import org.osmdroid.util.MapTileIndex
import org.osmdroid.views.MapView
import java.io.ByteArrayInputStream
import java.io.File
import java.io.IOException
import kotlin.math.cos
import kotlin.time.Duration.Companion.milliseconds

internal data class TileDownloadResult(
    val totalTiles: Int,
    val downloadedTiles: Int,
    val alreadyCachedTiles: Int,
    val failedTiles: Int
)

internal object OfflineMapCacheManager {
    private const val TAG = "OfflineMapCacheManager"
    private const val OSMDROID_DIR_NAME = "osmdroid"
    private const val OSMDROID_TILES_DIR_NAME = "tiles"
    private const val TILE_CACHE_MAX_BYTES = 250L * 1024L * 1024L
    private const val TILE_CACHE_TRIM_BYTES = 200L * 1024L * 1024L
    private const val TILE_EXPIRATION_OVERRIDE_MS = 30L * 24L * 60L * 60L * 1000L
    private const val BLOCK_MARGIN_METERS = 500.0
    private const val METERS_PER_DEGREE_LAT = 111_320.0
    private const val TILE_REQUEST_DELAY_MS = 60L
    private const val CACHED_ROUTE_FILE_NAME = "cached_route_polyline.json"
    private const val CACHED_ROUTE_TEMP_NAME = "cached_route_polyline.tmp"

    private val configLock = Any()

    @Volatile
    private var defaultsApplied = false

    @Volatile
    private var dirsConfigured = false

    /**
     * Stelt de osmdroid-paden en cache-instellingen in vóór een MapView geïnflate wordt,
     * zodat SqlTileWriter meteen de juiste interne cachemap gebruikt zonder zware externe opslagscan.
     */
    fun applyConfigurationDefaults(context: Context) {
        if (defaultsApplied) return
        val appContext = context.applicationContext ?: context
        synchronized(configLock) {
            if (defaultsApplied) return
            val baseDir = File(appContext.cacheDir, OSMDROID_DIR_NAME)
            val tileCacheDir = File(baseDir, OSMDROID_TILES_DIR_NAME)
            val config = Configuration.getInstance()
            config.userAgentValue = "${appContext.packageName}/Athena-Android"
            config.osmdroidBasePath = baseDir
            config.osmdroidTileCache = tileCacheDir
            config.tileFileSystemCacheMaxBytes = TILE_CACHE_MAX_BYTES
            config.tileFileSystemCacheTrimBytes = TILE_CACHE_TRIM_BYTES
            config.expirationOverrideDuration = TILE_EXPIRATION_OVERRIDE_MS
            defaultsApplied = true
        }
    }

    /**
     * Configureert osmdroid éénmalig en maakt de benodigde cachemappen aan (bedoeld voor Dispatchers.IO).
     */
    fun configure(context: Context) {
        if (dirsConfigured) return
        val appContext = context.applicationContext ?: context
        applyConfigurationDefaults(appContext)
        synchronized(configLock) {
            if (dirsConfigured) return
            val config = Configuration.getInstance()
            val baseDir = config.osmdroidBasePath ?: File(appContext.cacheDir, OSMDROID_DIR_NAME)
            val tileCacheDir = config.osmdroidTileCache ?: File(baseDir, OSMDROID_TILES_DIR_NAME)
            if (!baseDir.exists()) {
                baseDir.mkdirs()
            }
            if (!tileCacheDir.exists()) {
                tileCacheDir.mkdirs()
            }
            dirsConfigured = true
        }
    }

    /**
     * Downloadt kaarttegels (OpenTopoMap, Mapnik nacht/roodlicht en Esri satelliet) voor de
     * geselecteerde UTM-hokken met 500 m marge naar de lokale osmdroid-cache.
     * Rate-limited en volledig annuleerbaar via coroutine-annulering.
     */
    suspend fun downloadTilesForBlocks(
        context: Context,
        mapView: MapView,
        blocks: List<AssignedBlockGeometry>,
        zoomMin: Int = 13,
        zoomMax: Int = 16,
        onProgress: (Int, Int) -> Unit
    ): TileDownloadResult {
        val (activeSource, mapTileWriter) = withContext(Dispatchers.Main.immediate) {
            val provider = mapView.tileProvider
            val source = provider?.tileSource as? OnlineTileSourceBase
            val writer = provider?.tileWriter
            source to writer
        }
        return downloadTilesInternal(
            context = context,
            blocks = blocks,
            activeSource = activeSource,
            externalTileWriter = mapTileWriter,
            zoomMin = zoomMin,
            zoomMax = zoomMax,
            onProgress = onProgress
        )
    }

    /**
     * Downloadt kaarttegels rechtstreeks voor een reeks 1 × 1 km UTM-hokcodes zonder MapView
     * (bv. vanuit het Instellingenscherm).
     */
    suspend fun downloadTilesForBlockCodes(
        context: Context,
        blockCodes: Set<String>,
        zoomMin: Int = 13,
        zoomMax: Int = 16,
        onProgress: (Int, Int) -> Unit
    ): TileDownloadResult {
        val blocks = AssignedRouteGeometry.fromCodes(blockCodes)
        return downloadTilesInternal(
            context = context,
            blocks = blocks,
            activeSource = null,
            externalTileWriter = null,
            zoomMin = zoomMin,
            zoomMax = zoomMax,
            onProgress = onProgress
        )
    }

    /**
     * Berekent de huidige bestandsgrootte (in bytes) van de lokale osmdroid-tegelcache en
     * gecachete routepolylijn op een achtergrondthread.
     */
    suspend fun readCacheSizeBytes(context: Context): Long = withContext(Dispatchers.IO) {
        val appContext = context.applicationContext ?: context
        applyConfigurationDefaults(appContext)
        val baseDir = Configuration.getInstance().osmdroidBasePath
            ?: File(appContext.cacheDir, OSMDROID_DIR_NAME)
        val dirBytes = if (baseDir.exists()) {
            baseDir.walkTopDown().filter { it.isFile }.sumOf { it.length() }
        } else {
            0L
        }
        val routeFile = File(appContext.filesDir, CACHED_ROUTE_FILE_NAME)
        val routeBytes = if (routeFile.exists()) routeFile.length() else 0L
        (dirBytes + routeBytes).coerceAtLeast(0L)
    }

    /**
     * Wist de volledige lokale offline kaarttegelcache en gecachete routepolylijn.
     */
    suspend fun clearCache(context: Context) = withContext(Dispatchers.IO) {
        val appContext = context.applicationContext ?: context
        configure(appContext)
        runCatching {
            val writer = SqlTileWriter()
            try {
                writer.purgeCache()
            } finally {
                writer.onDetach()
            }
        }
        val baseDir = Configuration.getInstance().osmdroidBasePath
            ?: File(appContext.cacheDir, OSMDROID_DIR_NAME)
        if (baseDir.exists()) {
            baseDir.walkBottomUp().forEach { entry ->
                if (entry != baseDir) runCatching { entry.delete() }
            }
        }
        val tileCacheDir = Configuration.getInstance().osmdroidTileCache
            ?: File(baseDir, OSMDROID_TILES_DIR_NAME)
        if (!tileCacheDir.exists()) {
            tileCacheDir.mkdirs()
        }
        runCatching { File(appContext.filesDir, CACHED_ROUTE_FILE_NAME).delete() }
    }

    private suspend fun downloadTilesInternal(
        context: Context,
        blocks: List<AssignedBlockGeometry>,
        activeSource: OnlineTileSourceBase?,
        externalTileWriter: IFilesystemCache?,
        zoomMin: Int,
        zoomMax: Int,
        onProgress: (Int, Int) -> Unit
    ): TileDownloadResult {
        require(blocks.isNotEmpty()) { "Selecteer minstens één UTM-hok om offline op te slaan." }
        require(zoomMin <= zoomMax) { "Ongeldig zoombereik ($zoomMin..$zoomMax)." }

        val appContext = context.applicationContext ?: context
        return withContext(Dispatchers.IO) {
            configure(appContext)

            val sources = buildTileSourceList(activeSource)
            val tileWork = ArrayList<Pair<OnlineTileSourceBase, Long>>()
            sources.forEach { source ->
                val effectiveMin = maxOf(zoomMin, source.minimumZoomLevel)
                val effectiveMax = minOf(zoomMax, source.maximumZoomLevel)
                if (effectiveMin <= effectiveMax) {
                    val indices = collectTileIndicesForBlocks(blocks, effectiveMin, effectiveMax)
                    indices.forEach { tileIndex ->
                        tileWork.add(source to tileIndex)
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

            val ownedWriter = if (externalTileWriter == null) SqlTileWriter() else null
            val tileWriter: IFilesystemCache = externalTileWriter ?: checkNotNull(ownedWriter)
            val httpClient = AndroidOkHttpClient.clientFor(
                context = appContext,
                readTimeoutSeconds = 20L,
                callTimeoutSeconds = 25L
            )
            val userAgent = Configuration.getInstance().userAgentValue
                ?.takeIf(String::isNotBlank)
                ?: "${appContext.packageName}/Athena-Android"

            var processed = 0
            var downloaded = 0
            var alreadyCached = 0
            var failed = 0

            try {
                for ((source, tileIndex) in tileWork) {
                    currentCoroutineContext().ensureActive()

                    val cached = runCatching { tileWriter.exists(source, tileIndex) }.getOrDefault(false)
                    var didNetworkCall = false
                    if (cached) {
                        alreadyCached++
                    } else {
                        didNetworkCall = true
                        val success = downloadAndStoreTile(
                            httpClient = httpClient,
                            tileWriter = tileWriter,
                            source = source,
                            tileIndex = tileIndex,
                            userAgent = userAgent
                        )
                        if (success) {
                            downloaded++
                        } else {
                            failed++
                        }
                    }

                    processed++
                    withContext(Dispatchers.Main) {
                        onProgress(processed, total)
                    }

                    if (didNetworkCall && processed < total) {
                        delay(TILE_REQUEST_DELAY_MS.milliseconds)
                    }
                }
            } finally {
                runCatching { ownedWriter?.onDetach() }
            }

            TileDownloadResult(
                totalTiles = total,
                downloadedTiles = downloaded,
                alreadyCachedTiles = alreadyCached,
                failedTiles = failed
            )
        }
    }

    /**
     * Slaat de berekende routepolylijn lokaal op zodat NavigationActivity offline een fallback-lijn kan tonen.
     */
    fun saveCachedRoutePolyline(
        context: Context,
        points: List<GeoPoint>,
        mode: RouteMode? = null
    ) {
        val appContext = context.applicationContext ?: context
        val validPoints = points.filter {
            it.latitude.isFinite() && it.latitude in -90.0..90.0 &&
                it.longitude.isFinite() && it.longitude in -180.0..180.0
        }
        val coordinatesArray = JSONArray()
        validPoints.forEach { point ->
            coordinatesArray.put(
                JSONArray()
                    .put(point.latitude)
                    .put(point.longitude)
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
    fun loadCachedRoutePolyline(context: Context): List<GeoPoint> {
        val appContext = context.applicationContext ?: context
        val file = File(appContext.filesDir, CACHED_ROUTE_FILE_NAME)
        if (!file.exists()) return emptyList()
        return try {
            val root = JSONObject(file.readText(Charsets.UTF_8))
            val array = root.optJSONArray("points") ?: return emptyList()
            val result = ArrayList<GeoPoint>(array.length())
            for (index in 0 until array.length()) {
                val pair = array.optJSONArray(index) ?: continue
                if (pair.length() < 2) continue
                val lat = pair.optDouble(0, Double.NaN)
                val lon = pair.optDouble(1, Double.NaN)
                if (lat.isFinite() && lat in -90.0..90.0 &&
                    lon.isFinite() && lon in -180.0..180.0
                ) {
                    result.add(GeoPoint(lat, lon))
                }
            }
            result
        } catch (error: Exception) {
            Log.w(TAG, "Gecachete routepolylijn kon niet worden gelezen", error)
            emptyList()
        }
    }

    /**
     * Extraheert het relevante deel van de gecachete routelijn tussen [origin] en [destination].
     * Valt terug op een directe richtingslijn `[origin, destination]` als er geen passende cache-etappe is.
     */
    fun extractCachedLegPoints(
        fullRoute: List<GeoPoint>,
        origin: GeoPoint,
        destination: GeoPoint,
        maxOriginSnapMeters: Double = 800.0,
        maxDestinationSnapMeters: Double = 350.0
    ): List<GeoPoint> {
        if (fullRoute.size < 2) {
            return listOf(origin, destination)
        }

        val distanceBuffer = FloatArray(1)
        fun dist(a: GeoPoint, b: GeoPoint): Double {
            Location.distanceBetween(a.latitude, a.longitude, b.latitude, b.longitude, distanceBuffer)
            return distanceBuffer[0].toDouble()
        }

        var bestStartIdx = -1
        var bestStartDist = Double.POSITIVE_INFINITY
        for (i in 0 until fullRoute.lastIndex) {
            val d = dist(origin, fullRoute[i])
            if (d < bestStartDist) {
                bestStartDist = d
                bestStartIdx = i
            }
        }
        if (bestStartIdx < 0 || bestStartDist > maxOriginSnapMeters) {
            return listOf(origin, destination)
        }

        var bestEndIdx = -1
        var bestEndDist = Double.POSITIVE_INFINITY
        for (i in (bestStartIdx + 1)..fullRoute.lastIndex) {
            val d = dist(destination, fullRoute[i])
            if (d < bestEndDist) {
                bestEndDist = d
                bestEndIdx = i
            }
        }

        if (bestEndIdx > bestStartIdx && bestEndDist <= maxDestinationSnapMeters) {
            val slice = ArrayList<GeoPoint>(bestEndIdx - bestStartIdx + 3)
            slice.add(origin)
            for (i in bestStartIdx..bestEndIdx) {
                slice.add(fullRoute[i])
            }
            slice.add(destination)
            return slice
        }

        return listOf(origin, destination)
    }

    private fun buildTileSourceList(activeSource: OnlineTileSourceBase?): List<OnlineTileSourceBase> {
        val ordered = LinkedHashMap<String, OnlineTileSourceBase>()
        fun add(source: OnlineTileSourceBase?) {
            if (source != null) {
                ordered.putIfAbsent(source.name(), source)
            }
        }
        add(activeSource)
        add(AthenaMapTileSources.openTopoMap)
        add(TileSourceFactory.MAPNIK)
        add(AthenaMapTileSources.satellite)
        return ordered.values.toList()
    }

    private fun collectTileIndicesForBlocks(
        blocks: List<AssignedBlockGeometry>,
        zoomMin: Int,
        zoomMax: Int
    ): List<Long> {
        val tileSystem = MapView.getTileSystem()
        val uniqueIndices = LinkedHashSet<Long>()
        val expandedBoxes = blocks.mapNotNull(::expandedBoundingBoxForBlock)

        for (zoom in zoomMin..zoomMax) {
            val maxTileCoord = (1 shl zoom) - 1
            for (box in expandedBoxes) {
                val left = tileSystem.getTileXFromLongitude(box.lonWest, zoom).coerceIn(0, maxTileCoord)
                val right = tileSystem.getTileXFromLongitude(box.lonEast, zoom).coerceIn(0, maxTileCoord)
                val top = tileSystem.getTileYFromLatitude(box.latNorth, zoom).coerceIn(0, maxTileCoord)
                val bottom = tileSystem.getTileYFromLatitude(box.latSouth, zoom).coerceIn(0, maxTileCoord)
                val xStart = minOf(left, right)
                val xEnd = maxOf(left, right)
                val yStart = minOf(top, bottom)
                val yEnd = maxOf(top, bottom)
                for (x in xStart..xEnd) {
                    for (y in yStart..yEnd) {
                        uniqueIndices.add(MapTileIndex.getTileIndex(zoom, x, y))
                    }
                }
            }
        }
        return uniqueIndices.toList()
    }

    private fun expandedBoundingBoxForBlock(block: AssignedBlockGeometry): BoundingBox? {
        if (block.corners.isEmpty()) return null
        val latMin = block.corners.minOf { it.latitude }
        val latMax = block.corners.maxOf { it.latitude }
        val lonMin = block.corners.minOf { it.longitude }
        val lonMax = block.corners.maxOf { it.longitude }
        val midLatRad = Math.toRadians((latMin + latMax) / 2.0)
        val deltaLat = BLOCK_MARGIN_METERS / METERS_PER_DEGREE_LAT
        val deltaLon = BLOCK_MARGIN_METERS / (METERS_PER_DEGREE_LAT * cos(midLatRad).coerceAtLeast(0.1))
        return BoundingBox(
            (latMax + deltaLat).coerceAtMost(85.0511),
            (lonMax + deltaLon).coerceAtMost(180.0),
            (latMin - deltaLat).coerceAtLeast(-85.0511),
            (lonMin - deltaLon).coerceAtLeast(-180.0)
        )
    }

    private suspend fun downloadAndStoreTile(
        httpClient: okhttp3.OkHttpClient,
        tileWriter: IFilesystemCache,
        source: OnlineTileSourceBase,
        tileIndex: Long,
        userAgent: String
    ): Boolean {
        val url = try {
            source.getTileURLString(tileIndex)
        } catch (error: Exception) {
            Log.w(TAG, "Kon tegel-URL niet opbouwen voor ${source.name()}", error)
            return false
        }
        if (url.isNullOrBlank()) return false

        val request = Request.Builder()
            .url(url)
            .header("User-Agent", userAgent)
            .build()

        return try {
            val call = httpClient.newCall(request)
            currentCoroutineContext().ensureActive()
            call.execute().use { response ->
                if (!response.isSuccessful) {
                    return false
                }
                val bytes = response.body?.bytes()
                if (bytes == null || bytes.isEmpty()) {
                    return false
                }
                val expirationMillis = System.currentTimeMillis() + TILE_EXPIRATION_OVERRIDE_MS
                tileWriter.saveFile(
                    source,
                    tileIndex,
                    ByteArrayInputStream(bytes),
                    expirationMillis
                )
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

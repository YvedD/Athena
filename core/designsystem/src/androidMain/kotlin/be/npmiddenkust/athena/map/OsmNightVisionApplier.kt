package be.npmiddenkust.athena.map

import android.content.Context
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.DashPathEffect
import org.osmdroid.config.Configuration
import org.osmdroid.tileprovider.tilesource.OnlineTileSourceBase
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.util.MapTileIndex
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.TilesOverlay
import java.io.File

/**
 * Tile sources, offline cache-configuratie en kleurfilters (dag, donker, satelliet en roodlicht)
 * voor de Android OSMDroid-implementatie van [AthenaMapSurface].
 */
internal object OsmNightVisionApplier {
    private const val OSMDROID_DIR_NAME = "osmdroid"
    private const val OSMDROID_TILES_DIR_NAME = "tiles"
    private const val TILE_CACHE_MAX_BYTES = 250L * 1024L * 1024L
    private const val TILE_CACHE_TRIM_BYTES = 200L * 1024L * 1024L
    private const val TILE_EXPIRATION_OVERRIDE_MS = 30L * 24L * 60L * 60L * 1000L
    private const val RED_LIGHT_TILE_LUMINANCE_SCALE = 0.62f

    private val LOADING_BG_DAY = Color.rgb(216, 208, 208)
    private val LOADING_LINE_DAY = Color.rgb(200, 192, 192)
    private val LOADING_BG_DARK = Color.rgb(14, 18, 24)
    private val LOADING_LINE_DARK = Color.rgb(30, 38, 48)
    private val LOADING_BG_RED_LIGHT = Color.rgb(12, 0, 0)
    private val LOADING_LINE_RED_LIGHT = Color.rgb(38, 0, 0)

    private val configLock = Any()

    @Volatile
    private var defaultsApplied = false

    val openTopoMap: OnlineTileSourceBase = object : OnlineTileSourceBase(
        "OpenTopoMap",
        0,
        17,
        256,
        ".png",
        arrayOf(
            "https://a.tile.opentopomap.org/",
            "https://b.tile.opentopomap.org/",
            "https://c.tile.opentopomap.org/"
        )
    ) {
        override fun getTileURLString(pMapTileIndex: Long): String {
            val z = MapTileIndex.getZoom(pMapTileIndex)
            val x = MapTileIndex.getX(pMapTileIndex)
            val y = MapTileIndex.getY(pMapTileIndex)
            return "$baseUrl$z/$x/$y$mImageFilenameEnding"
        }
    }

    val satellite: OnlineTileSourceBase = object : OnlineTileSourceBase(
        "EsriWorldImagery",
        0,
        19,
        256,
        "",
        arrayOf(
            "https://server.arcgisonline.com/ArcGIS/rest/services/World_Imagery/MapServer/tile/"
        )
    ) {
        override fun getTileURLString(pMapTileIndex: Long): String {
            val z = MapTileIndex.getZoom(pMapTileIndex)
            val x = MapTileIndex.getX(pMapTileIndex)
            val y = MapTileIndex.getY(pMapTileIndex)
            return "$baseUrl$z/$y/$x"
        }
    }

    private val redLightTileColorFilter: ColorMatrixColorFilter by lazy {
        val s = RED_LIGHT_TILE_LUMINANCE_SCALE
        val matrix = ColorMatrix(
            floatArrayOf(
                -0.299f * s, -0.587f * s, -0.114f * s, 0f, 255f * s,
                0f, 0f, 0f, 0f, 0f,
                0f, 0f, 0f, 0f, 0f,
                0f, 0f, 0f, 1f, 0f
            )
        )
        ColorMatrixColorFilter(matrix)
    }

    /**
     * Stelt exact dezelfde interne osmdroid-cachepaden en limieten in als `OfflineMapCacheManager`,
     * zodat vooraf gedownloade kaarttegels 1-op-1 gedeeld worden.
     */
    fun ensureOsmDroidConfigured(context: Context) {
        if (defaultsApplied) return
        val appContext = context.applicationContext ?: context
        synchronized(configLock) {
            if (defaultsApplied) return
            val baseDir = File(appContext.cacheDir, OSMDROID_DIR_NAME)
            val tileCacheDir = File(baseDir, OSMDROID_TILES_DIR_NAME)
            val config = Configuration.getInstance()
            if (config.userAgentValue.isNullOrBlank()) {
                config.userAgentValue = "${appContext.packageName}/Athena-Android"
            }
            config.osmdroidBasePath = baseDir
            config.osmdroidTileCache = tileCacheDir
            config.tileFileSystemCacheMaxBytes = TILE_CACHE_MAX_BYTES
            config.tileFileSystemCacheTrimBytes = TILE_CACHE_TRIM_BYTES
            config.expirationOverrideDuration = TILE_EXPIRATION_OVERRIDE_MS
            defaultsApplied = true
        }
    }

    /**
     * Past kaartlaag, kleurfilter (`ColorMatrixColorFilter` voor [AthenaMapLayer.RED_LIGHT])
     * en bijpassende laadachtergrond toe op [mapView].
     */
    fun applyLayer(mapView: MapView, layer: AthenaMapLayer) {
        val targetSource = when (layer) {
            AthenaMapLayer.TOPO -> openTopoMap
            AthenaMapLayer.SATELLITE -> satellite
            AthenaMapLayer.OSM, AthenaMapLayer.DARK, AthenaMapLayer.RED_LIGHT -> TileSourceFactory.MAPNIK
        }
        if (mapView.tileProvider.tileSource.name() != targetSource.name()) {
            mapView.setTileSource(targetSource)
        }

        val tilesOverlay = mapView.overlayManager.tilesOverlay
        when (layer) {
            AthenaMapLayer.SATELLITE -> {
                tilesOverlay.setColorFilter(null)
                tilesOverlay.loadingBackgroundColor = LOADING_BG_DARK
                tilesOverlay.loadingLineColor = LOADING_LINE_DARK
                mapView.setBackgroundColor(LOADING_BG_DARK)
            }
            AthenaMapLayer.RED_LIGHT -> {
                tilesOverlay.setColorFilter(redLightTileColorFilter)
                tilesOverlay.loadingBackgroundColor = LOADING_BG_RED_LIGHT
                tilesOverlay.loadingLineColor = LOADING_LINE_RED_LIGHT
                mapView.setBackgroundColor(LOADING_BG_RED_LIGHT)
            }
            AthenaMapLayer.DARK -> {
                tilesOverlay.setColorFilter(TilesOverlay.INVERT_COLORS)
                tilesOverlay.loadingBackgroundColor = LOADING_BG_DARK
                tilesOverlay.loadingLineColor = LOADING_LINE_DARK
                mapView.setBackgroundColor(LOADING_BG_DARK)
            }
            AthenaMapLayer.TOPO, AthenaMapLayer.OSM -> {
                tilesOverlay.setColorFilter(null)
                tilesOverlay.loadingBackgroundColor = LOADING_BG_DAY
                tilesOverlay.loadingLineColor = LOADING_LINE_DAY
                mapView.setBackgroundColor(LOADING_BG_DAY)
            }
        }
    }

    fun resolveSubGridDashEffect(style: MapSubGridLineStyle): DashPathEffect? =
        when (style) {
            MapSubGridLineStyle.SOLID -> null
            MapSubGridLineStyle.DASHED -> DashPathEffect(floatArrayOf(12f, 10f), 0f)
            MapSubGridLineStyle.LONG_DASHED -> DashPathEffect(floatArrayOf(24f, 12f), 0f)
            MapSubGridLineStyle.DOTTED -> DashPathEffect(floatArrayOf(4f, 8f), 0f)
            MapSubGridLineStyle.DASH_DOT -> DashPathEffect(floatArrayOf(16f, 8f, 4f, 8f), 0f)
            MapSubGridLineStyle.DASH_DOT_DOT -> DashPathEffect(floatArrayOf(16f, 6f, 4f, 6f, 4f, 6f), 0f)
        }
}

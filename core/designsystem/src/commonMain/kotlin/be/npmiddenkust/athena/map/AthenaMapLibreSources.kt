package be.npmiddenkust.athena.map

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import org.maplibre.spatialk.geojson.BoundingBox
import org.maplibre.spatialk.geojson.Position

/**
 * Centrale tegelbron-URL's voor de officiële Belgische NGI CartoWeb.be WMTS-kaarten (top25/top10),
 * Esri World Imagery satellietbeelden en OSM-terugval buiten België.
 *
 * Publiek gedeeld met `:app` (`OfflineMapCacheManager`) zodat online weergave en offline
 * tegelcache altijd 100% identieke tegel-URL's gebruiken.
 */
object AthenaMapTileTemplates {
    const val NGI_TOPO: String =
        "https://cartoweb.wmts.ngi.be/1.0.0/topo/default/3857/{z}/{y}/{x}.png"

    const val NGI_CROSSBORDER: String =
        "https://cartoweb.wmts.ngi.be/1.0.0/crossborder/default/3857/{z}/{y}/{x}.png"

    const val NGI_TOPO_GREY: String =
        "https://cartoweb.wmts.ngi.be/1.0.0/topo_grey/default/3857/{z}/{y}/{x}.png"

    const val ESRI_SATELLITE: String =
        "https://server.arcgisonline.com/ArcGIS/rest/services/World_Imagery/MapServer/tile/{z}/{y}/{x}"

    const val OSM_FALLBACK: String =
        "https://tile.openstreetmap.org/{z}/{x}/{y}.png"

    const val NGI_TILE_SIZE: Int = 256
    const val NGI_MIN_TILE_ZOOM: Int = 0
    const val NGI_MAX_TILE_ZOOM: Int = 17
    const val NGI_MAX_CAMERA_ZOOM: Double = 17.5
    const val SATELLITE_MAX_TILE_ZOOM: Int = 18

    const val NGI_ATTRIBUTION_HTML: String = "© NGI / IGN België (CartoWeb.be)"
    const val ESRI_ATTRIBUTION_HTML: String = "© Esri, Maxar, Earthstar Geographics"
    const val OSM_ATTRIBUTION_HTML: String = "© OpenStreetMap-bijdragers"

    /**
     * Ruime dekking van België + grenszone voor NGI `crossborder`, zodat daarbuiten
     * automatisch de OSM-fallback zichtbaar blijft zonder onnodige NGI-verzoeken.
     */
    val BELGIUM_CROSSBORDER_BOUNDS: BoundingBox = BoundingBox(
        southwest = Position(longitude = 2.20, latitude = 49.30),
        northeast = Position(longitude = 6.70, latitude = 51.70),
    )

    fun formatUrl(template: String, z: Int, x: Int, y: Int): String =
        template
            .replace("{z}", z.toString())
            .replace("{x}", x.toString())
            .replace("{y}", y.toString())
}

@Immutable
internal data class AthenaRasterStyleSpec(
    val sourceKey: String,
    val primaryTileUrl: String,
    val fallbackTileUrl: String? = null,
    val fallbackAttributionHtml: String? = null,
    val primaryBounds: BoundingBox? = null,
    val maxTileZoom: Int,
    val attributionHtml: String,
    val backgroundColor: Color,
    val rasterOpacity: Float = 1f,
    val brightnessMin: Float = 0f,
    val brightnessMax: Float = 1f,
    val contrast: Float = 0f,
    val saturation: Float = 0f,
    val applyRedLightMultiply: Boolean = false,
)

internal object AthenaMapLibreSources {
    private val BG_DAY = Color(0xFFD8D0D0)
    private val BG_DARK = Color(0xFF0E1218)
    private val BG_RED_LIGHT = Color(0xFF0C0000)

    fun specFor(layer: AthenaMapLayer): AthenaRasterStyleSpec =
        when (layer) {
            AthenaMapLayer.TOPO -> AthenaRasterStyleSpec(
                sourceKey = "ngi_topo",
                primaryTileUrl = AthenaMapTileTemplates.NGI_TOPO,
                fallbackTileUrl = AthenaMapTileTemplates.OSM_FALLBACK,
                fallbackAttributionHtml = AthenaMapTileTemplates.OSM_ATTRIBUTION_HTML,
                primaryBounds = AthenaMapTileTemplates.BELGIUM_CROSSBORDER_BOUNDS,
                maxTileZoom = AthenaMapTileTemplates.NGI_MAX_TILE_ZOOM,
                attributionHtml = AthenaMapTileTemplates.NGI_ATTRIBUTION_HTML,
                backgroundColor = BG_DAY,
            )

            AthenaMapLayer.OSM -> AthenaRasterStyleSpec(
                sourceKey = "ngi_crossborder",
                primaryTileUrl = AthenaMapTileTemplates.NGI_CROSSBORDER,
                fallbackTileUrl = AthenaMapTileTemplates.OSM_FALLBACK,
                fallbackAttributionHtml = AthenaMapTileTemplates.OSM_ATTRIBUTION_HTML,
                primaryBounds = AthenaMapTileTemplates.BELGIUM_CROSSBORDER_BOUNDS,
                maxTileZoom = AthenaMapTileTemplates.NGI_MAX_TILE_ZOOM,
                attributionHtml = AthenaMapTileTemplates.NGI_ATTRIBUTION_HTML,
                backgroundColor = BG_DAY,
            )

            AthenaMapLayer.DARK -> AthenaRasterStyleSpec(
                sourceKey = "ngi_topo_grey_dark",
                primaryTileUrl = AthenaMapTileTemplates.NGI_TOPO_GREY,
                fallbackTileUrl = AthenaMapTileTemplates.OSM_FALLBACK,
                fallbackAttributionHtml = AthenaMapTileTemplates.OSM_ATTRIBUTION_HTML,
                primaryBounds = AthenaMapTileTemplates.BELGIUM_CROSSBORDER_BOUNDS,
                maxTileZoom = AthenaMapTileTemplates.NGI_MAX_TILE_ZOOM,
                attributionHtml = AthenaMapTileTemplates.NGI_ATTRIBUTION_HTML,
                backgroundColor = BG_DARK,
                rasterOpacity = 0.88f,
                brightnessMin = 0.0f,
                brightnessMax = 0.36f,
                contrast = 0.24f,
                saturation = -1.0f,
            )

            AthenaMapLayer.SATELLITE -> AthenaRasterStyleSpec(
                sourceKey = "esri_satellite",
                primaryTileUrl = AthenaMapTileTemplates.ESRI_SATELLITE,
                maxTileZoom = AthenaMapTileTemplates.SATELLITE_MAX_TILE_ZOOM,
                attributionHtml = AthenaMapTileTemplates.ESRI_ATTRIBUTION_HTML,
                backgroundColor = BG_DARK,
            )

            AthenaMapLayer.RED_LIGHT -> AthenaRasterStyleSpec(
                sourceKey = "ngi_topo_grey_redlight",
                primaryTileUrl = AthenaMapTileTemplates.NGI_TOPO_GREY,
                fallbackTileUrl = AthenaMapTileTemplates.OSM_FALLBACK,
                fallbackAttributionHtml = AthenaMapTileTemplates.OSM_ATTRIBUTION_HTML,
                primaryBounds = AthenaMapTileTemplates.BELGIUM_CROSSBORDER_BOUNDS,
                maxTileZoom = AthenaMapTileTemplates.NGI_MAX_TILE_ZOOM,
                attributionHtml = AthenaMapTileTemplates.NGI_ATTRIBUTION_HTML,
                backgroundColor = BG_RED_LIGHT,
                rasterOpacity = 0.84f,
                brightnessMin = 0.0f,
                brightnessMax = 0.34f,
                contrast = 0.26f,
                saturation = -1.0f,
                applyRedLightMultiply = true,
            )
        }

    /**
     * MapLibre `line-dasharray` (in meervouden van lijnbreedte) voor elk 500 m subgrid-patroon.
     * `null` betekent een doorlopende lijn (`SOLID`).
     */
    fun subGridDashArray(style: MapSubGridLineStyle): List<Number>? =
        when (style) {
            MapSubGridLineStyle.SOLID -> null
            MapSubGridLineStyle.DASHED -> listOf(4f, 3.3f)
            MapSubGridLineStyle.LONG_DASHED -> listOf(8f, 4f)
            MapSubGridLineStyle.DOTTED -> listOf(1.3f, 2.7f)
            MapSubGridLineStyle.DASH_DOT -> listOf(5.3f, 2.7f, 1.3f, 2.7f)
            MapSubGridLineStyle.DASH_DOT_DOT -> listOf(5.3f, 2f, 1.3f, 2f, 1.3f, 2f)
        }
}

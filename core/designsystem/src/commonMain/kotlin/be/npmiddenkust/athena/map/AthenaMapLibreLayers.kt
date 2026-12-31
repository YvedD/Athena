package be.npmiddenkust.athena.map

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.maplibre.compose.MaplibreComposable
import org.maplibre.compose.expression.dsl.asNumber
import org.maplibre.compose.expression.dsl.asString
import org.maplibre.compose.expression.dsl.branch
import org.maplibre.compose.expression.dsl.case
import org.maplibre.compose.expression.dsl.const
import org.maplibre.compose.expression.dsl.convertToBoolean
import org.maplibre.compose.expression.dsl.convertToColor
import org.maplibre.compose.expression.dsl.dp
import org.maplibre.compose.expression.dsl.feature
import org.maplibre.compose.expression.dsl.image
import org.maplibre.compose.expression.dsl.textOffset
import org.maplibre.compose.expression.value.IconRotationAlignment
import org.maplibre.compose.expression.value.LayerBlend
import org.maplibre.compose.expression.value.LineCap
import org.maplibre.compose.expression.value.LineJoin
import org.maplibre.compose.expression.value.SymbolAnchor
import org.maplibre.compose.layer.BackgroundLayer
import org.maplibre.compose.layer.CircleLayer
import org.maplibre.compose.layer.FillLayer
import org.maplibre.compose.layer.LineLayer
import org.maplibre.compose.layer.RasterLayer
import org.maplibre.compose.layer.SymbolLayer
import org.maplibre.compose.source.GeoJsonData
import org.maplibre.compose.source.rememberGeoJsonSource
import org.maplibre.compose.source.rememberRasterTileSource
import org.maplibre.spatialk.geojson.Feature
import org.maplibre.spatialk.geojson.FeatureCollection
import org.maplibre.spatialk.geojson.Polygon
import org.maplibre.spatialk.geojson.Position

internal const val ATHENA_CLICKABLE_MARKER_LAYER_ID: String = "athena-markers-clickable-hit"

private val ATHENA_MAP_FONT_BOLD =
    const(listOf("sans-serif-bold", "sans-serif-medium", "sans-serif", "Helvetica Neue Bold", "Arial Bold"))

private val WORLD_TINT_GEOJSON: FeatureCollection<Polygon, Nothing?> = FeatureCollection(
    listOf(
        Feature(
            Polygon(
                listOf(
                    listOf(
                        Position(-180.0, -85.0511),
                        Position(180.0, -85.0511),
                        Position(180.0, 85.0511),
                        Position(-180.0, 85.0511),
                        Position(-180.0, -85.0511),
                    ),
                ),
            ),
            null,
        ),
    ),
)

/**
 * Volledige declaratieve MapLibre-stijlsamenstelling voor [AthenaMapSurface]:
 * basiskaart (NGI CartoWeb.be / Esri / OSM-fallback), roodlichtfilter, UTM-grid,
 * polygonen, afstandsringen, routes, peilings-/simultaan-/verschuivingspijlen en markers.
 */
@Composable
@MaplibreComposable
internal fun AthenaMapStyleContent(
    scene: AthenaMapScene,
    geoJson: AthenaMapGeoJsonData,
    observerBitmap: ImageBitmap,
) {
    val isRed = scene.layer.isRedLight
    val isLight = scene.layer.isLightBackground
    val rasterSpec = remember(scene.layer) { AthenaMapLibreSources.specFor(scene.layer) }

    // 0. Achtergrondkleur (voorkomt flitsen tijdens het laden van tegels)
    BackgroundLayer(id = "athena-bg") {
        color = const(rasterSpec.backgroundColor)
    }

    // 1. Basiskaart: optionele OSM-fallback buiten België + NGI CartoWeb.be / Esri World Imagery
    if (rasterSpec.fallbackTileUrl != null) {
        val fallbackSource = rememberRasterTileSource(
            tiles = listOf(rasterSpec.fallbackTileUrl),
            tileSize = AthenaMapTileTemplates.NGI_TILE_SIZE,
        ) {
            minZoom = AthenaMapTileTemplates.NGI_MIN_TILE_ZOOM
            maxZoom = AthenaMapTileTemplates.NGI_MAX_TILE_ZOOM
            attributionHtml = rasterSpec.fallbackAttributionHtml
        }
        RasterLayer(id = "athena-raster-fallback-${rasterSpec.sourceKey}", source = fallbackSource) {
            opacity = const(rasterSpec.rasterOpacity)
            brightnessMin = const(rasterSpec.brightnessMin)
            brightnessMax = const(rasterSpec.brightnessMax)
            contrast = const(rasterSpec.contrast)
            saturation = const(rasterSpec.saturation)
        }
    }

    val primarySource = rememberRasterTileSource(
        tiles = listOf(rasterSpec.primaryTileUrl),
        tileSize = AthenaMapTileTemplates.NGI_TILE_SIZE,
    ) {
        minZoom = AthenaMapTileTemplates.NGI_MIN_TILE_ZOOM
        maxZoom = rasterSpec.maxTileZoom
        boundingBox = rasterSpec.primaryBounds
        attributionHtml = rasterSpec.attributionHtml
    }
    RasterLayer(id = "athena-raster-primary-${rasterSpec.sourceKey}", source = primarySource) {
        opacity = const(rasterSpec.rasterOpacity)
        brightnessMin = const(rasterSpec.brightnessMin)
        brightnessMax = const(rasterSpec.brightnessMax)
        contrast = const(rasterSpec.contrast)
        saturation = const(rasterSpec.saturation)
    }

    // 1b. Roodlicht-vermenigvuldigingsfilter rechtstreeks op de grijze NGI-basiskaart (GPU)
    if (rasterSpec.applyRedLightMultiply) {
        val redMaskSource = rememberGeoJsonSource(GeoJsonData.Features(WORLD_TINT_GEOJSON))
        FillLayer(id = "athena-redlight-multiply", source = redMaskSource) {
            color = const(Color(0xFFFF2414))
            opacity = const(1f)
            layerBlend = const(LayerBlend.Multiply)
        }
        FillLayer(id = "athena-redlight-scrim", source = redMaskSource) {
            color = const(Color(0xFF4D0000))
            opacity = const(0.22f)
        }
    }

    // 2. Polygonen (toegewezen/getelde UTM-hokken & afgewerkte kwadranten)
    val polyFillSrc = rememberGeoJsonSource(GeoJsonData.Features(geoJson.polygonsFill))
    FillLayer(id = "athena-polygons-fill", source = polyFillSrc) {
        color = feature["fillColor"].convertToColor(const(Color.Transparent))
    }

    val polyStrokeSrc = rememberGeoJsonSource(GeoJsonData.Features(geoJson.polygonsStroke))
    LineLayer(id = "athena-polygons-stroke", source = polyStrokeSrc) {
        color = feature["strokeColor"].convertToColor(const(Color(0xFF38BDF8)))
        width = feature["strokeWidth"].asNumber(const(1.6f)).dp
        cap = const(LineCap.Round)
        join = const(LineJoin.Round)
    }

    // 3. Dynamisch UTM-grid (Zone 31N: 1×1 km hokken + 500×500 m subgrid + toegewezen hokken)
    AthenaUtmGridLayers(scene = scene, geoJson = geoJson, isRed = isRed, isLight = isLight)

    // 4. Protocol-afstandsringen (100 m, 250 m, 500 m)
    AthenaCircleLayers(geoJson = geoJson, isRed = isRed)

    // 5. Polylijnen (routes, peilingspijlen, simultaanpijlen ◄- -►, ghost shifts)
    AthenaPolylineLayers(geoJson = geoJson, isRed = isRed)

    // 6. Labels (UTM-codes, kwadranten 1..4, polygoonbadges, afstandsringlabels, verschuiving-meters)
    AthenaLabelLayers(scene = scene, geoJson = geoJson, isRed = isRed, isLight = isLight)

    // 7. Markers (waarnemingen, bezochte/onbezochte standplaatsen, thuis, doel, verrekijker+pijl)
    AthenaMarkerLayers(
        geoJson = geoJson,
        observerBitmap = observerBitmap,
        isRed = isRed,
        isLight = isLight,
    )
}

@Composable
@MaplibreComposable
private fun AthenaUtmGridLayers(
    scene: AthenaMapScene,
    geoJson: AthenaMapGeoJsonData,
    isRed: Boolean,
    isLight: Boolean,
) {
    val centerFillColor = when {
        isRed -> Color(0x226E1414)
        isLight -> Color(0x201B5E20)
        else -> Color(0x268FC99E)
    }
    val centerStrokeColor = when {
        isRed -> Color(0xD9B83227)
        isLight -> Color(0xFF1B5E20)
        else -> Color(0xFF8FC99E)
    }
    val otherStrokeColor = when {
        isRed -> Color(0x7A7F1D1D)
        isLight -> Color(0x801B5E20)
        else -> Color(0x668FC99E)
    }
    val subCenterColor = if (isRed) Color(0xB3A83E1E) else Color(0xFFA04567)
    val subOtherColor = if (isRed) Color(0x6E7A2A16) else Color(0xFFA04567)
    val assignedColor = if (isRed) Color(0xD9C85A17) else Color(0xFFFFA94D)

    val utmCenterFillSrc = rememberGeoJsonSource(GeoJsonData.Features(geoJson.utmCenterFill))
    FillLayer(id = "athena-utm-center-fill", source = utmCenterFillSrc) {
        color = const(centerFillColor)
    }

    val utmOtherSrc = rememberGeoJsonSource(GeoJsonData.Features(geoJson.utmCellsOther))
    LineLayer(id = "athena-utm-cells-other", source = utmOtherSrc) {
        color = const(otherStrokeColor)
        width = const(1.0.dp)
    }

    val utmCenterSrc = rememberGeoJsonSource(GeoJsonData.Features(geoJson.utmCellsCenter))
    LineLayer(id = "athena-utm-cells-center", source = utmCenterSrc) {
        color = const(centerStrokeColor)
        width = const(2.0.dp)
    }

    val subDash = AthenaMapLibreSources.subGridDashArray(scene.subGridLineStyle)
    val utmSubOtherSrc = rememberGeoJsonSource(GeoJsonData.Features(geoJson.utmSubGridOther))
    LineLayer(id = "athena-utm-subgrid-other", source = utmSubOtherSrc) {
        visible = scene.showSubGrid500m
        minZoom = UtmGridCalculator.SUB_GRID_MIN_ZOOM.toFloat()
        color = const(subOtherColor)
        width = const(1.4.dp)
        if (subDash != null) dasharray = const(subDash)
    }

    val utmSubCenterSrc = rememberGeoJsonSource(GeoJsonData.Features(geoJson.utmSubGridCenter))
    LineLayer(id = "athena-utm-subgrid-center", source = utmSubCenterSrc) {
        visible = scene.showSubGrid500m
        minZoom = UtmGridCalculator.SUB_GRID_MIN_ZOOM.toFloat()
        color = const(subCenterColor)
        width = const(1.6.dp)
        if (subDash != null) dasharray = const(subDash)
    }

    val utmAssignedSrc = rememberGeoJsonSource(GeoJsonData.Features(geoJson.utmAssignedBlocks))
    LineLayer(id = "athena-utm-assigned-blocks", source = utmAssignedSrc) {
        color = const(assignedColor)
        width = const(2.5.dp)
        join = const(LineJoin.Round)
    }
}

@Composable
@MaplibreComposable
private fun AthenaCircleLayers(
    geoJson: AthenaMapGeoJsonData,
    isRed: Boolean,
) {
    val fillSrc = rememberGeoJsonSource(GeoJsonData.Features(geoJson.circlesFill))
    FillLayer(id = "athena-circles-fill", source = fillSrc) {
        color = feature["fillColor"].convertToColor(const(Color.Transparent))
    }

    val solidSrc = rememberGeoJsonSource(GeoJsonData.Features(geoJson.circlesStrokeSolid))
    LineLayer(id = "athena-circles-stroke-solid", source = solidSrc) {
        color = feature["strokeColor"].convertToColor(const(Color(0xCC38BDF8)))
        width = const(2.0.dp)
    }

    val dashedSrc = rememberGeoJsonSource(GeoJsonData.Features(geoJson.circlesStrokeDashed))
    LineLayer(id = "athena-circles-stroke-dashed", source = dashedSrc) {
        color = feature["strokeColor"].convertToColor(const(Color(0xCC38BDF8)))
        width = const(2.0.dp)
        dasharray = const(listOf(5f, 3.5f))
    }

    val centerSrc = rememberGeoJsonSource(GeoJsonData.Features(geoJson.circleCenters))
    CircleLayer(id = "athena-circles-center-dot", source = centerSrc) {
        radius = const(5.5.dp)
        color = const(if (isRed) Color(0xFFD94B2B) else Color(0xFF38BDF8))
        strokeColor = const(if (isRed) Color(0xFFF5C6B8) else Color.White)
        strokeWidth = const(2.0.dp)
    }
}

@Composable
@MaplibreComposable
private fun AthenaPolylineLayers(
    geoJson: AthenaMapGeoJsonData,
    isRed: Boolean,
) {
    val arrowPainter = remember { TriangleArrowSdfPainter() }

    // 1. Routes (solid + dashed) met contrasterende casing
    val routeSolidSrc = rememberGeoJsonSource(GeoJsonData.Features(geoJson.routesSolid))
    LineLayer(id = "athena-routes-solid-casing", source = routeSolidSrc) {
        color = feature["casingColor"].convertToColor(const(Color(0xCC0D1110)))
        width = feature["casingWidth"].asNumber(const(5.4f)).dp
        cap = const(LineCap.Round)
        join = const(LineJoin.Round)
    }
    LineLayer(id = "athena-routes-solid-line", source = routeSolidSrc) {
        color = feature["color"].convertToColor(const(Color(0xFF9103A9)))
        width = feature["width"].asNumber(const(3f)).dp
        cap = const(LineCap.Round)
        join = const(LineJoin.Round)
    }

    val routeDashedSrc = rememberGeoJsonSource(GeoJsonData.Features(geoJson.routesDashed))
    LineLayer(id = "athena-routes-dashed-casing", source = routeDashedSrc) {
        color = feature["casingColor"].convertToColor(const(Color(0xCC0D1110)))
        width = feature["casingWidth"].asNumber(const(5.4f)).dp
        cap = const(LineCap.Round)
        join = const(LineJoin.Round)
        dasharray = const(listOf(3.2f, 2.3f))
    }
    LineLayer(id = "athena-routes-dashed-line", source = routeDashedSrc) {
        color = feature["color"].convertToColor(const(Color(0xFF9103A9)))
        width = feature["width"].asNumber(const(3f)).dp
        cap = const(LineCap.Round)
        join = const(LineJoin.Round)
        dasharray = const(listOf(3.2f, 2.3f))
    }

    val routeArrowsSrc = rememberGeoJsonSource(GeoJsonData.Features(geoJson.routeDirectionArrows))
    SymbolLayer(id = "athena-routes-direction-arrows", source = routeArrowsSrc) {
        iconImage = image(arrowPainter, drawAsSdf = true)
        iconColor = const(if (isRed) Color(0xFFF5C6B8) else Color.White)
        iconHaloColor = const(if (isRed) Color(0xFF3A0A06) else Color(0xFF003C5A))
        iconHaloWidth = const(1.5.dp)
        iconSize = const(0.75f)
        iconRotate = feature["rotation"].asNumber(const(0f))
        iconRotationAlignment = const(IconRotationAlignment.Map)
        iconAllowOverlap = const(true)
        iconIgnorePlacement = const(true)
    }

    // 2. Peilingspijlen (standplaats → exemplaar)
    val bearingLineSrc = rememberGeoJsonSource(GeoJsonData.Features(geoJson.bearingLines))
    LineLayer(id = "athena-bearing-casing", source = bearingLineSrc) {
        color = feature["casingColor"].convertToColor(const(Color(0xB30D1110)))
        width = const(4.6.dp)
        cap = const(LineCap.Round)
    }
    LineLayer(id = "athena-bearing-line", source = bearingLineSrc) {
        color = feature["color"].convertToColor(const(Color(0xFFFFC107)))
        width = const(2.8.dp)
        cap = const(LineCap.Round)
    }

    val bearingHeadsSrc = rememberGeoJsonSource(GeoJsonData.Features(geoJson.bearingArrowHeads))
    SymbolLayer(id = "athena-bearing-heads", source = bearingHeadsSrc) {
        iconImage = image(arrowPainter, drawAsSdf = true)
        iconColor = feature["color"].convertToColor(const(Color(0xFFFFC107)))
        iconHaloColor = const(if (isRed) Color(0xB30A0000) else Color(0xB30D1110))
        iconHaloWidth = const(1.5.dp)
        iconSize = const(0.68f)
        iconRotate = feature["rotation"].asNumber(const(0f))
        iconRotationAlignment = const(IconRotationAlignment.Map)
        iconAllowOverlap = const(true)
        iconIgnorePlacement = const(true)
    }

    // 3. Simultaanpijlen (◄- - - -►)
    val simLineSrc = rememberGeoJsonSource(GeoJsonData.Features(geoJson.simultaneousLines))
    LineLayer(id = "athena-simultaneous-casing", source = simLineSrc) {
        color = feature["casingColor"].convertToColor(const(Color(0xCC0D1110)))
        width = const(5.4.dp)
        cap = const(LineCap.Round)
    }
    LineLayer(id = "athena-simultaneous-line", source = simLineSrc) {
        color = feature["color"].convertToColor(const(Color(0xFF22C55E)))
        width = const(3.0.dp)
        cap = const(LineCap.Round)
        dasharray = const(listOf(3.0f, 2.0f))
    }

    val simHeadsSrc = rememberGeoJsonSource(GeoJsonData.Features(geoJson.simultaneousArrowHeads))
    SymbolLayer(id = "athena-simultaneous-heads", source = simHeadsSrc) {
        iconImage = image(arrowPainter, drawAsSdf = true)
        iconColor = feature["color"].convertToColor(const(Color(0xFF22C55E)))
        iconHaloColor = const(if (isRed) Color(0xCC0A0000) else Color(0xCC0D1110))
        iconHaloWidth = const(1.8.dp)
        iconSize = const(0.74f)
        iconRotate = feature["rotation"].asNumber(const(0f))
        iconRotationAlignment = const(IconRotationAlignment.Map)
        iconAllowOverlap = const(true)
        iconIgnorePlacement = const(true)
    }

    // 4. Ghost shift (gestippelde verschuivingslijn + origineel ghost-punt)
    val ghostLineSrc = rememberGeoJsonSource(GeoJsonData.Features(geoJson.ghostShiftLines))
    LineLayer(id = "athena-ghost-shift-line", source = ghostLineSrc) {
        color = feature["color"].convertToColor(const(Color(0xCCF5F8FA)))
        width = const(2.6.dp)
        cap = const(LineCap.Round)
        dasharray = const(listOf(3.0f, 2.7f))
    }

    val ghostOriginsSrc = rememberGeoJsonSource(GeoJsonData.Features(geoJson.ghostShiftOrigins))
    CircleLayer(id = "athena-ghost-shift-origin", source = ghostOriginsSrc) {
        radius = const(7.5.dp)
        color = const(if (isRed) Color(0x554D0000) else Color(0x66121A24))
        strokeColor = const(if (isRed) Color(0xCCB84A24) else Color(0xCCB0BEC5))
        strokeWidth = const(2.0.dp)
    }

    // 5. Subtiel live verkenningsspoor (breadcrumb trail)
    val scoutTrailSrc = rememberGeoJsonSource(GeoJsonData.Features(geoJson.scoutTrailLines))
    LineLayer(id = "athena-scout-trail-casing", source = scoutTrailSrc) {
        color = feature["casingColor"].convertToColor(const(Color(0x66080E14)))
        width = const(5.2.dp)
        cap = const(LineCap.Round)
        join = const(LineJoin.Round)
    }
    LineLayer(id = "athena-scout-trail-line", source = scoutTrailSrc) {
        color = feature["color"].convertToColor(const(Color(0xCC38BDF8)))
        width = feature["width"].asNumber(const(3.0f)).dp
        cap = const(LineCap.Round)
        join = const(LineJoin.Round)
    }
}

@Composable
@MaplibreComposable
private fun AthenaLabelLayers(
    scene: AthenaMapScene,
    geoJson: AthenaMapGeoJsonData,
    isRed: Boolean,
    isLight: Boolean,
) {
    val gridCenterColor = when {
        isRed -> Color(0xE6D95A2B)
        isLight -> Color(0xFF1B5E20)
        else -> Color(0xFFD7F2DC)
    }
    val gridOtherColor = when {
        isRed -> Color(0xB3A83B22)
        isLight -> Color(0x991B5E20)
        else -> Color(0xFFD7F2DC)
    }
    val gridHaloColor = when {
        isRed -> Color(0xE60A0000)
        isLight -> Color(0xE6FFFFFF)
        else -> Color(0xE60D1110)
    }
    val quadCenterColor = when {
        isRed -> Color(0xE6C44524)
        isLight -> Color(0xFF1B5E20)
        else -> Color(0xFF8FC99E)
    }
    val quadOtherColor = when {
        isRed -> Color(0x998C2B1C)
        isLight -> Color(0x991B5E20)
        else -> Color(0x998FC99E)
    }

    // 1. UTM 1×1 km hokkencodes (bv. DS9876)
    val cellLabelsSrc = rememberGeoJsonSource(GeoJsonData.Features(geoJson.utmCellLabels))
    SymbolLayer(id = "athena-utm-cell-labels", source = cellLabelsSrc) {
        minZoom = 11.5f
        textField = feature["code"].asString(const("")).cast()
        textFont = ATHENA_MAP_FONT_BOLD
        textSize = const(12.5.sp)
        textColor = case(
            branch(test = feature["isCenter"].convertToBoolean(), output = const(gridCenterColor)),
            fallback = const(gridOtherColor),
        )
        textHaloColor = const(gridHaloColor)
        textHaloWidth = const(1.8.dp)
        textAllowOverlap = const(false)
        textIgnorePlacement = const(false)
    }

    // 2. Kwadrantlabels (1..4) bij zoom >= 13
    val quadLabelsSrc = rememberGeoJsonSource(GeoJsonData.Features(geoJson.utmQuadrantLabels))
    SymbolLayer(id = "athena-utm-quadrant-labels", source = quadLabelsSrc) {
        visible = scene.showQuadrantLabels
        minZoom = UtmGridCalculator.SUB_GRID_MIN_ZOOM.toFloat()
        textField = feature["number"].asString(const("")).cast()
        textFont = ATHENA_MAP_FONT_BOLD
        textSize = const(12.5.sp)
        textColor = case(
            branch(test = feature["isCenter"].convertToBoolean(), output = const(quadCenterColor)),
            fallback = const(quadOtherColor),
        )
        textHaloColor = const(gridHaloColor)
        textHaloWidth = const(1.8.dp)
        textAllowOverlap = const(true)
        textIgnorePlacement = const(true)
    }

    // 3. Polygoon- en kwadrantbadges (bv. R1 ✓ / R2 ✓ / R3 ✓)
    val polyLabelsSrc = rememberGeoJsonSource(GeoJsonData.Features(geoJson.polygonLabels))
    SymbolLayer(id = "athena-polygon-labels", source = polyLabelsSrc) {
        minZoom = 11.5f
        textField = feature["label"].asString(const("")).cast()
        textFont = ATHENA_MAP_FONT_BOLD
        textSize = const(11.5.sp)
        textColor = feature["textColor"].convertToColor(const(Color.White))
        textHaloColor = const(if (isRed) Color(0xE60A0000) else Color(0xE6080E14))
        textHaloWidth = const(2.2.dp)
        textAllowOverlap = const(true)
        textIgnorePlacement = const(true)
    }

    // 4. Afstandsringlabels (100 m, 250 m, 500 m)
    val circleLabelsSrc = rememberGeoJsonSource(GeoJsonData.Features(geoJson.circleLabels))
    SymbolLayer(id = "athena-circle-labels", source = circleLabelsSrc) {
        textField = feature["label"].asString(const("")).cast()
        textFont = ATHENA_MAP_FONT_BOLD
        textSize = const(11.5.sp)
        textColor = const(if (isRed) Color(0xFFF5C6B8) else Color.White)
        textHaloColor = const(if (isRed) Color(0xE60A0000) else Color(0xE6080E14))
        textHaloWidth = const(2.0.dp)
        textOffset = textOffset(0.dp, (-10).dp)
        textAllowOverlap = const(true)
        textIgnorePlacement = const(true)
    }

    // 5. Verschuivingsafstand (ghost shift meter-badge)
    val ghostLabelsSrc = rememberGeoJsonSource(GeoJsonData.Features(geoJson.ghostShiftLabels))
    SymbolLayer(id = "athena-ghost-shift-labels", source = ghostLabelsSrc) {
        textField = feature["label"].asString(const("")).cast()
        textFont = ATHENA_MAP_FONT_BOLD
        textSize = const(11.5.sp)
        textColor = const(if (isRed) Color(0xFFF5C6B8) else Color.White)
        textHaloColor = const(if (isRed) Color(0xE61A0505) else Color(0xE6121A24))
        textHaloWidth = const(2.2.dp)
        textOffset = textOffset(0.dp, (-12).dp)
        textAllowOverlap = const(true)
        textIgnorePlacement = const(true)
    }
}

@Composable
@MaplibreComposable
private fun AthenaMarkerLayers(
    geoJson: AthenaMapGeoJsonData,
    observerBitmap: ImageBitmap,
    isRed: Boolean,
    isLight: Boolean,
) {
    val checkmarkPainter = remember { CheckmarkSdfPainter() }
    val plannedBeaconPainter = remember { PlannedBeaconSdfPainter() }
    val homePainter = remember { HomeHouseSdfPainter() }
    val headingArrowPainter = remember { ObserverHeadingArrowSdfPainter() }
    val observerBinocularsPainter = remember(observerBitmap, isRed, isLight) {
        val tint = when {
            isRed -> ColorFilter.tint(Color(0xE6D95A2B))
            !isLight -> ColorFilter.tint(Color.White)
            else -> null
        }
        TintedBitmapPainter(observerBitmap, tint)
    }

    // 1. Selectie-gloedringen
    val glowSrc = rememberGeoJsonSource(GeoJsonData.Features(geoJson.markerGlows))
    CircleLayer(id = "athena-markers-glow", source = glowSrc) {
        radius = feature["radius"].asNumber(const(18f)).dp
        color = feature["fillColor"].convertToColor(const(Color.Transparent))
        strokeColor = feature["strokeColor"].convertToColor(const(Color.Transparent))
        strokeWidth = feature["strokeWidth"].asNumber(const(2.5f)).dp
    }

    // 2. Donkere contrast-halo onder waarnemingsmarkers
    val obsHaloSrc = rememberGeoJsonSource(GeoJsonData.Features(geoJson.markerObservationHalos))
    CircleLayer(id = "athena-markers-obs-halo", source = obsHaloSrc) {
        radius = feature["radius"].asNumber(const(10.2f)).dp
        color = const(if (isRed) Color(0xCC0A0000) else Color(0xCC080E14))
    }

    // 3. Hoofdcirkels van alle puntmarkers
    val circlesSrc = rememberGeoJsonSource(GeoJsonData.Features(geoJson.markerCircles))
    CircleLayer(id = "athena-markers-circles", source = circlesSrc) {
        radius = feature["radius"].asNumber(const(7f)).dp
        color = feature["fillColor"].convertToColor(const(Color(0xFF38BDF8)))
        strokeColor = feature["strokeColor"].convertToColor(const(Color.White))
        strokeWidth = feature["strokeWidth"].asNumber(const(2f)).dp
    }

    // 4. Vinkje (✓) op bezochte standplaatsen
    val visitedChecksSrc = rememberGeoJsonSource(GeoJsonData.Features(geoJson.markerVisitedChecks))
    SymbolLayer(id = "athena-markers-visited-checks", source = visitedChecksSrc) {
        iconImage = image(checkmarkPainter, drawAsSdf = true)
        iconColor = const(if (isRed) Color(0xFFF5C6B8) else Color.White)
        iconSize = const(0.72f)
        iconAllowOverlap = const(true)
        iconIgnorePlacement = const(true)
    }

    // 4b. Doel-baken symbool op vooraf verkende afspeelpunten
    val plannedBeaconsSrc = rememberGeoJsonSource(GeoJsonData.Features(geoJson.markerPlannedBeacons))
    SymbolLayer(id = "athena-markers-planned-beacons", source = plannedBeaconsSrc) {
        iconImage = image(plannedBeaconPainter, drawAsSdf = true)
        iconColor = const(if (isRed) Color(0xFFF5C6B8) else Color(0xFF38BDF8))
        iconSize = const(0.78f)
        iconAllowOverlap = const(true)
        iconIgnorePlacement = const(true)
    }

    // 5. Huisje op geselecteerde thuis-pin
    val homePinsSrc = rememberGeoJsonSource(GeoJsonData.Features(geoJson.markerHomePins))
    SymbolLayer(id = "athena-markers-home-pins", source = homePinsSrc) {
        iconImage = image(homePainter, drawAsSdf = true)
        iconColor = const(if (isRed) Color(0xFFF5C6B8) else Color.White)
        iconSize = const(0.78f)
        iconAllowOverlap = const(true)
        iconIgnorePlacement = const(true)
    }

    // 6. Aantallen (count > 1) midden in waarnemingscirkel
    val countsSrc = rememberGeoJsonSource(GeoJsonData.Features(geoJson.markerCounts))
    SymbolLayer(id = "athena-markers-counts", source = countsSrc) {
        textField = feature["count"].asString(const("")).cast()
        textFont = ATHENA_MAP_FONT_BOLD
        textSize = const(11.sp)
        textColor = const(if (isRed) Color(0xFFF5C6B8) else Color.White)
        textAllowOverlap = const(true)
        textIgnorePlacement = const(true)
    }

    // 7. Codebadges rechtsboven waarnemingen (bv. Z, R, Ex. 1)
    val badgesSrc = rememberGeoJsonSource(GeoJsonData.Features(geoJson.markerBadges))
    SymbolLayer(id = "athena-markers-badges", source = badgesSrc) {
        textField = feature["label"].asString(const("")).cast()
        textFont = ATHENA_MAP_FONT_BOLD
        textSize = const(11.5.sp)
        textColor = const(if (isRed) Color(0xFFF5C6B8) else Color.White)
        textHaloColor = feature["borderColor"].convertToColor(
            const(if (isRed) Color(0xFFD94B2B) else Color(0xFF0E141D)),
        )
        textHaloWidth = const(2.2.dp)
        textAnchor = const(SymbolAnchor.BottomLeft)
        textOffset = textOffset(10.dp, (-10).dp)
        textAllowOverlap = const(true)
        textIgnorePlacement = const(true)
    }

    // 8. Thuis-label en bezochte standplaats-labels
    val homeLabelsSrc = rememberGeoJsonSource(GeoJsonData.Features(geoJson.markerHomeLabels))
    SymbolLayer(id = "athena-markers-home-labels", source = homeLabelsSrc) {
        textField = feature["label"].asString(const("Thuis")).cast()
        textFont = ATHENA_MAP_FONT_BOLD
        textSize = const(12.5.sp)
        textColor = const(if (isRed) Color(0xFFF5C6B8) else Color.White)
        textHaloColor = const(if (isRed) Color(0xE60A0000) else Color(0xE6080E14))
        textHaloWidth = const(2.0.dp)
        textAnchor = const(SymbolAnchor.BottomLeft)
        textOffset = textOffset(10.dp, (-6).dp)
        textAllowOverlap = const(true)
        textIgnorePlacement = const(true)
    }

    val stationLabelsSrc = rememberGeoJsonSource(GeoJsonData.Features(geoJson.markerStationLabels))
    SymbolLayer(id = "athena-markers-station-labels", source = stationLabelsSrc) {
        textField = feature["label"].asString(const("")).cast()
        textFont = ATHENA_MAP_FONT_BOLD
        textSize = const(11.5.sp)
        textColor = const(if (isRed) Color(0xFFF5C6B8) else Color.White)
        textHaloColor = const(if (isRed) Color(0xE61A0505) else Color(0xE6121A24))
        textHaloWidth = const(2.2.dp)
        textAnchor = const(SymbolAnchor.Top)
        textOffset = textOffset(0.dp, 14.dp)
        textAllowOverlap = const(true)
        textIgnorePlacement = const(true)
    }

    // 9. Waarnemer: verrekijker + kompasrichtingpijl
    val observerBinoSrc = rememberGeoJsonSource(GeoJsonData.Features(geoJson.observerBinoculars))
    SymbolLayer(id = "athena-observer-binoculars", source = observerBinoSrc) {
        iconImage = image(observerBinocularsPainter)
        iconRotationAlignment = const(IconRotationAlignment.Viewport)
        iconAllowOverlap = const(true)
        iconIgnorePlacement = const(true)
    }

    val observerVpArrowsSrc = rememberGeoJsonSource(GeoJsonData.Features(geoJson.observerViewportArrows))
    SymbolLayer(id = "athena-observer-heading-viewport", source = observerVpArrowsSrc) {
        iconImage = image(headingArrowPainter, drawAsSdf = true)
        iconColor = feature["color"].convertToColor(const(Color.Red))
        iconRotationAlignment = const(IconRotationAlignment.Viewport)
        iconAllowOverlap = const(true)
        iconIgnorePlacement = const(true)
    }

    val observerMapArrowsSrc = rememberGeoJsonSource(GeoJsonData.Features(geoJson.observerMapArrows))
    SymbolLayer(id = "athena-observer-heading-map", source = observerMapArrowsSrc) {
        iconImage = image(headingArrowPainter, drawAsSdf = true)
        iconColor = feature["color"].convertToColor(const(Color.Red))
        iconRotate = feature["heading"].asNumber(const(0f))
        iconRotationAlignment = const(IconRotationAlignment.Map)
        iconAllowOverlap = const(true)
        iconIgnorePlacement = const(true)
    }

    // 10. Onzichtbare hit-laag uitsluitend voor klikbare markers (ruime 44dp+ tikdetectie via hitPadding)
    val clickableSrc = rememberGeoJsonSource(GeoJsonData.Features(geoJson.clickableMarkers))
    CircleLayer(id = ATHENA_CLICKABLE_MARKER_LAYER_ID, source = clickableSrc) {
        radius = const(12.dp)
        color = const(Color.Transparent)
        opacity = const(0.01f)
    }
}

private class TriangleArrowSdfPainter : Painter() {
    override val intrinsicSize: Size = Size(24f, 24f)

    override fun DrawScope.onDraw() {
        val w = size.width
        val h = size.height
        val path = Path().apply {
            moveTo(w * 0.5f, h * 0.08f)
            lineTo(w * 0.88f, h * 0.88f)
            lineTo(w * 0.5f, h * 0.72f)
            lineTo(w * 0.12f, h * 0.88f)
            close()
        }
        drawPath(path = path, color = Color.White)
    }
}

private class CheckmarkSdfPainter : Painter() {
    override val intrinsicSize: Size = Size(20f, 20f)

    override fun DrawScope.onDraw() {
        val w = size.width
        val h = size.height
        val path = Path().apply {
            moveTo(w * 0.22f, h * 0.52f)
            lineTo(w * 0.43f, h * 0.73f)
            lineTo(w * 0.80f, h * 0.28f)
        }
        drawPath(
            path = path,
            color = Color.White,
            style = Stroke(width = w * 0.18f, cap = StrokeCap.Round, join = StrokeJoin.Round),
        )
    }
}

private class PlannedBeaconSdfPainter : Painter() {
    override val intrinsicSize: Size = Size(22f, 22f)

    override fun DrawScope.onDraw() {
        val cx = size.width * 0.5f
        val cy = size.height * 0.5f
        val r = size.minDimension * 0.30f
        val strokeW = size.minDimension * 0.10f
        drawCircle(
            color = Color.White,
            radius = r,
            center = Offset(cx, cy),
            style = Stroke(width = strokeW),
        )
        drawCircle(
            color = Color.White,
            radius = size.minDimension * 0.10f,
            center = Offset(cx, cy),
        )
        val outer = size.minDimension * 0.44f
        val inner = r + strokeW * 0.35f
        drawLine(Color.White, Offset(cx, cy - outer), Offset(cx, cy - inner), strokeW, StrokeCap.Round)
        drawLine(Color.White, Offset(cx, cy + inner), Offset(cx, cy + outer), strokeW, StrokeCap.Round)
        drawLine(Color.White, Offset(cx - outer, cy), Offset(cx - inner, cy), strokeW, StrokeCap.Round)
        drawLine(Color.White, Offset(cx + inner, cy), Offset(cx + outer, cy), strokeW, StrokeCap.Round)
    }
}

private class HomeHouseSdfPainter : Painter() {
    override val intrinsicSize: Size = Size(22f, 22f)

    override fun DrawScope.onDraw() {
        val w = size.width
        val h = size.height
        val path = Path().apply {
            moveTo(w * 0.5f, h * 0.14f)
            lineTo(w * 0.88f, h * 0.48f)
            lineTo(w * 0.77f, h * 0.48f)
            lineTo(w * 0.77f, h * 0.84f)
            lineTo(w * 0.23f, h * 0.84f)
            lineTo(w * 0.23f, h * 0.48f)
            lineTo(w * 0.12f, h * 0.48f)
            close()
        }
        drawPath(path = path, color = Color.White)
    }
}

private class ObserverHeadingArrowSdfPainter : Painter() {
    override val intrinsicSize: Size = Size(28f, 92f)

    override fun DrawScope.onDraw() {
        val w = size.width
        val h = size.height
        val cx = w * 0.5f
        val head = Path().apply {
            moveTo(cx, h * 0.02f)
            lineTo(cx + w * 0.28f, h * 0.26f)
            lineTo(cx, h * 0.20f)
            lineTo(cx - w * 0.28f, h * 0.26f)
            close()
        }
        drawPath(path = head, color = Color.White)
        drawLine(
            color = Color.White,
            start = Offset(cx, h * 0.22f),
            end = Offset(cx, h * 0.90f),
            strokeWidth = w * 0.12f,
            cap = StrokeCap.Round,
        )
    }
}

private class TintedBitmapPainter(
    private val bitmap: ImageBitmap,
    private val tint: ColorFilter?,
) : Painter() {
    override val intrinsicSize: Size = Size(32f, 32f)

    override fun DrawScope.onDraw() {
        drawImage(
            image = bitmap,
            dstSize = androidx.compose.ui.unit.IntSize(size.width.toInt().coerceAtLeast(1), size.height.toInt().coerceAtLeast(1)),
            colorFilter = tint,
        )
    }
}

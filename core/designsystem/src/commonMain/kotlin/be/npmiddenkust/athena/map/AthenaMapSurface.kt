package be.npmiddenkust.athena.map

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import be.npmiddenkust.athena.GeoCoordinate
import be.npmiddenkust.athena.designsystem.GlassBackdrops
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive
import org.jetbrains.compose.resources.imageResource
import org.maplibre.compose.camera.BearingLimit
import org.maplibre.compose.camera.CameraAnimation
import org.maplibre.compose.camera.CameraConstraints
import org.maplibre.compose.camera.CameraFit
import org.maplibre.compose.camera.CameraPosition
import org.maplibre.compose.camera.CameraUpdate
import org.maplibre.compose.camera.DpPadding
import org.maplibre.compose.camera.PitchLimit
import org.maplibre.compose.interaction.ClickResult
import org.maplibre.compose.interaction.GestureOptions
import org.maplibre.compose.interaction.MapInteractions
import org.maplibre.compose.map.MapUiOptions
import org.maplibre.compose.map.MaplibreMap
import org.maplibre.compose.map.rememberMapState
import org.maplibre.compose.overlay.MapOverlay
import org.maplibre.compose.overlay.include
import org.maplibre.compose.style.BaseStyle
import org.maplibre.spatialk.geojson.BoundingBox
import org.maplibre.spatialk.geojson.Position
import kotlin.math.abs
import kotlin.time.Duration.Companion.milliseconds

/**
 * Platformonafhankelijke Compose Multiplatform kaartcomponent voor alle 7 kaartschermen
 * op Android én iOS (iPhone/iPad), op basis van MapLibre Compose met officiële Belgische
 * NGI CartoWeb.be topografische kaarten (`topo` / `topo_grey` / `crossborder`),
 * Esri World Imagery, roodlicht-nachtzichtmodus en alle Athena-veldwerkoverlays.
 */
@OptIn(FlowPreview::class)
@Composable
fun AthenaMapSurface(
    scene: AthenaMapScene,
    camera: MapCameraSpec,
    onTap: (GeoCoordinate) -> Unit = {},
    onLongPress: (GeoCoordinate) -> Unit = {},
    onCameraChanged: (GeoCoordinate, Double, BoundingBoxData) -> Unit = { _, _, _ -> },
    modifier: Modifier = Modifier,
    onMarkerClick: (MapMarkerModel) -> Unit = {},
    onUserMapGesture: () -> Unit = {},
    overlayContent: @Composable (AthenaMapProjectionBridge) -> Unit = {},
) {
    val density = LocalDensity.current
    val currentOnTap by rememberUpdatedState(onTap)
    val currentOnLongPress by rememberUpdatedState(onLongPress)
    val currentOnCameraChanged by rememberUpdatedState(onCameraChanged)
    val currentOnMarkerClick by rememberUpdatedState(onMarkerClick)
    val currentOnUserMapGesture by rememberUpdatedState(onUserMapGesture)

    val observerBitmap = imageResource(GlassBackdrops.BirdHide)
    val geoJson = remember(scene) { AthenaMapLibreGeoJsonBuilder.build(scene) }
    val clickableMarkersById = remember(scene.markers) {
        buildMap {
            scene.markers.forEach { marker ->
                if (marker.clickable) put(marker.id, marker)
            }
        }
    }
    val currentMarkersById by rememberUpdatedState(clickableMarkersById)

    val initialPosition = remember {
        val validCenter = if (camera.center.isValid) camera.center else GeoCoordinate(51.23, 2.98)
        CameraPosition(
            center = Position(longitude = validCenter.longitude, latitude = validCenter.latitude),
            zoom = camera.zoom.coerceIn(scene.minZoom, scene.maxZoom),
            bearing = if (scene.allowRotation) orientationToBearing(camera.orientationDegrees) else 0.0,
            pitch = 0.0,
        )
    }

    val currentScene by rememberUpdatedState(scene)
    val currentGeoJson by rememberUpdatedState(geoJson)

    val mapState = rememberMapState(
        baseStyle = BaseStyle.Empty,
        initialCameraPosition = initialPosition,
    ) {
        AthenaMapStyleContent(
            scene = currentScene,
            geoJson = currentGeoJson,
            observerBitmap = observerBitmap,
        )
    }

    var lastAppliedCameraRequestId by remember { mutableLongStateOf(camera.requestId) }
    var lastAppliedBoxRequestId by remember { mutableLongStateOf(Long.MIN_VALUE) }
    var lastAppliedBearing by remember {
        mutableLongStateOf(
            (if (scene.allowRotation) orientationToBearing(camera.orientationDegrees) else 0.0).toBits(),
        )
    }

    // 1. Eenmalige zoom-to-bounds aanvragen via MapBoundingBoxRequest.requestId
    val boxReq = camera.boundingBoxRequest
    LaunchedEffect(boxReq?.requestId, boxReq?.box) {
        if (boxReq == null || !boxReq.box.isValid || boxReq.requestId == lastAppliedBoxRequestId) {
            return@LaunchedEffect
        }
        lastAppliedBoxRequestId = boxReq.requestId
        val targetBox = BoundingBox(
            southwest = Position(longitude = boxReq.box.lonWest, latitude = boxReq.box.latSouth),
            northeast = Position(longitude = boxReq.box.lonEast, latitude = boxReq.box.latNorth),
        )
        val marginDp = with(density) { boxReq.paddingPx.toDp() }
        val fit = CameraFit(
            bearing = if (scene.allowRotation) orientationToBearing(camera.orientationDegrees) else 0.0,
            pitch = 0.0,
            margin = DpPadding(marginDp),
        )
        val fitted = mapState.cameraForBounds(targetBox, fit) ?: return@LaunchedEffect
        val clampedZoom = fitted.zoom.coerceIn(
            scene.minZoom,
            minOf(boxReq.maxZoom, scene.maxZoom),
        )
        val update = CameraUpdate(
            center = fitted.center,
            zoom = clampedZoom,
            bearing = fitted.bearing,
            pitch = 0.0,
        )
        if (boxReq.animate) {
            mapState.animateCamera(
                update = update,
                animation = CameraAnimation.Ease { duration = 350.milliseconds },
            )
        } else {
            mapState.moveCamera(update)
        }
    }

    // 2. Programmatische camerabewegingen via MapCameraSpec.requestId
    LaunchedEffect(camera.requestId) {
        if (camera.requestId == lastAppliedCameraRequestId || !camera.center.isValid) {
            return@LaunchedEffect
        }
        lastAppliedCameraRequestId = camera.requestId
        val bearing = if (scene.allowRotation) orientationToBearing(camera.orientationDegrees) else 0.0
        lastAppliedBearing = bearing.toBits()
        val update = CameraUpdate(
            center = Position(longitude = camera.center.longitude, latitude = camera.center.latitude),
            zoom = camera.zoom.coerceIn(scene.minZoom, scene.maxZoom),
            bearing = bearing,
            pitch = 0.0,
        )
        if (camera.animate) {
            mapState.animateCamera(
                update = update,
                animation = CameraAnimation.Ease { duration = 350.milliseconds },
            )
        } else {
            mapState.moveCamera(update)
        }
    }

    // 3. Kompasrotatie (orientationDegrees -> MapLibre bearing) zonder center/zoom te verstoren
    LaunchedEffect(camera.orientationDegrees, scene.allowRotation) {
        val targetBearing = if (scene.allowRotation) orientationToBearing(camera.orientationDegrees) else 0.0
        val previousBearing = Double.fromBits(lastAppliedBearing)
        if (abs(shortestAngleDelta(previousBearing, targetBearing)) >= 0.5) {
            lastAppliedBearing = targetBearing.toBits()
            mapState.moveCamera(CameraUpdate(bearing = targetBearing))
        }
    }

    // 4. Camera- en boundingbox-wijzigingen doorgeven aan ViewModels (UTM-grid & viewport)
    LaunchedEffect(mapState) {
        snapshotFlow { mapState.viewport }
            .filterNotNull()
            .debounce(60.milliseconds)
            .distinctUntilChanged { old, new -> old.cameraPosition == new.cameraPosition && old.size == new.size }
            .collect { viewport ->
                val cam = viewport.cameraPosition
                val bounds = viewport.visibleBounds() ?: return@collect
                val centerCoord = GeoCoordinate(cam.center.latitude, cam.center.longitude)
                val boxData = BoundingBoxData(
                    latNorth = bounds.north.coerceIn(-85.0511, 85.0511),
                    lonEast = bounds.east.coerceIn(-180.0, 180.0),
                    latSouth = bounds.south.coerceIn(-85.0511, 85.0511),
                    lonWest = bounds.west.coerceIn(-180.0, 180.0),
                )
                if (centerCoord.isValid && boxData.isValid) {
                    currentOnCameraChanged(centerCoord, cam.zoom, boxData)
                }
            }
    }

    // 4b. Gebruikersgebaar detecteren (bv. om GPS auto-follow los te koppelen bij handmatig pannen)
    LaunchedEffect(mapState) {
        snapshotFlow { mapState.cameraMotion.gestureInProgress }
            .distinctUntilChanged()
            .filter { it }
            .collect {
                currentOnUserMapGesture()
            }
    }

    val cameraConstraints = remember(scene.minZoom, scene.maxZoom, scene.allowRotation) {
        CameraConstraints {
            minZoom = scene.minZoom
            maxZoom = scene.maxZoom
            minPitch = 0.0
            maxPitch = PitchLimit.Fixed(0.0)
            bearingLimit = if (scene.allowRotation) BearingLimit.Free else BearingLimit.Locked(0.0)
        }
    }

    val gestureOptions = remember(scene.allowRotation) {
        GestureOptions {
            rotate { enabled = scene.allowRotation }
            pitch { enabled = false }
        }
    }

    val interactions = remember {
        MapInteractions {
            features {
                layers(ATHENA_CLICKABLE_MARKER_LAYER_ID) {
                    hitPadding = 22.dp
                    onClick { event ->
                        val marker = event.hits.firstNotNullOfOrNull { hit ->
                            val id = hit.feature.properties?.get("id")?.jsonPrimitive?.contentOrNull
                            id?.let { currentMarkersById[it] }
                        }
                        if (marker != null) {
                            currentOnMarkerClick(marker)
                            ClickResult.Consume
                        } else {
                            ClickResult.Pass
                        }
                    }
                }
            }
            onUnhandledClick { event ->
                val pos = event.position
                if (pos != null) {
                    currentOnTap(GeoCoordinate(pos.latitude, pos.longitude))
                    ClickResult.Consume
                } else {
                    ClickResult.Pass
                }
            }
            onLongClick { event ->
                val pos = event.position
                if (pos != null) {
                    currentOnLongPress(GeoCoordinate(pos.latitude, pos.longitude))
                    ClickResult.Consume
                } else {
                    ClickResult.Pass
                }
            }
        }
    }

    val rasterSpec = remember(scene.layer) { AthenaMapLibreSources.specFor(scene.layer) }
    val uiOptions = remember(rasterSpec.backgroundColor) {
        MapUiOptions {
            loadColor = rasterSpec.backgroundColor
        }
    }

    val viewport = mapState.viewport
    val projectionBridge = remember(viewport, mapState) {
        object : AthenaMapProjectionBridge {
            override val isReady: Boolean
                get() = viewport != null

            override val viewportWidthDp: Dp
                get() = viewport?.size?.width ?: 0.dp

            override val viewportHeightDp: Dp
                get() = viewport?.size?.height ?: 0.dp

            override val zoom: Double
                get() = viewport?.cameraPosition?.zoom ?: camera.zoom

            override fun screenOffsetFromCoordinate(coordinate: GeoCoordinate): DpOffset? {
                if (!coordinate.isValid) return null
                return viewport?.screenLocationFromPosition(
                    Position(longitude = coordinate.longitude, latitude = coordinate.latitude),
                )
            }

            override fun coordinateFromScreenOffset(offset: DpOffset): GeoCoordinate? {
                val pos = viewport?.positionFromScreenLocation(offset) ?: return null
                val coord = GeoCoordinate(latitude = pos.latitude, longitude = pos.longitude)
                return coord.takeIf { it.isValid }
            }

            override fun metersPerDpAtLatitude(latitude: Double): Double? =
                viewport?.metersPerDpAtLatitude(latitude)

            override fun panCameraByScreenDelta(deltaX: Dp, deltaY: Dp) {
                val vp = mapState.viewport ?: return
                val targetScreen = DpOffset(
                    x = vp.size.width / 2f + deltaX,
                    y = vp.size.height / 2f + deltaY,
                )
                val targetPos = vp.positionFromScreenLocation(targetScreen) ?: return
                mapState.moveCamera(CameraUpdate(center = targetPos))
            }
        }
    }

    Box(modifier = modifier.fillMaxSize()) {
        MaplibreMap(
            modifier = Modifier.fillMaxSize(),
            state = mapState,
            cameraConstraints = cameraConstraints,
            gestureOptions = gestureOptions,
            interactions = interactions,
            uiOptions = uiOptions,
            overlay = {
                include(MapOverlay.AttributionOnly)
            },
        )

        overlayContent(projectionBridge)
    }
}

private fun orientationToBearing(orientationDegrees: Float): Double {
    val raw = (360.0 - orientationDegrees.toDouble()) % 360.0
    return if (raw < 0.0) raw + 360.0 else raw
}

private fun shortestAngleDelta(fromDeg: Double, toDeg: Double): Double {
    val diff = (toDeg - fromDeg + 540.0) % 360.0 - 180.0
    return if (diff < -180.0) diff + 360.0 else diff
}

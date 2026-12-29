package be.npmiddenkust.athena.map

import android.graphics.Bitmap
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import be.npmiddenkust.athena.GeoCoordinate
import be.npmiddenkust.athena.designsystem.GlassBackdrops
import org.jetbrains.compose.resources.imageResource
import org.osmdroid.events.DelayedMapListener
import org.osmdroid.events.MapEventsReceiver
import org.osmdroid.events.MapListener
import org.osmdroid.events.ScrollEvent
import org.osmdroid.events.ZoomEvent
import org.osmdroid.util.BoundingBox
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.CustomZoomButtonsController
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.MapEventsOverlay
import org.osmdroid.views.overlay.gestures.RotationGestureOverlay

/**
 * Android-implementatie van [AthenaMapSurface] op basis van OSMDroid [MapView].
 *
 * Rendert [AthenaMapScene] 1-op-1 met exact dezelfde tile sources, offline cache,
 * roodlicht-`ColorMatrixColorFilter`, UTM-grid, peilingspijlen, groene gestippelde
 * simultaanpijlen, groene `✓`-standplaatsen en de verrekijker+pijl-marker.
 */
@Composable
actual fun AthenaMapSurface(
    scene: AthenaMapScene,
    camera: MapCameraSpec,
    onTap: (GeoCoordinate) -> Unit,
    onLongPress: (GeoCoordinate) -> Unit,
    onCameraChanged: (GeoCoordinate, Double, BoundingBoxData) -> Unit,
    modifier: Modifier,
    onMarkerClick: (MapMarkerModel) -> Unit
) {
    val lifecycleOwner = LocalLifecycleOwner.current

    val currentOnTap by rememberUpdatedState(onTap)
    val currentOnLongPress by rememberUpdatedState(onLongPress)
    val currentOnCameraChanged by rememberUpdatedState(onCameraChanged)
    val currentOnMarkerClick by rememberUpdatedState(onMarkerClick)

    val observerImageBitmap = imageResource(GlassBackdrops.BirdHide)
    val observerBitmap: Bitmap = remember(observerImageBitmap) {
        observerImageBitmap.asAndroidBitmap()
    }

    val polygonsAndCirclesOverlay = remember { OsmPolygonsAndCirclesOverlay() }
    val utmOverlay = remember { OsmUtmGridOverlay() }
    val polylinesOverlay = remember { OsmPolylinesOverlay() }
    val markersOverlay = remember { OsmMarkersAndArrowsOverlay() }

    var mapViewRef by remember { mutableStateOf<MapView?>(null) }
    var lastAppliedCameraRequestId by remember { mutableLongStateOf(Long.MIN_VALUE) }
    var lastAppliedBoxRequestId by remember { mutableLongStateOf(Long.MIN_VALUE) }
    var lastAppliedLayer by remember { mutableStateOf<AthenaMapLayer?>(null) }

    DisposableEffect(lifecycleOwner, mapViewRef) {
        val mapView = mapViewRef
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> mapView?.onResume()
                Lifecycle.Event.ON_PAUSE -> mapView?.onPause()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            mapView?.onDetach()
        }
    }

    AndroidView(
        modifier = modifier,
        factory = { ctx ->
            OsmNightVisionApplier.ensureOsmDroidConfigured(ctx)
            MapView(ctx).apply {
                setMultiTouchControls(true)
                zoomController.setVisibility(CustomZoomButtonsController.Visibility.NEVER)
                minZoomLevel = scene.minZoom
                maxZoomLevel = scene.maxZoom

                val rotationOverlay = RotationGestureOverlay(this).apply {
                    isEnabled = scene.allowRotation
                }
                val eventsOverlay = MapEventsOverlay(object : MapEventsReceiver {
                    override fun singleTapConfirmedHelper(p: GeoPoint?): Boolean {
                        if (p == null) return false
                        val screenPt = projection.toPixels(p, null)
                        val hit = markersOverlay.hitTestMarker(
                            screenX = screenPt.x.toFloat(),
                            screenY = screenPt.y.toFloat(),
                            mapView = this@apply
                        )
                        if (hit != null) {
                            currentOnMarkerClick(hit)
                        } else {
                            currentOnTap(GeoCoordinate(p.latitude, p.longitude))
                        }
                        return true
                    }

                    override fun longPressHelper(p: GeoPoint?): Boolean {
                        if (p == null) return false
                        currentOnLongPress(GeoCoordinate(p.latitude, p.longitude))
                        return true
                    }
                })

                overlays.add(polygonsAndCirclesOverlay)
                overlays.add(utmOverlay)
                overlays.add(polylinesOverlay)
                overlays.add(markersOverlay)
                overlays.add(rotationOverlay)
                overlays.add(eventsOverlay)

                addMapListener(
                    DelayedMapListener(
                        object : MapListener {
                            override fun onScroll(event: ScrollEvent?): Boolean {
                                emitCameraSnapshot(this@apply, currentOnCameraChanged)
                                return false
                            }

                            override fun onZoom(event: ZoomEvent?): Boolean {
                                emitCameraSnapshot(this@apply, currentOnCameraChanged)
                                return false
                            }
                        },
                        60L
                    )
                )

                OsmNightVisionApplier.applyLayer(this, scene.layer)
                lastAppliedLayer = scene.layer

                if (camera.center.isValid) {
                    controller.setZoom(camera.zoom)
                    controller.setCenter(GeoPoint(camera.center.latitude, camera.center.longitude))
                    lastAppliedCameraRequestId = camera.requestId
                }
                mapOrientation = if (scene.allowRotation) camera.orientationDegrees else 0f

                post {
                    emitCameraSnapshot(this, currentOnCameraChanged)
                }
                mapViewRef = this
            }
        },
        update = { mapView ->
            mapView.minZoomLevel = scene.minZoom
            mapView.maxZoomLevel = scene.maxZoom

            if (lastAppliedLayer != scene.layer) {
                OsmNightVisionApplier.applyLayer(mapView, scene.layer)
                lastAppliedLayer = scene.layer
            }

            mapView.overlays.filterIsInstance<RotationGestureOverlay>().forEach {
                it.isEnabled = scene.allowRotation
            }

            polygonsAndCirclesOverlay.updateScene(scene)
            utmOverlay.updateScene(scene)
            polylinesOverlay.updateScene(scene)
            markersOverlay.updateScene(scene, observerBitmap)

            val boxReq = camera.boundingBoxRequest
            if (boxReq != null && boxReq.box.isValid && boxReq.requestId != lastAppliedBoxRequestId) {
                lastAppliedBoxRequestId = boxReq.requestId
                val osmdroidBox = BoundingBox(
                    boxReq.box.latNorth,
                    boxReq.box.lonEast,
                    boxReq.box.latSouth,
                    boxReq.box.lonWest
                )
                fun applyZoomBox() {
                    runCatching {
                        mapView.zoomToBoundingBox(
                            osmdroidBox,
                            boxReq.animate,
                            boxReq.paddingPx,
                            boxReq.maxZoom,
                            null
                        )
                    }
                }
                mapView.post {
                    if (mapView.width > 0 && mapView.height > 0) {
                        applyZoomBox()
                    } else {
                        mapView.post {
                            if (mapView.width > 0 && mapView.height > 0) {
                                applyZoomBox()
                            }
                        }
                    }
                }
            } else if (camera.requestId != lastAppliedCameraRequestId && camera.center.isValid) {
                lastAppliedCameraRequestId = camera.requestId
                val target = GeoPoint(camera.center.latitude, camera.center.longitude)
                if (camera.animate) {
                    mapView.controller.animateTo(target, camera.zoom, 350L)
                } else {
                    mapView.controller.setZoom(camera.zoom)
                    mapView.controller.setCenter(target)
                }
            }

            val targetOrientation = if (scene.allowRotation) camera.orientationDegrees else 0f
            if (mapView.mapOrientation != targetOrientation) {
                mapView.mapOrientation = targetOrientation
            }

            mapView.invalidate()
        }
    )
}

private fun emitCameraSnapshot(
    mapView: MapView,
    onCameraChanged: (GeoCoordinate, Double, BoundingBoxData) -> Unit
) {
    val center = mapView.mapCenter ?: return
    val box = mapView.boundingBox ?: return
    val centerCoord = GeoCoordinate(center.latitude, center.longitude)
    val boxData = BoundingBoxData(
        latNorth = box.latNorth,
        lonEast = box.lonEast,
        latSouth = box.latSouth,
        lonWest = box.lonWest
    )
    if (centerCoord.isValid && boxData.isValid) {
        onCameraChanged(centerCoord, mapView.zoomLevelDouble, boxData)
    }
}

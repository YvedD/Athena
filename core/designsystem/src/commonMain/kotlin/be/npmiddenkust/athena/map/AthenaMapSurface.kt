package be.npmiddenkust.athena.map

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import be.npmiddenkust.athena.GeoCoordinate

/**
 * Platformonafhankelijke Compose Multiplatform kaartcomponent voor alle 7 kaartschermen.
 *
 * - Op Android gerenderd via OSMDroid (`AndroidOsmMapSurface.kt`) met identieke tile sources,
 *   offline cache, roodlicht-`ColorMatrixColorFilter`, UTM-grid, pijlen en markers.
 * - Op iOS voorzien van een compileerbare stub (`IosMapSurfaceStub.kt`) tot Stap 5.1.
 */
@Composable
expect fun AthenaMapSurface(
    scene: AthenaMapScene,
    camera: MapCameraSpec,
    onTap: (GeoCoordinate) -> Unit = {},
    onLongPress: (GeoCoordinate) -> Unit = {},
    onCameraChanged: (GeoCoordinate, Double, BoundingBoxData) -> Unit = { _, _, _ -> },
    modifier: Modifier = Modifier,
    onMarkerClick: (MapMarkerModel) -> Unit = {}
)

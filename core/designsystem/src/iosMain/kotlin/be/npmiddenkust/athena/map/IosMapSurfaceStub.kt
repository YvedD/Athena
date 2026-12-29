package be.npmiddenkust.athena.map

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import be.npmiddenkust.athena.GeoCoordinate
import be.npmiddenkust.athena.designsystem.AthenaGlassTheme
import be.npmiddenkust.athena.designsystem.GlassCard
import be.npmiddenkust.athena.designsystem.GlassTypography

/**
 * Compileerbare iOS-placeholder voor [AthenaMapSurface].
 * Wordt in Stap 5.1 vervangen door de native iOS-kaartengine (MapKit / MapLibre).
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
    val colors = AthenaGlassTheme.colors

    LaunchedEffect(camera.center, camera.zoom, camera.requestId) {
        val latSpan = 0.02
        val lonSpan = 0.03
        onCameraChanged(
            camera.center,
            camera.zoom,
            BoundingBoxData(
                latNorth = (camera.center.latitude + latSpan).coerceAtMost(85.0),
                lonEast = (camera.center.longitude + lonSpan).coerceAtMost(180.0),
                latSouth = (camera.center.latitude - latSpan).coerceAtLeast(-85.0),
                lonWest = (camera.center.longitude - lonSpan).coerceAtLeast(-180.0)
            )
        )
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(if (scene.layer.isRedLight) colors.nightVisionRedScrim else colors.surface),
        contentAlignment = Alignment.Center
    ) {
        GlassCard(
            modifier = Modifier.padding(20.dp)
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = "Athena Kaartweergave (iOS)",
                    style = GlassTypography.MaterialTypography.titleMedium,
                    color = colors.titleText
                )
                Text(
                    text = "Laag: ${scene.layer.name} · Zoom: ${camera.zoom}",
                    style = GlassTypography.MaterialTypography.bodySmall,
                    color = colors.subtitleText
                )
                Text(
                    text = "Markers: ${scene.markers.size} · Lijnen: ${scene.polylines.size} · Polygonen: ${scene.polygons.size}",
                    style = GlassTypography.MaterialTypography.bodySmall,
                    color = colors.subtitleText
                )
            }
        }
    }
}

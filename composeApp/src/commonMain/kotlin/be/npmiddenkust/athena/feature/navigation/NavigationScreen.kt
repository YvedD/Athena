package be.npmiddenkust.athena.feature.navigation

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import be.npmiddenkust.athena.GeoCoordinate
import be.npmiddenkust.athena.designsystem.AthenaGlassTheme
import be.npmiddenkust.athena.designsystem.GlassCard
import be.npmiddenkust.athena.designsystem.GlassChip
import be.npmiddenkust.athena.designsystem.GlassDimensions
import be.npmiddenkust.athena.designsystem.GlassOutlinedButton
import be.npmiddenkust.athena.designsystem.GlassRadii
import be.npmiddenkust.athena.designsystem.NightVisionRedScrim
import be.npmiddenkust.athena.map.AthenaMapSurface
import be.npmiddenkust.athena.map.BoundingBoxData

/**
 * Multiplatform turn-by-turn navigatiescherm (`NavigationScreen`) bovenop [AthenaMapSurface],
 * met gesproken begeleiding via [be.npmiddenkust.athena.platform.TtsSpeakerController],
 * offline route-fallback, roodlicht-nachtzichtmodus en terugkeer naar het startscherm
 * via *"Navigatie afsluiten"*.
 */
@Composable
fun NavigationScreen(
    uiState: NavigationUiState,
    onToggleRedLightClick: () -> Unit,
    onCameraZoomChanged: (Double) -> Unit,
    onSkipToNextStationClick: () -> Unit,
    onCloseNavigationClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = AthenaGlassTheme.colors
    val isTablet = AthenaGlassTheme.isTabletLayout
    val scene = remember(
        uiState.mapLayer,
        uiState.currentLocation,
        uiState.activeTargetPoint,
        uiState.routePoints,
        uiState.isRouteDashed,
    ) {
        uiState.buildMapScene()
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(colors.backdropBottom),
    ) {
        AthenaMapSurface(
            scene = scene,
            camera = uiState.camera,
            onCameraChanged = { _: GeoCoordinate, zoom: Double, _: BoundingBoxData ->
                onCameraZoomChanged(zoom)
            },
            modifier = Modifier.fillMaxSize(),
        )

        Box(
            modifier = Modifier
                .fillMaxSize()
                .systemBarsPadding(),
        ) {
            // Bovenste Glassmorph navigatiepaneel
            GlassCard(
                modifier = Modifier
                    .align(if (isTablet) Alignment.TopStart else Alignment.TopCenter)
                    .then(
                        if (isTablet) Modifier.widthIn(max = GlassDimensions.TabletMapPanelMaxWidth) else Modifier,
                    )
                    .fillMaxWidth()
                    .padding(12.dp),
                cornerRadius = GlassRadii.Card,
                showTopHighlight = true,
                contentPadding = PaddingValues(16.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = uiState.modeHeaderText,
                        color = if (uiState.isRedLightEnabled) {
                            colors.nightVisionRedChipText
                        } else {
                            colors.cyanBright
                        },
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                        ),
                        modifier = Modifier.weight(1f),
                    )

                    Spacer(modifier = Modifier.width(8.dp))

                    GlassChip(
                        text = NavigationStrings.RED_LIGHT_CHIP,
                        selected = uiState.isRedLightEnabled,
                        onClick = onToggleRedLightClick,
                        useRedLightStyle = true,
                    )
                }

                Spacer(modifier = Modifier.height(6.dp))

                Text(
                    text = uiState.instructionText,
                    color = colors.titleText,
                    style = MaterialTheme.typography.headlineSmall.copy(
                        fontSize = 21.sp,
                        lineHeight = 27.sp,
                        fontWeight = FontWeight.Bold,
                    ),
                )

                if (uiState.nextStationText.isNotBlank()) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = uiState.nextStationText,
                        color = colors.subtitleText,
                        style = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.sp),
                    )
                }

                if (uiState.statusText.isNotBlank()) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = uiState.statusText,
                        color = colors.subtitleText,
                        style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp),
                    )
                }
            }

            // Onderste Glassmorph actiepaneel ("Volgend richtpunt" + "Navigatie afsluiten")
            GlassCard(
                modifier = Modifier
                    .align(if (isTablet) Alignment.BottomStart else Alignment.BottomCenter)
                    .then(
                        if (isTablet) Modifier.widthIn(max = GlassDimensions.TabletMapPanelMaxWidth) else Modifier,
                    )
                    .fillMaxWidth()
                    .padding(12.dp),
                cornerRadius = GlassRadii.Panel,
                showTopHighlight = true,
                contentPadding = PaddingValues(10.dp),
            ) {
                if (uiState.showSkipToNextButton) {
                    GlassOutlinedButton(
                        text = NavigationStrings.SKIP_TO_NEXT_STATION,
                        onClick = onSkipToNextStationClick,
                        minHeight = GlassDimensions.PreferredButtonHeight,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                }

                GlassOutlinedButton(
                    text = NavigationStrings.CLOSE_NAVIGATION,
                    onClick = onCloseNavigationClick,
                    minHeight = GlassDimensions.PreferredButtonHeight,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }

        NightVisionRedScrim(visible = uiState.isRedLightEnabled)
    }
}

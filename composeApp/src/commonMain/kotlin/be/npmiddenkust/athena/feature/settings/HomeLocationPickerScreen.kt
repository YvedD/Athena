package be.npmiddenkust.athena.feature.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import be.npmiddenkust.athena.GeoCoordinate
import be.npmiddenkust.athena.designsystem.AthenaGlassTheme
import be.npmiddenkust.athena.designsystem.GlassCard
import be.npmiddenkust.athena.designsystem.GlassChip
import be.npmiddenkust.athena.designsystem.GlassDimensions
import be.npmiddenkust.athena.designsystem.GlassDivider
import be.npmiddenkust.athena.designsystem.GlassOutlinedButton
import be.npmiddenkust.athena.designsystem.GlassPrimaryButton
import be.npmiddenkust.athena.designsystem.GlassRadii
import be.npmiddenkust.athena.designsystem.NightVisionRedScrim
import be.npmiddenkust.athena.map.AthenaMapSurface

/**
 * Volledig scherm kaartkiezer (`HomeLocationPickerScreen`) bovenop [AthenaMapSurface]
 * om de vertrekplaats Thuis visueel op de kaart aan te wijzen of naar de huidige GPS-locatie
 * te springen en te bewaren.
 */
@Composable
fun HomeLocationPickerScreen(
    uiState: HomeLocationPickerUiState,
    onBackClick: () -> Unit,
    onMapTap: (GeoCoordinate) -> Unit,
    onSelectBaseLayer: (PickerBaseMapLayer) -> Unit,
    onToggleRedLight: () -> Unit,
    onUseCurrentGpsClick: () -> Unit,
    onSaveClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = AthenaGlassTheme.colors
    val isTablet = AthenaGlassTheme.isTabletLayout
    val scene = remember(
        uiState.effectiveMapLayer,
        uiState.selectedPoint,
        uiState.gpsPoint,
        uiState.isRedLightEnabled,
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
            onTap = onMapTap,
            modifier = Modifier.fillMaxSize(),
        )

        Box(
            modifier = Modifier
                .fillMaxSize()
                .systemBarsPadding(),
        ) {
            // Zwevend Glassmorph kop-paneel
            GlassCard(
                modifier = Modifier
                    .align(if (isTablet) Alignment.TopStart else Alignment.TopCenter)
                    .then(
                        if (isTablet) Modifier.widthIn(max = GlassDimensions.TabletMapPanelMaxWidth) else Modifier,
                    )
                    .fillMaxWidth()
                    .padding(start = if (isTablet) 16.dp else 12.dp, top = 10.dp, end = 12.dp),
                cornerRadius = GlassRadii.DialogCompact,
                showTopHighlight = true,
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    GlassOutlinedButton(
                        text = HomeLocationPickerStrings.ACTION_BACK,
                        onClick = onBackClick,
                        minHeight = GlassDimensions.MinTouchTarget,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                    )

                    Spacer(modifier = Modifier.width(10.dp))

                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = HomeLocationPickerStrings.TITLE,
                            color = colors.titleText,
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold,
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = HomeLocationPickerStrings.HINT,
                            color = colors.subtitleText,
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                        )
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))
                GlassDivider()
                Spacer(modifier = Modifier.height(6.dp))

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    GlassChip(
                        text = HomeLocationPickerStrings.LAYER_TOPO,
                        selected = uiState.activeBaseLayer == PickerBaseMapLayer.TOPO,
                        onClick = { onSelectBaseLayer(PickerBaseMapLayer.TOPO) },
                    )
                    GlassChip(
                        text = HomeLocationPickerStrings.LAYER_OSM,
                        selected = uiState.activeBaseLayer == PickerBaseMapLayer.OSM,
                        onClick = { onSelectBaseLayer(PickerBaseMapLayer.OSM) },
                    )
                    GlassChip(
                        text = HomeLocationPickerStrings.LAYER_SATELLITE,
                        selected = uiState.activeBaseLayer == PickerBaseMapLayer.SATELLITE,
                        onClick = { onSelectBaseLayer(PickerBaseMapLayer.SATELLITE) },
                    )
                    GlassChip(
                        text = HomeLocationPickerStrings.LAYER_RED_LIGHT,
                        selected = uiState.isRedLightEnabled,
                        onClick = onToggleRedLight,
                        useRedLightStyle = true,
                    )
                }
            }

            // Zwevend Glassmorph onderpaneel met coördinaten + knoppen
            GlassCard(
                modifier = Modifier
                    .align(if (isTablet) Alignment.BottomStart else Alignment.BottomCenter)
                    .then(
                        if (isTablet) Modifier.widthIn(max = GlassDimensions.TabletMapPanelMaxWidth) else Modifier,
                    )
                    .fillMaxWidth()
                    .padding(start = if (isTablet) 16.dp else 12.dp, end = 12.dp, bottom = 12.dp),
                cornerRadius = GlassRadii.DialogCompact,
                showTopHighlight = true,
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
            ) {
                Text(
                    text = uiState.coordinatesLabel,
                    color = colors.titleText,
                    style = MaterialTheme.typography.bodyMedium.copy(
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                    ),
                )

                Spacer(modifier = Modifier.height(10.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    GlassOutlinedButton(
                        text = HomeLocationPickerStrings.USE_GPS_BUTTON,
                        onClick = onUseCurrentGpsClick,
                        enabled = !uiState.isFetchingGps,
                        minHeight = GlassDimensions.PreferredButtonHeight,
                        modifier = Modifier.weight(1f),
                    )
                    GlassPrimaryButton(
                        text = HomeLocationPickerStrings.SAVE_BUTTON,
                        onClick = onSaveClick,
                        enabled = uiState.canSave,
                        minHeight = GlassDimensions.PreferredButtonHeight,
                        modifier = Modifier.weight(1.2f),
                    )
                }
            }
        }

        NightVisionRedScrim(visible = uiState.isRedLightEnabled)
    }
}

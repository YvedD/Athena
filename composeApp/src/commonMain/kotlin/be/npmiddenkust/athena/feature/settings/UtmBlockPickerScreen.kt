package be.npmiddenkust.athena.feature.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import be.npmiddenkust.athena.GeoCoordinate
import be.npmiddenkust.athena.designsystem.AthenaGlassTheme
import be.npmiddenkust.athena.designsystem.GlassBadge
import be.npmiddenkust.athena.designsystem.GlassBadgeStyle
import be.npmiddenkust.athena.designsystem.GlassCard
import be.npmiddenkust.athena.designsystem.GlassChip
import be.npmiddenkust.athena.designsystem.GlassConfirmDialog
import be.npmiddenkust.athena.designsystem.GlassDimensions
import be.npmiddenkust.athena.designsystem.GlassDivider
import be.npmiddenkust.athena.designsystem.GlassOutlinedButton
import be.npmiddenkust.athena.designsystem.GlassPrimaryButton
import be.npmiddenkust.athena.designsystem.GlassRadii
import be.npmiddenkust.athena.designsystem.GlassSubCard
import be.npmiddenkust.athena.designsystem.NightVisionRedScrim
import be.npmiddenkust.athena.map.AthenaMapSurface
import be.npmiddenkust.athena.map.BoundingBoxData

/**
 * Volledig scherm kaartkiezer (`UtmBlockPickerScreen`) bovenop [AthenaMapSurface] en
 * [be.npmiddenkust.athena.map.UtmGridCalculator] waarmee de gebruiker toegewezen 1×1 km
 * UTM-hokken visueel kan selecteren en deselecteren (bewust zonder 500×500 m kwadranten),
 * met Glassmorph-bevestigingspopup *"Dit UTM-hok toevoegen aan de reeks?"* (`[Annuleren][OK]`).
 */
@Composable
fun UtmBlockPickerScreen(
    uiState: UtmBlockPickerUiState,
    onBackClick: () -> Unit,
    onMapTap: (GeoCoordinate) -> Unit,
    onCameraChanged: (GeoCoordinate, Double, BoundingBoxData) -> Unit,
    onSelectBaseLayer: (PickerBaseMapLayer) -> Unit,
    onToggleRedLight: () -> Unit,
    onMyLocationClick: () -> Unit,
    onFocusSelectedBlock: (String) -> Unit,
    onRemoveSelectedBlock: (String) -> Unit,
    onConfirmPendingBlock: () -> Unit,
    onDismissPendingBlock: () -> Unit,
    onSaveClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = AthenaGlassTheme.colors
    val isTablet = AthenaGlassTheme.isTabletLayout
    val scene = remember(
        uiState.effectiveMapLayer,
        uiState.utmGrid,
        uiState.selectedBlocks,
        uiState.pendingConfirmation,
        uiState.pendingCorners,
        uiState.homePoint,
        uiState.gpsPoint,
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
            onCameraChanged = onCameraChanged,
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
                        text = UtmBlockPickerStrings.ACTION_BACK,
                        onClick = onBackClick,
                        minHeight = GlassDimensions.MinTouchTarget,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                    )

                    Spacer(modifier = Modifier.width(10.dp))

                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = UtmBlockPickerStrings.TITLE,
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
                            text = UtmBlockPickerStrings.HINT,
                            color = colors.subtitleText,
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                        )
                    }

                    Spacer(modifier = Modifier.width(8.dp))

                    GlassBadge(
                        text = UtmBlockPickerStrings.countBadge(uiState.selectedBlocks.size),
                        style = GlassBadgeStyle.NEW,
                    )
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
                        text = UtmBlockPickerStrings.LAYER_TOPO,
                        selected = uiState.activeBaseLayer == PickerBaseMapLayer.TOPO,
                        onClick = { onSelectBaseLayer(PickerBaseMapLayer.TOPO) },
                    )
                    GlassChip(
                        text = UtmBlockPickerStrings.LAYER_OSM,
                        selected = uiState.activeBaseLayer == PickerBaseMapLayer.OSM,
                        onClick = { onSelectBaseLayer(PickerBaseMapLayer.OSM) },
                    )
                    GlassChip(
                        text = UtmBlockPickerStrings.LAYER_SATELLITE,
                        selected = uiState.activeBaseLayer == PickerBaseMapLayer.SATELLITE,
                        onClick = { onSelectBaseLayer(PickerBaseMapLayer.SATELLITE) },
                    )
                    GlassChip(
                        text = UtmBlockPickerStrings.LAYER_RED_LIGHT,
                        selected = uiState.isRedLightEnabled,
                        onClick = onToggleRedLight,
                        useRedLightStyle = true,
                    )
                    Spacer(modifier = Modifier.width(2.dp))
                    GlassOutlinedButton(
                        text = UtmBlockPickerStrings.MY_LOCATION_BUTTON,
                        onClick = onMyLocationClick,
                        enabled = !uiState.isFetchingGps,
                        minHeight = GlassDimensions.MinTouchTarget,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                    )
                }

                if (uiState.tooZoomedOut) {
                    Spacer(modifier = Modifier.height(6.dp))
                    GlassSubCard(
                        modifier = Modifier.fillMaxWidth(),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                    ) {
                        Text(
                            text = UtmBlockPickerStrings.ZOOM_IN_HINT,
                            color = colors.orange,
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                            ),
                            textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }

            // Zwevend Glassmorph onderpaneel met geselecteerde hokken + Bewaren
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
                contentPadding = PaddingValues(
                    start = 14.dp,
                    top = 10.dp,
                    end = 14.dp,
                    bottom = 12.dp,
                ),
            ) {
                if (uiState.selectedBlocks.isEmpty()) {
                    Text(
                        text = UtmBlockPickerStrings.NONE_SELECTED,
                        color = colors.subtitleText,
                        style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp),
                    )
                } else {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        uiState.selectedBlocks.forEach { item ->
                            GlassChip(
                                text = item.label,
                                selected = true,
                                onClick = { onFocusSelectedBlock(item.code) },
                                trailingIcon = {
                                    Text(
                                        text = "✕",
                                        color = if (uiState.isRedLightEnabled) {
                                            colors.nightVisionRedChipText
                                        } else {
                                            colors.cyanBright
                                        },
                                        style = MaterialTheme.typography.labelMedium.copy(
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.Bold,
                                        ),
                                        modifier = Modifier
                                            .clip(CircleShape)
                                            .clickable(
                                                role = Role.Button,
                                                onClick = { onRemoveSelectedBlock(item.code) },
                                            )
                                            .padding(horizontal = 4.dp, vertical = 2.dp),
                                    )
                                },
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                GlassPrimaryButton(
                    text = UtmBlockPickerStrings.SAVE_BUTTON,
                    onClick = onSaveClick,
                    minHeight = GlassDimensions.PreferredButtonHeight,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }

        NightVisionRedScrim(visible = uiState.isRedLightEnabled)
    }

    val pending = uiState.pendingConfirmation
    if (pending != null) {
        if (pending.isAlreadySelected) {
            GlassConfirmDialog(
                title = UtmBlockPickerStrings.dialogTitle(pending.displayLabel),
                message = UtmBlockPickerStrings.removeDialogMessage(pending.displayLabel),
                confirmText = UtmBlockPickerStrings.ACTION_REMOVE,
                dismissText = UtmBlockPickerStrings.ACTION_CANCEL,
                destructive = true,
                onConfirm = onConfirmPendingBlock,
                onDismiss = onDismissPendingBlock,
            )
        } else {
            GlassConfirmDialog(
                title = UtmBlockPickerStrings.dialogTitle(pending.displayLabel),
                message = UtmBlockPickerStrings.addDialogMessage(pending.displayLabel),
                confirmText = UtmBlockPickerStrings.ACTION_OK,
                dismissText = UtmBlockPickerStrings.ACTION_CANCEL,
                destructive = false,
                onConfirm = onConfirmPendingBlock,
                onDismiss = onDismissPendingBlock,
            )
        }
    }
}

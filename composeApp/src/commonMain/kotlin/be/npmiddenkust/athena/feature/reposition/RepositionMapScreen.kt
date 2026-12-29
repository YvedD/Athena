package be.npmiddenkust.athena.feature.reposition

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import be.npmiddenkust.athena.GeoCoordinate
import be.npmiddenkust.athena.designsystem.AthenaGlassTheme
import be.npmiddenkust.athena.designsystem.GlassBorders
import be.npmiddenkust.athena.designsystem.GlassCard
import be.npmiddenkust.athena.designsystem.GlassConfirmDialog
import be.npmiddenkust.athena.designsystem.GlassDimensions
import be.npmiddenkust.athena.designsystem.GlassProgressDialog
import be.npmiddenkust.athena.designsystem.GlassRadii
import be.npmiddenkust.athena.designsystem.NightVisionRedScrim
import be.npmiddenkust.athena.map.AthenaMapSurface
import be.npmiddenkust.athena.map.BoundingBoxData
import be.npmiddenkust.athena.map.MapMarkerModel

/**
 * Interactief kaart-editorscherm bovenop [AthenaMapSurface] voor het achteraf nauwkeurig
 * verplaatsen van één/meerdere roepende exemplaren of de afspeelplaats, inclusief live groene
 * gestippelde simultaanpijlen, schuifafstand in meters en dubbele bevestiging.
 */
@Composable
fun RepositionMapScreen(
    uiState: RepositionUiState,
    onBackClick: () -> Unit,
    onSelectBaseLayer: (RepositionBaseMapLayer) -> Unit,
    onToggleRedLight: () -> Unit,
    onRecenterClick: () -> Unit,
    onMapTap: (GeoCoordinate) -> Unit,
    onMarkerClick: (MapMarkerModel) -> Unit,
    onCameraChanged: (GeoCoordinate, Double, BoundingBoxData) -> Unit,
    onSelectOwl: (String) -> Unit,
    onResetSelectedClick: () -> Unit,
    onResetAllClick: () -> Unit,
    onProvisionalConfirmClick: () -> Unit,
    onStationScopeChanged: (Boolean) -> Unit,
    onFinalConfirmApplyClick: () -> Unit,
    onDismissDialog: () -> Unit,
    onConfirmDiscard: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = AthenaGlassTheme.colors
    val isTablet = AthenaGlassTheme.isTabletLayout
    val scene = remember(
        uiState.effectiveMapLayer,
        uiState.isRedLightEnabled,
        uiState.utmGrid,
        uiState.subGridLineStyle,
        uiState.mode,
        uiState.owls,
        uiState.selectedOwlId,
        uiState.originalStationPos,
        uiState.currentStationPos,
        uiState.liveSimultaneousEdges,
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
            onMarkerClick = onMarkerClick,
            onCameraChanged = onCameraChanged,
            modifier = Modifier.fillMaxSize(),
        )

        Box(
            modifier = Modifier
                .fillMaxSize()
                .systemBarsPadding(),
        ) {
            RepositionHeaderCard(
                uiState = uiState,
                onBackClick = onBackClick,
                onSelectBaseLayer = onSelectBaseLayer,
                onToggleRedLight = onToggleRedLight,
                onRecenterClick = onRecenterClick,
                modifier = Modifier
                    .align(if (isTablet) Alignment.TopStart else Alignment.TopCenter)
                    .then(
                        if (isTablet) Modifier.widthIn(max = GlassDimensions.TabletMapPanelMaxWidth) else Modifier,
                    )
                    .fillMaxWidth()
                    .padding(start = if (isTablet) 16.dp else 12.dp, top = 10.dp, end = 12.dp),
            )

            RepositionBottomPanel(
                uiState = uiState,
                onSelectOwl = onSelectOwl,
                onResetSelectedClick = onResetSelectedClick,
                onProvisionalConfirmClick = onProvisionalConfirmClick,
                onResetAllClick = onResetAllClick,
                onCancelClick = onBackClick,
                modifier = Modifier
                    .align(if (isTablet) Alignment.BottomStart else Alignment.BottomCenter)
                    .then(
                        if (isTablet) Modifier.widthIn(max = GlassDimensions.TabletMapPanelMaxWidth) else Modifier,
                    )
                    .fillMaxWidth()
                    .padding(start = if (isTablet) 16.dp else 12.dp, end = 12.dp, bottom = 12.dp),
            )

            if (uiState.isLoading) {
                GlassCard(
                    modifier = Modifier.align(Alignment.Center),
                    cornerRadius = GlassRadii.DialogCompact,
                    borderWidth = GlassBorders.Dialog,
                    contentPadding = PaddingValues(16.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(
                            color = colors.cyanBright,
                            trackColor = colors.divider,
                            strokeWidth = 2.8.dp,
                            modifier = Modifier.size(24.dp),
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Text(
                            text = RepositionStrings.LOADING,
                            color = colors.titleText,
                            style = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.sp),
                        )
                    }
                }
            }
        }

        NightVisionRedScrim(visible = uiState.isRedLightEnabled)
    }

    if (uiState.dialogState == RepositionDialogState.CONFIRM_SAVE && uiState.confirmSummary != null) {
        RepositionConfirmDialog(
            summary = uiState.confirmSummary,
            applyToAllStationRecords = uiState.applyToAllStationRecords,
            onStationScopeChanged = onStationScopeChanged,
            onApplyClick = onFinalConfirmApplyClick,
            onBackToMapClick = onDismissDialog,
        )
    } else if (uiState.dialogState == RepositionDialogState.CONFIRM_DISCARD) {
        GlassConfirmDialog(
            title = RepositionStrings.DISCARD_TITLE,
            message = RepositionStrings.DISCARD_MESSAGE,
            confirmText = RepositionStrings.DISCARD_CONFIRM,
            destructive = true,
            onConfirm = onConfirmDiscard,
            onDismiss = onDismissDialog,
        )
    }

    if (uiState.isSaving) {
        GlassProgressDialog(message = RepositionStrings.SAVING_PROGRESS)
    }
}

package be.npmiddenkust.athena.feature.navigation

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.LinearProgressIndicator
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
import be.npmiddenkust.athena.RouteMode
import be.npmiddenkust.athena.designsystem.AthenaGlassTheme
import be.npmiddenkust.athena.designsystem.GlassCard
import be.npmiddenkust.athena.designsystem.GlassChip
import be.npmiddenkust.athena.designsystem.GlassDimensions
import be.npmiddenkust.athena.designsystem.GlassDivider
import be.npmiddenkust.athena.designsystem.GlassFloatingDialog
import be.npmiddenkust.athena.designsystem.GlassOutlinedButton
import be.npmiddenkust.athena.designsystem.GlassPrimaryButton
import be.npmiddenkust.athena.designsystem.GlassProgressDialog
import be.npmiddenkust.athena.designsystem.GlassRadii
import be.npmiddenkust.athena.designsystem.GlassSecondaryButton
import be.npmiddenkust.athena.designsystem.NightVisionMode
import be.npmiddenkust.athena.designsystem.NightVisionRedScrim
import be.npmiddenkust.athena.map.AthenaMapSurface

/**
 * Multiplatform routekaartscherm (`AssignedRouteScreen`) bovenop [AthenaMapSurface]:
 * berekent de beste OSRM fiets- of autoroute langs minstens één volledig 1×1 km UTM-hok
 * (4 kwadranten), toont louter informatieve routestandplaatsen zonder deze permanent op te slaan,
 * en biedt start van navigatie, PNG-export en offline kaarttegel-caching.
 */
@Composable
fun AssignedRouteScreen(
    uiState: AssignedRouteUiState,
    onBackClick: () -> Unit,
    onSelectRouteMode: (RouteMode) -> Unit,
    onSelectRoundTrip: (Boolean) -> Unit,
    onToggleBlockSelection: (String) -> Unit,
    onCalculateRouteClick: () -> Unit,
    onSavePngClick: () -> Unit,
    onStartNavigationClick: () -> Unit,
    onCacheOfflineMapClick: () -> Unit,
    onCancelOfflineDownloadClick: () -> Unit,
    modifier: Modifier = Modifier,
    showSavePngButton: Boolean = true,
    showOfflineCacheButton: Boolean = true,
) {
    val colors = AthenaGlassTheme.colors
    val isTablet = AthenaGlassTheme.isTabletLayout
    val scene = remember(
        uiState.mapLayer,
        uiState.blockGeometry,
        uiState.selectedBlockCodes,
        uiState.plannedStationsByBlockQuad,
        uiState.homeLocation,
        uiState.currentRoute,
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
            modifier = Modifier.fillMaxSize(),
        )

        Box(
            modifier = Modifier
                .fillMaxSize()
                .systemBarsPadding(),
        ) {
            // Bovenste Glassmorph kaartpaneel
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
                contentPadding = PaddingValues(14.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    GlassOutlinedButton(
                        text = AssignedRouteStrings.ACTION_BACK,
                        onClick = onBackClick,
                        minHeight = GlassDimensions.MinTouchTarget,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Text(
                        text = uiState.titleText,
                        color = colors.titleText,
                        style = MaterialTheme.typography.titleLarge.copy(
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold,
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                }

                Spacer(modifier = Modifier.height(8.dp))

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    GlassChip(
                        text = AssignedRouteStrings.MODE_BICYCLE,
                        selected = uiState.routeMode == RouteMode.BICYCLE,
                        onClick = { onSelectRouteMode(RouteMode.BICYCLE) },
                    )
                    GlassChip(
                        text = AssignedRouteStrings.MODE_CAR,
                        selected = uiState.routeMode == RouteMode.CAR,
                        onClick = { onSelectRouteMode(RouteMode.CAR) },
                    )
                    GlassChip(
                        text = AssignedRouteStrings.ROUTE_TYPE_OPEN,
                        selected = !uiState.roundTrip,
                        onClick = { onSelectRoundTrip(false) },
                    )
                    GlassChip(
                        text = AssignedRouteStrings.ROUTE_TYPE_ROUND_TRIP,
                        selected = uiState.roundTrip,
                        onClick = { onSelectRoundTrip(true) },
                    )
                }

                Spacer(modifier = Modifier.height(8.dp))

                Text(
                    text = uiState.statusMessage,
                    color = colors.subtitleText,
                    style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.sp),
                )

                if (uiState.blockGeometry.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        uiState.blockGeometry.forEach { geometry ->
                            val code = geometry.block.code
                            GlassChip(
                                text = geometry.block.displayCode,
                                selected = code in uiState.selectedBlockCodes,
                                onClick = { onToggleBlockSelection(code) },
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = uiState.selectionCountText,
                        color = colors.cyanBright,
                        style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp),
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = uiState.stationSourceSummaryText,
                        color = if (uiState.selectedPlannedStationCount > 0) colors.green else colors.subtitleText,
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                    )
                }

                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = AssignedRouteStrings.MAP_ATTRIBUTION,
                    color = colors.subtitleText,
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                )
            }

            // Onderste Glassmorph actiepaneel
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
                GlassPrimaryButton(
                    text = AssignedRouteStrings.START_NAVIGATION,
                    onClick = onStartNavigationClick,
                    enabled = uiState.canStartNavigation,
                    modifier = Modifier.fillMaxWidth(),
                )

                Spacer(modifier = Modifier.height(6.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    GlassPrimaryButton(
                        text = AssignedRouteStrings.CALCULATE_ROUTE,
                        onClick = onCalculateRouteClick,
                        enabled = uiState.canCalculateRoute,
                        modifier = Modifier.weight(1f),
                    )
                    if (showSavePngButton) {
                        GlassSecondaryButton(
                            text = AssignedRouteStrings.SAVE_PNG,
                            onClick = onSavePngClick,
                            enabled = uiState.canSavePng,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }

                if (showOfflineCacheButton) {
                    Spacer(modifier = Modifier.height(6.dp))

                    GlassOutlinedButton(
                        text = AssignedRouteStrings.CACHE_OFFLINE_MAP,
                        onClick = onCacheOfflineMapClick,
                        enabled = uiState.canCacheOfflineMap,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }

        NightVisionRedScrim(visible = uiState.nightVisionMode == NightVisionMode.RED_LIGHT)
    }

    val activeProgressMsg = when {
        uiState.externalProgressMessage != null -> uiState.externalProgressMessage
        uiState.isLoadingBlocks -> AssignedRouteStrings.LOADING_UTM
        uiState.isCalculatingRoute -> AssignedRouteStrings.CALCULATING_PROGRESS
        else -> null
    }
    if (activeProgressMsg != null) {
        GlassProgressDialog(message = activeProgressMsg)
    }

    if (uiState.offlineDownload.isDownloading) {
        OfflineTileDownloadDialog(
            progress = uiState.offlineDownload,
            onCancel = onCancelOfflineDownloadClick,
        )
    }
}

@Composable
private fun OfflineTileDownloadDialog(
    progress: RouteOfflineDownloadProgress,
    onCancel: () -> Unit,
) {
    val colors = AthenaGlassTheme.colors
    GlassFloatingDialog(
        onDismissRequest = {},
        dismissOnBackPress = false,
        dismissOnClickOutside = false,
    ) {
        Text(
            text = AssignedRouteStrings.CACHE_DIALOG_TITLE,
            color = colors.titleText,
            style = MaterialTheme.typography.titleLarge.copy(
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
            ),
        )

        Spacer(modifier = Modifier.height(10.dp))

        Text(
            text = AssignedRouteStrings.cacheProgress(
                completed = progress.completedTiles,
                total = progress.totalTiles,
            ),
            color = colors.titleText,
            style = MaterialTheme.typography.bodyMedium.copy(fontSize = 15.sp),
        )

        Spacer(modifier = Modifier.height(14.dp))

        if (progress.totalTiles > 0) {
            val fraction = (progress.completedTiles.toFloat() / progress.totalTiles.toFloat())
                .coerceIn(0f, 1f)
            LinearProgressIndicator(
                progress = { fraction },
                color = colors.cyanBright,
                trackColor = colors.divider,
                modifier = Modifier.fillMaxWidth(),
            )
        } else {
            LinearProgressIndicator(
                color = colors.cyanBright,
                trackColor = colors.divider,
                modifier = Modifier.fillMaxWidth(),
            )
        }

        Spacer(modifier = Modifier.height(16.dp))
        GlassDivider()
        Spacer(modifier = Modifier.height(12.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End,
        ) {
            GlassOutlinedButton(
                text = AssignedRouteStrings.ACTION_CANCEL,
                onClick = onCancel,
                minHeight = GlassDimensions.MinTouchTarget,
            )
        }
    }
}

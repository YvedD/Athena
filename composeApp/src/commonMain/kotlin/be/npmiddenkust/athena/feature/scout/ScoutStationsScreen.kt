package be.npmiddenkust.athena.feature.scout

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import be.npmiddenkust.athena.GeoCoordinate
import be.npmiddenkust.athena.GeoMath
import be.npmiddenkust.athena.data.PlannedStationEntity
import be.npmiddenkust.athena.designsystem.AthenaGlassTheme
import be.npmiddenkust.athena.designsystem.GlassBorders
import be.npmiddenkust.athena.designsystem.GlassCard
import be.npmiddenkust.athena.designsystem.GlassConfirmDialog
import be.npmiddenkust.athena.designsystem.GlassDestructiveButton
import be.npmiddenkust.athena.designsystem.GlassDimensions
import be.npmiddenkust.athena.designsystem.GlassDivider
import be.npmiddenkust.athena.designsystem.GlassFloatingDialog
import be.npmiddenkust.athena.designsystem.GlassOutlinedButton
import be.npmiddenkust.athena.designsystem.GlassPrimaryButton
import be.npmiddenkust.athena.designsystem.GlassProgressDialog
import be.npmiddenkust.athena.designsystem.GlassRadii
import be.npmiddenkust.athena.designsystem.GlassSectionHeader
import be.npmiddenkust.athena.designsystem.GlassTile
import be.npmiddenkust.athena.designsystem.GlassTileState
import be.npmiddenkust.athena.designsystem.GlassTopHighlight
import be.npmiddenkust.athena.designsystem.NightVisionRedScrim
import be.npmiddenkust.athena.map.AthenaMapSurface
import be.npmiddenkust.athena.map.BoundingBoxData
import be.npmiddenkust.athena.map.MapMarkerModel

private enum class ScoutBottomPillMode {
    IDLE,
    DRAFT,
    SELECTED_STATION,
}

/**
 * Minimalistisch Glassmorph Verkenningsscherm voor het vooraf uitzetten van afspeelpunten:
 * - Strikt niet-roterende kaart (Noord-boven) met live GPS-volgmodus & verkenningsspoor
 * - Slanke zwevende top-bar (Terug · UTM/kwadrant + GPS-precisie · dekkingsteller · kaartlaag)
 * - Eén enkele zwevende actie-pill onderaan met 2-staps Drop → Grip & Glide → Bevestig
 * - Volledig los van telrondes (geen Ronde 1/2/3 gekoppeld).
 */
@Composable
fun ScoutStationsScreen(
    uiState: ScoutStationsUiState,
    onBackClick: () -> Unit,
    onCycleMapLayerClick: () -> Unit,
    onToggleCoverageDialog: () -> Unit,
    onDismissCoverageDialog: () -> Unit,
    onJumpToQuadrant: (GeoCoordinate) -> Unit,
    onToggleFollowGpsClick: () -> Unit,
    onUserMapGesture: () -> Unit,
    onCameraChanged: (GeoCoordinate, Double, BoundingBoxData) -> Unit,
    onMapTap: (GeoCoordinate) -> Unit,
    onMapLongPress: (GeoCoordinate) -> Unit,
    onMarkerClick: (MapMarkerModel) -> Unit,
    onMarkCurrentLocationClick: () -> Unit,
    onDraftPinGrabbed: () -> Unit,
    onDraftPinDragged: (GeoCoordinate, Boolean) -> Unit,
    onDraftPinReleased: () -> Unit,
    onResetDraftToGpsClick: () -> Unit,
    onCancelDraftClick: () -> Unit,
    onConfirmSaveDraftClick: () -> Unit,
    onStartMoveSelectedStationClick: () -> Unit,
    onRequestDeleteSelectedStationClick: () -> Unit,
    onDismissSelectedStation: () -> Unit,
    onConfirmDeleteStationClick: () -> Unit,
    onDismissDeleteDialog: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = AthenaGlassTheme.colors
    val isTablet = AthenaGlassTheme.isTabletLayout

    val scene = remember(
        uiState.mapLayer,
        uiState.utmGrid,
        uiState.subGridLineStyle,
        uiState.assignedBlocks,
        uiState.assignedQuadrantCenters,
        uiState.plannedStations,
        uiState.historicalStations,
        uiState.currentLocation,
        uiState.trailPoints,
        uiState.draftPin?.editingStationId,
        uiState.selectedStationId,
    ) {
        uiState.buildMapScene()
    }

    val pillMode = when {
        uiState.draftPin != null -> ScoutBottomPillMode.DRAFT
        uiState.selectedStation != null -> ScoutBottomPillMode.SELECTED_STATION
        else -> ScoutBottomPillMode.IDLE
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
            onLongPress = onMapLongPress,
            onCameraChanged = onCameraChanged,
            onMarkerClick = onMarkerClick,
            onUserMapGesture = onUserMapGesture,
            modifier = Modifier.fillMaxSize(),
            overlayContent = { projectionBridge ->
                ScoutDraggablePinOverlay(
                    draftPin = uiState.draftPin,
                    savedPulseCoordinate = uiState.savedPulseCoordinate,
                    savedPulseRequestId = uiState.savedPulseRequestId,
                    isRedLight = uiState.isRedLightEnabled,
                    projectionBridge = projectionBridge,
                    onGrabPin = onDraftPinGrabbed,
                    onDragPin = onDraftPinDragged,
                    onReleasePin = onDraftPinReleased,
                )
            },
        )

        Box(
            modifier = Modifier
                .fillMaxSize()
                .systemBarsPadding(),
        ) {
            // 1. Slanke zwevende Glassmorph top-bar
            ScoutTopBar(
                uiState = uiState,
                onBackClick = onBackClick,
                onToggleCoverageDialog = onToggleCoverageDialog,
                onCycleMapLayerClick = onCycleMapLayerClick,
                modifier = Modifier
                    .align(if (isTablet) Alignment.TopStart else Alignment.TopCenter)
                    .then(
                        if (isTablet) Modifier.widthIn(max = GlassDimensions.TabletMapPanelMaxWidth) else Modifier,
                    )
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
            )

            // 2. Zwevende "Volg mij"-pill rechts (uit het zicht tijdens actief slepen)
            if (uiState.draftPin == null) {
                ScoutFollowGpsPill(
                    isFollowing = uiState.isFollowingGps,
                    isRedLight = uiState.isRedLightEnabled,
                    onClick = onToggleFollowGpsClick,
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(end = 12.dp, bottom = 108.dp),
                )
            }

            // 3. Eén enkele minimalistische onderste Glassmorph-pill (met vloeiende overgang)
            Box(
                modifier = Modifier
                    .align(if (isTablet) Alignment.BottomStart else Alignment.BottomCenter)
                    .then(
                        if (isTablet) Modifier.widthIn(max = GlassDimensions.TabletMapPanelMaxWidth) else Modifier,
                    )
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 12.dp),
            ) {
                AnimatedContent(
                    targetState = pillMode,
                    transitionSpec = {
                        fadeIn(tween(180)) togetherWith fadeOut(tween(140))
                    },
                    label = "scoutBottomPill",
                ) { mode ->
                    when (mode) {
                        ScoutBottomPillMode.IDLE -> ScoutIdleActionPill(
                            uiState = uiState,
                            onClick = onMarkCurrentLocationClick,
                        )

                        ScoutBottomPillMode.DRAFT -> {
                            val draft = uiState.draftPin
                            if (draft != null) {
                                ScoutDraftConfirmPill(
                                    draft = draft,
                                    hasLiveGps = uiState.currentLocation?.coordinate?.isValid == true,
                                    isRedLight = uiState.isRedLightEnabled,
                                    isSaving = uiState.isSaving,
                                    onCancelClick = onCancelDraftClick,
                                    onResetToGpsClick = onResetDraftToGpsClick,
                                    onConfirmSaveClick = onConfirmSaveDraftClick,
                                )
                            }
                        }

                        ScoutBottomPillMode.SELECTED_STATION -> {
                            val selected = uiState.selectedStation
                            if (selected != null) {
                                ScoutSelectedStationPill(
                                    station = selected,
                                    isOutsideAssigned = uiState.assignedBlocks.isNotEmpty() &&
                                        selected.utmCode !in uiState.assignedBlockDisplayCodes,
                                    onMoveClick = onStartMoveSelectedStationClick,
                                    onDeleteClick = onRequestDeleteSelectedStationClick,
                                    onCloseClick = onDismissSelectedStation,
                                )
                            }
                        }
                    }
                }
            }
        }

        NightVisionRedScrim(visible = uiState.isRedLightEnabled)
    }

    // Compact verkenningsoverzicht (tik op dekkingsteller in top-bar)
    if (uiState.showCoverageDialog) {
        ScoutCoverageDialog(
            uiState = uiState,
            onJumpToQuadrant = onJumpToQuadrant,
            onDismiss = onDismissCoverageDialog,
        )
    }

    // Verwijderbevestiging
    val pendingDelete = uiState.pendingDeleteStation
    if (pendingDelete != null) {
        GlassConfirmDialog(
            title = ScoutStationsStrings.DELETE_DIALOG_TITLE,
            message = ScoutStationsStrings.deleteMessage(pendingDelete.utmCode, pendingDelete.quadrant),
            confirmText = ScoutStationsStrings.DELETE_CONFIRM,
            destructive = true,
            onConfirm = onConfirmDeleteStationClick,
            onDismiss = onDismissDeleteDialog,
        )
    }

    if (uiState.isSaving) {
        GlassProgressDialog(message = "Afspeelpunt bewaren…")
    }
}

@Composable
private fun ScoutTopBar(
    uiState: ScoutStationsUiState,
    onBackClick: () -> Unit,
    onToggleCoverageDialog: () -> Unit,
    onCycleMapLayerClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = AthenaGlassTheme.colors
    val isRed = uiState.isRedLightEnabled
    val accuracy = uiState.currentLocation?.accuracyMeters
    val gpsDotColor = when {
        accuracy == null || !accuracy.isFinite() -> colors.subtitleText
        isRed -> colors.nightVisionRedAccent
        accuracy <= 10f -> colors.green
        accuracy <= 25f -> colors.orange
        else -> colors.red
    }
    val activeUtm = uiState.draftPin?.utmCode?.ifBlank { null }
        ?: uiState.currentUtmCode.ifBlank { null }
    val activeQuad = uiState.draftPin?.quadrant?.ifBlank { null }
        ?: uiState.currentQuadrant.ifBlank { null }

    GlassCard(
        modifier = modifier,
        cornerRadius = GlassRadii.DialogCompact,
        showTopHighlight = true,
        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            GlassOutlinedButton(
                text = ScoutStationsStrings.ACTION_BACK,
                onClick = onBackClick,
                minHeight = GlassDimensions.MinTouchTarget,
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                textFontSize = 13.sp,
            )

            // Live UTM · Kwadrant + GPS-precisie
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.Center,
            ) {
                Text(
                    text = if (activeUtm != null && activeQuad != null) {
                        "$activeUtm · Q$activeQuad"
                    } else {
                        "Verkenning"
                    },
                    color = colors.titleText,
                    style = MaterialTheme.typography.titleSmall.copy(
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(7.dp)
                            .clip(CircleShape)
                            .background(gpsDotColor),
                    )
                    val accText = ScoutStationsStrings.gpsAccuracyLabel(accuracy)
                    Text(
                        text = if (accText.isNotBlank()) "GPS $accText · Noord" else "Noord-boven",
                        color = colors.subtitleText,
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            // Dekkingsteller-chip (opent snel overzicht)
            ScoutCompactChip(
                text = uiState.coverageLabel,
                borderColor = if (isRed) colors.nightVisionRedChipStroke else colors.cyanBright,
                backgroundColor = if (isRed) colors.nightVisionRedChipBg else colors.chipActiveBg,
                textColor = if (isRed) colors.nightVisionRedChipText else colors.titleText,
                onClick = onToggleCoverageDialog,
            )

            // 1-tik kaartlaag-cyclus (Topo / Satelliet / Nacht)
            ScoutCompactChip(
                text = uiState.mapLayer.shortLabel,
                borderColor = if (isRed) colors.nightVisionRedChipStroke else colors.cyanStroke,
                backgroundColor = if (isRed) colors.nightVisionRedChipBg else colors.chipInactiveBg,
                textColor = if (isRed) colors.nightVisionRedChipText else colors.titleText,
                onClick = onCycleMapLayerClick,
            )
        }
    }
}

@Composable
private fun ScoutCompactChip(
    text: String,
    borderColor: Color,
    backgroundColor: Color,
    textColor: Color,
    onClick: () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(GlassRadii.Pill),
        color = backgroundColor,
        border = BorderStroke(1.2.dp, borderColor),
        modifier = Modifier
            .heightIn(min = GlassDimensions.MinTouchTarget)
            .clip(RoundedCornerShape(GlassRadii.Pill))
            .clickable(onClick = onClick),
    ) {
        Box(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = text,
                color = textColor,
                style = MaterialTheme.typography.labelMedium.copy(
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                ),
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun ScoutFollowGpsPill(
    isFollowing: Boolean,
    isRedLight: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = AthenaGlassTheme.colors
    val border = when {
        isRedLight && isFollowing -> colors.nightVisionRedAccent
        isRedLight -> colors.nightVisionRedChipStroke.copy(alpha = 0.6f)
        isFollowing -> colors.cyanBright
        else -> colors.cyanStroke
    }
    val bg = when {
        isRedLight && isFollowing -> colors.nightVisionRedChipBg
        isFollowing -> colors.chipActiveBg
        else -> colors.cardBg
    }
    val dotColor = when {
        isRedLight -> colors.nightVisionRedAccent
        isFollowing -> colors.cyanBright
        else -> colors.subtitleText
    }
    Surface(
        modifier = modifier
            .heightIn(min = GlassDimensions.MinTouchTarget)
            .clip(RoundedCornerShape(GlassRadii.Pill))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(GlassRadii.Pill),
        color = bg,
        border = BorderStroke(1.5.dp, border),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(7.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(dotColor),
            )
            Text(
                text = if (isFollowing) {
                    ScoutStationsStrings.ACTION_FOLLOW_ON
                } else {
                    ScoutStationsStrings.ACTION_FOLLOW_OFF
                },
                color = colors.titleText,
                style = MaterialTheme.typography.labelMedium.copy(
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                ),
            )
        }
    }
}

/**
 * Ruststand-pill onderaan de kaart: 1 enkele slanke Glassmorph-knop met ademende
 * Smart Arrival Pulse wanneer de gebruiker stopt in een onverkend toegewezen kwadrant.
 */
@Composable
private fun ScoutIdleActionPill(
    uiState: ScoutStationsUiState,
    onClick: () -> Unit,
) {
    val colors = AthenaGlassTheme.colors
    val isRed = uiState.isRedLightEnabled
    val hasGps = uiState.currentLocation?.coordinate?.isValid == true &&
        uiState.currentUtmCode.isNotBlank() &&
        uiState.currentQuadrant.isNotBlank()
    val existing = uiState.currentQuadrantExistingStation

    val infiniteTransition = rememberInfiniteTransition(label = "smartArrivalPulse")
    val pulseAlpha by infiniteTransition.animateFloat(
        initialValue = 0.45f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1050, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "pulseAlpha",
    )

    val borderColor = when {
        isRed -> colors.nightVisionRedAccent.copy(
            alpha = if (uiState.smartArrivalPulseActive) pulseAlpha else 0.85f,
        )
        uiState.smartArrivalPulseActive -> colors.cyanBright.copy(alpha = pulseAlpha)
        hasGps && existing == null -> colors.cyanBright
        else -> colors.cyanStroke
    }
    val containerColor = when {
        isRed -> colors.nightVisionRedChipBg
        uiState.smartArrivalPulseActive -> colors.tileRecentBg
        else -> colors.cardBg
    }

    val titleText = when {
        !uiState.hasLocationPermission && !hasGps -> ScoutStationsStrings.NO_PERMISSION_TITLE
        !hasGps -> ScoutStationsStrings.WAITING_GPS_TITLE
        existing != null -> ScoutStationsStrings.idleUpdateQuestion(uiState.currentUtmCode, uiState.currentQuadrant)
        uiState.smartArrivalPulseActive ->
            ScoutStationsStrings.idleArrivalPulseQuestion(uiState.currentUtmCode, uiState.currentQuadrant)
        else -> ScoutStationsStrings.idleMarkQuestion(uiState.currentUtmCode, uiState.currentQuadrant)
    }

    val subtitleText = when {
        !uiState.hasLocationPermission && !hasGps -> ScoutStationsStrings.NO_PERMISSION_HINT
        !hasGps -> ScoutStationsStrings.WAITING_GPS_HINT
        existing != null -> {
            val loc = uiState.currentLocation.coordinate
            val dist = GeoMath.distanceMeters(loc.latitude, loc.longitude, existing.latitude, existing.longitude)
            ScoutStationsStrings.existingDistanceHint(dist)
        }
        else -> ScoutStationsStrings.IDLE_DRAG_HINT
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 58.dp)
            .clip(RoundedCornerShape(GlassRadii.Dialog))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(GlassRadii.Dialog),
        color = containerColor,
        border = BorderStroke(
            width = if (uiState.smartArrivalPulseActive) 2.2.dp else 1.5.dp,
            color = borderColor,
        ),
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            GlassTopHighlight()
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
            ) {
                Text(
                    text = titleText,
                    color = colors.titleText,
                    style = MaterialTheme.typography.titleSmall.copy(
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                    ),
                )
                Spacer(modifier = Modifier.height(3.dp))
                Text(
                    text = subtitleText,
                    color = if (uiState.smartArrivalPulseActive && !isRed) {
                        colors.cyanBright
                    } else {
                        colors.subtitleText
                    },
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.5.sp),
                )
            }
        }
    }
}

/**
 * Bevestigingspill tijdens de "Grip & Glide" versleepmodus.
 */
@Composable
private fun ScoutDraftConfirmPill(
    draft: ScoutDraftPin,
    hasLiveGps: Boolean,
    isRedLight: Boolean,
    isSaving: Boolean,
    onCancelClick: () -> Unit,
    onResetToGpsClick: () -> Unit,
    onConfirmSaveClick: () -> Unit,
) {
    val colors = AthenaGlassTheme.colors
    val borderColor = when {
        isRedLight -> colors.nightVisionRedAccent
        draft.snappedHistoricalPoint != null -> colors.green
        draft.isOverlapWarning || draft.isOutsideAssignedBlocks -> colors.orange
        else -> colors.cyanBright
    }

    val confirmLabel = when {
        draft.willReplaceDifferentStation -> ScoutStationsStrings.ACTION_REPLACE
        draft.isUpdatingExistingSameStation -> ScoutStationsStrings.ACTION_UPDATE
        else -> ScoutStationsStrings.ACTION_SAVE
    }

    GlassCard(
        modifier = Modifier.fillMaxWidth(),
        cornerRadius = GlassRadii.Dialog,
        borderWidth = GlassBorders.Dialog,
        borderColor = borderColor,
        showTopHighlight = true,
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
    ) {
        Text(
            text = ScoutStationsStrings.draftSaveQuestion(draft.utmCode, draft.quadrant),
            color = colors.titleText,
            style = MaterialTheme.typography.titleSmall.copy(
                fontSize = 14.5.sp,
                fontWeight = FontWeight.Bold,
            ),
        )

        Spacer(modifier = Modifier.height(4.dp))

        // Live veldfeedback: historisch snap / overlap / buiten toegewezen hokken / vervanging / sleephint
        val (statusText, statusColor) = when {
            draft.snappedHistoricalPoint != null ->
                ScoutStationsStrings.HISTORICAL_SNAP_HINT to (if (isRedLight) colors.nightVisionRedChipText else colors.green)

            draft.isOverlapWarning && draft.nearestOtherPlannedDistanceMeters != null ->
                ScoutStationsStrings.overlapWarning(
                    draft.nearestOtherPlannedDistanceMeters,
                    draft.nearestOtherPlannedLabel,
                ) to (if (isRedLight) colors.nightVisionRedChipText else colors.orange)

            draft.isOutsideAssignedBlocks ->
                ScoutStationsStrings.outsideAssignedWarning(draft.utmCode) to
                    (if (isRedLight) colors.nightVisionRedChipText else colors.orange)

            draft.willReplaceDifferentStation ->
                ScoutStationsStrings.replaceWarning(draft.utmCode, draft.quadrant) to
                    (if (isRedLight) colors.nightVisionRedChipText else colors.orange)

            draft.hasMeaningfulGpsDisplacement ->
                "${ScoutStationsStrings.DRAG_INSTRUCTION} · ${draft.gpsDisplacementBadge}" to colors.subtitleText

            else ->
                ScoutStationsStrings.DRAG_INSTRUCTION to colors.subtitleText
        }

        Text(
            text = statusText,
            color = statusColor,
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.5.sp),
        )

        Spacer(modifier = Modifier.height(10.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            GlassOutlinedButton(
                text = ScoutStationsStrings.ACTION_CANCEL,
                onClick = onCancelClick,
                enabled = !isSaving,
                minHeight = GlassDimensions.PreferredButtonHeight,
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                textFontSize = 13.sp,
            )

            if (hasLiveGps && draft.hasMeaningfulGpsDisplacement) {
                GlassOutlinedButton(
                    text = ScoutStationsStrings.ACTION_RESET_GPS,
                    onClick = onResetToGpsClick,
                    enabled = !isSaving,
                    minHeight = GlassDimensions.PreferredButtonHeight,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                    textFontSize = 12.sp,
                )
            }

            GlassPrimaryButton(
                text = confirmLabel,
                onClick = onConfirmSaveClick,
                enabled = !isSaving,
                minHeight = GlassDimensions.PreferredButtonHeight,
                modifier = Modifier.weight(1f),
                textFontSize = 14.sp,
            )
        }
    }
}

/**
 * Compacte beheer-pill wanneer de gebruiker een bestaand cyaan afspeelpunt op de kaart aantikt.
 */
@Composable
private fun ScoutSelectedStationPill(
    station: PlannedStationEntity,
    isOutsideAssigned: Boolean,
    onMoveClick: () -> Unit,
    onDeleteClick: () -> Unit,
    onCloseClick: () -> Unit,
) {
    val colors = AthenaGlassTheme.colors
    GlassCard(
        modifier = Modifier.fillMaxWidth(),
        cornerRadius = GlassRadii.Dialog,
        borderWidth = GlassBorders.Dialog,
        borderColor = if (isOutsideAssigned) colors.orange else colors.cyanBright,
        showTopHighlight = true,
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = ScoutStationsStrings.selectedStationTitle(station.utmCode, station.quadrant),
                    color = colors.titleText,
                    style = MaterialTheme.typography.titleSmall.copy(
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                    ),
                )
                Spacer(modifier = Modifier.height(2.dp))
                val origin = if (station.isFieldVerified) {
                    ScoutStationsStrings.SOURCE_FIELD_VERIFIED
                } else {
                    ScoutStationsStrings.SOURCE_MAP_PLANNED
                }
                val suffix = if (isOutsideAssigned) " · Buiten toegewezen hokken" else ""
                Text(
                    text = "$origin$suffix",
                    color = if (isOutsideAssigned) colors.orange else colors.subtitleText,
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.5.sp),
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            GlassOutlinedButton(
                text = ScoutStationsStrings.ACTION_CLOSE,
                onClick = onCloseClick,
                minHeight = GlassDimensions.MinTouchTarget,
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                textFontSize = 12.sp,
            )
        }

        Spacer(modifier = Modifier.height(10.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            GlassDestructiveButton(
                text = ScoutStationsStrings.ACTION_DELETE,
                onClick = onDeleteClick,
                minHeight = GlassDimensions.PreferredButtonHeight,
                modifier = Modifier.weight(1f),
            )
            GlassPrimaryButton(
                text = ScoutStationsStrings.ACTION_MOVE,
                onClick = onMoveClick,
                minHeight = GlassDimensions.PreferredButtonHeight,
                modifier = Modifier.weight(1.2f),
            )
        }
    }
}

/**
 * Lichtgewicht Glassmorph overzichtsdialoog met verkenningsdekking per toegewezen UTM-hok
 * en eventuele extra punten buiten toegewezen hokken (bv. waterpartij-rand).
 */
@Composable
private fun ScoutCoverageDialog(
    uiState: ScoutStationsUiState,
    onJumpToQuadrant: (GeoCoordinate) -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = AthenaGlassTheme.colors
    val coverages = uiState.blockCoverages
    val outsideStations = uiState.outsideAssignedPlannedStations

    GlassFloatingDialog(
        onDismissRequest = onDismiss,
        contentPadding = PaddingValues(18.dp),
    ) {
        Text(
            text = ScoutStationsStrings.COVERAGE_DIALOG_TITLE,
            color = colors.titleText,
            style = MaterialTheme.typography.titleMedium.copy(
                fontSize = 17.sp,
                fontWeight = FontWeight.Bold,
            ),
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = ScoutStationsStrings.COVERAGE_DIALOG_SUBTITLE,
            color = colors.subtitleText,
            style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp),
        )

        Spacer(modifier = Modifier.height(10.dp))
        GlassDivider()
        Spacer(modifier = Modifier.height(10.dp))

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 360.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (coverages.isEmpty()) {
                Text(
                    text = ScoutStationsStrings.COVERAGE_EMPTY_BLOCKS,
                    color = colors.subtitleText,
                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.5.sp),
                )
            } else {
                coverages.forEach { block ->
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "UTM ${block.blockDisplayCode}",
                                color = colors.titleText,
                                style = MaterialTheme.typography.titleSmall.copy(
                                    fontSize = 13.5.sp,
                                    fontWeight = FontWeight.Bold,
                                ),
                            )
                            Text(
                                text = "${block.plannedCount}/4 verkend",
                                color = if (block.plannedCount == 4) colors.green else colors.cyanBright,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.Bold,
                                ),
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            block.quadrants.forEach { item ->
                                val planned = item.plannedStation
                                val target = if (planned != null) {
                                    GeoCoordinate(planned.latitude, planned.longitude)
                                } else {
                                    item.center
                                }
                                GlassTile(
                                    modifier = Modifier.weight(1f),
                                    state = if (planned != null) GlassTileState.SELECTED else GlassTileState.DEFAULT,
                                    contentPadding = PaddingValues(vertical = 10.dp, horizontal = 6.dp),
                                    onClick = { onJumpToQuadrant(target) },
                                ) {
                                    Column(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                    ) {
                                        Text(
                                            text = "Q${item.quadrant}",
                                            color = colors.titleText,
                                            style = MaterialTheme.typography.labelMedium.copy(
                                                fontSize = 12.5.sp,
                                                fontWeight = FontWeight.Bold,
                                            ),
                                        )
                                        Text(
                                            text = if (planned != null) "✓" else "Open",
                                            color = if (planned != null) colors.green else colors.subtitleText,
                                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            if (outsideStations.isNotEmpty()) {
                GlassSectionHeader(
                    text = ScoutStationsStrings.COVERAGE_OUTSIDE_HEADER,
                    color = colors.orange,
                )
                outsideStations.forEach { station ->
                    GlassTile(
                        state = GlassTileState.PENDING,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                        onClick = {
                            onJumpToQuadrant(GeoCoordinate(station.latitude, station.longitude))
                        },
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "UTM ${station.utmCode} · Kwadrant ${station.quadrant}",
                                color = colors.titleText,
                                style = MaterialTheme.typography.bodySmall.copy(
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold,
                                ),
                            )
                            Text(
                                text = "Toon →",
                                color = colors.orange,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.Bold,
                                ),
                            )
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(14.dp))
        GlassOutlinedButton(
            text = ScoutStationsStrings.ACTION_CLOSE,
            onClick = onDismiss,
            minHeight = GlassDimensions.PreferredButtonHeight,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

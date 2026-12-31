package be.npmiddenkust.athena.feature.fieldmap

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import be.npmiddenkust.athena.GeoCoordinate
import be.npmiddenkust.athena.data.ObservationEntity
import be.npmiddenkust.athena.designsystem.AthenaGlassTheme
import be.npmiddenkust.athena.designsystem.GlassBorders
import be.npmiddenkust.athena.designsystem.GlassChip
import be.npmiddenkust.athena.designsystem.GlassDimensions
import be.npmiddenkust.athena.designsystem.GlassDivider
import be.npmiddenkust.athena.designsystem.GlassIconButton
import be.npmiddenkust.athena.designsystem.GlassIcons
import be.npmiddenkust.athena.designsystem.GlassOutlinedButton
import be.npmiddenkust.athena.designsystem.GlassPrimaryButton
import be.npmiddenkust.athena.designsystem.GlassProgressDialog
import be.npmiddenkust.athena.designsystem.GlassRadii
import be.npmiddenkust.athena.designsystem.GlassSecondaryButton
import be.npmiddenkust.athena.designsystem.NightVisionMode
import be.npmiddenkust.athena.designsystem.NightVisionRedScrim
import be.npmiddenkust.athena.feature.observations.editor.ManualObservationEditorScreen
import be.npmiddenkust.athena.map.AthenaMapSurface
import be.npmiddenkust.athena.map.BoundingBoxData
import be.npmiddenkust.athena.map.MapMarkerModel
import org.jetbrains.compose.resources.painterResource

/**
 * Volledige Compose Multiplatform Veldkaart & Overzichtskaart (`FieldMapScreen`), gebouwd op
 * [AthenaMapSurface] met Glassmorph top-chips, protocol-overlay, GPS-/prik-/simultaan-banners,
 * spraakinvoer-icoonknop, handmatige waarnemingsknop en alle veldkaart-dialogen.
 */
@Composable
fun FieldMapScreen(
    uiState: FieldMapUiState,
    onMapViewportChanged: (GeoCoordinate, Double, BoundingBoxData) -> Unit,
    onMapTap: (GeoCoordinate, BoundingBoxData?, Float, Float) -> Unit,
    onMarkerClick: (MapMarkerModel) -> Unit,
    onSelectOverviewMode: (Boolean) -> Unit,
    onToggleSubGrid500m: (Boolean) -> Unit,
    onSelectDayMode: (Boolean) -> Unit,
    onToggleRedLightMode: (Boolean) -> Unit,
    onToggleSatelliteMode: (Boolean) -> Unit,
    onVoiceInputClick: () -> Unit,
    onVoiceHelpClick: () -> Unit,
    onCompassHelpClick: () -> Unit,
    onStartProtocolClick: () -> Unit,
    onManualObservationClick: () -> Unit,
    onCenterMapClick: () -> Unit,
    onToggleMapRotationFreeze: () -> Unit,
    onCancelGpsWaitClick: () -> Unit,
    onUndoSimultaneousClick: () -> Unit,
    onCancelPickOrSimultaneousClick: () -> Unit,
    onToggleProtocolOverlayCollapsed: () -> Unit,
    onQuickPickLittleOwl: () -> Unit,
    onPlayOrResumeProtocol: () -> Unit,
    onPauseProtocol: () -> Unit,
    onStopProtocolToPostListen: () -> Unit,
    onCancelReadyProtocol: () -> Unit,
    onAddPostListenObservation: () -> Unit,
    onFinishStationEarly: () -> Unit,
    onAbortTawnyOwl: () -> Unit,
    onSaveNullVisit: () -> Unit,
    onRegisterTawnyOwl: () -> Unit,
    onRequestCloseProtocol: () -> Unit,
    onDismissDialog: () -> Unit,
    onOpenObservationManager: (String) -> Unit,
    onEditObservation: (ObservationEntity) -> Unit,
    onRequestDeleteObservation: (ObservationEntity) -> Unit,
    onConfirmDeleteObservation: () -> Unit,
    onSaveObservationFromEditor: (ObservationEntity, List<String>, (Result<Unit>) -> Unit) -> Unit,
    onCloseObservationEditor: () -> Unit,
    onPickLocationForDraft: (ObservationEntity) -> Unit,
    onStartMultiSimultaneousPlacement: (ObservationEntity, Int, Boolean) -> Unit,
    onConfirmSimultaneousPoint: (String, String) -> Unit,
    onRepickSimultaneousPoint: () -> Unit,
    onConfirmNewStationStart: () -> Unit,
    onSelectRound: (Int) -> Unit,
    onConfirmDiscardProtocol: () -> Unit,
    onOpenObservationsTab: () -> Unit,
    onOpenStartTab: () -> Unit,
    onOpenAdministration: () -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = AthenaGlassTheme.colors
    val isTablet = AthenaGlassTheme.isTabletLayout
    val scene = remember(
        uiState.effectiveMapLayer,
        uiState.utmGrid,
        uiState.showSubGrid500m,
        uiState.subGridLineStyle,
        uiState.observations,
        uiState.simultaneousLinks,
        uiState.stationVisits,
        uiState.plannedStations,
        uiState.assignedBlocks,
        uiState.assignedQuadrantCenters,
        uiState.homeLocation,
        uiState.completedQuadrants,
        uiState.currentLocation,
        uiState.currentHeadingDegrees,
        uiState.protocol,
        uiState.simultaneousSession,
        uiState.isOverviewMode,
    ) {
        FieldMapSceneBuilder.buildScene(uiState)
    }

    var latestVisibleBounds by remember { mutableStateOf<BoundingBoxData?>(null) }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(colors.backdropBottom),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .systemBarsPadding(),
        ) {
            FieldMapTopAppBar(
                isOverviewMode = uiState.isOverviewMode,
                onOpenAdministration = onOpenAdministration,
                onOpenSettings = onOpenSettings,
                onOpenStart = onOpenStartTab,
            )

            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
            ) {
                val viewportWidthDp = maxWidth.value
                val viewportHeightDp = maxHeight.value

                AthenaMapSurface(
                    scene = scene,
                    camera = uiState.camera,
                    onTap = { coord: GeoCoordinate ->
                        onMapTap(coord, latestVisibleBounds, viewportWidthDp, viewportHeightDp)
                    },
                    onMarkerClick = { marker: MapMarkerModel ->
                        onMarkerClick(marker)
                    },
                    onCameraChanged = { center: GeoCoordinate, zoom: Double, box: BoundingBoxData ->
                        latestVisibleBounds = box
                        onMapViewportChanged(center, zoom, box)
                    },
                    modifier = Modifier.fillMaxSize(),
                )

                // Bovenste overlays (ofwel UTM + chips + spraak, ofwel protocol-overlay / prik-banner)
                Column(
                    modifier = Modifier
                        .align(if (isTablet) Alignment.TopStart else Alignment.TopCenter)
                        .fillMaxWidth()
                        .padding(horizontal = if (isTablet) 16.dp else 12.dp, vertical = 10.dp),
                    horizontalAlignment = Alignment.Start,
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (uiState.showTopUtmAndChips) {
                        FieldMapUtmInfoCard(
                            uiState = uiState,
                            onCompassHelpClick = onCompassHelpClick,
                        )
                        FieldMapModeChipsRow(
                            uiState = uiState,
                            onSelectOverviewMode = onSelectOverviewMode,
                            onToggleSubGrid500m = onToggleSubGrid500m,
                            onSelectDayMode = onSelectDayMode,
                            onToggleRedLightMode = onToggleRedLightMode,
                            onToggleSatelliteMode = onToggleSatelliteMode,
                        )
                        if (uiState.showVoiceButton) {
                            VoiceInputIconControls(
                                voiceState = uiState.voiceCaptureState,
                                isRedLightMode = uiState.isRedLightMode,
                                onVoiceClick = onVoiceInputClick,
                                onVoiceHelpClick = onVoiceHelpClick,
                            )
                        }
                    }

                    if (uiState.showProtocolCard) {
                        ProtocolOverlayBar(
                            uiState = uiState,
                            onToggleCollapse = onToggleProtocolOverlayCollapsed,
                            onQuickPickLittleOwl = onQuickPickLittleOwl,
                            onSelectDayMode = { onSelectDayMode(true) },
                            onSelectDarkMode = { onSelectDayMode(false) },
                            onVoiceClick = onVoiceInputClick,
                            onVoiceHelpClick = onVoiceHelpClick,
                            onPlayOrResume = onPlayOrResumeProtocol,
                            onPause = onPauseProtocol,
                            onStopToPostListen = onStopProtocolToPostListen,
                            onCancelReady = onCancelReadyProtocol,
                            onAddPostListenObservation = onAddPostListenObservation,
                            onFinishStationEarly = onFinishStationEarly,
                            onAbortTawnyOwl = onAbortTawnyOwl,
                            onSaveNullVisit = onSaveNullVisit,
                            onRegisterTawnyOwl = onRegisterTawnyOwl,
                            onCloseProtocol = onRequestCloseProtocol,
                        )
                    }

                    if (uiState.showPickBanner) {
                        uiState.pickBannerText?.let { bannerText ->
                            FieldMapPickBanner(
                                promptText = bannerText,
                                progressText = uiState.pickBannerProgressText,
                                canUndoLast = uiState.canUndoSimultaneousPoint,
                                onUndoClick = onUndoSimultaneousClick,
                                onCancelClick = onCancelPickOrSimultaneousClick,
                            )
                        }
                    }
                }

                // Onderste acties (GPS-lock banner, Start protocol, Handmatige waarneming, Centreren)
                Column(
                    modifier = Modifier
                        .align(if (isTablet) Alignment.BottomStart else Alignment.BottomCenter)
                        .fillMaxWidth()
                        .padding(horizontal = if (isTablet) 16.dp else 12.dp, vertical = 12.dp),
                    horizontalAlignment = Alignment.Start,
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (uiState.showGpsWaitBanner) {
                        GpsWaitProtocolBanner(onCancelClick = onCancelGpsWaitClick)
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        if (isTablet) {
                            if (uiState.showStartProtocolButton) {
                                GlassPrimaryButton(
                                    text = "Start protocol",
                                    onClick = onStartProtocolClick,
                                    enabled = !uiState.isStartingProtocol,
                                    minHeight = 52.dp,
                                    modifier = Modifier.widthIn(min = 180.dp, max = 260.dp),
                                )
                            }
                            if (!uiState.isOverviewMode && !uiState.showPickBanner && !uiState.showGpsWaitBanner) {
                                GlassSecondaryButton(
                                    text = "+ Waarneming",
                                    onClick = onManualObservationClick,
                                    minHeight = 52.dp,
                                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                                )
                            }
                            Spacer(modifier = Modifier.weight(1f))
                        } else {
                            if (uiState.showStartProtocolButton) {
                                GlassPrimaryButton(
                                    text = "Start protocol",
                                    onClick = onStartProtocolClick,
                                    enabled = !uiState.isStartingProtocol,
                                    minHeight = 52.dp,
                                    modifier = Modifier.weight(1f),
                                )
                            } else {
                                Spacer(modifier = Modifier.weight(1f))
                            }

                            if (!uiState.isOverviewMode && !uiState.showPickBanner && !uiState.showGpsWaitBanner) {
                                GlassSecondaryButton(
                                    text = "+ Waarneming",
                                    onClick = onManualObservationClick,
                                    minHeight = 52.dp,
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                                )
                            }
                        }

                        if (uiState.isOverviewMode) {
                            GlassIconButton(
                                onClick = onCenterMapClick,
                                size = 52.dp,
                                cornerRadius = GlassRadii.Button,
                            ) {
                                Text(
                                    text = "⤢",
                                    color = if (uiState.isRedLightMode) colors.nightVisionRedAccent else colors.cyanBright,
                                    style = MaterialTheme.typography.titleLarge.copy(
                                        fontSize = 22.sp,
                                        fontWeight = FontWeight.Bold,
                                    ),
                                )
                            }
                        } else {
                            GlassIconButton(
                                onClick = onToggleMapRotationFreeze,
                                selected = uiState.isMapRotationFrozen,
                                size = 52.dp,
                                cornerRadius = GlassRadii.Button,
                                modifier = Modifier.semantics {
                                    contentDescription = if (uiState.isMapRotationFrozen) {
                                        "Kaartrotatie bevroren — tik om weer mee te draaien met het kompas"
                                    } else {
                                        "Kaart draait mee met kompas — tik om kaartrotatie te bevriezen"
                                    }
                                },
                            ) {
                                CompassRotationFreezeIcon(
                                    isFrozen = uiState.isMapRotationFrozen,
                                    isRedLightMode = uiState.isRedLightMode,
                                )
                            }
                        }
                    }
                }
            }

            FieldMapBottomNavBar(
                onOpenObservations = onOpenObservationsTab,
                onOpenStart = onOpenStartTab,
            )
        }

        if (uiState.activeObservationEditor == null) {
            FieldMapDialogHost(
                dialogState = uiState.dialogState,
                isProtocolActive = uiState.showProtocolCard,
                onDismiss = onDismissDialog,
                onOpenObservationManager = onOpenObservationManager,
                onEditObservation = onEditObservation,
                onRequestDeleteObservation = onRequestDeleteObservation,
                onConfirmDeleteObservation = onConfirmDeleteObservation,
                onConfirmSimultaneousPoint = onConfirmSimultaneousPoint,
                onRepickSimultaneousPoint = onRepickSimultaneousPoint,
                onConfirmNewStationStart = onConfirmNewStationStart,
                onSelectRound = onSelectRound,
                onConfirmDiscardProtocol = onConfirmDiscardProtocol,
            )
        }

        uiState.activeObservationEditor?.let { draft ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {},
                    ),
            ) {
                ManualObservationEditorScreen(
                    observation = draft.observation,
                    title = if (draft.isEditExisting) "Waarneming bewerken" else "Waarneming registreren",
                    headerSubtitle = uiState.activeEditorProtocolSubtitle,
                    isProtocolObservation = draft.isProtocolObservation || uiState.showProtocolCard,
                    hasExplicitTargetPin = draft.hasExplicitTargetPin,
                    fetchWeatherAutomatically = !draft.isEditExisting,
                    recentVisitObservations = draft.recentNightObservations,
                    stationUtmCode = draft.stationUtmCode,
                    currentSurveyDate = draft.surveyDate,
                    existingRoundDatesByRound = draft.existingRoundDatesByRound,
                    includeNightVisionScrim = false,
                    onPickLocation = onPickLocationForDraft,
                    onStartMultiSimultaneousPlacement = if (!draft.isEditExisting) {
                        onStartMultiSimultaneousPlacement
                    } else {
                        null
                    },
                    onSave = onSaveObservationFromEditor,
                    onCancel = onCloseObservationEditor,
                )
            }
        }

        if (uiState.isBusy) {
            GlassProgressDialog(message = uiState.busyMessage ?: "Bezig…")
        }

        NightVisionRedScrim(visible = uiState.isRedLightMode)
    }
}

@Composable
private fun FieldMapTopAppBar(
    isOverviewMode: Boolean,
    onOpenAdministration: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenStart: () -> Unit,
) {
    val colors = AthenaGlassTheme.colors
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(colors.subcardBg)
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Athena",
                    color = colors.titleText,
                    style = MaterialTheme.typography.titleLarge.copy(fontSize = 18.sp, fontWeight = FontWeight.Bold),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = if (isOverviewMode) "Overzichtskaart" else "Veldkaart",
                    color = colors.subtitleText,
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                )
            }
            GlassOutlinedButton(
                text = "Administratie",
                onClick = onOpenAdministration,
                minHeight = GlassDimensions.MinTouchTarget,
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
            )
            Spacer(modifier = Modifier.width(6.dp))
            GlassIconButton(
                onClick = onOpenSettings,
                size = GlassDimensions.MinTouchTarget,
            ) {
                Icon(
                    painter = painterResource(GlassIcons.Settings),
                    contentDescription = "Instellingen",
                    tint = colors.cyanBright,
                    modifier = Modifier.size(20.dp),
                )
            }
            Spacer(modifier = Modifier.width(6.dp))
            GlassIconButton(
                onClick = onOpenStart,
                size = GlassDimensions.MinTouchTarget,
            ) {
                Icon(
                    painter = painterResource(GlassIcons.Home),
                    contentDescription = "Startscherm",
                    tint = colors.cyanBright,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
        GlassDivider()
    }
}

@Composable
private fun FieldMapModeChipsRow(
    uiState: FieldMapUiState,
    onSelectOverviewMode: (Boolean) -> Unit,
    onToggleSubGrid500m: (Boolean) -> Unit,
    onSelectDayMode: (Boolean) -> Unit,
    onToggleRedLightMode: (Boolean) -> Unit,
    onToggleSatelliteMode: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        GlassChip(
            text = if (uiState.isOverviewMode) "Overzicht" else "Veldwerk",
            selected = uiState.isOverviewMode,
            onClick = { onSelectOverviewMode(!uiState.isOverviewMode) },
        )
        GlassChip(
            text = "500×500 m",
            selected = uiState.showSubGrid500m,
            onClick = { onToggleSubGrid500m(!uiState.showSubGrid500m) },
        )
        GlassChip(
            text = "Dagweergave",
            selected = uiState.themeMode == NightVisionMode.DAY && !uiState.isSatelliteMode,
            onClick = { onSelectDayMode(true) },
        )
        GlassChip(
            text = "Donker",
            selected = uiState.themeMode == NightVisionMode.DARK && !uiState.isSatelliteMode,
            onClick = { onSelectDayMode(false) },
        )
        GlassChip(
            text = "Roodlicht",
            selected = uiState.isRedLightMode,
            onClick = { onToggleRedLightMode(!uiState.isRedLightMode) },
            useRedLightStyle = true,
        )
        GlassChip(
            text = "Satelliet",
            selected = uiState.isSatelliteMode,
            onClick = { onToggleSatelliteMode(!uiState.isSatelliteMode) },
        )
    }
}

@Composable
private fun FieldMapBottomNavBar(
    onOpenObservations: () -> Unit,
    onOpenStart: () -> Unit,
) {
    val colors = AthenaGlassTheme.colors
    Column(modifier = Modifier.fillMaxWidth()) {
        GlassDivider()
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(colors.subcardBg)
                .padding(horizontal = 10.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            BottomNavPill(
                label = "Kaart",
                selected = true,
                onClick = {},
                modifier = Modifier.weight(1f),
            )
            BottomNavPill(
                label = "Waarnemingen",
                selected = false,
                onClick = onOpenObservations,
                modifier = Modifier.weight(1f),
            )
            BottomNavPill(
                label = "Start",
                selected = false,
                onClick = onOpenStart,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun BottomNavPill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = AthenaGlassTheme.colors
    Surface(
        onClick = onClick,
        modifier = modifier,
        shape = RoundedCornerShape(GlassRadii.SubCard),
        color = if (selected) colors.chipActiveBg else colors.subcardBg,
        border = BorderStroke(
            width = if (selected) GlassBorders.ChipActive else GlassBorders.ChipInactive,
            color = if (selected) colors.cyanBright else colors.divider,
        ),
        tonalElevation = 0.dp,
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 10.dp, horizontal = 8.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = label,
                color = if (selected) colors.white else colors.subtitleText,
                style = MaterialTheme.typography.labelMedium.copy(
                    fontSize = 13.sp,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/**
 * Verkeersbord-stijl kompasicoon (rode cirkel met witte achtergrond en kompasnaald binnenin).
 * Wanneer [isFrozen] actief is, loopt er een schuine rode verbodsstreep diagonaal door het bord.
 */
@Composable
private fun CompassRotationFreezeIcon(
    isFrozen: Boolean,
    isRedLightMode: Boolean,
    modifier: Modifier = Modifier,
) {
    val colors = AthenaGlassTheme.colors
    val signRed = if (isRedLightMode) colors.nightVisionRedAccent else colors.red
    val signWhite = if (isRedLightMode) colors.nightVisionRedChipText else colors.white
    val needleDark = colors.onPrimary

    Canvas(modifier = modifier.size(34.dp)) {
        val d = size.minDimension
        val cx = size.width / 2f
        val cy = size.height / 2f
        val ringStroke = d * 0.13f
        val outerRadius = d / 2f - ringStroke / 2f
        val innerRadius = outerRadius - ringStroke / 2f

        // Witte verkeersbord-achtergrond
        drawCircle(
            color = signWhite,
            radius = outerRadius,
            center = Offset(cx, cy),
        )

        // Subtiele kompasstreepjes op N / O / Z / W
        val tickColor = needleDark.copy(alpha = 0.45f)
        val tickStroke = d * 0.045f
        val tickInner = innerRadius * 0.76f
        val tickOuter = innerRadius * 0.94f
        drawLine(tickColor, Offset(cx, cy - tickOuter), Offset(cx, cy - tickInner), strokeWidth = tickStroke, cap = StrokeCap.Round)
        drawLine(tickColor, Offset(cx, cy + tickInner), Offset(cx, cy + tickOuter), strokeWidth = tickStroke, cap = StrokeCap.Round)
        drawLine(tickColor, Offset(cx - tickOuter, cy), Offset(cx - tickInner, cy), strokeWidth = tickStroke, cap = StrokeCap.Round)
        drawLine(tickColor, Offset(cx + tickInner, cy), Offset(cx + tickOuter, cy), strokeWidth = tickStroke, cap = StrokeCap.Round)

        // Kompasnaald (licht gekanteld zodat hij duidelijk contrasteert met de diagonale streep)
        rotate(degrees = 32f, pivot = Offset(cx, cy)) {
            val needleHalfLen = innerRadius * 0.78f
            val needleHalfWidth = innerRadius * 0.25f

            val northPath = Path().apply {
                moveTo(cx, cy - needleHalfLen)
                lineTo(cx + needleHalfWidth, cy)
                lineTo(cx - needleHalfWidth, cy)
                close()
            }
            drawPath(path = northPath, color = signRed)

            val southPath = Path().apply {
                moveTo(cx, cy + needleHalfLen)
                lineTo(cx + needleHalfWidth, cy)
                lineTo(cx - needleHalfWidth, cy)
                close()
            }
            drawPath(path = southPath, color = needleDark)

            drawCircle(
                color = signWhite,
                radius = d * 0.055f,
                center = Offset(cx, cy),
            )
            drawCircle(
                color = needleDark,
                radius = d * 0.055f,
                center = Offset(cx, cy),
                style = Stroke(width = d * 0.025f),
            )
        }

        // Diagonale rode streep wanneer de kaartrotatie bevroren is
        if (isFrozen) {
            val diag = innerRadius * 0.76f
            val start = Offset(cx - diag, cy - diag)
            val end = Offset(cx + diag, cy + diag)
            drawLine(
                color = signWhite,
                start = start,
                end = end,
                strokeWidth = d * 0.17f,
                cap = StrokeCap.Butt,
            )
            drawLine(
                color = signRed,
                start = start,
                end = end,
                strokeWidth = d * 0.12f,
                cap = StrokeCap.Butt,
            )
        }

        // Rode buitenring van het verkeersbord
        drawCircle(
            color = signRed,
            radius = outerRadius,
            center = Offset(cx, cy),
            style = Stroke(width = ringStroke),
        )
    }
}

package be.npmiddenkust.athena.feature.fieldmap

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import be.npmiddenkust.athena.ProtocolPhase
import be.npmiddenkust.athena.designsystem.AthenaGlassTheme
import be.npmiddenkust.athena.designsystem.GlassBackdrops
import be.npmiddenkust.athena.designsystem.GlassBorders
import be.npmiddenkust.athena.designsystem.GlassCard
import be.npmiddenkust.athena.designsystem.GlassChip
import be.npmiddenkust.athena.designsystem.GlassDimensions
import be.npmiddenkust.athena.designsystem.GlassDivider
import be.npmiddenkust.athena.designsystem.GlassEmergencyButton
import be.npmiddenkust.athena.designsystem.GlassIconButton
import be.npmiddenkust.athena.designsystem.GlassIcons
import be.npmiddenkust.athena.designsystem.GlassOutlinedButton
import be.npmiddenkust.athena.designsystem.GlassPauseButton
import be.npmiddenkust.athena.designsystem.GlassPrimaryButton
import be.npmiddenkust.athena.designsystem.GlassRadii
import be.npmiddenkust.athena.designsystem.GlassSecondaryButton
import be.npmiddenkust.athena.designsystem.GlassTypography
import be.npmiddenkust.athena.platform.VoiceCaptureState
import org.jetbrains.compose.resources.painterResource

/**
 * Compacte uitklapbare/inklapbare Glassmorph protocol-overlay bovenaan de Veldkaart:
 * - Header: standplaatslabel + fase/titel links; spraakuitleg (`!`), microfoon, Steenuil `+` en
 *   in-/uitklapknop (`▲`/`▼`) rechts (ingeklapt: enkel header + compacte timer + Steenuil `+` + `▼`).
 * - Rij 1 (4 × 1/4 breedte): chronometer · ▶ Start/Hervat · ⏸ Pauze · ■ Stop.
 * - Rij 2 (2 × 1/2 breedte): Stop Protocol · Bosuil gehoord.
 * - Rij 3 (2 × 1/2 breedte): Dagweergave · Nachtweergave.
 */
@Composable
fun ProtocolOverlayBar(
    uiState: FieldMapUiState,
    onToggleCollapse: () -> Unit,
    onQuickPickLittleOwl: () -> Unit,
    onSelectDayMode: () -> Unit,
    onSelectDarkMode: () -> Unit,
    onVoiceClick: () -> Unit,
    onVoiceHelpClick: () -> Unit,
    onPlayOrResume: () -> Unit,
    onPause: () -> Unit,
    onStopToPostListen: () -> Unit,
    onCancelReady: () -> Unit,
    onAddPostListenObservation: () -> Unit,
    onFinishStationEarly: () -> Unit,
    onAbortTawnyOwl: () -> Unit,
    onSaveNullVisit: () -> Unit,
    onRegisterTawnyOwl: () -> Unit,
    onCloseProtocol: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = AthenaGlassTheme.colors
    val isTablet = AthenaGlassTheme.isTabletLayout
    val accentColor = if (uiState.isRedLightMode) colors.nightVisionRedAccent else colors.cyanBright
    val collapsed = uiState.isProtocolOverlayCollapsed

    GlassCard(
        modifier = modifier
            .then(
                if (isTablet) Modifier.widthIn(max = GlassDimensions.TabletFieldPanelMaxWidth) else Modifier,
            )
            .fillMaxWidth(),
        cornerRadius = GlassRadii.Dialog,
        borderWidth = GlassBorders.Dialog,
        borderColor = if (uiState.isRedLightMode) colors.nightVisionRedAccent else colors.cyanStroke,
        showTopHighlight = true,
        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
    ) {
        // Altijd zichtbare compacte header-rij (ook ingeklapt)
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = uiState.protocolStationLabel.uppercase(),
                    color = accentColor,
                    style = GlassTypography.SectionHeader.copy(
                        fontSize = 11.sp,
                        lineHeight = 14.sp,
                        letterSpacing = 0.6.sp,
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (uiState.protocolPhaseTitle.isNotBlank()) {
                    Spacer(modifier = Modifier.height(1.dp))
                    Text(
                        text = uiState.protocolPhaseTitle,
                        color = colors.titleText,
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontSize = 14.sp,
                            lineHeight = 18.sp,
                            fontWeight = FontWeight.Bold,
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            Spacer(modifier = Modifier.width(6.dp))

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                if (collapsed) {
                    if (uiState.protocol.phase.isActive) {
                        Text(
                            text = uiState.protocolCompactTimerText,
                            color = accentColor,
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontFamily = FontFamily.Monospace,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold,
                            ),
                            maxLines = 1,
                        )
                    }
                } else if (uiState.protocol.phase.isActive) {
                    GlassCircleGlyphButton(
                        glyph = "!",
                        contentDescription = "Uitleg over spraakinvoer",
                        accentColor = accentColor,
                        onClick = onVoiceHelpClick,
                    )
                    ProtocolVoiceMicButton(
                        voiceState = uiState.voiceCaptureState,
                        accentColor = accentColor,
                        onClick = onVoiceClick,
                    )
                }

                if (uiState.showQuickPickLittleOwlButton) {
                    ProtocolQuickOwlButton(
                        accentColor = accentColor,
                        onClick = onQuickPickLittleOwl,
                    )
                }

                GlassCircleGlyphButton(
                    glyph = if (collapsed) "▼" else "▲",
                    contentDescription = if (collapsed) "Protocolpaneel uitklappen" else "Protocolpaneel inklappen",
                    accentColor = accentColor,
                    onClick = onToggleCollapse,
                )
            }
        }

        // Volumewaarschuwing (altijd zichtbaar indien actief)
        if (uiState.showVolumeZeroWarning) {
            Spacer(modifier = Modifier.height(6.dp))
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(GlassRadii.Input),
                color = colors.tilePendingBg,
                border = BorderStroke(GlassBorders.TileAccent, colors.orange),
            ) {
                Text(
                    text = "Let op: mediavolume staat op 0% — controleer je Bluetooth-speaker of toestelvolume.",
                    color = colors.orange,
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                    ),
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                )
            }
        }

        // Compact uitklapbaar inhoudsgedeelte
        if (!collapsed) {
            Spacer(modifier = Modifier.height(6.dp))
            GlassDivider()
            Spacer(modifier = Modifier.height(8.dp))

            if (uiState.showPlaybackControls) {
                ProtocolPlaybackControlsRow(
                    timerText = uiState.protocolFormattedTimer,
                    accentColor = accentColor,
                    isRedLightMode = uiState.isRedLightMode,
                    isPaused = uiState.protocol.phase == ProtocolPhase.PAUSED,
                    canPlayOrResume = uiState.canPlayOrResumeProtocol,
                    canPause = uiState.canPauseProtocol,
                    canStop = uiState.canStopProtocolToPostListen,
                    onPlayOrResume = onPlayOrResume,
                    onPause = onPause,
                    onStopToPostListen = onStopToPostListen,
                )
            } else if (uiState.showPostListenActions) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    ProtocolCompactTimerPill(
                        timerText = uiState.protocolFormattedTimer,
                        accentColor = accentColor,
                        isRedLightMode = uiState.isRedLightMode,
                        modifier = Modifier.weight(1f),
                    )
                    GlassPrimaryButton(
                        text = "+1 Extra",
                        onClick = onAddPostListenObservation,
                        minHeight = GlassDimensions.MinTouchTarget,
                        cornerRadius = GlassRadii.Pill,
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                        textFontSize = 12.sp,
                        modifier = Modifier.weight(1f),
                    )
                    GlassOutlinedButton(
                        text = "Afronden",
                        onClick = onFinishStationEarly,
                        minHeight = GlassDimensions.MinTouchTarget,
                        cornerRadius = GlassRadii.Pill,
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                        textFontSize = 12.sp,
                        modifier = Modifier.weight(1.2f),
                    )
                }
            }

            if (uiState.protocol.phase.isActive) {
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    GlassSecondaryButton(
                        text = "Stop Protocol",
                        onClick = onCancelReady,
                        minHeight = GlassDimensions.MinTouchTarget,
                        cornerRadius = GlassRadii.Pill,
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                        textFontSize = 13.sp,
                        modifier = Modifier.weight(1f),
                    )
                    GlassTawnyOwlButton(
                        text = "Bosuil gehoord",
                        onClick = onAbortTawnyOwl,
                        modifier = Modifier.weight(1f),
                    )
                }

                Spacer(modifier = Modifier.height(6.dp))
                val daySelected = uiState.isDayMode && !uiState.isSatelliteMode
                val nightSelected = !uiState.isDayMode && !uiState.isSatelliteMode
                val checkColor = if (uiState.isRedLightMode) colors.nightVisionRedChipText else colors.cyanBright
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    GlassChip(
                        text = "Dagweergave",
                        selected = daySelected,
                        onClick = onSelectDayMode,
                        leadingIcon = if (daySelected) {
                            {
                                Text(
                                    text = "✓",
                                    color = checkColor,
                                    style = MaterialTheme.typography.labelMedium.copy(
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Bold,
                                    ),
                                )
                            }
                        } else {
                            null
                        },
                        modifier = Modifier.weight(1f),
                    )
                    GlassChip(
                        text = "Nachtweergave",
                        selected = nightSelected,
                        onClick = onSelectDarkMode,
                        leadingIcon = if (nightSelected) {
                            {
                                Text(
                                    text = "✓",
                                    color = checkColor,
                                    style = MaterialTheme.typography.labelMedium.copy(
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Bold,
                                    ),
                                )
                            }
                        } else {
                            null
                        },
                        modifier = Modifier.weight(1f),
                    )
                }
            }

            if (uiState.showTerminalActions) {
                if (uiState.protocolPhaseDetail.isNotBlank()) {
                    Text(
                        text = uiState.protocolPhaseDetail,
                        color = colors.subtitleText,
                        style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp, lineHeight = 16.sp),
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                }
                if (uiState.showSaveNullButton) {
                    GlassPrimaryButton(
                        text = "Nulwaarneming opslaan",
                        onClick = onSaveNullVisit,
                        minHeight = GlassDimensions.MinTouchTarget,
                        cornerRadius = GlassRadii.Pill,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                }
                if (uiState.showRegisterTawnyOwlButton) {
                    GlassTawnyOwlButton(
                        text = "Bosuil registreren op kaart",
                        onClick = onRegisterTawnyOwl,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                }
                GlassSecondaryButton(
                    text = "Sluiten",
                    onClick = onCloseProtocol,
                    minHeight = GlassDimensions.MinTouchTarget,
                    cornerRadius = GlassRadii.Pill,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

@Composable
private fun ProtocolVoiceMicButton(
    voiceState: VoiceCaptureState,
    accentColor: Color,
    onClick: () -> Unit,
) {
    val colors = AthenaGlassTheme.colors
    val iconTint: Color = when (voiceState) {
        VoiceCaptureState.LISTENING -> colors.green
        VoiceCaptureState.PARSING -> colors.orange
        VoiceCaptureState.ERROR, VoiceCaptureState.UNAVAILABLE -> colors.red
        VoiceCaptureState.IDLE -> accentColor
    }
    GlassIconButton(
        onClick = onClick,
        selected = voiceState == VoiceCaptureState.LISTENING || voiceState == VoiceCaptureState.PARSING,
        size = GlassDimensions.MinTouchTarget,
        cornerRadius = GlassRadii.Pill,
    ) {
        Icon(
            painter = painterResource(GlassIcons.MicVoice),
            contentDescription = "Spraakinvoer",
            tint = iconTint,
            modifier = Modifier.size(21.dp),
        )
    }
}

@Composable
private fun ProtocolQuickOwlButton(
    accentColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = AthenaGlassTheme.colors
    val shape = RoundedCornerShape(GlassRadii.Pill)
    val interactionSource = remember { MutableInteractionSource() }

    Surface(
        modifier = modifier
            .defaultMinSize(minHeight = GlassDimensions.MinTouchTarget)
            .clip(shape)
            .clickable(
                role = Role.Button,
                interactionSource = interactionSource,
                indication = ripple(color = accentColor.copy(alpha = 0.25f)),
                onClick = onClick,
            )
            .semantics { contentDescription = "Steenuil waarneming snel toevoegen" },
        shape = shape,
        color = colors.subcardBg,
        border = BorderStroke(GlassBorders.ButtonOutlined, accentColor),
        tonalElevation = 0.dp,
        shadowElevation = 0.dp,
    ) {
        Row(
            modifier = Modifier
                .defaultMinSize(minHeight = GlassDimensions.MinTouchTarget)
                .padding(start = 6.dp, end = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
        ) {
            Image(
                painter = painterResource(GlassBackdrops.Steenuil),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(28.dp)
                    .clip(CircleShape),
            )
            Spacer(modifier = Modifier.width(4.dp))
            Text(
                text = "+",
                color = accentColor,
                style = MaterialTheme.typography.titleMedium.copy(
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                ),
            )
        }
    }
}

@Composable
private fun ProtocolCompactTimerPill(
    timerText: String,
    accentColor: Color,
    isRedLightMode: Boolean,
    modifier: Modifier = Modifier,
) {
    val colors = AthenaGlassTheme.colors
    val borderColor = if (isRedLightMode) colors.nightVisionRedAccent else colors.cyanStroke
    Surface(
        modifier = modifier.defaultMinSize(minHeight = GlassDimensions.MinTouchTarget),
        shape = RoundedCornerShape(GlassRadii.Pill),
        color = colors.subcardBg,
        border = BorderStroke(GlassBorders.ButtonSecondary, borderColor),
        tonalElevation = 0.dp,
        shadowElevation = 0.dp,
    ) {
        Box(
            modifier = Modifier
                .defaultMinSize(minHeight = GlassDimensions.MinTouchTarget)
                .padding(horizontal = 4.dp, vertical = 8.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = timerText,
                color = accentColor,
                textAlign = TextAlign.Center,
                style = MaterialTheme.typography.titleMedium.copy(
                    fontFamily = FontFamily.Monospace,
                    fontSize = 16.sp,
                    lineHeight = 20.sp,
                    fontWeight = FontWeight.Bold,
                ),
                maxLines = 1,
                softWrap = false,
            )
        }
    }
}

@Composable
private fun ProtocolPlaybackControlsRow(
    timerText: String,
    accentColor: Color,
    isRedLightMode: Boolean,
    isPaused: Boolean,
    canPlayOrResume: Boolean,
    canPause: Boolean,
    canStop: Boolean,
    onPlayOrResume: () -> Unit,
    onPause: () -> Unit,
    onStopToPostListen: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ProtocolCompactTimerPill(
            timerText = timerText,
            accentColor = accentColor,
            isRedLightMode = isRedLightMode,
            modifier = Modifier.weight(1f),
        )
        GlassPrimaryButton(
            text = if (isPaused) "▶ Hervat" else "▶ Start",
            onClick = onPlayOrResume,
            enabled = canPlayOrResume,
            minHeight = GlassDimensions.MinTouchTarget,
            cornerRadius = GlassRadii.Pill,
            contentPadding = PaddingValues(horizontal = 4.dp, vertical = 8.dp),
            textFontSize = 12.sp,
            modifier = Modifier.weight(1f),
        )
        GlassPauseButton(
            text = "⏸ Pauze",
            onClick = onPause,
            enabled = canPause,
            minHeight = GlassDimensions.MinTouchTarget,
            cornerRadius = GlassRadii.Pill,
            contentPadding = PaddingValues(horizontal = 4.dp, vertical = 8.dp),
            textFontSize = 12.sp,
            modifier = Modifier.weight(1f),
        )
        GlassEmergencyButton(
            text = "■ Stop",
            onClick = onStopToPostListen,
            enabled = canStop,
            minHeight = GlassDimensions.MinTouchTarget,
            cornerRadius = GlassRadii.Pill,
            contentPadding = PaddingValues(horizontal = 4.dp, vertical = 8.dp),
            textFontSize = 12.sp,
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun GlassTawnyOwlButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = AthenaGlassTheme.colors
    val shape = RoundedCornerShape(GlassRadii.Pill)
    val interactionSource = remember { MutableInteractionSource() }
    Surface(
        modifier = modifier
            .defaultMinSize(minHeight = GlassDimensions.MinTouchTarget)
            .clip(shape)
            .clickable(
                role = Role.Button,
                interactionSource = interactionSource,
                indication = ripple(color = colors.pauseButtonRipple),
                onClick = onClick,
            ),
        shape = shape,
        color = colors.subcardBg,
        border = BorderStroke(GlassBorders.ButtonOutlined, colors.orange),
        tonalElevation = 0.dp,
        shadowElevation = 0.dp,
    ) {
        Box(
            modifier = Modifier
                .defaultMinSize(minHeight = GlassDimensions.MinTouchTarget)
                .padding(horizontal = 8.dp, vertical = 8.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = text,
                color = colors.orange,
                textAlign = TextAlign.Center,
                style = MaterialTheme.typography.labelLarge.copy(
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

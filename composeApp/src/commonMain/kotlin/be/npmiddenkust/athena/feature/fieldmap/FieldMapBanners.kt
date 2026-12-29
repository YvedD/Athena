package be.npmiddenkust.athena.feature.fieldmap

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import be.npmiddenkust.athena.designsystem.AthenaGlassTheme
import be.npmiddenkust.athena.designsystem.GlassBorders
import be.npmiddenkust.athena.designsystem.GlassCard
import be.npmiddenkust.athena.designsystem.GlassDimensions
import be.npmiddenkust.athena.designsystem.GlassIconButton
import be.npmiddenkust.athena.designsystem.GlassIcons
import be.npmiddenkust.athena.designsystem.GlassOutlinedButton
import be.npmiddenkust.athena.designsystem.GlassRadii
import be.npmiddenkust.athena.platform.VoiceCaptureState
import org.jetbrains.compose.resources.painterResource

/**
 * Bovenste Glassmorph UTM- & GPS-infokaart op de Veldkaart / Overzichtskaart.
 */
@Composable
fun FieldMapUtmInfoCard(
    uiState: FieldMapUiState,
    onCompassHelpClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = AthenaGlassTheme.colors
    val isTablet = AthenaGlassTheme.isTabletLayout
    val utmText = when {
        uiState.currentDisplayedUtmCode.isNotBlank() && uiState.currentDisplayedQuadrant.isNotBlank() ->
            "UTM: ${uiState.currentDisplayedUtmCode} · kwadrant ${uiState.currentDisplayedQuadrant}"
        uiState.currentDisplayedUtmCode.isNotBlank() ->
            "UTM: ${uiState.currentDisplayedUtmCode}"
        else -> "UTM: zoeken…"
    }
    val statusText = when {
        uiState.isOverviewMode -> uiState.overviewStatusText
        uiState.gpsStatusText.isNotBlank() -> uiState.gpsStatusText
        else -> "Wachten op GPS-signaal…"
    }
    val quadrantProgressText = if (!uiState.isOverviewMode) {
        uiState.currentUtmQuadrantProgress?.formatBannerText()
    } else {
        null
    }

    GlassCard(
        modifier = modifier
            .then(
                if (isTablet) Modifier.widthIn(max = GlassDimensions.TabletFieldPanelMaxWidth) else Modifier,
            )
            .fillMaxWidth(),
        cornerRadius = GlassRadii.Panel,
        borderWidth = GlassBorders.Card,
        showTopHighlight = true,
        contentPadding = PaddingValues(12.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = utmText,
                    color = if (uiState.isRedLightMode) colors.nightVisionRedAccent else colors.cyanBright,
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp,
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = statusText,
                    color = colors.subtitleText,
                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                if (!quadrantProgressText.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = quadrantProgressText,
                        color = if (uiState.currentUtmQuadrantProgress?.isComplete == true) {
                            colors.green
                        } else {
                            colors.subtitleText
                        },
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            Spacer(modifier = Modifier.width(8.dp))

            GlassCircleGlyphButton(
                glyph = "!",
                contentDescription = "Uitleg over het kompas",
                accentColor = if (uiState.isRedLightMode) colors.nightVisionRedAccent else colors.cyanBright,
                onClick = onCompassHelpClick,
            )
        }
    }
}

/**
 * Compacte spraakinvoer-icoonknop (`ic_mic_voice`) met live statustint
 * (`IDLE` = cyaan, `LISTENING` = groen, `PARSING` = oranje, fout = rood) + `?`-helpknop.
 */
@Composable
fun VoiceInputIconControls(
    voiceState: VoiceCaptureState,
    isRedLightMode: Boolean,
    onVoiceClick: () -> Unit,
    onVoiceHelpClick: () -> Unit,
    modifier: Modifier = Modifier,
    showStatusPill: Boolean = true,
) {
    val colors = AthenaGlassTheme.colors
    val iconTint: Color = when (voiceState) {
        VoiceCaptureState.LISTENING -> colors.green
        VoiceCaptureState.PARSING -> colors.orange
        VoiceCaptureState.ERROR, VoiceCaptureState.UNAVAILABLE -> colors.red
        VoiceCaptureState.IDLE -> if (isRedLightMode) colors.nightVisionRedAccent else colors.cyanBright
    }
    val statusText: String? = when (voiceState) {
        VoiceCaptureState.LISTENING -> "Luisteren…"
        VoiceCaptureState.PARSING -> "Herkennen…"
        else -> null
    }

    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        GlassIconButton(
            onClick = onVoiceClick,
            selected = voiceState == VoiceCaptureState.LISTENING || voiceState == VoiceCaptureState.PARSING,
            size = GlassDimensions.MinTouchTarget,
            cornerRadius = GlassRadii.Pill,
        ) {
            Icon(
                painter = painterResource(GlassIcons.MicVoice),
                contentDescription = "Spraakinvoer",
                tint = iconTint,
                modifier = Modifier.size(22.dp),
            )
        }

        if (showStatusPill && statusText != null) {
            Surface(
                shape = RoundedCornerShape(GlassRadii.Pill),
                color = colors.cardBg,
                border = BorderStroke(GlassBorders.ChipActive, iconTint),
                tonalElevation = 0.dp,
            ) {
                Text(
                    text = statusText,
                    color = iconTint,
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.sp,
                    ),
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                )
            }
        }

        GlassCircleGlyphButton(
            glyph = "?",
            contentDescription = "Uitleg over spraakinvoer",
            accentColor = if (isRedLightMode) colors.nightVisionRedAccent else colors.cyanBright,
            onClick = onVoiceHelpClick,
        )
    }
}

/**
 * GPS-lock statusbanner bij automatisch starten van het veldprotocol.
 */
@Composable
fun GpsWaitProtocolBanner(
    onCancelClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = AthenaGlassTheme.colors
    val isTablet = AthenaGlassTheme.isTabletLayout
    GlassCard(
        modifier = modifier
            .then(
                if (isTablet) Modifier.widthIn(max = GlassDimensions.TabletFieldPanelMaxWidth) else Modifier,
            )
            .fillMaxWidth(),
        cornerRadius = GlassRadii.Panel,
        borderWidth = GlassBorders.Card,
        showTopHighlight = true,
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            CircularProgressIndicator(
                color = colors.cyanBright,
                trackColor = colors.divider,
                strokeWidth = 2.5.dp,
                modifier = Modifier.size(22.dp),
            )
            Spacer(modifier = Modifier.width(10.dp))
            Text(
                text = "GPS-positie bepalen om standplaats vast te leggen…",
                color = colors.titleText,
                style = MaterialTheme.typography.bodySmall.copy(
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                ),
                modifier = Modifier.weight(1f),
            )
            Spacer(modifier = Modifier.width(8.dp))
            GlassOutlinedButton(
                text = "Annuleren",
                onClick = onCancelClick,
                minHeight = GlassDimensions.MinTouchTarget,
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
            )
        }
    }
}

/**
 * Opvallende banner voor het kiezen van een uilenlocatie op de kaart of het stapsgewijs plaatsen
 * van simultaan roepende exemplaren (met teller, ongedaan-knop en annuleren).
 */
@Composable
fun FieldMapPickBanner(
    promptText: String,
    canUndoLast: Boolean,
    onUndoClick: () -> Unit,
    onCancelClick: () -> Unit,
    modifier: Modifier = Modifier,
    progressText: String? = null,
) {
    val colors = AthenaGlassTheme.colors
    val isTablet = AthenaGlassTheme.isTabletLayout
    GlassCard(
        modifier = modifier
            .then(
                if (isTablet) Modifier.widthIn(max = GlassDimensions.TabletFieldPanelMaxWidth) else Modifier,
            )
            .fillMaxWidth(),
        cornerRadius = GlassRadii.Panel,
        borderWidth = GlassBorders.ButtonOutlined,
        borderColor = colors.cyanBright,
        containerColor = colors.chipActiveBg,
        showTopHighlight = true,
        contentPadding = PaddingValues(12.dp),
    ) {
        Text(
            text = promptText,
            color = colors.white,
            style = MaterialTheme.typography.bodySmall.copy(
                fontSize = 13.sp,
                lineHeight = 18.sp,
                fontWeight = FontWeight.Bold,
            ),
        )
        if (!progressText.isNullOrBlank()) {
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = progressText,
                color = colors.cyanBright,
                style = MaterialTheme.typography.labelMedium.copy(
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                ),
            )
        }
        Spacer(modifier = Modifier.height(8.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (canUndoLast) {
                GlassOutlinedButton(
                    text = "Vorige ongedaan",
                    onClick = onUndoClick,
                    minHeight = GlassDimensions.MinTouchTarget,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                )
                Spacer(modifier = Modifier.width(8.dp))
            }
            GlassOutlinedButton(
                text = "Annuleren",
                onClick = onCancelClick,
                minHeight = GlassDimensions.MinTouchTarget,
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
            )
        }
    }
}

/**
 * Ronde glazen knop (minstens 44×44dp) voor compacte symbolen (`?`, `!`, `▲`, `▼`).
 */
@Composable
fun GlassCircleGlyphButton(
    glyph: String,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    accentColor: Color = AthenaGlassTheme.colors.cyanBright,
) {
    val colors = AthenaGlassTheme.colors
    Surface(
        onClick = onClick,
        modifier = modifier
            .defaultMinSize(
                minWidth = GlassDimensions.MinTouchTarget,
                minHeight = GlassDimensions.MinTouchTarget,
            )
            .semantics { this.contentDescription = contentDescription },
        shape = CircleShape,
        color = colors.subcardBg,
        border = BorderStroke(GlassBorders.ButtonOutlined, colors.cyanStroke),
        tonalElevation = 0.dp,
    ) {
        Row(
            modifier = Modifier
                .defaultMinSize(
                    minWidth = GlassDimensions.MinTouchTarget,
                    minHeight = GlassDimensions.MinTouchTarget,
                )
                .padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
        ) {
            Text(
                text = glyph,
                color = accentColor,
                style = MaterialTheme.typography.titleMedium.copy(
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Bold,
                ),
            )
        }
    }
}

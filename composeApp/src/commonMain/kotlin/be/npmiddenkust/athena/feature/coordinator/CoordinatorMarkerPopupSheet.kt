package be.npmiddenkust.athena.feature.coordinator

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import be.npmiddenkust.athena.designsystem.AthenaGlassTheme
import be.npmiddenkust.athena.designsystem.GlassBadge
import be.npmiddenkust.athena.designsystem.GlassBadgeStyle
import be.npmiddenkust.athena.designsystem.GlassBorders
import be.npmiddenkust.athena.designsystem.GlassCard
import be.npmiddenkust.athena.designsystem.GlassDimensions
import be.npmiddenkust.athena.designsystem.GlassDivider
import be.npmiddenkust.athena.designsystem.GlassIconButton
import be.npmiddenkust.athena.designsystem.GlassRadii
import be.npmiddenkust.athena.designsystem.GlassSubCard
import kotlin.math.roundToInt

/**
 * Zwevende Glassmorph popup onderaan de Coördinator-Totaalkaart met paginering (`◀ 1 / 3 ▶`)
 * bij overlappende markers, waarnemingsdetails en UTM-hok samenvattingsmodus.
 */
@Composable
fun CoordinatorMarkerPopupSheet(
    selection: PopupSelection,
    simultaneousPartnersByObsId: Map<String, List<SimultaneousPartnerInfo>>,
    onPreviousClick: () -> Unit,
    onNextClick: () -> Unit,
    onDismissClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val isTablet = AthenaGlassTheme.isTabletLayout
    val scrollState = rememberScrollState()
    LaunchedEffect(selection) { scrollState.scrollTo(0) }

    GlassCard(
        modifier = modifier
            .then(
                if (isTablet) Modifier.widthIn(max = GlassDimensions.TabletMapPanelMaxWidth) else Modifier,
            )
            .fillMaxWidth(),
        cornerRadius = GlassRadii.Dialog,
        borderWidth = GlassBorders.Dialog,
        showTopHighlight = true,
        contentPadding = PaddingValues(0.dp),
    ) {
        if (selection is PopupSelection.Observations && selection.candidates.size > 1) {
            PopupPaginationBar(selection.index, selection.candidates.size, onPreviousClick, onNextClick)
            GlassDivider()
        }
        PopupHeader(selection = selection, onDismissClick = onDismissClick)
        GlassDivider()
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 250.dp)
                .verticalScroll(scrollState)
                .padding(start = 16.dp, top = 10.dp, end = 16.dp, bottom = 14.dp),
        ) {
            when (selection) {
                is PopupSelection.Observations -> ObservationDetailsContent(
                    obs = selection.current,
                    partners = simultaneousPartnersByObsId[selection.current.uniqueId].orEmpty(),
                )
                is PopupSelection.UtmBlock -> UtmBlockDetailsContent(block = selection.block)
            }
        }
    }
}

@Composable
private fun PopupPaginationBar(
    currentIndex: Int,
    totalCount: Int,
    onPreviousClick: () -> Unit,
    onNextClick: () -> Unit,
) {
    val colors = AthenaGlassTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(colors.subcardBg)
            .padding(horizontal = 10.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        GlassIconButton(
            onClick = onPreviousClick,
            size = GlassDimensions.MinTouchTarget,
            modifier = Modifier.semantics { contentDescription = "Vorige overlappende waarneming" },
        ) {
            Text("◀", color = colors.titleText, fontSize = 15.sp, fontWeight = FontWeight.Bold)
        }
        Text(
            text = "${currentIndex + 1} / $totalCount overlappend",
            color = colors.cyanBright,
            style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp, fontWeight = FontWeight.Bold),
            textAlign = TextAlign.Center,
            modifier = Modifier.weight(1f),
        )
        GlassIconButton(
            onClick = onNextClick,
            size = GlassDimensions.MinTouchTarget,
            modifier = Modifier.semantics { contentDescription = "Volgende overlappende waarneming" },
        ) {
            Text("▶", color = colors.titleText, fontSize = 15.sp, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun PopupHeader(
    selection: PopupSelection,
    onDismissClick: () -> Unit,
) {
    val colors = AthenaGlassTheme.colors
    val dotColor: Color
    val title: String
    val badgeText: String
    val badgeStyle: GlassBadgeStyle
    val subtitle: String

    when (selection) {
        is PopupSelection.Observations -> {
            val obs = selection.current
            dotColor = Color(obs.colorArgb)
            title = obs.species
            badgeText = "${obs.individualCount} ex."
            badgeStyle = GlassBadgeStyle.NEW
            subtitle = CoordinatorOverviewFormatters.resolveBehaviorDisplayLabel(obs.behaviorType, obs.observationType)
        }
        is PopupSelection.UtmBlock -> {
            val block = selection.block
            dotColor = if (block.hasObservations) colors.green else colors.cyanBright
            title = "UTM-hok ${block.utmCode}"
            badgeText = if (block.hasObservations) "Met waarnemingen" else "Nulbezoek"
            badgeStyle = if (block.hasObservations) GlassBadgeStyle.NEW else GlassBadgeStyle.IMPROVED
            subtitle = block.years.joinToString(", ")
        }
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 16.dp, top = 12.dp, end = 10.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(14.dp)
                .clip(CircleShape)
                .background(dotColor)
                .border(1.5.dp, colors.white, CircleShape),
        )
        Spacer(modifier = Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = title,
                    color = colors.titleText,
                    style = MaterialTheme.typography.titleMedium.copy(fontSize = 17.sp, fontWeight = FontWeight.Bold),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                GlassBadge(text = badgeText, style = badgeStyle)
            }
            if (subtitle.isNotBlank()) {
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    color = colors.cyanBright,
                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp, fontWeight = FontWeight.Bold),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Spacer(modifier = Modifier.width(8.dp))
        GlassIconButton(
            onClick = onDismissClick,
            size = GlassDimensions.MinTouchTarget,
            modifier = Modifier.semantics { contentDescription = "Popup sluiten" },
        ) {
            Text("×", color = colors.titleText, fontSize = 18.sp, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun ObservationDetailsContent(
    obs: OverviewObservation,
    partners: List<SimultaneousPartnerInfo>,
) {
    val colors = AthenaGlassTheme.colors
    val dateStr = CoordinatorOverviewFormatters.formatDateDisplay(obs.surveyDate, obs.observedAtMillis)
        .ifBlank { "Datum onbekend" }
    val timeStr = obs.observationTime.ifBlank {
        CoordinatorOverviewDataLoader.formatTimeFromMillis(obs.observedAtMillis)
    }.ifBlank { "uur onbekend" }
    val timeLine = when {
        obs.roundNumber > 0 && obs.observationCode.isNotBlank() ->
            "$dateStr om $timeStr • Ronde ${obs.roundNumber} (code ${obs.observationCode})"
        obs.roundNumber > 0 -> "$dateStr om $timeStr • Ronde ${obs.roundNumber}"
        obs.observationCode.isNotBlank() -> "$dateStr om $timeStr (code ${obs.observationCode})"
        else -> "$dateStr om $timeStr"
    }
    Text(timeLine, color = colors.titleText, style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp, fontWeight = FontWeight.Bold))

    Spacer(modifier = Modifier.height(6.dp))
    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(
            text = "Waarnemer: ${obs.observerName}",
            color = colors.titleText,
            style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp),
            modifier = Modifier.weight(1f),
        )
        if (obs.isLocalOwn) {
            Spacer(modifier = Modifier.width(8.dp))
            GlassBadge(text = "Eigen telling", style = GlassBadgeStyle.NEW)
        }
    }
    if (!obs.isLocalOwn && obs.observerEmail.isNotBlank()) {
        Spacer(modifier = Modifier.height(2.dp))
        Text(obs.observerEmail, color = colors.subtitleText, style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp))
    }

    val displayUtm = obs.utmCode.ifBlank { obs.stationUtmCode }
    val locBase = when {
        displayUtm.isNotBlank() && obs.utmQuadrant.isNotBlank() -> "UTM-hok $displayUtm • Kwadrant ${obs.utmQuadrant}"
        displayUtm.isNotBlank() -> "UTM-hok $displayUtm"
        else -> CoordinatorOverviewFormatters.formatCoordPair(obs.latitude, obs.longitude)
    }
    val locLine = if (obs.stationUtmCode.isNotBlank() && obs.stationUtmCode != displayUtm) {
        "$locBase (standplaats ${obs.stationUtmCode})"
    } else locBase
    val bearing = CoordinatorOverviewFormatters.resolveBearingSummary(obs)

    Spacer(modifier = Modifier.height(8.dp))
    GlassSubCard(contentPadding = PaddingValues(10.dp)) {
        Text(locLine, color = colors.titleText, style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp))
        if (bearing.isNotBlank()) {
            Spacer(modifier = Modifier.height(3.dp))
            Text("Peiling vanaf standplaats: $bearing", color = colors.subtitleText, style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp))
        }
    }

    val simText = when {
        partners.isNotEmpty() -> "Simultaan gekoppeld met " + partners.joinToString(", ") { p ->
            "${p.partnerCode} (${p.distanceMeters.roundToInt().coerceAtLeast(0)} m)"
        }
        obs.simultaneous -> "Simultaan met ander roepend exemplaar"
        else -> ""
    }
    if (simText.isNotBlank()) {
        Spacer(modifier = Modifier.height(8.dp))
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(GlassRadii.SubCard),
            color = colors.tileSelectedBg,
            border = BorderStroke(GlassBorders.Badge, colors.green),
        ) {
            Text(
                text = simText,
                color = colors.green,
                style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp, fontWeight = FontWeight.Bold),
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            )
        }
    }

    val protocol = CoordinatorOverviewFormatters.resolveProtocolSummary(obs.triggerPhase, obs.responseLatencySeconds)
    if (protocol.isNotBlank()) {
        Spacer(modifier = Modifier.height(6.dp))
        Text("Protocol: $protocol", color = colors.subtitleText, style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp))
    }
    val weather = CoordinatorOverviewFormatters.buildWeatherSummary(obs)
    if (weather.isNotBlank()) {
        Spacer(modifier = Modifier.height(4.dp))
        Text("Weer: $weather", color = colors.subtitleText, style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp))
    }
    if (obs.notes.isNotBlank()) {
        Spacer(modifier = Modifier.height(6.dp))
        GlassSubCard(contentPadding = PaddingValues(8.dp)) {
            Text("Opmerking: ${obs.notes}", color = colors.titleText, style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp))
        }
    }
}

@Composable
private fun UtmBlockDetailsContent(block: RenderedUtmBlock) {
    val colors = AthenaGlassTheme.colors
    val roundsLine = if (block.rounds.isNotEmpty()) {
        "Getelde rondes: ${block.rounds.joinToString(", ") { "R$it" }}"
    } else "Getelde rondes: onbekend"
    val quadCount = block.completedQuadrants.size
    val timeText = if (quadCount > 0) {
        val list = block.completedQuadrants.joinToString(", ") { it.quadrant.toString() }
        val qLine = if (quadCount >= 4) "Getelde kwadranten: 4/4 ✓ ($list)" else "Getelde kwadranten: $quadCount/4 ($list)"
        "$roundsLine\n$qLine"
    } else roundsLine

    Text(timeText, color = colors.titleText, style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp, fontWeight = FontWeight.Bold))
    Spacer(modifier = Modifier.height(6.dp))
    Text(
        text = "Waarnemer(s): ${block.observerNames.joinToString(", ").ifBlank { "-" }}",
        color = colors.titleText,
        style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp),
    )
    Spacer(modifier = Modifier.height(8.dp))
    GlassSubCard(contentPadding = PaddingValues(10.dp)) {
        Text(
            text = "${block.observationCount} waarneming(en) (${block.totalIndividuals} ex.) • ${block.stationVisitCount} bezochte standplaats(en)",
            color = colors.titleText,
            style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp),
        )
        if (block.nullVisitCount > 0) {
            Spacer(modifier = Modifier.height(3.dp))
            Text(
                text = "Waarvan ${block.nullVisitCount} nulbezoek(en) zonder waarneming",
                color = colors.subtitleText,
                style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp),
            )
        }
    }
    if (block.speciesList.isNotEmpty()) {
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = "Soorten: ${block.speciesList.joinToString(", ")}",
            color = colors.subtitleText,
            style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp),
        )
    }
}

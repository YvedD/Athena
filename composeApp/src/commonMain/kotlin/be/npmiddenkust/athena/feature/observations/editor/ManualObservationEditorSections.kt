package be.npmiddenkust.athena.feature.observations.editor

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import be.npmiddenkust.athena.designsystem.AthenaGlassTheme
import be.npmiddenkust.athena.designsystem.GlassBadge
import be.npmiddenkust.athena.designsystem.GlassBadgeStyle
import be.npmiddenkust.athena.designsystem.GlassCard
import be.npmiddenkust.athena.designsystem.GlassChip
import be.npmiddenkust.athena.designsystem.GlassDimensions
import be.npmiddenkust.athena.designsystem.GlassOutlinedButton
import be.npmiddenkust.athena.designsystem.GlassSectionHeader
import be.npmiddenkust.athena.designsystem.GlassSubCard
import be.npmiddenkust.athena.designsystem.GlassTextField
import be.npmiddenkust.athena.feature.observations.manager.ObservationBehaviorCodes

@Composable
internal fun EditorIdentityAndRoundCard(state: ManualObservationEditorState) {
    val colors = AthenaGlassTheme.colors
    GlassCard(
        modifier = Modifier.fillMaxWidth(),
        showTopHighlight = true,
        contentPadding = PaddingValues(14.dp),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            state.protocolMetaText?.let { meta ->
                GlassSubCard(
                    modifier = Modifier.fillMaxWidth(),
                    borderColor = colors.cyanBright,
                    containerColor = colors.tileRecentBg,
                ) {
                    Text(
                        text = meta,
                        color = colors.cyanBright,
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                GlassSectionHeader(text = "Telronde (verplicht)")
                GlassBadge(
                    text = if (state.selectedRound in 1..3) "OK" else "Verplicht",
                    style = if (state.selectedRound in 1..3) GlassBadgeStyle.OK else GlassBadgeStyle.ERROR,
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                (1..3).forEach { round ->
                    GlassChip(
                        text = "Ronde $round",
                        selected = state.selectedRound == round,
                        onClick = { state.selectRound(round) },
                        modifier = Modifier.weight(1f),
                    )
                }
            }

            Text(
                text = state.roundError ?: if (state.selectedRound in 1..3) {
                    "Ronde ${state.selectedRound} geselecteerd"
                } else {
                    "Kies eerst een telronde (Ronde 1, 2 of 3)"
                },
                color = if (state.selectedRound in 1..3 && state.roundError == null) colors.green else colors.red,
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
            )

            state.roundProtocolWarning?.let { warning ->
                GlassSubCard(borderColor = colors.orange, containerColor = colors.tilePendingBg) {
                    Text(text = warning, color = colors.orange, style = MaterialTheme.typography.bodySmall)
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                GlassTextField(
                    value = state.observationCode,
                    onValueChange = { state.observationCode = it },
                    label = "Waarnemingscode",
                    modifier = Modifier.weight(1f),
                )
                GlassTextField(
                    value = state.timeText,
                    onValueChange = { state.timeText = it },
                    label = "Tijdstip (uu:mm)",
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun EditorSpeciesAndBehaviorCard(state: ManualObservationEditorState) {
    GlassCard(
        modifier = Modifier.fillMaxWidth(),
        showTopHighlight = true,
        contentPadding = PaddingValues(14.dp),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            GlassSectionHeader(text = "Soort")
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                ObservationBehaviorCodes.presetSpecies.forEach { preset ->
                    GlassChip(
                        text = preset,
                        selected = state.selectedSpeciesChip == preset,
                        onClick = { state.selectedSpeciesChip = preset },
                    )
                }
                GlassChip(
                    text = "Andere",
                    selected = state.selectedSpeciesChip == ObservationBehaviorCodes.SPECIES_OTHER_KEY,
                    onClick = { state.selectedSpeciesChip = ObservationBehaviorCodes.SPECIES_OTHER_KEY },
                )
            }
            if (state.selectedSpeciesChip == ObservationBehaviorCodes.SPECIES_OTHER_KEY) {
                GlassTextField(
                    value = state.customSpecies,
                    onValueChange = { state.customSpecies = it },
                    label = "Soort",
                )
            }

            GlassSectionHeader(text = "Roeptype / gedrag")
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                ObservationBehaviorCodes.behaviorOptions.forEach { option ->
                    GlassChip(
                        text = option.label,
                        selected = state.behaviorCode == option.code,
                        onClick = { state.selectBehavior(option.code) },
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun EditorSimultaneousCard(state: ManualObservationEditorState) {
    val colors = AthenaGlassTheme.colors
    val minSimultaneousCount = state.minCountForSimultaneousStepper

    GlassCard(
        modifier = Modifier.fillMaxWidth(),
        showTopHighlight = true,
        borderColor = if (state.isSimultaneous) colors.cyanBright else colors.cyanStroke,
        contentPadding = PaddingValues(14.dp),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                GlassSectionHeader(text = "Simultaan & aantal exemplaren")
                if (state.isSimultaneous && state.individualCount >= 2) {
                    GlassBadge(
                        text = "${state.individualCount} exemplaren",
                        style = GlassBadgeStyle.IMPROVED,
                    )
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = GlassDimensions.MinTouchTarget)
                    .clickable { state.toggleSimultaneous(!state.isSimultaneous) },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Checkbox(
                    checked = state.isSimultaneous,
                    onCheckedChange = { state.toggleSimultaneous(it) },
                    colors = CheckboxDefaults.colors(
                        checkedColor = colors.cyanBright,
                        uncheckedColor = colors.cyanStroke,
                        checkmarkColor = colors.onPrimary,
                    ),
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Simultaan",
                        color = colors.titleText,
                        style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Bold),
                    )
                    Text(
                        text = "Meerdere exemplaren tegelijkertijd gehoord",
                        color = colors.subtitleText,
                        style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp),
                    )
                }
            }

            if (state.isSimultaneous) {
                GlassSubCard(
                    modifier = Modifier.fillMaxWidth(),
                    borderColor = colors.cyanBright,
                    containerColor = colors.tileRecentBg,
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            text = "Hoeveel exemplaren werden tegelijkertijd gehoord?",
                            color = colors.titleText,
                            style = MaterialTheme.typography.titleSmall.copy(
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold,
                            ),
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            (2..5).forEach { count ->
                                GlassChip(
                                    text = count.toString(),
                                    selected = state.individualCount == count,
                                    onClick = { state.setCount(count, fromUser = true) },
                                    modifier = Modifier.weight(1f),
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = "Exact aantal exemplaren:",
                                color = colors.subtitleText,
                                style = MaterialTheme.typography.bodyMedium,
                            )
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                GlassOutlinedButton(
                                    text = "−",
                                    onClick = {
                                        state.setCount(
                                            (state.individualCount - 1).coerceAtLeast(minSimultaneousCount),
                                            fromUser = true,
                                        )
                                    },
                                    enabled = state.individualCount > minSimultaneousCount,
                                    minHeight = GlassDimensions.MinTouchTarget,
                                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                                )
                                Text(
                                    text = state.individualCount.toString(),
                                    color = colors.titleText,
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.width(36.dp),
                                )
                                GlassOutlinedButton(
                                    text = "+",
                                    onClick = { state.setCount(state.individualCount + 1, fromUser = true) },
                                    enabled = state.individualCount < ObservationBehaviorCodes.MAX_INDIVIDUAL_COUNT,
                                    minHeight = GlassDimensions.MinTouchTarget,
                                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                                )
                            }
                        }

                        if (state.isMultiSimultaneousAvailable) {
                            val timeLabel = state.timeText.trim()
                                .ifBlank { state.observation.observationTime.ifBlank { "--:--" } }
                            val explanationText = if (state.shouldPinFromFirstExemplar) {
                                "Na bevestiging prik je alle ${state.individualCount} exemplaren ($timeLabel) " +
                                    "één voor één vast op de Veldkaart. Daarna keer je terug naar het protocolscherm."
                            } else {
                                "Exemplaar 1 is al op de Veldkaart geprikt. Na bevestiging prik je nog " +
                                    "${state.individualCount - 1} exempla${if (state.individualCount - 1 == 1) "ar" else "ren"} " +
                                    "(exemplaar 2 t/m ${state.individualCount}) één voor één vast op de Veldkaart."
                            }

                            Text(
                                text = explanationText,
                                color = colors.titleText,
                                style = MaterialTheme.typography.bodySmall.copy(lineHeight = 18.sp),
                            )

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(
                                    text = "Alle ${state.individualCount} exemplaren één voor één op de Veldkaart vastprikken",
                                    color = colors.cyanBright,
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                    modifier = Modifier.weight(1f),
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Switch(
                                    checked = state.multiSimultaneousSplitEnabled,
                                    onCheckedChange = { state.multiSimultaneousSplitEnabled = it },
                                    colors = SwitchDefaults.colors(
                                        checkedThumbColor = colors.white,
                                        checkedTrackColor = colors.cyanBright,
                                    ),
                                )
                            }

                            if (state.multiSimultaneousSplitEnabled && state.hasCoordinates && state.hasExplicitTargetPin) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .defaultMinSize(minHeight = GlassDimensions.MinTouchTarget)
                                        .clickable {
                                            state.pinAllExemplarsFromFirst = !state.pinAllExemplarsFromFirst
                                        },
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Checkbox(
                                        checked = state.pinAllExemplarsFromFirst,
                                        onCheckedChange = { state.pinAllExemplarsFromFirst = it },
                                        colors = CheckboxDefaults.colors(
                                            checkedColor = colors.cyanBright,
                                            uncheckedColor = colors.cyanStroke,
                                            checkmarkColor = colors.onPrimary,
                                        ),
                                    )
                                    Text(
                                        text = "Ook exemplaar 1 opnieuw vastprikken op de Veldkaart",
                                        color = colors.subtitleText,
                                        style = MaterialTheme.typography.bodySmall,
                                    )
                                }
                            }
                        }
                    }
                }
            } else if (!state.hasMultiSimultaneousAction) {
                // Bestaande waarneming bewerken: exact aantal blijft rechtstreeks aanpasbaar.
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = "Aantal individuen:",
                        color = colors.subtitleText,
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        GlassOutlinedButton(
                            text = "−",
                            onClick = { state.setCount(state.individualCount - 1, fromUser = true) },
                            enabled = state.individualCount > 1,
                            minHeight = GlassDimensions.MinTouchTarget,
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                        )
                        Text(
                            text = state.individualCount.toString(),
                            color = colors.titleText,
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            textAlign = TextAlign.Center,
                            modifier = Modifier.width(34.dp),
                        )
                        GlassOutlinedButton(
                            text = "+",
                            onClick = { state.setCount(state.individualCount + 1, fromUser = true) },
                            enabled = state.individualCount < ObservationBehaviorCodes.MAX_INDIVIDUAL_COUNT,
                            minHeight = GlassDimensions.MinTouchTarget,
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                        )
                    }
                }
            }

            if (state.linkablePartners.isNotEmpty()) {
                Spacer(modifier = Modifier.height(2.dp))
                GlassSectionHeader(text = "Koppelen met eerdere waarneming (optioneel)")
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    state.linkablePartners.forEach { partner ->
                        GlassChip(
                            text = partner.label,
                            selected = partner.id in state.selectedPartnerIds,
                            onClick = { state.togglePartner(partner.id) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun EditorDirectionAndNotesCard(state: ManualObservationEditorState) {
    GlassCard(
        modifier = Modifier.fillMaxWidth(),
        showTopHighlight = true,
        contentPadding = PaddingValues(14.dp),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            GlassSectionHeader(text = "Richting, afstand & opmerkingen")
            GlassTextField(
                value = state.directionAndDistance,
                onValueChange = { state.directionAndDistance = it },
                label = "Richting en afstand",
            )
            GlassTextField(
                value = state.notes,
                onValueChange = { state.notes = it },
                label = "Opmerkingen",
                singleLine = false,
                minLines = 2,
            )
        }
    }
}

@Composable
internal fun EditorWeatherCard(state: ManualObservationEditorState) {
    val colors = AthenaGlassTheme.colors
    GlassCard(
        modifier = Modifier.fillMaxWidth(),
        showTopHighlight = true,
        contentPadding = PaddingValues(14.dp),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            GlassSectionHeader(text = "Weersomstandigheden (YR.no; controleer en pas aan)")
            GlassOutlinedButton(
                text = if (state.isFetchingWeather) "Weer ophalen…" else "Actueel weer ophalen (YR.no)",
                onClick = { state.fetchWeather(overwriteExisting = true) },
                enabled = !state.isFetchingWeather && !state.isSaving,
                modifier = Modifier.fillMaxWidth(),
            )
            state.weatherStatus?.let { status ->
                Text(
                    text = status,
                    color = if (state.isWeatherStatusError) colors.red else colors.subtitleText,
                    style = MaterialTheme.typography.bodySmall,
                )
            }
            state.weatherWarning?.let { warning ->
                GlassSubCard(borderColor = colors.orange, containerColor = colors.tilePendingBg) {
                    Text(
                        text = warning,
                        color = colors.orange,
                        style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold),
                    )
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                GlassTextField(
                    value = state.temperatureC,
                    onValueChange = { state.temperatureC = it },
                    label = "Temperatuur (°C)",
                    modifier = Modifier.weight(1f),
                )
                GlassTextField(
                    value = state.precipitation,
                    onValueChange = { state.precipitation = it },
                    label = "Neerslag",
                    modifier = Modifier.weight(1f),
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                GlassTextField(
                    value = state.cloudCover,
                    onValueChange = { state.cloudCover = it },
                    label = "Bewolking",
                    modifier = Modifier.weight(1f),
                )
                GlassTextField(
                    value = state.moonPhase,
                    onValueChange = { state.moonPhase = it },
                    label = "Maan",
                    modifier = Modifier.weight(1f),
                )
            }
            GlassTextField(
                value = state.wind,
                onValueChange = { state.wind = it },
                label = "Wind",
            )
        }
    }
}

@Composable
internal fun EditorLocationCard(
    state: ManualObservationEditorState,
    onPickLocation: (() -> Unit)?,
) {
    val colors = AthenaGlassTheme.colors
    GlassCard(
        modifier = Modifier.fillMaxWidth(),
        showTopHighlight = true,
        contentPadding = PaddingValues(14.dp),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            GlassSectionHeader(text = "Kaartlocatie")
            if (onPickLocation != null) {
                GlassOutlinedButton(
                    text = "Waarnemingslocatie op Veldkaart kiezen",
                    onClick = {
                        if (state.applyFieldsToObservation(requireRound = false)) {
                            onPickLocation()
                        }
                    },
                    enabled = !state.isSaving,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = GlassDimensions.MinTouchTarget)
                    .clickable { state.hasCoordinates = !state.hasCoordinates },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Checkbox(
                    checked = state.hasCoordinates,
                    onCheckedChange = { state.hasCoordinates = it },
                    colors = CheckboxDefaults.colors(
                        checkedColor = colors.cyanBright,
                        uncheckedColor = colors.cyanStroke,
                        checkmarkColor = colors.onPrimary,
                    ),
                )
                Text(
                    text = "Kaartlocatie aanwezig",
                    color = colors.titleText,
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
            if (state.hasCoordinates) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    GlassTextField(
                        value = state.latText,
                        onValueChange = { state.latText = it },
                        label = "Breedtegraad",
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.weight(1f),
                    )
                    GlassTextField(
                        value = state.lonText,
                        onValueChange = { state.lonText = it },
                        label = "Lengtegraad",
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }
}

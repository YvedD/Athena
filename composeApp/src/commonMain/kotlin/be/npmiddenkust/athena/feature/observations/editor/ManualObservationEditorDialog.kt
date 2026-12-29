package be.npmiddenkust.athena.feature.observations.editor

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import be.npmiddenkust.athena.data.ObservationEntity
import be.npmiddenkust.athena.designsystem.AthenaGlassTheme
import be.npmiddenkust.athena.designsystem.GlassBadge
import be.npmiddenkust.athena.designsystem.GlassBadgeStyle
import be.npmiddenkust.athena.designsystem.GlassChip
import be.npmiddenkust.athena.designsystem.GlassDimensions
import be.npmiddenkust.athena.designsystem.GlassDivider
import be.npmiddenkust.athena.designsystem.GlassFloatingDialog
import be.npmiddenkust.athena.designsystem.GlassOutlinedButton
import be.npmiddenkust.athena.designsystem.GlassPrimaryButton
import be.npmiddenkust.athena.designsystem.GlassProgressDialog
import be.npmiddenkust.athena.designsystem.GlassSectionHeader
import be.npmiddenkust.athena.designsystem.GlassSubCard
import be.npmiddenkust.athena.designsystem.GlassTextField
import be.npmiddenkust.athena.feature.observations.manager.ObservationBehaviorCodes
import kotlinx.coroutines.launch

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ManualObservationEditorDialog(
    observation: ObservationEntity,
    title: String = "Waarneming bewerken",
    fetchWeatherAutomatically: Boolean = false,
    recentVisitObservations: List<ObservationEntity> = emptyList(),
    stationUtmCode: String = "",
    currentSurveyDate: String = "",
    existingRoundDatesByRound: Map<Int, List<String>> = emptyMap(),
    onPickLocation: (() -> Unit)? = null,
    onStartMultiSimultaneousPlacement: ((ObservationEntity, Int) -> Unit)? = null,
    onSave: (ObservationEntity, List<String>, (Result<Unit>) -> Unit) -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = AthenaGlassTheme.colors
    val scope = rememberCoroutineScope()
    val state = remember(observation.id) {
        ManualObservationEditorState(
            observation = observation,
            title = title,
            stationUtmCode = stationUtmCode,
            currentSurveyDate = currentSurveyDate,
            existingRoundDatesByRound = existingRoundDatesByRound,
            recentVisitObservations = recentVisitObservations,
            hasPickLocationAction = onPickLocation != null,
            hasMultiSimultaneousAction = onStartMultiSimultaneousPlacement != null,
            scope = scope,
        )
    }

    LaunchedEffect(observation.id, fetchWeatherAutomatically) {
        if (fetchWeatherAutomatically && observation.hasObserverCoordinates) {
            state.fetchWeather(overwriteExisting = false)
        }
    }

    GlassFloatingDialog(
        onDismissRequest = { if (!state.isSaving) onDismiss() },
        dismissOnBackPress = !state.isSaving,
        dismissOnClickOutside = !state.isSaving,
    ) {
        Text(
            text = state.title,
            color = colors.titleText,
            style = MaterialTheme.typography.titleLarge.copy(fontSize = 18.sp, fontWeight = FontWeight.Bold),
        )
        Spacer(modifier = Modifier.height(10.dp))

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 520.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            state.protocolMetaText?.let { meta ->
                GlassSubCard(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = meta,
                        color = colors.cyanBright,
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                    )
                }
            }

            GlassTextField(
                value = state.observationCode,
                onValueChange = { state.observationCode = it },
                label = "Waarnemingscode",
            )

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
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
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

            GlassTextField(
                value = state.timeText,
                onValueChange = { state.timeText = it },
                label = "Tijdstip (uu:mm)",
            )

            GlassSectionHeader(text = "Soort")
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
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
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                ObservationBehaviorCodes.behaviorOptions.forEach { option ->
                    GlassChip(
                        text = option.label,
                        selected = state.behaviorCode == option.code,
                        onClick = { state.selectBehavior(option.code) },
                    )
                }
            }

            GlassSectionHeader(text = "Aantal individuen")
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                (1..4).forEach { count ->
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
                Text(text = "Exact aantal:", color = colors.subtitleText, style = MaterialTheme.typography.bodyMedium)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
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

            if (state.isMultiSimultaneousAvailable) {
                val timeLabel = state.timeText.trim().ifBlank { observation.observationTime.ifBlank { "--:--" } }
                val infoText = if (state.hasCoordinates) {
                    "Simultaan roepend: plaats alle ${state.individualCount} exemplaren ($timeLabel) afzonderlijk op de kaart. Nog ${state.individualCount - 1} te plaatsen."
                } else {
                    "Simultaan roepend: plaats alle ${state.individualCount} exemplaren afzonderlijk op de kaart."
                }
                GlassSubCard(modifier = Modifier.fillMaxWidth()) {
                    Text(text = infoText, color = colors.titleText, style = MaterialTheme.typography.bodySmall)
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = "Plaats alle ${state.individualCount} exemplaren afzonderlijk op de kaart",
                            color = colors.cyanBright,
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                            modifier = Modifier.weight(1f),
                        )
                        Switch(
                            checked = state.multiSimultaneousSplitEnabled,
                            onCheckedChange = { state.multiSimultaneousSplitEnabled = it },
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = colors.white,
                                checkedTrackColor = colors.cyanBright,
                            ),
                        )
                    }
                }
            }

            EditorSimultaneousAndNotesSection(state = state)
            EditorWeatherAndLocationSection(
                state = state,
                onPickLocation = onPickLocation,
                onDismiss = onDismiss,
            )

            state.saveStatus?.let { status ->
                Text(text = status, color = colors.red, style = MaterialTheme.typography.bodySmall)
            }
        }

        Spacer(modifier = Modifier.height(10.dp))
        GlassDivider()
        Spacer(modifier = Modifier.height(10.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            GlassOutlinedButton(
                text = "Annuleren",
                onClick = onDismiss,
                enabled = !state.isSaving,
                minHeight = GlassDimensions.MinTouchTarget,
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
            )
            Spacer(modifier = Modifier.width(10.dp))
            GlassPrimaryButton(
                text = state.positiveButtonLabel,
                enabled = !state.isSaving,
                minHeight = GlassDimensions.MinTouchTarget,
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                onClick = {
                    scope.launch {
                        state.isSaving = true
                        state.awaitInFlightWeatherBeforeSave()
                        if (!state.applyFieldsToObservation(requireRound = true)) {
                            state.isSaving = false
                            return@launch
                        }
                        if (onStartMultiSimultaneousPlacement != null &&
                            state.individualCount > 1 &&
                            state.multiSimultaneousSplitEnabled
                        ) {
                            observation.simultaneous = true
                            state.isSaving = false
                            onDismiss()
                            onStartMultiSimultaneousPlacement(observation, state.individualCount)
                            return@launch
                        }
                        onSave(observation, state.selectedPartnerIds.toList()) { result ->
                            state.isSaving = false
                            result.fold(
                                onSuccess = { onDismiss() },
                                onFailure = { error ->
                                    state.saveStatus = error.message?.takeIf(String::isNotBlank)
                                        ?: "Opslaan mislukt. Controleer de gegevens en probeer opnieuw."
                                },
                            )
                        }
                    }
                },
            )
        }
    }

    if (state.isSaving) {
        GlassProgressDialog(message = "Waarneming opslaan…")
    }
}

package be.npmiddenkust.athena.feature.observations.manager

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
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
import be.npmiddenkust.athena.designsystem.GlassDropdown
import be.npmiddenkust.athena.designsystem.GlassOutlinedButton
import be.npmiddenkust.athena.designsystem.GlassSectionHeader
import be.npmiddenkust.athena.designsystem.GlassSubCard
import be.npmiddenkust.athena.designsystem.GlassTextField

@Composable
internal fun ObservationIdentitySection(
    uiState: ObservationManagerUiState,
    onObservationCodeChanged: (String) -> Unit,
    onStationOutcomeSelected: (String) -> Unit,
    onPlaybackDurationChanged: (String) -> Unit,
    onOpenDatePicker: () -> Unit,
    onOpenTimePicker: () -> Unit,
    onRoundSelected: (Int) -> Unit,
) {
    val colors = AthenaGlassTheme.colors
    GlassCard(modifier = Modifier.fillMaxWidth()) {
        GlassSectionHeader(text = "Identiteit, datum & telronde")
        Spacer(modifier = Modifier.height(10.dp))

        if (uiState.mode == ObservationRecordMode.OBSERVATION) {
            GlassTextField(
                value = uiState.observationCode,
                onValueChange = onObservationCodeChanged,
                label = "Waarnemingscode",
            )
        } else {
            val selectedOutcome = uiState.stationOutcomeOptions.firstOrNull {
                it.code == uiState.stationOutcomeCode
            }
            GlassDropdown(
                items = uiState.stationOutcomeOptions,
                selectedItem = selectedOutcome,
                onItemSelected = { onStationOutcomeSelected(it.code) },
                itemLabel = { it.label },
                label = "Uitkomst standplaatsbezoek",
            )
            Spacer(modifier = Modifier.height(10.dp))
            GlassTextField(
                value = uiState.playbackDurationText,
                onValueChange = onPlaybackDurationChanged,
                label = "Afspeelduur (seconden)",
                isError = uiState.playbackDurationError != null,
                supportingText = uiState.playbackDurationError,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            )
        }

        Spacer(modifier = Modifier.height(10.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            GlassOutlinedButton(
                text = uiState.formattedDateButton,
                onClick = onOpenDatePicker,
                modifier = Modifier.weight(1f),
            )
            GlassOutlinedButton(
                text = uiState.formattedTimeButton,
                onClick = onOpenTimePicker,
                modifier = Modifier.weight(1f),
            )
        }

        Spacer(modifier = Modifier.height(12.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            GlassSectionHeader(text = "Telronde (verplicht)")
            GlassBadge(
                text = if (uiState.roundStatusOk) "OK" else "Verplicht",
                style = if (uiState.roundStatusOk) GlassBadgeStyle.OK else GlassBadgeStyle.ERROR,
            )
        }
        Spacer(modifier = Modifier.height(8.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            (1..3).forEach { round ->
                GlassChip(
                    text = "Ronde $round",
                    selected = uiState.selectedRound == round,
                    onClick = { onRoundSelected(round) },
                    modifier = Modifier.weight(1f),
                )
            }
        }
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = uiState.roundStatusHint,
            color = if (uiState.roundStatusOk) colors.green else colors.red,
            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
        )
        if (!uiState.roundProtocolWarning.isNullOrBlank()) {
            Spacer(modifier = Modifier.height(8.dp))
            GlassSubCard(borderColor = colors.orange, containerColor = colors.tilePendingBg) {
                Text(
                    text = uiState.roundProtocolWarning,
                    color = colors.orange,
                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ObservationSpeciesBehaviorSection(
    uiState: ObservationManagerUiState,
    onSpeciesChipSelected: (String) -> Unit,
    onCustomSpeciesChanged: (String) -> Unit,
    onBehaviorSelected: (String) -> Unit,
    onCountDelta: (Int) -> Unit,
    onTriggerPhaseSelected: (String) -> Unit,
    onResponseLatencyChanged: (String) -> Unit,
) {
    val colors = AthenaGlassTheme.colors
    GlassCard(modifier = Modifier.fillMaxWidth()) {
        GlassSectionHeader(text = "Soort, gedrag & protocol")
        Spacer(modifier = Modifier.height(10.dp))
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            ObservationBehaviorCodes.presetSpecies.forEach { preset ->
                GlassChip(
                    text = preset,
                    selected = uiState.selectedSpeciesChip == preset,
                    onClick = { onSpeciesChipSelected(preset) },
                )
            }
            GlassChip(
                text = "Andere",
                selected = uiState.selectedSpeciesChip == ObservationBehaviorCodes.SPECIES_OTHER_KEY,
                onClick = { onSpeciesChipSelected(ObservationBehaviorCodes.SPECIES_OTHER_KEY) },
            )
        }
        if (uiState.selectedSpeciesChip == ObservationBehaviorCodes.SPECIES_OTHER_KEY) {
            Spacer(modifier = Modifier.height(8.dp))
            GlassTextField(
                value = uiState.customSpecies,
                onValueChange = onCustomSpeciesChanged,
                label = "Andere soort (vrij invoerveld)",
                isError = uiState.customSpeciesError != null,
                supportingText = uiState.customSpeciesError,
            )
        }

        Spacer(modifier = Modifier.height(12.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = "Aantal exemplaren",
                color = colors.titleText,
                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                GlassOutlinedButton(
                    text = "−",
                    onClick = { onCountDelta(-1) },
                    enabled = uiState.individualCount > 1,
                    minHeight = GlassDimensions.MinTouchTarget,
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                )
                Text(
                    text = uiState.individualCount.toString(),
                    color = colors.titleText,
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold, fontSize = 18.sp),
                    textAlign = TextAlign.Center,
                    modifier = Modifier.width(36.dp),
                )
                GlassOutlinedButton(
                    text = "+",
                    onClick = { onCountDelta(1) },
                    enabled = uiState.individualCount < ObservationBehaviorCodes.MAX_INDIVIDUAL_COUNT,
                    minHeight = GlassDimensions.MinTouchTarget,
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                )
            }
        }

        Spacer(modifier = Modifier.height(12.dp))
        GlassSectionHeader(text = "Roeptype / gedrag")
        Spacer(modifier = Modifier.height(8.dp))
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            ObservationBehaviorCodes.behaviorOptions.forEach { option ->
                GlassChip(
                    text = option.label,
                    selected = uiState.behaviorCode == option.code,
                    onClick = { onBehaviorSelected(option.code) },
                )
            }
        }

        Spacer(modifier = Modifier.height(12.dp))
        val selectedTrigger = uiState.triggerPhaseOptions.firstOrNull {
            it.code.equals(uiState.triggerPhaseCode, ignoreCase = true)
        } ?: uiState.triggerPhaseOptions.firstOrNull()
        GlassDropdown(
            items = uiState.triggerPhaseOptions,
            selectedItem = selectedTrigger,
            onItemSelected = { onTriggerPhaseSelected(it.code) },
            itemLabel = { it.label },
            label = "Reactiefase",
        )

        Spacer(modifier = Modifier.height(10.dp))
        GlassTextField(
            value = uiState.responseLatencyText,
            onValueChange = onResponseLatencyChanged,
            label = "Latentietijd (seconden, optioneel)",
            isError = uiState.responseLatencyError != null,
            supportingText = uiState.responseLatencyError,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        )
    }
}

@Composable
internal fun ObservationWeatherNotesSection(
    uiState: ObservationManagerUiState,
    onTemperatureChanged: (String) -> Unit,
    onPrecipitationChanged: (String) -> Unit,
    onCloudCoverChanged: (String) -> Unit,
    onMoonPhaseChanged: (String) -> Unit,
    onWindChanged: (String) -> Unit,
    onWindBeaufortChanged: (String) -> Unit,
    onWindSpeedChanged: (String) -> Unit,
    onNotesChanged: (String) -> Unit,
) {
    GlassCard(modifier = Modifier.fillMaxWidth()) {
        GlassSectionHeader(text = "Weer & opmerkingen")
        Spacer(modifier = Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            GlassTextField(value = uiState.temperatureC, onValueChange = onTemperatureChanged, label = "Temperatuur (°C)", modifier = Modifier.weight(1f))
            GlassTextField(value = uiState.precipitation, onValueChange = onPrecipitationChanged, label = "Neerslag", modifier = Modifier.weight(1f))
        }
        Spacer(modifier = Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            GlassTextField(value = uiState.cloudCover, onValueChange = onCloudCoverChanged, label = "Bewolking", modifier = Modifier.weight(1f))
            GlassTextField(value = uiState.moonPhase, onValueChange = onMoonPhaseChanged, label = "Maanstand", modifier = Modifier.weight(1f))
        }
        Spacer(modifier = Modifier.height(8.dp))
        GlassTextField(value = uiState.wind, onValueChange = onWindChanged, label = "Wind")
        Spacer(modifier = Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            GlassTextField(
                value = uiState.windBeaufortText,
                onValueChange = onWindBeaufortChanged,
                label = "Windkracht (Bft 0–12)",
                isError = uiState.windBeaufortError != null,
                supportingText = uiState.windBeaufortError,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.weight(1f),
            )
            GlassTextField(
                value = uiState.windSpeedText,
                onValueChange = onWindSpeedChanged,
                label = "Windsnelheid (m/s)",
                isError = uiState.windSpeedError != null,
                supportingText = uiState.windSpeedError,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                modifier = Modifier.weight(1f),
            )
        }
        Spacer(modifier = Modifier.height(8.dp))
        GlassTextField(
            value = uiState.notes,
            onValueChange = onNotesChanged,
            label = "Opmerkingen",
            singleLine = false,
            minLines = 3,
        )
    }
}

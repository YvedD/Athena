package be.npmiddenkust.athena.feature.observations.editor

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import be.npmiddenkust.athena.designsystem.AthenaGlassTheme
import be.npmiddenkust.athena.designsystem.GlassChip
import be.npmiddenkust.athena.designsystem.GlassDimensions
import be.npmiddenkust.athena.designsystem.GlassOutlinedButton
import be.npmiddenkust.athena.designsystem.GlassSectionHeader
import be.npmiddenkust.athena.designsystem.GlassSubCard
import be.npmiddenkust.athena.designsystem.GlassTextField

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun EditorSimultaneousAndNotesSection(state: ManualObservationEditorState) {
    val colors = AthenaGlassTheme.colors

    if (state.linkablePartners.isNotEmpty()) {
        GlassSectionHeader(text = "Simultaan koppelen")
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

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = GlassDimensions.MinTouchTarget)
            .clickable { state.isSimultaneous = !state.isSimultaneous },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Checkbox(
            checked = state.isSimultaneous,
            onCheckedChange = { state.isSimultaneous = it },
            colors = CheckboxDefaults.colors(
                checkedColor = colors.cyanBright,
                uncheckedColor = colors.cyanStroke,
                checkmarkColor = colors.onPrimary,
            ),
        )
        Text(text = "Simultaan", color = colors.titleText, style = MaterialTheme.typography.bodyMedium)
    }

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

@Composable
internal fun EditorWeatherAndLocationSection(
    state: ManualObservationEditorState,
    onPickLocation: (() -> Unit)?,
    onDismiss: () -> Unit,
) {
    val colors = AthenaGlassTheme.colors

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

    if (onPickLocation != null) {
        GlassOutlinedButton(
            text = "Waarnemingslocatie op kaart kiezen",
            onClick = {
                if (state.applyFieldsToObservation(requireRound = false)) {
                    onDismiss()
                    onPickLocation()
                }
            },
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
        Text(text = "Kaartlocatie aanwezig", color = colors.titleText, style = MaterialTheme.typography.bodyMedium)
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

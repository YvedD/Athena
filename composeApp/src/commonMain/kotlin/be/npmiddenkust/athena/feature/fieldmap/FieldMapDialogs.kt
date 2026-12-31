package be.npmiddenkust.athena.feature.fieldmap

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import be.npmiddenkust.athena.data.ObservationEntity
import be.npmiddenkust.athena.designsystem.AthenaGlassTheme
import be.npmiddenkust.athena.designsystem.GlassBackdrops
import be.npmiddenkust.athena.designsystem.GlassChip
import be.npmiddenkust.athena.designsystem.GlassConfirmDialog
import be.npmiddenkust.athena.designsystem.GlassDestructiveButton
import be.npmiddenkust.athena.designsystem.GlassDimensions
import be.npmiddenkust.athena.designsystem.GlassDivider
import be.npmiddenkust.athena.designsystem.GlassFloatingDialog
import be.npmiddenkust.athena.designsystem.GlassIcons
import be.npmiddenkust.athena.designsystem.GlassOutlinedButton
import be.npmiddenkust.athena.designsystem.GlassPrimaryButton
import be.npmiddenkust.athena.designsystem.GlassSecondaryButton
import be.npmiddenkust.athena.designsystem.GlassSectionHeader
import be.npmiddenkust.athena.designsystem.GlassSubCard
import be.npmiddenkust.athena.designsystem.GlassTextField
import org.jetbrains.compose.resources.painterResource
import kotlin.math.roundToInt

/**
 * Centrale dialoog-host voor alle zwevende Glassmorph dialogen op [FieldMapScreen].
 */
@Composable
fun FieldMapDialogHost(
    dialogState: FieldMapDialogState,
    isProtocolActive: Boolean,
    onDismiss: () -> Unit,
    onOpenObservationManager: (String) -> Unit,
    onEditObservation: (ObservationEntity) -> Unit,
    onRequestDeleteObservation: (ObservationEntity) -> Unit,
    onConfirmDeleteObservation: () -> Unit,
    onConfirmSimultaneousPoint: (String, String) -> Unit,
    onRepickSimultaneousPoint: () -> Unit,
    onConfirmNewStationStart: () -> Unit,
    onSelectRound: (Int) -> Unit,
    onConfirmDiscardProtocol: () -> Unit,
) {
    when (dialogState) {
        FieldMapDialogState.None -> Unit

        is FieldMapDialogState.ObservationActions -> ObservationActionsDialog(
            observation = dialogState.observation,
            onOpenManager = { onOpenObservationManager(dialogState.observation.id) },
            onQuickEdit = { onEditObservation(dialogState.observation) },
            onDelete = { onRequestDeleteObservation(dialogState.observation) },
            onDismiss = onDismiss,
        )

        is FieldMapDialogState.ConfirmDeleteObservation -> GlassConfirmDialog(
            title = "Waarneming verwijderen?",
            message = "Wil je waarneming ${dialogState.observation.species.ifBlank { "Steenuil" }} " +
                "(${dialogState.observation.observationCode.ifBlank { "-" }}, " +
                "${dialogState.observation.observationTime.ifBlank { "-" }}) definitief verwijderen?",
            confirmText = "Verwijderen",
            destructive = true,
            onConfirm = onConfirmDeleteObservation,
            onDismiss = onDismiss,
        )

        is FieldMapDialogState.SimultaneousPointConfirm -> SimultaneousPointConfirmDialog(
            state = dialogState,
            isProtocolActive = isProtocolActive,
            onAccept = onConfirmSimultaneousPoint,
            onRepick = onRepickSimultaneousPoint,
        )

        is FieldMapDialogState.NewStationConfirm -> NewStationConfirmDialog(
            state = dialogState,
            onConfirm = onConfirmNewStationStart,
            onDismiss = onDismiss,
        )

        is FieldMapDialogState.SelectRound -> SelectRoundDialog(
            request = dialogState.request,
            onConfirmRound = onSelectRound,
            onDismiss = onDismiss,
        )

        is FieldMapDialogState.ConfirmDiscardProtocol -> GlassConfirmDialog(
            title = "Protocol sluiten zonder opslaan?",
            message = "Er is nog geen waarneming of nulwaarneming opgeslagen. Wil je dit " +
                "niet-afgeronde standplaatsbezoek verwijderen?",
            confirmText = "Verwijderen en sluiten",
            destructive = true,
            onConfirm = onConfirmDiscardProtocol,
            onDismiss = onDismiss,
        )

        is FieldMapDialogState.ProtocolInfo -> ProtocolInfoDialog(
            title = dialogState.title,
            message = dialogState.message,
            onDismiss = onDismiss,
        )

        FieldMapDialogState.CompassCalibrationHelp -> CompassCalibrationHelpDialog(onDismiss = onDismiss)

        FieldMapDialogState.VoiceInputHelp -> VoiceInputHelpDialog(onDismiss = onDismiss)
    }
}

@Composable
fun NewStationConfirmDialog(
    state: FieldMapDialogState.NewStationConfirm,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = AthenaGlassTheme.colors
    val isPlanned = state.regularAnchor.isPlannedStation
    val anchorTypeLabel = if (isPlanned) "Vooraf verkend afspeelpunt" else "Regulier afspeelpunt"
    val detailText = "$anchorTypeLabel (UTM ${state.regularAnchor.utmCode.ifBlank { "-" }} · " +
        "kwadrant ${state.regularAnchor.quadrant.ifBlank { "-" }}) ligt op " +
        "${state.distanceMeters.roundToInt()} m van uw huidige positie."

    GlassFloatingDialog(onDismissRequest = onDismiss) {
        Text(
            text = "Afwijkend afspeelpunt",
            color = colors.titleText,
            style = MaterialTheme.typography.titleLarge.copy(fontSize = 18.sp, fontWeight = FontWeight.Bold),
        )
        Spacer(modifier = Modifier.height(10.dp))
        Text(
            text = if (isPlanned) {
                "U bent niet precies op uw vooraf verkende afspeelpunt. Verder gaan en toch op deze locatie starten?"
            } else {
                "U bent niet precies op uw reguliere afspeelpunt. Verder gaan en een nieuw afspeelpunt maken?"
            },
            color = colors.titleText,
            style = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.sp, lineHeight = 20.sp),
        )
        Spacer(modifier = Modifier.height(12.dp))
        GlassSubCard(modifier = Modifier.fillMaxWidth()) {
            Text(
                text = detailText,
                color = colors.orange,
                style = MaterialTheme.typography.bodySmall.copy(
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    lineHeight = 18.sp,
                ),
            )
        }
        Spacer(modifier = Modifier.height(18.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End,
        ) {
            GlassSecondaryButton(
                text = "Annuleren",
                onClick = onDismiss,
                minHeight = GlassDimensions.MinTouchTarget,
            )
            Spacer(modifier = Modifier.width(10.dp))
            GlassPrimaryButton(
                text = "OK",
                onClick = onConfirm,
                minHeight = GlassDimensions.MinTouchTarget,
            )
        }
    }
}

@Composable
fun SelectRoundDialog(
    request: SelectRoundRequest,
    onConfirmRound: (Int) -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = AthenaGlassTheme.colors
    var selectedRound by remember(request) { mutableStateOf<Int?>(null) }
    val conflictDates = selectedRound?.let { round ->
        request.existingRoundDatesByRound[round].orEmpty().filter { it != request.surveyDate }
    }.orEmpty()

    GlassFloatingDialog(onDismissRequest = onDismiss) {
        Text(
            text = request.title.ifBlank { "Telronde kiezen" },
            color = colors.titleText,
            style = MaterialTheme.typography.titleLarge.copy(fontSize = 18.sp, fontWeight = FontWeight.Bold),
        )
        if (request.subtitle.isNotBlank()) {
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = request.subtitle,
                color = colors.subtitleText,
                style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp, lineHeight = 18.sp),
            )
        }
        Spacer(modifier = Modifier.height(14.dp))
        GlassSectionHeader(text = "Telronde (verplicht)")
        Spacer(modifier = Modifier.height(8.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                (1..3).forEach { round ->
                    GlassChip(
                        text = "Ronde $round",
                        selected = selectedRound == round,
                        onClick = { selectedRound = round },
                    )
                }
            }
            Image(
                painter = painterResource(
                    if (selectedRound != null) GlassIcons.RoundStatusOk else GlassIcons.RoundStatusMissing,
                ),
                contentDescription = if (selectedRound != null) "Telronde gekozen" else "Telronde ontbreekt",
                modifier = Modifier.size(30.dp),
            )
        }

        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = if (selectedRound != null) {
                "Ronde $selectedRound geselecteerd"
            } else {
                "Kies eerst een telronde om op te slaan"
            },
            color = if (selectedRound != null) colors.green else colors.red,
            style = MaterialTheme.typography.labelMedium.copy(fontSize = 12.sp, fontWeight = FontWeight.Bold),
        )

        if (conflictDates.isNotEmpty()) {
            Spacer(modifier = Modifier.height(8.dp))
            GlassSubCard(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = "Let op: voor UTM ${request.utmCode} is ronde $selectedRound ook al geregistreerd op " +
                        conflictDates.joinToString(", ") + ".",
                    color = colors.orange,
                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp, lineHeight = 17.sp),
                )
            }
        }

        Spacer(modifier = Modifier.height(16.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End,
        ) {
            GlassSecondaryButton(
                text = "Annuleren",
                onClick = onDismiss,
                minHeight = GlassDimensions.MinTouchTarget,
            )
            Spacer(modifier = Modifier.width(10.dp))
            GlassPrimaryButton(
                text = "Opslaan",
                enabled = selectedRound != null,
                onClick = { selectedRound?.let(onConfirmRound) },
                minHeight = GlassDimensions.MinTouchTarget,
            )
        }
    }
}

@Composable
fun SimultaneousPointConfirmDialog(
    state: FieldMapDialogState.SimultaneousPointConfirm,
    isProtocolActive: Boolean,
    onAccept: (String, String) -> Unit,
    onRepick: () -> Unit,
) {
    val colors = AthenaGlassTheme.colors
    val p = state.pendingPoint
    var timeHm by remember(p.exemplarIndex, p.tapMillis) { mutableStateOf(p.tapTimeHm) }
    var notes by remember(p.exemplarIndex, p.tapMillis) { mutableStateOf(p.templateNotes) }

    val locationLine = if (p.distanceMeters > 0.0) {
        "UTM ${p.utmCode} · kwadrant ${p.quadrant.ifBlank { "-" }} · " +
            "${p.headingDegrees.roundToInt()}° · ${p.distanceMeters.roundToInt()} m vanaf standplaats"
    } else {
        "UTM ${p.utmCode} · kwadrant ${p.quadrant.ifBlank { "-" }}"
    }
    val exactTimeLine = if (p.responseLatencySeconds >= 0) {
        "Exact tikmoment: ${p.tapExactTimeHms} · reactietijd ${p.responseLatencySeconds} s"
    } else {
        "Exact tikmoment: ${p.tapExactTimeHms}"
    }
    val acceptLabel = when {
        p.isLastExemplar && isProtocolActive -> "Bevestig laatste (${p.totalCount}/${p.totalCount}) → Protocol"
        p.isLastExemplar -> "Alle ${p.totalCount} exemplaren opslaan"
        else -> "Bevestig & prik ${p.exemplarIndex + 1}/${p.totalCount} op kaart"
    }

    GlassFloatingDialog(
        onDismissRequest = { if (!state.isSaving) onRepick() },
        dismissOnBackPress = !state.isSaving,
        dismissOnClickOutside = !state.isSaving,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 520.dp)
                .verticalScroll(rememberScrollState()),
        ) {
            Text(
                text = "Simultaan exemplaar ${p.exemplarIndex} van ${p.totalCount}",
                color = colors.titleText,
                style = MaterialTheme.typography.titleLarge.copy(fontSize = 19.sp, fontWeight = FontWeight.Bold),
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = p.species.ifBlank { FieldMapHelpers.SPECIES_LITTLE_OWL },
                color = colors.cyanBright,
                style = MaterialTheme.typography.labelLarge.copy(fontSize = 13.sp, fontWeight = FontWeight.Bold),
            )
            Spacer(modifier = Modifier.height(12.dp))
            GlassSubCard(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = locationLine,
                    color = colors.titleText,
                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp, lineHeight = 18.sp),
                )
            }
            Spacer(modifier = Modifier.height(12.dp))
            GlassTextField(
                value = timeHm,
                onValueChange = { timeHm = it },
                label = "Tijdstip waarneming (HH:mm)",
                isError = !state.timeError.isNullOrBlank(),
                supportingText = state.timeError,
                enabled = !state.isSaving,
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = exactTimeLine,
                color = colors.subtitleText,
                style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp),
            )
            Spacer(modifier = Modifier.height(12.dp))
            GlassTextField(
                value = notes,
                onValueChange = { notes = it },
                label = "Opmerking voor dit exemplaar (optioneel)",
                singleLine = false,
                minLines = 2,
                maxLines = 3,
                enabled = !state.isSaving,
            )
            Spacer(modifier = Modifier.height(16.dp))
            if (state.isSaving) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    CircularProgressIndicator(color = colors.cyanBright, modifier = Modifier.size(26.dp))
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(text = "Opslaan…", color = colors.titleText)
                }
            } else {
                GlassPrimaryButton(
                    text = acceptLabel,
                    onClick = { onAccept(timeHm, notes) },
                    minHeight = GlassDimensions.PreferredButtonHeight,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(modifier = Modifier.height(8.dp))
                GlassOutlinedButton(
                    text = "Opnieuw prikken",
                    onClick = onRepick,
                    minHeight = GlassDimensions.MinTouchTarget,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

@Composable
fun ProtocolInfoDialog(
    title: String,
    message: String,
    onDismiss: () -> Unit,
) {
    val colors = AthenaGlassTheme.colors
    GlassFloatingDialog(onDismissRequest = onDismiss) {
        Text(
            text = title,
            color = colors.titleText,
            style = MaterialTheme.typography.titleLarge.copy(fontSize = 18.sp, fontWeight = FontWeight.Bold),
        )
        Spacer(modifier = Modifier.height(10.dp))
        Text(
            text = message,
            color = colors.subtitleText,
            style = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.sp, lineHeight = 20.sp),
        )
        Spacer(modifier = Modifier.height(16.dp))
        GlassDivider()
        Spacer(modifier = Modifier.height(12.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            GlassPrimaryButton(
                text = "OK",
                onClick = onDismiss,
                minHeight = GlassDimensions.MinTouchTarget,
                contentPadding = PaddingValues(horizontal = 20.dp, vertical = 10.dp),
            )
        }
    }
}

@Composable
private fun ObservationActionsDialog(
    observation: ObservationEntity,
    onOpenManager: () -> Unit,
    onQuickEdit: () -> Unit,
    onDelete: () -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = AthenaGlassTheme.colors
    val header = "${observation.species.ifBlank { "Steenuil" }} · ${observation.observationCode.ifBlank { "-" }}"
    val sub = listOfNotNull(
        observation.observationTime.takeIf(String::isNotBlank),
        observation.utmCode.takeIf(String::isNotBlank)?.let { "UTM $it" },
        observation.utmQuadrant.takeIf(String::isNotBlank)?.let { "kw. $it" },
        observation.roundNumber.takeIf { it in 1..3 }?.let { "Ronde $it" },
    ).joinToString(" · ")

    GlassFloatingDialog(onDismissRequest = onDismiss) {
        Text(
            text = header,
            color = colors.titleText,
            style = MaterialTheme.typography.titleLarge.copy(fontSize = 18.sp, fontWeight = FontWeight.Bold),
        )
        if (sub.isNotBlank()) {
            Spacer(modifier = Modifier.height(4.dp))
            Text(text = sub, color = colors.cyanBright, style = MaterialTheme.typography.bodySmall)
        }
        Spacer(modifier = Modifier.height(14.dp))
        GlassPrimaryButton(
            text = "Openen in waarnemingsbeheer",
            onClick = onOpenManager,
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(modifier = Modifier.height(8.dp))
        GlassSecondaryButton(
            text = "Snel bewerken",
            onClick = onQuickEdit,
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(modifier = Modifier.height(8.dp))
        GlassDestructiveButton(
            text = "Verwijderen",
            onClick = onDelete,
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(modifier = Modifier.height(8.dp))
        GlassOutlinedButton(
            text = "Sluiten",
            onClick = onDismiss,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun CompassCalibrationHelpDialog(onDismiss: () -> Unit) {
    val colors = AthenaGlassTheme.colors
    GlassFloatingDialog(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 520.dp)
                .verticalScroll(rememberScrollState()),
        ) {
            Text(
                text = "Kompas kalibreren",
                color = colors.titleText,
                style = MaterialTheme.typography.titleLarge.copy(fontSize = 18.sp, fontWeight = FontWeight.Bold),
            )
            Spacer(modifier = Modifier.height(12.dp))
            Image(
                painter = painterResource(GlassBackdrops.SmartphoneGpsCalibration),
                contentDescription = "Illustratie van de 8-vormige beweging om het kompas te kalibreren",
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(160.dp),
            )
            Spacer(modifier = Modifier.height(12.dp))
            Text(
                text = "Sta liefst buiten, uit de buurt van auto's, metalen voorwerpen, magneten en luidsprekers.\n\n" +
                    "Houd je telefoon plat met het scherm naar boven en beweeg hem rustig drie keer in een grote 8-vorm. " +
                    "Kantel en draai hem daarna ook rustig in verschillende richtingen.\n\n" +
                    "Blijft de pijl onrustig? Herhaal dit op een andere plek. Sommige telefoons tonen ook zelf een kalibratie-instructie.",
                color = colors.subtitleText,
                style = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.sp, lineHeight = 20.sp),
            )
            Spacer(modifier = Modifier.height(16.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                GlassPrimaryButton(text = "Sluiten", onClick = onDismiss)
            }
        }
    }
}

@Composable
private fun VoiceInputHelpDialog(onDismiss: () -> Unit) {
    val colors = AthenaGlassTheme.colors
    GlassFloatingDialog(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 520.dp)
                .verticalScroll(rememberScrollState()),
        ) {
            Text(
                text = "Spraakinvoer gebruiken",
                color = colors.titleText,
                style = MaterialTheme.typography.titleLarge.copy(fontSize = 18.sp, fontWeight = FontWeight.Bold),
            )
            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = "Richt de bovenkant van je toestel naar de roepende uil en tik op de microfoonknop.\n\n" +
                    "Zodra ‘Luisteren…’ verschijnt en je een korte trilpuls voelt, is de kompasrichting vergrendeld. " +
                    "Je hoeft je toestel daarna niet meer omhoog te houden tijdens het uitspreken.\n\n" +
                    "Spreek de soort en de afstand uit (het woord ‘op’ is niet verplicht, ook telwoorden en windrichtingen werken). Voorbeelden:\n\n" +
                    "• Steenuil 80 meter\n" +
                    "• Bosuil op 150 meter\n" +
                    "• Steenuil noordoost 200 meter\n" +
                    "• Steenuil tachtig meter duet\n\n" +
                    "Geen soort genoemd? Dan kiest Athena automatisch Steenuil. Ook zonder afstand opent het formulier met je ingesproken tekst als notitie.",
                color = colors.subtitleText,
                style = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.sp, lineHeight = 20.sp),
            )
            Spacer(modifier = Modifier.height(16.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                GlassPrimaryButton(text = "Sluiten", onClick = onDismiss)
            }
        }
    }
}

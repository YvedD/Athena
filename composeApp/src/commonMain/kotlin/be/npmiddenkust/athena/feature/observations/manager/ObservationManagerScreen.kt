package be.npmiddenkust.athena.feature.observations.manager

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import be.npmiddenkust.athena.designsystem.AthenaGlassTheme
import be.npmiddenkust.athena.designsystem.GlassBackdropScaffold
import be.npmiddenkust.athena.designsystem.GlassBadgeStyle
import be.npmiddenkust.athena.designsystem.GlassConfirmDialog
import be.npmiddenkust.athena.designsystem.GlassDestructiveButton
import be.npmiddenkust.athena.designsystem.GlassDimensions
import be.npmiddenkust.athena.designsystem.GlassDivider
import be.npmiddenkust.athena.designsystem.GlassPrimaryButton
import be.npmiddenkust.athena.designsystem.GlassProgressDialog
import be.npmiddenkust.athena.designsystem.GlassScrimStrength
import be.npmiddenkust.athena.designsystem.GlassScreenHeader

@Composable
fun ObservationManagerScreen(
    uiState: ObservationManagerUiState,
    onBackClick: () -> Unit,
    onObservationCodeChanged: (String) -> Unit,
    onStationOutcomeSelected: (String) -> Unit,
    onPlaybackDurationChanged: (String) -> Unit,
    onOpenDatePicker: () -> Unit,
    onDismissDatePicker: () -> Unit,
    onDatePicked: (Int, Int, Int) -> Unit,
    onOpenTimePicker: () -> Unit,
    onDismissTimePicker: () -> Unit,
    onTimePicked: (Int, Int) -> Unit,
    onRoundSelected: (Int) -> Unit,
    onSpeciesChipSelected: (String) -> Unit,
    onCustomSpeciesChanged: (String) -> Unit,
    onBehaviorSelected: (String) -> Unit,
    onCountDelta: (Int) -> Unit,
    onTriggerPhaseSelected: (String) -> Unit,
    onResponseLatencyChanged: (String) -> Unit,
    onHasTargetLocationChanged: (Boolean) -> Unit,
    onToggleManualOwlCoords: () -> Unit,
    onOwlLatChanged: (String) -> Unit,
    onOwlLonChanged: (String) -> Unit,
    onRepositionOwlsClick: () -> Unit,
    onToggleManualStationCoords: () -> Unit,
    onStationLatChanged: (String) -> Unit,
    onStationLonChanged: (String) -> Unit,
    onRepositionStationClick: () -> Unit,
    onRelatedOwlClick: (String) -> Unit,
    onSimultaneousCheckedChanged: (Boolean) -> Unit,
    onSimultaneousPartnerToggle: (String) -> Unit,
    onTemperatureChanged: (String) -> Unit,
    onPrecipitationChanged: (String) -> Unit,
    onCloudCoverChanged: (String) -> Unit,
    onMoonPhaseChanged: (String) -> Unit,
    onWindChanged: (String) -> Unit,
    onWindBeaufortChanged: (String) -> Unit,
    onWindSpeedChanged: (String) -> Unit,
    onNotesChanged: (String) -> Unit,
    onDeleteClick: () -> Unit,
    onSaveClick: () -> Unit,
    onConfirmDialogAccepted: () -> Unit,
    onDismissConfirmDialog: () -> Unit,
) {
    val colors = AthenaGlassTheme.colors
    val isTablet = AthenaGlassTheme.isTabletLayout

    GlassBackdropScaffold(
        scrimStrength = GlassScrimStrength.STRONG,
        maxContentWidth = GlassDimensions.TabletFormMaxWidth,
        header = {
            GlassScreenHeader(
                title = uiState.headerTitle,
                subtitle = uiState.headerSubtitle.ifBlank { null },
                onBackClick = onBackClick,
                badgeText = uiState.headerBadgeText.ifBlank { null },
                badgeStyle = GlassBadgeStyle.IMPROVED,
            )
        },
        bottomBar = {
            if (!uiState.isLoading) {
                Column(
                    modifier = Modifier.fillMaxWidth().background(colors.subcardBg),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    GlassDivider()
                    Row(
                        modifier = Modifier
                            .then(
                                if (isTablet) {
                                    Modifier.widthIn(max = GlassDimensions.TabletFormMaxWidth)
                                } else {
                                    Modifier
                                },
                            )
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        GlassDestructiveButton(
                            text = "Verwijderen",
                            onClick = onDeleteClick,
                            enabled = !uiState.isSavingOrDeleting,
                            modifier = Modifier.weight(0.42f),
                        )
                        GlassPrimaryButton(
                            text = "Wijzigingen opslaan",
                            onClick = onSaveClick,
                            enabled = !uiState.isSavingOrDeleting,
                            modifier = Modifier.weight(0.58f),
                        )
                    }
                }
            }
        },
    ) {
        if (uiState.isLoading) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = colors.cyanBright)
            }
        } else if (isTablet) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 16.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                    verticalAlignment = Alignment.Top,
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        ObservationIdentitySection(
                            uiState = uiState,
                            onObservationCodeChanged = onObservationCodeChanged,
                            onStationOutcomeSelected = onStationOutcomeSelected,
                            onPlaybackDurationChanged = onPlaybackDurationChanged,
                            onOpenDatePicker = onOpenDatePicker,
                            onOpenTimePicker = onOpenTimePicker,
                            onRoundSelected = onRoundSelected,
                        )

                        if (uiState.mode == ObservationRecordMode.OBSERVATION) {
                            ObservationSpeciesBehaviorSection(
                                uiState = uiState,
                                onSpeciesChipSelected = onSpeciesChipSelected,
                                onCustomSpeciesChanged = onCustomSpeciesChanged,
                                onBehaviorSelected = onBehaviorSelected,
                                onCountDelta = onCountDelta,
                                onTriggerPhaseSelected = onTriggerPhaseSelected,
                                onResponseLatencyChanged = onResponseLatencyChanged,
                            )
                        } else {
                            ObservationWeatherNotesSection(
                                uiState = uiState,
                                onTemperatureChanged = onTemperatureChanged,
                                onPrecipitationChanged = onPrecipitationChanged,
                                onCloudCoverChanged = onCloudCoverChanged,
                                onMoonPhaseChanged = onMoonPhaseChanged,
                                onWindChanged = onWindChanged,
                                onWindBeaufortChanged = onWindBeaufortChanged,
                                onWindSpeedChanged = onWindSpeedChanged,
                                onNotesChanged = onNotesChanged,
                            )
                        }
                    }

                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        ObservationLocationSection(
                            uiState = uiState,
                            onHasTargetLocationChanged = onHasTargetLocationChanged,
                            onToggleManualOwlCoords = onToggleManualOwlCoords,
                            onOwlLatChanged = onOwlLatChanged,
                            onOwlLonChanged = onOwlLonChanged,
                            onRepositionOwlsClick = onRepositionOwlsClick,
                            onToggleManualStationCoords = onToggleManualStationCoords,
                            onStationLatChanged = onStationLatChanged,
                            onStationLonChanged = onStationLonChanged,
                            onRepositionStationClick = onRepositionStationClick,
                        )

                        if (uiState.mode == ObservationRecordMode.OBSERVATION) {
                            SimultaneousPartnersSection(
                                relatedOwls = uiState.relatedOwls,
                                isSimultaneousChecked = uiState.isSimultaneousChecked,
                                partners = uiState.simultaneousPartners,
                                onRelatedOwlClick = onRelatedOwlClick,
                                onSimultaneousCheckedChanged = onSimultaneousCheckedChanged,
                                onPartnerToggle = onSimultaneousPartnerToggle,
                            )

                            ObservationWeatherNotesSection(
                                uiState = uiState,
                                onTemperatureChanged = onTemperatureChanged,
                                onPrecipitationChanged = onPrecipitationChanged,
                                onCloudCoverChanged = onCloudCoverChanged,
                                onMoonPhaseChanged = onMoonPhaseChanged,
                                onWindChanged = onWindChanged,
                                onWindBeaufortChanged = onWindBeaufortChanged,
                                onWindSpeedChanged = onWindSpeedChanged,
                                onNotesChanged = onNotesChanged,
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                ObservationIdentitySection(
                    uiState = uiState,
                    onObservationCodeChanged = onObservationCodeChanged,
                    onStationOutcomeSelected = onStationOutcomeSelected,
                    onPlaybackDurationChanged = onPlaybackDurationChanged,
                    onOpenDatePicker = onOpenDatePicker,
                    onOpenTimePicker = onOpenTimePicker,
                    onRoundSelected = onRoundSelected,
                )

                if (uiState.mode == ObservationRecordMode.OBSERVATION) {
                    ObservationSpeciesBehaviorSection(
                        uiState = uiState,
                        onSpeciesChipSelected = onSpeciesChipSelected,
                        onCustomSpeciesChanged = onCustomSpeciesChanged,
                        onBehaviorSelected = onBehaviorSelected,
                        onCountDelta = onCountDelta,
                        onTriggerPhaseSelected = onTriggerPhaseSelected,
                        onResponseLatencyChanged = onResponseLatencyChanged,
                    )
                }

                ObservationLocationSection(
                    uiState = uiState,
                    onHasTargetLocationChanged = onHasTargetLocationChanged,
                    onToggleManualOwlCoords = onToggleManualOwlCoords,
                    onOwlLatChanged = onOwlLatChanged,
                    onOwlLonChanged = onOwlLonChanged,
                    onRepositionOwlsClick = onRepositionOwlsClick,
                    onToggleManualStationCoords = onToggleManualStationCoords,
                    onStationLatChanged = onStationLatChanged,
                    onStationLonChanged = onStationLonChanged,
                    onRepositionStationClick = onRepositionStationClick,
                )

                if (uiState.mode == ObservationRecordMode.OBSERVATION) {
                    SimultaneousPartnersSection(
                        relatedOwls = uiState.relatedOwls,
                        isSimultaneousChecked = uiState.isSimultaneousChecked,
                        partners = uiState.simultaneousPartners,
                        onRelatedOwlClick = onRelatedOwlClick,
                        onSimultaneousCheckedChanged = onSimultaneousCheckedChanged,
                        onPartnerToggle = onSimultaneousPartnerToggle,
                    )
                }

                ObservationWeatherNotesSection(
                    uiState = uiState,
                    onTemperatureChanged = onTemperatureChanged,
                    onPrecipitationChanged = onPrecipitationChanged,
                    onCloudCoverChanged = onCloudCoverChanged,
                    onMoonPhaseChanged = onMoonPhaseChanged,
                    onWindChanged = onWindChanged,
                    onWindBeaufortChanged = onWindBeaufortChanged,
                    onWindSpeedChanged = onWindSpeedChanged,
                    onNotesChanged = onNotesChanged,
                )

                Spacer(modifier = Modifier.height(8.dp))
            }
        }
    }

    if (uiState.showDatePicker) {
        GlassDatePickerDialog(
            initialYear = uiState.year,
            initialMonth = uiState.month,
            initialDay = uiState.day,
            onDateSelected = onDatePicked,
            onDismiss = onDismissDatePicker,
        )
    }
    if (uiState.showTimePicker) {
        GlassTimePickerDialog(
            initialHour = uiState.hour,
            initialMinute = uiState.minute,
            onTimeSelected = onTimePicked,
            onDismiss = onDismissTimePicker,
        )
    }
    uiState.confirmDialog?.let { dialog ->
        when (dialog) {
            ManagerConfirmDialogState.DiscardChanges -> GlassConfirmDialog(
                title = "Wijzigingen verwerpen?",
                message = "Je hebt onopgeslagen wijzigingen. Wil je dit scherm sluiten zonder op te slaan?",
                confirmText = "Verwerpen",
                destructive = true,
                onConfirm = onConfirmDialogAccepted,
                onDismiss = onDismissConfirmDialog,
            )
            is ManagerConfirmDialogState.UnsavedBeforeMap -> GlassConfirmDialog(
                title = "Onopgeslagen wijzigingen",
                message = "Je hebt nog niet-opgeslagen wijzigingen in dit formulier. Eerst opslaan en daarna de kaart openen?",
                confirmText = "Opslaan & kaart openen",
                destructive = false,
                onConfirm = onConfirmDialogAccepted,
                onDismiss = onDismissConfirmDialog,
            )
            is ManagerConfirmDialogState.DeleteRecord -> GlassConfirmDialog(
                title = dialog.title,
                message = dialog.message,
                confirmText = "Verwijderen",
                destructive = true,
                onConfirm = onConfirmDialogAccepted,
                onDismiss = onDismissConfirmDialog,
            )
        }
    }
    uiState.progressMessage?.let { msg -> GlassProgressDialog(message = msg) }
}

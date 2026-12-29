package be.npmiddenkust.athena.feature.observations.editor

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import be.npmiddenkust.athena.data.ObservationEntity
import be.npmiddenkust.athena.designsystem.AthenaGlassTheme
import be.npmiddenkust.athena.designsystem.GlassBackdropScaffold
import be.npmiddenkust.athena.designsystem.GlassBadgeStyle
import be.npmiddenkust.athena.designsystem.GlassDimensions
import be.npmiddenkust.athena.designsystem.GlassDivider
import be.npmiddenkust.athena.designsystem.GlassOutlinedButton
import be.npmiddenkust.athena.designsystem.GlassPrimaryButton
import be.npmiddenkust.athena.designsystem.GlassProgressDialog
import be.npmiddenkust.athena.designsystem.GlassScrimStrength
import be.npmiddenkust.athena.designsystem.GlassScreenHeader
import kotlinx.coroutines.launch

/**
 * Volledig Glassmorph waarnemingsscherm voor het registreren of bewerken van een veldwaarneming
 * tijdens een protocoltelling of rechtstreeks vanaf de Veldkaart.
 *
 * Bevat onderaan een vaste bevestigingsbalk:
 * - Bij een enkelvoudige waarneming wordt opgeslagen en keert de app terug naar het protocolscherm.
 * - Wanneer `[x] Simultaan` aangevinkt is, vraagt het scherm het exacte aantal exemplaren op en
 *   start na bevestiging de stapsgewijze prikflow op de Veldkaart voor elk afzonderlijk exemplaar.
 */
@Composable
fun ManualObservationEditorScreen(
    observation: ObservationEntity,
    title: String = "Waarneming registreren",
    headerSubtitle: String? = null,
    isProtocolObservation: Boolean = false,
    hasExplicitTargetPin: Boolean = observation.hasCoordinates,
    fetchWeatherAutomatically: Boolean = false,
    recentVisitObservations: List<ObservationEntity> = emptyList(),
    stationUtmCode: String = "",
    currentSurveyDate: String = "",
    existingRoundDatesByRound: Map<Int, List<String>> = emptyMap(),
    includeNightVisionScrim: Boolean = false,
    onPickLocation: ((ObservationEntity) -> Unit)? = null,
    onStartMultiSimultaneousPlacement: ((ObservationEntity, Int, Boolean) -> Unit)? = null,
    onSave: (ObservationEntity, List<String>, (Result<Unit>) -> Unit) -> Unit,
    onCancel: () -> Unit,
) {
    val colors = AthenaGlassTheme.colors
    val isTablet = AthenaGlassTheme.isTabletLayout
    val scope = rememberCoroutineScope()
    val state = remember(observation.id, observation.latitude, observation.longitude, observation.hasCoordinates) {
        ManualObservationEditorState(
            observation = observation,
            title = title,
            stationUtmCode = stationUtmCode,
            currentSurveyDate = currentSurveyDate,
            existingRoundDatesByRound = existingRoundDatesByRound,
            recentVisitObservations = recentVisitObservations,
            hasPickLocationAction = onPickLocation != null,
            hasMultiSimultaneousAction = onStartMultiSimultaneousPlacement != null,
            isProtocolObservation = isProtocolObservation,
            hasExplicitTargetPin = hasExplicitTargetPin,
            scope = scope,
        )
    }

    LaunchedEffect(observation.id, fetchWeatherAutomatically) {
        if (fetchWeatherAutomatically && observation.hasObserverCoordinates) {
            state.fetchWeather(overwriteExisting = false)
        }
    }

    val resolvedSubtitle = headerSubtitle?.takeIf(String::isNotBlank)
        ?: stationUtmCode.takeIf(String::isNotBlank)?.let { "Standplaats · UTM $it" }

    GlassBackdropScaffold(
        scrimStrength = GlassScrimStrength.STRONG,
        maxContentWidth = GlassDimensions.TabletFormMaxWidth,
        includeNightVisionScrim = includeNightVisionScrim,
        header = {
            GlassScreenHeader(
                title = state.title,
                subtitle = resolvedSubtitle,
                onBackClick = { if (!state.isSaving) onCancel() },
                backLabel = if (isProtocolObservation) "Protocol" else "Terug",
                badgeText = state.observationCode.trim().takeIf(String::isNotBlank),
                badgeStyle = GlassBadgeStyle.IMPROVED,
            )
        },
        bottomBar = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(colors.subcardBg),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                GlassDivider()
                Column(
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
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    state.saveStatus?.let { status ->
                        Text(
                            text = status,
                            color = colors.red,
                            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold),
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        GlassOutlinedButton(
                            text = "Annuleren",
                            onClick = onCancel,
                            enabled = !state.isSaving,
                            minHeight = GlassDimensions.PreferredButtonHeight,
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                            modifier = Modifier.weight(0.34f),
                        )
                        GlassPrimaryButton(
                            text = state.positiveButtonLabel,
                            enabled = !state.isSaving,
                            minHeight = GlassDimensions.PreferredButtonHeight,
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                            modifier = Modifier.weight(0.66f),
                            onClick = {
                                scope.launch {
                                    state.isSaving = true
                                    state.awaitInFlightWeatherBeforeSave()
                                    if (!state.applyFieldsToObservation(requireRound = true)) {
                                        state.isSaving = false
                                        return@launch
                                    }
                                    if (onStartMultiSimultaneousPlacement != null &&
                                        state.isMultiSimultaneousAvailable &&
                                        state.multiSimultaneousSplitEnabled
                                    ) {
                                        observation.simultaneous = true
                                        val includeFirstAsPlaced = !state.shouldPinFromFirstExemplar
                                        state.isSaving = false
                                        onStartMultiSimultaneousPlacement(
                                            observation,
                                            state.individualCount,
                                            includeFirstAsPlaced,
                                        )
                                        return@launch
                                    }
                                    onSave(observation, state.selectedPartnerIds.toList()) { result ->
                                        state.isSaving = false
                                        result.fold(
                                            onSuccess = { /* ViewModel sluit het scherm en keert terug naar protocol */ },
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
            }
        },
    ) {
        if (isTablet) {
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
                        EditorIdentityAndRoundCard(state = state)
                        EditorSpeciesAndBehaviorCard(state = state)
                        EditorSimultaneousCard(state = state)
                    }
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        EditorDirectionAndNotesCard(state = state)
                        EditorWeatherCard(state = state)
                        EditorLocationCard(
                            state = state,
                            onPickLocation = onPickLocation?.let { cb -> { cb(observation) } },
                        )
                    }
                }
                Spacer(modifier = Modifier.height(16.dp))
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 12.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                EditorIdentityAndRoundCard(state = state)
                EditorSpeciesAndBehaviorCard(state = state)
                EditorSimultaneousCard(state = state)
                EditorDirectionAndNotesCard(state = state)
                EditorWeatherCard(state = state)
                EditorLocationCard(
                    state = state,
                    onPickLocation = onPickLocation?.let { cb -> { cb(observation) } },
                )
                Spacer(modifier = Modifier.height(12.dp))
            }
        }
    }

    if (state.isSaving) {
        GlassProgressDialog(message = "Waarneming opslaan…")
    }
}

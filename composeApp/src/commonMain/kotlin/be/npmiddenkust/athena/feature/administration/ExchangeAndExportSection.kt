package be.npmiddenkust.athena.feature.administration

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import be.npmiddenkust.athena.ExportScope
import be.npmiddenkust.athena.SurveyExportFormat
import be.npmiddenkust.athena.designsystem.AthenaGlassTheme
import be.npmiddenkust.athena.designsystem.GlassCard
import be.npmiddenkust.athena.designsystem.GlassChip
import be.npmiddenkust.athena.designsystem.GlassDropdown
import be.npmiddenkust.athena.designsystem.GlassOutlinedButton
import be.npmiddenkust.athena.designsystem.GlassPrimaryButton
import be.npmiddenkust.athena.designsystem.GlassSecondaryButton
import be.npmiddenkust.athena.designsystem.GlassSectionHeader
import be.npmiddenkust.athena.designsystem.GlassSubCard

/**
 * Kaarten 2 en 3 op het Administratiescherm:
 * - Uitwisselingspakket per e-mail / `.json` met scope, jaar-dropdown, ronde- & UTM-chips en live tellers.
 * - Wetenschappelijke export (CSV & GeoJSON) van de eigen lokale dataset.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ExchangeAndExportSection(
    uiState: AdministrationUiState,
    controlsEnabled: Boolean,
    onScopeSelected: (ExportScope) -> Unit,
    onYearSelected: (Int?) -> Unit,
    onToggleRound: (Int) -> Unit,
    onToggleUtm: (String) -> Unit,
    onEmailClick: () -> Unit,
    onSaveExchangeJsonClick: () -> Unit,
    onExportScientificClick: (SurveyExportFormat) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = AthenaGlassTheme.colors
    val stats = uiState.previewStats
    val selectedYearOption = uiState.yearOptions.firstOrNull { it.year == uiState.selectedYear }
        ?: uiState.yearOptions.firstOrNull()

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        // KAART 2: Gegevens doorsturen per e-mail / JSON
        GlassCard(modifier = Modifier.fillMaxWidth()) {
            GlassSectionHeader(text = AdministrationStrings.CARD_EXCHANGE_TITLE)
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = if (uiState.isPersistedCoordinator) {
                    AdministrationStrings.CARD_EXCHANGE_SUBTITLE_COORDINATOR
                } else {
                    AdministrationStrings.CARD_EXCHANGE_SUBTITLE_OBSERVER
                },
                color = colors.subtitleText,
                style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.sp),
            )

            Spacer(modifier = Modifier.height(12.dp))
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                GlassChip(
                    text = AdministrationStrings.SCOPE_FULL,
                    selected = uiState.selectedScope == ExportScope.FULL,
                    onClick = { onScopeSelected(ExportScope.FULL) },
                    enabled = controlsEnabled,
                )
                GlassChip(
                    text = AdministrationStrings.SCOPE_PARTIAL,
                    selected = uiState.selectedScope == ExportScope.PARTIAL,
                    onClick = { onScopeSelected(ExportScope.PARTIAL) },
                    enabled = controlsEnabled,
                )
            }

            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = if (uiState.selectedScope == ExportScope.PARTIAL) {
                    AdministrationStrings.SCOPE_PARTIAL_EXPLANATION
                } else {
                    AdministrationStrings.SCOPE_FULL_EXPLANATION
                },
                color = colors.subtitleText,
                style = MaterialTheme.typography.bodySmall,
            )

            if (uiState.selectedScope == ExportScope.PARTIAL) {
                Spacer(modifier = Modifier.height(12.dp))
                GlassSubCard(modifier = Modifier.fillMaxWidth()) {
                    GlassDropdown(
                        items = uiState.yearOptions,
                        selectedItem = selectedYearOption,
                        onItemSelected = { option -> onYearSelected(option.year) },
                        itemLabel = { it.label },
                        label = AdministrationStrings.FILTER_YEAR_LABEL,
                        enabled = controlsEnabled,
                    )

                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = AdministrationStrings.FILTER_ROUNDS_LABEL,
                        color = colors.subtitleText,
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        uiState.availableRounds.forEach { roundNumber ->
                            GlassChip(
                                text = "R$roundNumber",
                                selected = roundNumber in uiState.selectedRounds,
                                onClick = { onToggleRound(roundNumber) },
                                enabled = controlsEnabled,
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = AdministrationStrings.FILTER_UTMS_LABEL,
                        color = colors.subtitleText,
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    if (uiState.availableUtmCodes.isEmpty()) {
                        Text(
                            text = AdministrationStrings.FILTER_UTMS_EMPTY,
                            color = colors.subtitleText,
                            style = MaterialTheme.typography.bodySmall,
                        )
                    } else {
                        FlowRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            uiState.availableUtmCodes.forEach { utmCode ->
                                GlassChip(
                                    text = utmCode,
                                    selected = utmCode in uiState.selectedUtmCodes,
                                    onClick = { onToggleUtm(utmCode) },
                                    enabled = controlsEnabled,
                                )
                            }
                        }
                    }
                }
            }

            // Live selectie-preview
            Spacer(modifier = Modifier.height(12.dp))
            GlassSubCard(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = AdministrationStrings.liveSummary(
                        obs = stats.observationCount,
                        visits = stats.stationVisitCount,
                        links = stats.simultaneousLinkCount,
                        utms = stats.countedUtmCodes.size,
                    ),
                    color = colors.titleText,
                    style = MaterialTheme.typography.bodyMedium.copy(
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                    ),
                )
                if (stats.countedUtmCodes.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = AdministrationStrings.liveUtms(
                            stats.countedUtmCodes.sorted().joinToString(", "),
                        ),
                        color = colors.subtitleText,
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))
            GlassPrimaryButton(
                text = uiState.emailButtonLabel,
                onClick = onEmailClick,
                enabled = controlsEnabled,
                minHeight = 52.dp,
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(modifier = Modifier.height(10.dp))
            GlassSecondaryButton(
                text = AdministrationStrings.SAVE_EXCHANGE_JSON_BUTTON,
                onClick = onSaveExchangeJsonClick,
                enabled = controlsEnabled,
                modifier = Modifier.fillMaxWidth(),
            )
        }

        // KAART 3: Wetenschappelijke export (CSV & GeoJSON)
        GlassCard(modifier = Modifier.fillMaxWidth()) {
            GlassSectionHeader(text = AdministrationStrings.CARD_SCIENTIFIC_EXPORT_TITLE)
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = AdministrationStrings.CARD_SCIENTIFIC_EXPORT_SUBTITLE,
                color = colors.subtitleText,
                style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.sp),
            )
            Spacer(modifier = Modifier.height(12.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                GlassOutlinedButton(
                    text = AdministrationStrings.EXPORT_CSV_BUTTON,
                    onClick = { onExportScientificClick(SurveyExportFormat.CSV) },
                    enabled = controlsEnabled,
                    modifier = Modifier.weight(1f),
                )
                GlassOutlinedButton(
                    text = AdministrationStrings.EXPORT_GEOJSON_BUTTON,
                    onClick = { onExportScientificClick(SurveyExportFormat.GEOJSON) },
                    enabled = controlsEnabled,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

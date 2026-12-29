package be.npmiddenkust.athena.feature.observations.manager

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import be.npmiddenkust.athena.designsystem.AthenaGlassTheme
import be.npmiddenkust.athena.designsystem.GlassCard
import be.npmiddenkust.athena.designsystem.GlassOutlinedButton
import be.npmiddenkust.athena.designsystem.GlassSectionHeader
import be.npmiddenkust.athena.designsystem.GlassSubCard
import be.npmiddenkust.athena.designsystem.GlassTextField

@Composable
fun ObservationLocationSection(
    uiState: ObservationManagerUiState,
    onHasTargetLocationChanged: (Boolean) -> Unit,
    onToggleManualOwlCoords: () -> Unit,
    onOwlLatChanged: (String) -> Unit,
    onOwlLonChanged: (String) -> Unit,
    onRepositionOwlsClick: () -> Unit,
    onToggleManualStationCoords: () -> Unit,
    onStationLatChanged: (String) -> Unit,
    onStationLonChanged: (String) -> Unit,
    onRepositionStationClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = AthenaGlassTheme.colors

    GlassCard(modifier = modifier.fillMaxWidth()) {
        GlassSectionHeader(text = "Locaties & kaart")
        Spacer(modifier = Modifier.height(10.dp))

        if (uiState.mode == ObservationRecordMode.OBSERVATION) {
            GlassSubCard(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = "Roepend exemplaar (uil)",
                        color = colors.titleText,
                        style = MaterialTheme.typography.titleSmall.copy(
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.sp,
                        ),
                        modifier = Modifier.weight(1f),
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = "Heeft locatie",
                            color = colors.subtitleText,
                            style = MaterialTheme.typography.labelMedium,
                        )
                        Switch(
                            checked = uiState.hasTargetLocation,
                            onCheckedChange = onHasTargetLocationChanged,
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = colors.white,
                                checkedTrackColor = colors.cyanBright,
                                uncheckedThumbColor = colors.subtitleText,
                                uncheckedTrackColor = colors.subcardBg,
                                uncheckedBorderColor = colors.cyanStroke,
                            ),
                        )
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = uiState.owlLocationSummary,
                    color = colors.subtitleText,
                    style = MaterialTheme.typography.bodySmall.copy(lineHeight = 18.sp),
                )

                Spacer(modifier = Modifier.height(10.dp))
                GlassOutlinedButton(
                    text = "Roepend(e) exempla(a)r(en) verplaatsen op kaart",
                    onClick = onRepositionOwlsClick,
                    modifier = Modifier.fillMaxWidth(),
                )

                Spacer(modifier = Modifier.height(8.dp))
                GlassOutlinedButton(
                    text = if (uiState.isManualOwlCoordsExpanded) {
                        "Handmatige coördinaten verbergen"
                    } else {
                        "Handmatige coördinaten invoeren"
                    },
                    onClick = onToggleManualOwlCoords,
                    enabled = uiState.hasTargetLocation,
                    modifier = Modifier.fillMaxWidth(),
                )

                if (uiState.isManualOwlCoordsExpanded && uiState.hasTargetLocation) {
                    Spacer(modifier = Modifier.height(10.dp))
                    CoordinateInputRow(
                        latValue = uiState.owlLatText,
                        lonValue = uiState.owlLonText,
                        onLatChanged = onOwlLatChanged,
                        onLonChanged = onOwlLonChanged,
                        errorText = uiState.owlCoordError,
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))
        }

        GlassSubCard(modifier = Modifier.fillMaxWidth()) {
            Text(
                text = "Afspeelplaats (standplaats)",
                color = colors.titleText,
                style = MaterialTheme.typography.titleSmall.copy(
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp,
                ),
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = uiState.stationLocationSummary,
                color = colors.subtitleText,
                style = MaterialTheme.typography.bodySmall.copy(lineHeight = 18.sp),
            )

            Spacer(modifier = Modifier.height(10.dp))
            GlassOutlinedButton(
                text = "Afspeelplaats wijzigen op kaart",
                onClick = onRepositionStationClick,
                modifier = Modifier.fillMaxWidth(),
            )

            Spacer(modifier = Modifier.height(8.dp))
            GlassOutlinedButton(
                text = if (uiState.isManualStationCoordsExpanded) {
                    "Standplaatscoördinaten verbergen"
                } else {
                    "Handmatige standplaatscoördinaten"
                },
                onClick = onToggleManualStationCoords,
                modifier = Modifier.fillMaxWidth(),
            )

            if (uiState.isManualStationCoordsExpanded) {
                Spacer(modifier = Modifier.height(10.dp))
                CoordinateInputRow(
                    latValue = uiState.stationLatText,
                    lonValue = uiState.stationLonText,
                    onLatChanged = onStationLatChanged,
                    onLonChanged = onStationLonChanged,
                    errorText = uiState.stationCoordError,
                )
            }
        }
    }
}

@Composable
private fun CoordinateInputRow(
    latValue: String,
    lonValue: String,
    onLatChanged: (String) -> Unit,
    onLonChanged: (String) -> Unit,
    errorText: String?,
) {
    val colors = AthenaGlassTheme.colors
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            GlassTextField(
                value = latValue,
                onValueChange = onLatChanged,
                label = "Breedtegraad",
                isError = errorText != null,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                modifier = Modifier.weight(1f),
            )
            GlassTextField(
                value = lonValue,
                onValueChange = onLonChanged,
                label = "Lengtegraad",
                isError = errorText != null,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                modifier = Modifier.weight(1f),
            )
        }
        if (!errorText.isNullOrBlank()) {
            Text(
                text = errorText,
                color = colors.red,
                style = MaterialTheme.typography.labelSmall,
            )
        }
    }
}

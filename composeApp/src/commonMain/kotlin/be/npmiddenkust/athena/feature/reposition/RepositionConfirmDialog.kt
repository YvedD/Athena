package be.npmiddenkust.athena.feature.reposition

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import be.npmiddenkust.athena.designsystem.AthenaGlassTheme
import be.npmiddenkust.athena.designsystem.GlassBadge
import be.npmiddenkust.athena.designsystem.GlassBadgeStyle
import be.npmiddenkust.athena.designsystem.GlassDimensions
import be.npmiddenkust.athena.designsystem.GlassDivider
import be.npmiddenkust.athena.designsystem.GlassFloatingDialog
import be.npmiddenkust.athena.designsystem.GlassOutlinedButton
import be.npmiddenkust.athena.designsystem.GlassPrimaryButton
import be.npmiddenkust.athena.designsystem.GlassSectionHeader
import be.npmiddenkust.athena.designsystem.GlassSubCard

/**
 * Stap 2 van de verplichte dubbele bevestiging (vervangt `dialog_reposition_confirm.xml`):
 * zwevende Glassmorph-dialoog met alle oude vs. nieuwe posities, verschuiving in meters,
 * live herberekeningsmelding voor simultane pijlen en optionele scope-keuze voor afspeelplaats.
 */
@Composable
fun RepositionConfirmDialog(
    summary: RepositionSummary,
    applyToAllStationRecords: Boolean,
    onStationScopeChanged: (Boolean) -> Unit,
    onApplyClick: () -> Unit,
    onBackToMapClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = AthenaGlassTheme.colors

    GlassFloatingDialog(
        onDismissRequest = onBackToMapClick,
        modifier = modifier,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState()),
        ) {
            GlassBadge(
                text = RepositionStrings.CONFIRM_STEP_BADGE,
                style = GlassBadgeStyle.NEW,
            )

            Spacer(modifier = Modifier.height(10.dp))

            Text(
                text = RepositionStrings.CONFIRM_TITLE,
                color = colors.titleText,
                style = MaterialTheme.typography.titleLarge.copy(
                    fontSize = 19.sp,
                    fontWeight = FontWeight.Bold,
                ),
            )

            Spacer(modifier = Modifier.height(4.dp))

            Text(
                text = RepositionStrings.CONFIRM_SUBTITLE,
                color = colors.subtitleText,
                style = MaterialTheme.typography.bodyMedium.copy(
                    fontSize = 13.sp,
                    lineHeight = 19.sp,
                ),
            )

            Spacer(modifier = Modifier.height(12.dp))

            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                summary.items.forEach { item ->
                    RepositionSummaryItemCard(item = item)
                }
            }

            if (summary.touchesSimultaneous) {
                Spacer(modifier = Modifier.height(10.dp))
                GlassSubCard(
                    modifier = Modifier.fillMaxWidth(),
                    contentPadding = PaddingValues(10.dp),
                ) {
                    Text(
                        text = RepositionStrings.CONFIRM_SIMULTANEOUS_NOTE,
                        color = colors.green,
                        style = MaterialTheme.typography.bodySmall.copy(
                            fontSize = 12.sp,
                            lineHeight = 17.sp,
                        ),
                    )
                }
            }

            if (summary.showStationScope) {
                Spacer(modifier = Modifier.height(12.dp))
                GlassSubCard(
                    modifier = Modifier.fillMaxWidth(),
                    contentPadding = PaddingValues(12.dp),
                ) {
                    GlassSectionHeader(text = RepositionStrings.STATION_SCOPE_HEADER)
                    Spacer(modifier = Modifier.height(6.dp))
                    StationScopeRadioRow(
                        label = summary.scopeAllLabel,
                        selected = applyToAllStationRecords,
                        emphasizeText = true,
                        onClick = { onStationScopeChanged(true) },
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    StationScopeRadioRow(
                        label = summary.scopeSingleLabel,
                        selected = !applyToAllStationRecords,
                        emphasizeText = false,
                        onClick = { onStationScopeChanged(false) },
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))
            GlassDivider()
            Spacer(modifier = Modifier.height(12.dp))

            GlassPrimaryButton(
                text = RepositionStrings.CONFIRM_APPLY,
                onClick = onApplyClick,
                minHeight = GlassDimensions.PreferredButtonHeight,
                modifier = Modifier.fillMaxWidth(),
            )

            Spacer(modifier = Modifier.height(8.dp))

            GlassOutlinedButton(
                text = RepositionStrings.CONFIRM_BACK_TO_MAP,
                onClick = onBackToMapClick,
                minHeight = GlassDimensions.MinTouchTarget,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
private fun RepositionSummaryItemCard(item: RepositionSummaryItem) {
    val colors = AthenaGlassTheme.colors
    GlassSubCard(
        modifier = Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = item.title,
                color = colors.titleText,
                style = MaterialTheme.typography.titleSmall.copy(
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                ),
                modifier = Modifier.weight(1f),
            )
            Spacer(modifier = Modifier.width(8.dp))
            GlassBadge(
                text = item.badge,
                style = GlassBadgeStyle.IMPROVED,
            )
        }

        Spacer(modifier = Modifier.height(5.dp))

        Text(
            text = item.oldLine,
            color = colors.subtitleText,
            style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp),
        )

        Spacer(modifier = Modifier.height(2.dp))

        Text(
            text = item.newLine,
            color = colors.cyanBright,
            style = MaterialTheme.typography.bodySmall.copy(
                fontSize = 12.5.sp,
                fontWeight = FontWeight.Bold,
            ),
        )

        if (!item.extraLine.isNullOrBlank()) {
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = item.extraLine,
                color = colors.green,
                style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp),
            )
        }
    }
}

@Composable
private fun StationScopeRadioRow(
    label: String,
    selected: Boolean,
    emphasizeText: Boolean,
    onClick: () -> Unit,
) {
    val colors = AthenaGlassTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = GlassDimensions.MinTouchTarget)
            .clickable(role = Role.RadioButton, onClick = onClick)
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(
            selected = selected,
            onClick = null,
            colors = RadioButtonDefaults.colors(
                selectedColor = colors.cyanBright,
                unselectedColor = colors.subtitleText,
            ),
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = label,
            color = if (selected || emphasizeText) colors.titleText else colors.subtitleText,
            style = MaterialTheme.typography.bodySmall.copy(
                fontSize = 13.sp,
                lineHeight = 18.sp,
            ),
            modifier = Modifier.weight(1f),
        )
    }
}

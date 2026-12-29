package be.npmiddenkust.athena.feature.observations.manager

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import be.npmiddenkust.athena.designsystem.AthenaGlassTheme
import be.npmiddenkust.athena.designsystem.GlassCard
import be.npmiddenkust.athena.designsystem.GlassChip
import be.npmiddenkust.athena.designsystem.GlassDimensions
import be.npmiddenkust.athena.designsystem.GlassSectionHeader
import be.npmiddenkust.athena.designsystem.GlassSubCard

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SimultaneousPartnersSection(
    relatedOwls: List<RelatedOwlItem>,
    isSimultaneousChecked: Boolean,
    partners: List<SimultaneousPartnerItem>,
    onRelatedOwlClick: (String) -> Unit,
    onSimultaneousCheckedChanged: (Boolean) -> Unit,
    onPartnerToggle: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = AthenaGlassTheme.colors

    GlassCard(modifier = modifier.fillMaxWidth()) {
        if (relatedOwls.isNotEmpty()) {
            GlassSubCard(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = "Overige roepende exemplaren in dit bezoek / deze groep:",
                    color = colors.subtitleText,
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                )
                Spacer(modifier = Modifier.height(8.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    relatedOwls.forEach { item ->
                        GlassChip(
                            text = item.label,
                            selected = false,
                            onClick = { onRelatedOwlClick(item.id) },
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.height(14.dp))
        }

        GlassSectionHeader(text = "Simultane waarnemingen")
        Spacer(modifier = Modifier.height(8.dp))

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = GlassDimensions.MinTouchTarget)
                .clickable { onSimultaneousCheckedChanged(!isSimultaneousChecked) },
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Checkbox(
                checked = isSimultaneousChecked,
                onCheckedChange = onSimultaneousCheckedChanged,
                colors = CheckboxDefaults.colors(
                    checkedColor = colors.cyanBright,
                    uncheckedColor = colors.cyanStroke,
                    checkmarkColor = colors.onPrimary,
                ),
            )
            Text(
                text = "Simultaan met ander exemplaar",
                color = colors.titleText,
                style = MaterialTheme.typography.bodyMedium.copy(
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 14.sp,
                ),
            )
        }

        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = if (partners.isNotEmpty()) {
                "Selecteer andere waarnemingen uit dezelfde inventarisatienacht om ze simultaan te koppelen."
            } else {
                "Geen andere waarnemingen gevonden in dezelfde inventarisatienacht."
            },
            color = colors.subtitleText,
            style = MaterialTheme.typography.bodySmall.copy(lineHeight = 18.sp),
        )

        if (partners.isNotEmpty()) {
            Spacer(modifier = Modifier.height(10.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                partners.forEach { partner ->
                    GlassChip(
                        text = partner.label,
                        selected = partner.isSelected,
                        onClick = { onPartnerToggle(partner.id) },
                    )
                }
            }
        }
    }
}

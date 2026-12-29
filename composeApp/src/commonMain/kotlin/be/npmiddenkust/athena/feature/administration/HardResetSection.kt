package be.npmiddenkust.athena.feature.administration

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import be.npmiddenkust.athena.designsystem.AthenaGlassTheme
import be.npmiddenkust.athena.designsystem.GlassCard
import be.npmiddenkust.athena.designsystem.GlassIcons
import be.npmiddenkust.athena.designsystem.GlassPauseButton
import be.npmiddenkust.athena.designsystem.GlassSectionHeader
import be.npmiddenkust.athena.designsystem.GlassSubCard
import org.jetbrains.compose.resources.painterResource

/**
 * Sectie onderaan het Administratiescherm: "Harde RESET (opnieuw beginnen)".
 * Ruimt lokale test- en veldwerkdata op met behoud van persoonsgegevens,
 * thuislocatie, permissies, app-updates en offline kaarten.
 */
@Composable
fun HardResetSection(
    controlsEnabled: Boolean,
    onRequestHardResetClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = AthenaGlassTheme.colors

    GlassCard(
        modifier = modifier.fillMaxWidth(),
        borderColor = colors.orange,
        borderWidth = 1.4.dp,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                painter = painterResource(GlassIcons.RadioactiveWarning),
                contentDescription = null,
                tint = colors.orange,
                modifier = Modifier.size(24.dp),
            )
            Spacer(modifier = Modifier.width(10.dp))
            GlassSectionHeader(
                text = AdministrationStrings.HARD_RESET_TITLE,
                color = colors.orange,
                modifier = Modifier.weight(1f),
            )
        }

        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = AdministrationStrings.HARD_RESET_SUBTITLE,
            color = colors.subtitleText,
            style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.sp),
        )

        Spacer(modifier = Modifier.height(10.dp))
        GlassSubCard(
            modifier = Modifier.fillMaxWidth(),
            borderColor = colors.orange.copy(alpha = 0.55f),
        ) {
            Text(
                text = AdministrationStrings.HARD_RESET_PRESERVED_NOTE,
                color = colors.green,
                style = MaterialTheme.typography.bodySmall,
            )
        }

        Spacer(modifier = Modifier.height(14.dp))
        GlassPauseButton(
            text = AdministrationStrings.HARD_RESET_BUTTON,
            onClick = onRequestHardResetClick,
            enabled = controlsEnabled,
            leadingIcon = {
                Icon(
                    painter = painterResource(GlassIcons.RadioactiveWarning),
                    contentDescription = null,
                    tint = colors.orange,
                    modifier = Modifier.size(20.dp),
                )
            },
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

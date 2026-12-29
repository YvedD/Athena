package be.npmiddenkust.athena.feature.administration

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import be.npmiddenkust.athena.designsystem.AthenaGlassTheme
import be.npmiddenkust.athena.designsystem.GlassBorders
import be.npmiddenkust.athena.designsystem.GlassDivider
import be.npmiddenkust.athena.designsystem.GlassEmergencyButton
import be.npmiddenkust.athena.designsystem.GlassFloatingDialog
import be.npmiddenkust.athena.designsystem.GlassIcons
import be.npmiddenkust.athena.designsystem.GlassOutlinedButton
import be.npmiddenkust.athena.designsystem.GlassPauseButton
import be.npmiddenkust.athena.designsystem.GlassRadii
import be.npmiddenkust.athena.designsystem.GlassSubCard
import org.jetbrains.compose.resources.painterResource

/**
 * 3-traps bevestigingsdialoog voor de Harde RESET (`GlassFloatingDialog` met oranje rand
 * `vt5_orange`, `ic_radioactive_warning` en stappenteller "Stap 1/2/3 van 3").
 */
@Composable
fun HardResetConfirmDialog(
    state: HardResetDialogState,
    onAdvanceStep: () -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = AthenaGlassTheme.colors
    val step = state.step.coerceIn(1, 3)

    val title = when (step) {
        1 -> "Harde RESET starten?"
        2 -> "Ben je echt zeker?"
        else -> "Laatste waarschuwing!"
    }
    val message = when (step) {
        1 -> "Alle lokale waarnemingen, standplaatsen, telrondes, geïmporteerde waarnemers en tijdelijke bestanden worden gewist. Je persoonsgegevens, thuislocatie, map-toestemming, app-updates en offline kaarten blijven bewaard."
        2 -> "Gegevens die je nog niet hebt doorgestuurd per e-mail of opgeslagen buiten Documents/Athena zijn na deze reset definitief verdwenen. Deze actie kan niet ongedaan worden gemaakt."
        else -> "Tik hieronder om alle test- en veldwerkdata onmiddellijk te wissen en Athena opnieuw op te starten met een schone lei."
    }
    val confirmLabel = when (step) {
        1 -> "Verder (1/3)"
        2 -> "Ik begrijp het (2/3)"
        else -> "DEFINITIEF WISSEN"
    }

    GlassFloatingDialog(
        onDismissRequest = onDismiss,
        borderColor = colors.orange,
        dismissOnBackPress = true,
        dismissOnClickOutside = false,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    painter = painterResource(GlassIcons.RadioactiveWarning),
                    contentDescription = null,
                    tint = colors.orange,
                    modifier = Modifier.size(28.dp),
                )
                Spacer(modifier = Modifier.width(10.dp))
                Text(
                    text = title,
                    color = colors.titleText,
                    style = MaterialTheme.typography.titleLarge.copy(
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                    ),
                )
            }
        }

        Spacer(modifier = Modifier.height(10.dp))
        Surface(
            shape = RoundedCornerShape(GlassRadii.Pill),
            color = colors.tilePendingBg,
            border = BorderStroke(GlassBorders.Badge, colors.orange),
            tonalElevation = 0.dp,
        ) {
            Text(
                text = "Stap $step van 3",
                color = colors.orange,
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            )
        }

        Spacer(modifier = Modifier.height(12.dp))
        GlassSubCard(
            modifier = Modifier.fillMaxWidth(),
            borderColor = colors.orange.copy(alpha = 0.55f),
        ) {
            Text(
                text = message,
                color = colors.titleText,
                style = MaterialTheme.typography.bodyMedium.copy(
                    fontSize = 13.sp,
                    lineHeight = 19.sp,
                ),
            )
        }

        Spacer(modifier = Modifier.height(14.dp))
        GlassDivider()
        Spacer(modifier = Modifier.height(12.dp))

        if (step < 3) {
            GlassPauseButton(
                text = confirmLabel,
                onClick = onAdvanceStep,
                modifier = Modifier.fillMaxWidth(),
            )
        } else {
            GlassEmergencyButton(
                text = confirmLabel,
                onClick = onAdvanceStep,
                modifier = Modifier.fillMaxWidth(),
            )
        }

        Spacer(modifier = Modifier.height(8.dp))
        GlassOutlinedButton(
            text = AdministrationStrings.ACTION_CANCEL,
            onClick = onDismiss,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

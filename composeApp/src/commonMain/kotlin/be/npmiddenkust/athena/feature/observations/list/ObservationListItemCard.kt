package be.npmiddenkust.athena.feature.observations.list

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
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
import be.npmiddenkust.athena.designsystem.GlassDestructiveButton
import be.npmiddenkust.athena.designsystem.GlassDimensions
import be.npmiddenkust.athena.designsystem.GlassDivider
import be.npmiddenkust.athena.designsystem.GlassOutlinedButton
import be.npmiddenkust.athena.designsystem.GlassRadii

/**
 * Kaart voor één waarneming of standplaatsbezoek / nulwaarneming in `ObservationsListScreen`,
 * 1-op-1 gebaseerd op `item_observation.xml`:
 * - `GlassCard` met hoekradius 14dp (`GlassRadii.Panel`), 2dp cyaan `GlassTopHighlight` en
 *   volledige kaart-klik naar `ObservationManager`
 * - Detailtekst (`14sp`, `titleText`), beheerhint (`12sp Bold`, `cyanBright`)
 * - 1dp `GlassDivider`
 * - Rechts uitgelijnde actieknoppen: `Beheren` (`GlassOutlinedButton`) en
 *   `Verwijderen` (`GlassDestructiveButton`), elk ≥ 44dp hoog.
 */
@Composable
fun ObservationListItemCard(
    item: ObservationListItemUi,
    onManageClick: () -> Unit,
    onDeleteClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = AthenaGlassTheme.colors

    GlassCard(
        modifier = modifier.fillMaxWidth(),
        cornerRadius = GlassRadii.Panel,
        showTopHighlight = true,
        contentPadding = PaddingValues(14.dp),
        onClick = onManageClick,
    ) {
        Text(
            text = item.detailText,
            color = colors.titleText,
            style = MaterialTheme.typography.bodyMedium.copy(
                fontSize = 14.sp,
                lineHeight = 20.sp,
            ),
        )

        Spacer(modifier = Modifier.height(6.dp))

        Text(
            text = ObservationsListStrings.TAP_TO_MANAGE_HINT,
            color = colors.cyanBright,
            style = MaterialTheme.typography.bodySmall.copy(
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
            ),
        )

        Spacer(modifier = Modifier.height(10.dp))
        GlassDivider()
        Spacer(modifier = Modifier.height(10.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            GlassOutlinedButton(
                text = ObservationsListStrings.ACTION_MANAGE,
                onClick = onManageClick,
                minHeight = GlassDimensions.MinTouchTarget,
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
            )

            Spacer(modifier = Modifier.width(8.dp))

            GlassDestructiveButton(
                text = ObservationsListStrings.ACTION_DELETE,
                onClick = onDeleteClick,
                minHeight = GlassDimensions.MinTouchTarget,
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
            )
        }
    }
}

package be.npmiddenkust.athena.feature.coordinator

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import be.npmiddenkust.athena.designsystem.AthenaGlassTheme
import be.npmiddenkust.athena.designsystem.GlassChip
import be.npmiddenkust.athena.designsystem.GlassDimensions
import be.npmiddenkust.athena.designsystem.GlassDivider
import be.npmiddenkust.athena.designsystem.GlassDropdown
import be.npmiddenkust.athena.designsystem.GlassSectionHeader

/**
 * Kaartlaag-chips (`Topografisch`, `Donker`, `Satelliet`) in de vaste bovenbalk van de Totaalkaart.
 */
@Composable
fun CoordinatorMapLayerStrip(
    activeLayerStyle: CoordinatorMapLayerStyle,
    onSelectLayerStyle: (CoordinatorMapLayerStyle) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        CoordinatorMapLayerStyle.entries.forEach { style ->
            GlassChip(
                text = style.label,
                selected = activeLayerStyle == style,
                onClick = { onSelectLayerStyle(style) },
            )
        }
    }
}

/**
 * Uitklapbaar Glassmorph-filterpaneel voor de Coördinator-Totaalkaart:
 * - Donkere `GlassDropdown` voor Teljaar en Waarnemer (nooit standaard wit)
 * - Ronde-chips (`Alle`, `R1`, `R2`, `R3`)
 * - Zichtbare lagen toggles (`Eigen tellingen`, `Standplaatsen (✓)`, `Pijlen`)
 * - Compacte legende voor alle kaartlagen
 */
@Composable
fun CoordinatorFilterPanel(
    uiState: CoordinatorOverviewUiState,
    onSelectYear: (YearOption) -> Unit,
    onSelectObserver: (ObserverOption) -> Unit,
    onSelectRound: (Int?) -> Unit,
    onToggleOwnSurveys: () -> Unit,
    onToggleStations: () -> Unit,
    onToggleArrows: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = AthenaGlassTheme.colors
    val isTablet = AthenaGlassTheme.isTabletLayout

    Column(
        modifier = modifier
            .then(
                if (isTablet) Modifier.widthIn(max = GlassDimensions.TabletMapPanelMaxWidth) else Modifier,
            )
            .fillMaxWidth(),
    ) {
        GlassDivider(modifier = Modifier.padding(top = 8.dp, bottom = 10.dp))

        // Teljaar & Waarnemer naast elkaar (donkere Glassmorph dropdowns)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            GlassDropdown(
                items = uiState.yearOptions,
                selectedItem = uiState.selectedYearOption,
                onItemSelected = onSelectYear,
                itemLabel = { it.label },
                label = "Teljaar",
                modifier = Modifier.weight(0.42f),
            )
            GlassDropdown(
                items = uiState.observerOptions,
                selectedItem = uiState.selectedObserverOption,
                onItemSelected = onSelectObserver,
                itemLabel = { it.label },
                label = "Waarnemer",
                modifier = Modifier.weight(0.58f),
            )
        }

        Spacer(modifier = Modifier.height(10.dp))

        // Telronde-chips
        GlassSectionHeader(text = "Telronde")
        Spacer(modifier = Modifier.height(4.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            val roundChoices = listOf(
                null to "Alle",
                1 to "R1",
                2 to "R2",
                3 to "R3",
            )
            roundChoices.forEach { (roundValue, label) ->
                GlassChip(
                    text = label,
                    selected = uiState.selectedRound == roundValue,
                    onClick = { onSelectRound(roundValue) },
                )
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        // Zichtbare lagen toggles
        GlassSectionHeader(text = "Zichtbare lagen")
        Spacer(modifier = Modifier.height(4.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            if (uiState.hasLocalOwnData) {
                GlassChip(
                    text = "Eigen tellingen",
                    selected = uiState.includeOwnSurveys,
                    onClick = onToggleOwnSurveys,
                )
            }
            GlassChip(
                text = "Standplaatsen (✓)",
                selected = uiState.showStations,
                onClick = onToggleStations,
            )
            GlassChip(
                text = "Pijlen",
                selected = uiState.showArrows,
                onClick = onToggleArrows,
            )
        }

        Spacer(modifier = Modifier.height(8.dp))

        // Compacte legende (minimaal 11sp conform Glassmorph-richtlijnen)
        Text(
            text = "Groen hok: waarnemingen • Cyaan hok: nulbezoek • Groene ✓: standplaats • Geel: peilingspijl • Groen gestippeld (◄- -►): simultaan",
            color = colors.subtitleText,
            style = MaterialTheme.typography.labelSmall.copy(
                fontSize = 11.sp,
                lineHeight = 15.sp,
            ),
        )
    }
}

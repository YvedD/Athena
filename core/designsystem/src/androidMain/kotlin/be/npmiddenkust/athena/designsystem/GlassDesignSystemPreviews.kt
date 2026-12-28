package be.npmiddenkust.athena.designsystem

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.painterResource

@Preview(
    name = "1. Kaarten, Tegels & Backdrop",
    widthDp = 390,
    heightDp = 760,
)
@Composable
fun GlassCardsAndTilesPreview() {
    AthenaGlassTheme(nightVisionMode = NightVisionMode.DARK) {
        GlassBackdropScaffold(
            title = "Veldoverzicht",
            subtitle = "Hok DS9875 • Ronde 1",
            onBackClick = {},
            badgeText = "ACTIEF",
            badgeStyle = GlassBadgeStyle.NEW,
            backdropResource = GlassBackdrops.Steenuil,
            applySystemBarsPadding = false,
            headerActions = {
                GlassIconButton(onClick = {}) {
                    Icon(
                        painter = painterResource(GlassIcons.Settings),
                        contentDescription = "Instellingen",
                        tint = AthenaGlassTheme.colors.cyanBright,
                        modifier = Modifier.size(20.dp),
                    )
                }
            },
        ) {
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                GlassCard(showTopHighlight = true) {
                    GlassSectionHeader(text = "Hoofdpaneel")
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "Steenuilinventarisatie Middenkust",
                        color = AthenaGlassTheme.colors.titleText,
                        style = MaterialTheme.typography.titleMedium,
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Donker glas met cyaan rand (1.2dp) en hoge leesbaarheid buiten.",
                        color = AthenaGlassTheme.colors.subtitleText,
                        style = MaterialTheme.typography.bodySmall,
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    GlassSubCard {
                        Text(
                            text = "Subpaneel met geneste metadata (99% donker glas)",
                            color = AthenaGlassTheme.colors.subtitleText,
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    GlassExampleCard {
                        Text(
                            text = "Voorbeeld: Tik op een telpunt op de kaart om direct een waarneming vast te leggen.",
                            color = AthenaGlassTheme.colors.titleText,
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                }

                GlassSectionHeader(text = "Tegelstatussen")

                GlassTile(state = GlassTileState.DEFAULT, onClick = {}) {
                    Text(
                        text = "Standaard telpunt — nog te bezoeken",
                        color = AthenaGlassTheme.colors.titleText,
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
                GlassTile(state = GlassTileState.SELECTED, onClick = {}) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Icon(
                            painter = painterResource(GlassIcons.RoundStatusOk),
                            contentDescription = null,
                            tint = androidx.compose.ui.graphics.Color.Unspecified,
                            modifier = Modifier.size(24.dp),
                        )
                        Text(
                            text = "Geselecteerd / bezocht met waarneming",
                            color = AthenaGlassTheme.colors.titleText,
                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                        )
                    }
                }
                GlassTile(state = GlassTileState.RECENT, onClick = {}) {
                    Text(
                        text = "Recent bezocht — geen reactie",
                        color = AthenaGlassTheme.colors.titleText,
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
                GlassTile(state = GlassTileState.PENDING, onClick = {}) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Icon(
                            painter = painterResource(GlassIcons.RoundStatusMissing),
                            contentDescription = null,
                            tint = androidx.compose.ui.graphics.Color.Unspecified,
                            modifier = Modifier.size(24.dp),
                        )
                        Text(
                            text = "In afwachting / bosuil waargenomen",
                            color = AthenaGlassTheme.colors.titleText,
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                }
            }
        }
    }
}

@Preview(
    name = "2. Knoppen",
    widthDp = 390,
    heightDp = 560,
)
@Composable
fun GlassButtonsPreview() {
    AthenaGlassTheme {
        GlassBackdropScaffold(
            backdropResource = GlassBackdrops.BirdHide,
            scrimStrength = GlassScrimStrength.STRONG,
            applySystemBarsPadding = false,
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                GlassCard(showTopHighlight = true) {
                    GlassSectionHeader(text = "Glassmorph Knoppen (≥ 44dp)")
                    Spacer(modifier = Modifier.height(12.dp))
                    GlassPrimaryButton(
                        text = "Start protocol",
                        onClick = {},
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    GlassSecondaryButton(
                        text = "Thuislocatie opslaan",
                        onClick = {},
                        modifier = Modifier.fillMaxWidth(),
                        leadingIcon = {
                            Icon(
                                painter = painterResource(GlassIcons.Home),
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                        },
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        GlassOutlinedButton(
                            text = "Protocol PDF",
                            onClick = {},
                            modifier = Modifier.weight(1f),
                            leadingIcon = {
                                Icon(
                                    painter = painterResource(GlassIcons.ProtocolPdf),
                                    contentDescription = null,
                                    tint = AthenaGlassTheme.colors.cyanBright,
                                    modifier = Modifier.size(18.dp),
                                )
                            },
                        )
                        GlassOutlinedButton(
                            text = "Actief",
                            selected = true,
                            onClick = {},
                            modifier = Modifier.weight(1f),
                        )
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        GlassPauseButton(
                            text = "Pauzeer",
                            onClick = {},
                            modifier = Modifier.weight(1f),
                        )
                        GlassEmergencyButton(
                            text = "Noodstop",
                            onClick = {},
                            modifier = Modifier.weight(1f),
                        )
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    GlassDestructiveButton(
                        text = "Waarneming verwijderen",
                        onClick = {},
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        GlassIconButton(onClick = {}) {
                            Icon(
                                painter = painterResource(GlassIcons.WelcomeInfo),
                                contentDescription = "Info",
                                modifier = Modifier.size(22.dp),
                            )
                        }
                        GlassIconButton(onClick = {}, selected = true) {
                            Icon(
                                painter = painterResource(GlassIcons.WhatsNew),
                                contentDescription = "Wat is nieuw",
                                tint = AthenaGlassTheme.colors.cyanBright,
                                modifier = Modifier.size(22.dp),
                            )
                        }
                        GlassIconButton(onClick = {}) {
                            Icon(
                                painter = painterResource(GlassIcons.Settings),
                                contentDescription = "Instellingen",
                                modifier = Modifier.size(22.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Preview(
    name = "3. Invoer, Dropdown, Chips & Badges",
    widthDp = 390,
    heightDp = 760,
)
@Composable
fun GlassInputsAndDropdownPreview() {
    AthenaGlassTheme {
        var observerName by remember { mutableStateOf("Jan Janssens") }
        var selectedRound by remember { mutableStateOf("Ronde 1 (februari – maart)") }
        val rounds = listOf(
            "Ronde 1 (februari – maart)",
            "Ronde 2 (maart – april)",
            "Ronde 3 (april – mei)",
        )

        GlassBackdropScaffold(
            backdropResource = GlassBackdrops.Steenuil,
            applySystemBarsPadding = false,
        ) {
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                GlassCard(showTopHighlight = true) {
                    GlassSectionHeader(text = "Invoervelden & Dropdown")
                    Spacer(modifier = Modifier.height(10.dp))
                    GlassTextField(
                        value = observerName,
                        onValueChange = { observerName = it },
                        label = "Naam waarnemer",
                        placeholder = "Voornaam en familienaam",
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    GlassDropdown(
                        label = "Actieve telronde",
                        items = rounds,
                        selectedItem = selectedRound,
                        onItemSelected = { selectedRound = it },
                        itemLabel = { it },
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    // Visuele voorvertoning van het donkere glass-dropdownmenu (#EB121A24, 1.5dp cyaan rand)
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(GlassRadii.Dropdown),
                        color = AthenaGlassTheme.colors.dropdownBg,
                        border = BorderStroke(GlassBorders.Dropdown, AthenaGlassTheme.colors.cyanStroke),
                    ) {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            rounds.forEach { round ->
                                val isSelected = round == selectedRound
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .defaultMinSize(minHeight = GlassDimensions.DropdownItemMinHeight)
                                        .background(
                                            if (isSelected) AthenaGlassTheme.colors.tileRecentBg
                                            else AthenaGlassTheme.colors.dropdownBg,
                                        )
                                        .padding(horizontal = 14.dp, vertical = 10.dp),
                                    contentAlignment = Alignment.CenterStart,
                                ) {
                                    Text(
                                        text = round,
                                        color = if (isSelected) {
                                            AthenaGlassTheme.colors.cyanBright
                                        } else {
                                            AthenaGlassTheme.colors.titleText
                                        },
                                        style = MaterialTheme.typography.bodyMedium.copy(
                                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                        ),
                                    )
                                }
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(14.dp))
                    GlassSectionHeader(text = "Filterchips")
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        GlassChip(text = "Roepend ♂", selected = true, onClick = {})
                        GlassChip(text = "Paar", selected = false, onClick = {})
                        GlassChip(text = "Gezien", selected = false, onClick = {})
                    }
                    Spacer(modifier = Modifier.height(14.dp))
                    GlassSectionHeader(text = "Statusbadges")
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        GlassBadge(text = "NIEUW", style = GlassBadgeStyle.NEW)
                        GlassBadge(text = "VERBETERD", style = GlassBadgeStyle.IMPROVED)
                        GlassBadge(text = "BASIS", style = GlassBadgeStyle.BASE)
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        GlassBadge(text = "RONDE OK", style = GlassBadgeStyle.OK)
                        GlassBadge(text = "ONTBREEKT", style = GlassBadgeStyle.ERROR)
                    }
                }
            }
        }
    }
}

@Preview(
    name = "4. Zwevende Dialogen",
    widthDp = 390,
    heightDp = 560,
)
@Composable
fun GlassDialogsPreview() {
    AthenaGlassTheme {
        GlassBackdropScaffold(
            backdropResource = GlassBackdrops.Steenuil,
            applySystemBarsPadding = false,
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                GlassDialogCardSurface(modifier = Modifier.fillMaxWidth()) {
                    GlassConfirmDialogContent(
                        title = "Waarneming verwijderen?",
                        message = "Deze waarneming in hok DS9875 (punt P04) wordt definitief verwijderd uit het lokale logboek.",
                        confirmText = "Verwijderen",
                        onConfirm = {},
                        dismissText = "Annuleren",
                        onDismiss = {},
                        destructive = true,
                    )
                }

                GlassDialogCardSurface(modifier = Modifier.fillMaxWidth()) {
                    GlassProgressDialogContent(
                        message = "Exportbestand voorbereiden…",
                    )
                }
            }
        }
    }
}

@Preview(
    name = "5. Roodlicht-nachtzichtmodus",
    widthDp = 390,
    heightDp = 540,
)
@Composable
fun GlassNightVisionRedLightPreview() {
    AthenaGlassTheme(nightVisionMode = NightVisionMode.RED_LIGHT) {
        GlassBackdropScaffold(
            title = "Veldkaart (Roodlicht)",
            subtitle = "Scotopisch nachtzicht actief",
            onBackClick = {},
            badgeText = "ROODLICHT",
            badgeStyle = GlassBadgeStyle.ERROR,
            backdropResource = GlassBackdrops.Steenuil,
            applySystemBarsPadding = false,
        ) {
            Box(modifier = Modifier.padding(16.dp)) {
                GlassCard(showTopHighlight = true) {
                    GlassSectionHeader(
                        text = "Nachtzicht-filters",
                        color = AthenaGlassTheme.colors.nightVisionRedAccent,
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        GlassChip(text = "Roodlicht", selected = true, onClick = {})
                        GlassChip(text = "UTM-raster", selected = true, onClick = {})
                        GlassChip(text = "Satelliet", selected = false, onClick = {})
                    }
                    Spacer(modifier = Modifier.height(14.dp))
                    GlassSubCard {
                        Text(
                            text = "De rode scrim (#334D0000) en donkerrode actieve chips sparen het nachtzicht in het veld.",
                            color = AthenaGlassTheme.colors.subtitleText,
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                    Spacer(modifier = Modifier.height(14.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        GlassPauseButton(
                            text = "Pauze",
                            onClick = {},
                            modifier = Modifier.weight(1f),
                        )
                        GlassEmergencyButton(
                            text = "Stop",
                            onClick = {},
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
        }
    }
}

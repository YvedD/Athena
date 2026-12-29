package be.npmiddenkust.athena.feature.start

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import be.npmiddenkust.athena.WhatsNewBadge
import be.npmiddenkust.athena.WhatsNewCatalog
import be.npmiddenkust.athena.WhatsNewItem
import be.npmiddenkust.athena.WhatsNewRelease
import be.npmiddenkust.athena.designsystem.AthenaGlassTheme
import be.npmiddenkust.athena.designsystem.GlassBadge
import be.npmiddenkust.athena.designsystem.GlassBadgeStyle
import be.npmiddenkust.athena.designsystem.GlassDivider
import be.npmiddenkust.athena.designsystem.GlassDropdown
import be.npmiddenkust.athena.designsystem.GlassExampleCard
import be.npmiddenkust.athena.designsystem.GlassFloatingDialog
import be.npmiddenkust.athena.designsystem.GlassIcons
import be.npmiddenkust.athena.designsystem.GlassPrimaryButton
import be.npmiddenkust.athena.designsystem.GlassSectionHeader
import be.npmiddenkust.athena.designsystem.GlassSubCard
import org.jetbrains.compose.resources.painterResource

/**
 * Zwevende Glassmorph "Wat is nieuw?"-dialoog (`WhatsNewDialog`), 1-op-1 opgebouwd uit
 * `dialog_whats_new.xml`, `item_whats_new_feature.xml` en `WhatsNewDialogHelper.kt`:
 * - `GlassFloatingDialog` (transparant venster, `cardBg`, radius 20dp, `cyanStroke` 1.5dp, top-highlight)
 * - Header met `ic_whats_new`, titel en subtitel
 * - Donkere `GlassDropdown` voor alle release-historie (`WhatsNewCatalog.releases`) met versielabel + datum/Nieuwste versie
 * - Datum + `NIEUWSTE`-pill, menselijke intro, primaire `highlights`, optionele `earlierHighlights`
 *   met `NEW`/`IMPROVED`/`BASE`-badges en praktijkvoorbeelden (`GlassExampleCard`),
 *   gevolgd door de wetenschappelijke protocolkaart + PDF-knop
 * - Footer met *"Niet meer tonen bij opstarten"*-checkbox (≥ 44dp) en *"Begrepen"*-sluitknop (`GlassPrimaryButton`).
 */
@Composable
fun WhatsNewDialog(
    releases: List<WhatsNewRelease> = WhatsNewCatalog.releases,
    isLatestDismissed: Boolean,
    onDismissedChanged: (Boolean) -> Unit,
    onOpenProtocolPdf: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val safeReleases = releases.ifEmpty { WhatsNewCatalog.releases }
    val latestRelease = safeReleases.first()
    var selectedRelease by remember(safeReleases) { mutableStateOf(latestRelease) }
    val scrollState = rememberScrollState()
    val colors = AthenaGlassTheme.colors

    LaunchedEffect(selectedRelease.id) {
        scrollState.scrollTo(0)
    }

    GlassFloatingDialog(
        onDismissRequest = onDismiss,
        modifier = modifier.fillMaxHeight(0.86f),
        contentPadding = PaddingValues(0.dp),
    ) {
        // Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 20.dp, top = 18.dp, end = 20.dp, bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                painter = painterResource(GlassIcons.WhatsNew),
                contentDescription = null,
                tint = colors.cyanBright,
                modifier = Modifier.size(30.dp),
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = StartStrings.WHATS_NEW_DIALOG_TITLE,
                    color = colors.titleText,
                    style = MaterialTheme.typography.headlineSmall.copy(
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold,
                    ),
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = StartStrings.WHATS_NEW_DIALOG_SUBTITLE,
                    color = colors.cyanBright,
                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp),
                )
            }
        }

        // Versieselectie via donkere GlassDropdown
        GlassDropdown(
            items = safeReleases,
            selectedItem = selectedRelease,
            onItemSelected = { release -> selectedRelease = release },
            itemLabel = { it.versionLabel },
            itemSubtitle = { release ->
                if (release.id == latestRelease.id) {
                    StartStrings.whatsNewDropdownLatestSuffix(release.dateLabel)
                } else {
                    release.dateLabel
                }
            },
            label = StartStrings.WHATS_NEW_VERSION_SELECTOR_LABEL,
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 20.dp, end = 20.dp, bottom = 12.dp),
        )

        GlassDivider()

        // Scrollbare inhoud per gekozen versie
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .verticalScroll(scrollState)
                .padding(horizontal = 18.dp, vertical = 14.dp),
        ) {
            // Datum en NIEUWSTE-pill
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = selectedRelease.dateLabel,
                    color = colors.cyanBright,
                    style = MaterialTheme.typography.bodySmall.copy(
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                    ),
                    modifier = Modifier.weight(1f),
                )
                if (selectedRelease.id == latestRelease.id) {
                    GlassBadge(
                        text = StartStrings.WHATS_NEW_BADGE_LATEST,
                        style = GlassBadgeStyle.NEW,
                    )
                }
            }

            // Korte menselijke inleiding
            Text(
                text = selectedRelease.intro,
                color = colors.titleText,
                style = MaterialTheme.typography.bodyMedium.copy(
                    fontSize = 14.sp,
                    lineHeight = 20.sp,
                ),
            )

            // Primaire sectie: nieuwe en verbeterde functies
            Spacer(modifier = Modifier.height(16.dp))
            GlassSectionHeader(
                text = selectedRelease.highlightsHeader ?: StartStrings.WHATS_NEW_SECTION_HIGHLIGHTS,
            )
            Spacer(modifier = Modifier.height(10.dp))

            selectedRelease.highlights.forEachIndexed { index, item ->
                WhatsNewFeatureSubCard(item = item)
                if (index < selectedRelease.highlights.lastIndex) {
                    Spacer(modifier = Modifier.height(10.dp))
                }
            }

            // Optionele tweede sectie: eerdere kernfuncties (earlierHighlights)
            if (selectedRelease.earlierHighlights.isNotEmpty()) {
                Spacer(modifier = Modifier.height(12.dp))
                GlassSectionHeader(text = StartStrings.WHATS_NEW_SECTION_EARLIER)
                Spacer(modifier = Modifier.height(10.dp))

                selectedRelease.earlierHighlights.forEachIndexed { index, item ->
                    WhatsNewFeatureSubCard(item = item)
                    if (index < selectedRelease.earlierHighlights.lastIndex) {
                        Spacer(modifier = Modifier.height(10.dp))
                    }
                }
            }

            // Wetenschappelijk referentiedocument (Verwaerde et al., 1999) + PDF-snelkoppeling
            Spacer(modifier = Modifier.height(16.dp))
            GlassSectionHeader(text = StartStrings.WELCOME_PROTOCOL_SECTION_HEADER)
            Spacer(modifier = Modifier.height(10.dp))

            ProtocolReferenceSubCard(onOpenProtocolPdf = onOpenProtocolPdf)
        }

        GlassDivider()

        // Footer met checkbox en sluitknop
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 18.dp, top = 10.dp, end = 18.dp, bottom = 16.dp),
        ) {
            GlassDialogCheckboxRow(
                checked = isLatestDismissed,
                onCheckedChange = onDismissedChanged,
                label = StartStrings.WHATS_NEW_DONT_SHOW_AGAIN,
            )
            Spacer(modifier = Modifier.height(8.dp))
            GlassPrimaryButton(
                text = StartStrings.WELCOME_CLOSE_BUTTON,
                onClick = onDismiss,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
private fun WhatsNewFeatureSubCard(
    item: WhatsNewItem,
    modifier: Modifier = Modifier,
) {
    val colors = AthenaGlassTheme.colors

    GlassSubCard(
        modifier = modifier.fillMaxWidth(),
        contentPadding = PaddingValues(13.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = item.title,
                color = colors.cyanBright,
                style = MaterialTheme.typography.titleSmall.copy(
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                ),
                modifier = Modifier.weight(1f),
            )
            val badge = item.badge
            if (badge != null) {
                Spacer(modifier = Modifier.width(8.dp))
                val (badgeLabel, badgeStyle) = when (badge) {
                    WhatsNewBadge.NEW -> StartStrings.WHATS_NEW_BADGE_NEW to GlassBadgeStyle.NEW
                    WhatsNewBadge.IMPROVED ->
                        StartStrings.WHATS_NEW_BADGE_IMPROVED to GlassBadgeStyle.IMPROVED
                    WhatsNewBadge.BASE -> StartStrings.WHATS_NEW_BADGE_BASE to GlassBadgeStyle.BASE
                }
                GlassBadge(
                    text = badgeLabel,
                    style = badgeStyle,
                )
            }
        }

        Spacer(modifier = Modifier.height(4.dp))

        Text(
            text = item.description,
            color = colors.subtitleText,
            style = MaterialTheme.typography.bodySmall.copy(
                fontSize = 13.sp,
                lineHeight = 18.sp,
            ),
        )

        if (!item.example.isNullOrBlank()) {
            Spacer(modifier = Modifier.height(8.dp))
            GlassExampleCard(
                modifier = Modifier.fillMaxWidth(),
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
            ) {
                Text(
                    text = item.example.orEmpty(),
                    color = colors.titleText,
                    style = MaterialTheme.typography.bodySmall.copy(
                        fontSize = 12.sp,
                        lineHeight = 17.sp,
                    ),
                )
            }
        }
    }
}

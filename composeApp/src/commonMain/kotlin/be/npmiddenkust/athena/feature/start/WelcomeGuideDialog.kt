package be.npmiddenkust.athena.feature.start

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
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
import be.npmiddenkust.athena.designsystem.GlassIcons
import be.npmiddenkust.athena.designsystem.GlassOutlinedButton
import be.npmiddenkust.athena.designsystem.GlassPrimaryButton
import be.npmiddenkust.athena.designsystem.GlassRadii
import be.npmiddenkust.athena.designsystem.GlassSectionHeader
import be.npmiddenkust.athena.designsystem.GlassSubCard
import org.jetbrains.compose.resources.painterResource

/**
 * Zwevende Glassmorph welkomstgids (`WelcomeGuideDialog`), 1-op-1 opgebouwd uit
 * `dialog_welcome_guide.xml`:
 * - `GlassFloatingDialog` (hoekradius 20dp, `cyanStroke` 1.5dp, 2dp top-highlight)
 * - Header met `ic_welcome_info`, titel en subtitel + `GlassDivider`
 * - Scrollbaar overzicht met intro, wetenschappelijk protocol (Verwaerde et al., 1999) + PDF-knop,
 *   en de 7 kernonderdelen van Athena (inclusief oranje `NIEUW`-badge bij Waarnemingenbeheer & export)
 * - Footer met `GlassDivider`, *"Niet meer opnieuw tonen bij het opstarten"*-checkbox (≥ 44dp) en
 *   *"Begrepen"*-sluitknop (`GlassPrimaryButton`).
 */
@Composable
fun WelcomeGuideDialog(
    dontShowAgain: Boolean,
    onDontShowAgainChanged: (Boolean) -> Unit,
    onOpenProtocolPdf: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    showUpdateFeatureSection: Boolean = true,
) {
    val colors = AthenaGlassTheme.colors
    val scrollState = rememberScrollState()

    GlassFloatingDialog(
        onDismissRequest = onDismiss,
        modifier = modifier.fillMaxHeight(0.84f),
        contentPadding = PaddingValues(0.dp),
    ) {
        // Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 20.dp, top = 18.dp, end = 20.dp, bottom = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                painter = painterResource(GlassIcons.WelcomeInfo),
                contentDescription = null,
                tint = colors.cyanBright,
                modifier = Modifier.size(30.dp),
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = StartStrings.WELCOME_DIALOG_TITLE,
                    color = colors.titleText,
                    style = MaterialTheme.typography.headlineSmall.copy(
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold,
                    ),
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = StartStrings.WELCOME_DIALOG_SUBTITLE,
                    color = colors.cyanBright,
                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp),
                )
            }
        }

        GlassDivider()

        // Scrollbare inhoud
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .verticalScroll(scrollState)
                .padding(horizontal = 18.dp, vertical = 14.dp),
        ) {
            Text(
                text = StartStrings.WELCOME_DIALOG_INTRO,
                color = colors.titleText,
                style = MaterialTheme.typography.bodyMedium.copy(
                    fontSize = 14.sp,
                    lineHeight = 20.sp,
                ),
            )

            // Wetenschappelijk protocol (Verwaerde et al., 1999) + PDF-snelkoppeling
            Spacer(modifier = Modifier.height(16.dp))
            GlassSectionHeader(text = StartStrings.WELCOME_PROTOCOL_SECTION_HEADER)
            Spacer(modifier = Modifier.height(10.dp))

            ProtocolReferenceSubCard(onOpenProtocolPdf = onOpenProtocolPdf)

            // Wat deze app in huis heeft
            Spacer(modifier = Modifier.height(16.dp))
            GlassSectionHeader(text = StartStrings.WELCOME_DIALOG_FEATURES_HEADER)
            Spacer(modifier = Modifier.height(10.dp))

            // 1. Kaartweergaves
            WelcomeFeatureSubCard(
                title = StartStrings.WELCOME_FEATURE_MAPS_TITLE,
                body = StartStrings.WELCOME_FEATURE_MAPS_BODY,
            )
            Spacer(modifier = Modifier.height(10.dp))

            // 2. Spraakinvoer (met tip-blok)
            WelcomeFeatureSubCard(
                title = StartStrings.WELCOME_FEATURE_VOICE_TITLE,
                body = StartStrings.WELCOME_FEATURE_VOICE_BODY,
                extraContent = {
                    Spacer(modifier = Modifier.height(8.dp))
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(
                                color = colors.tileRecentBg,
                                shape = RoundedCornerShape(GlassRadii.Example),
                            )
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                    ) {
                        Text(
                            text = StartStrings.WELCOME_FEATURE_VOICE_TIP,
                            color = colors.titleText,
                            style = MaterialTheme.typography.bodySmall.copy(
                                fontSize = 13.sp,
                                lineHeight = 18.sp,
                                fontWeight = FontWeight.Bold,
                            ),
                        )
                    }
                },
            )
            Spacer(modifier = Modifier.height(10.dp))

            // 3. Persoonsgegevens
            WelcomeFeatureSubCard(
                title = StartStrings.WELCOME_FEATURE_PROFILE_TITLE,
                body = StartStrings.WELCOME_FEATURE_PROFILE_BODY,
            )
            Spacer(modifier = Modifier.height(10.dp))

            // 4. UTM-hokken
            WelcomeFeatureSubCard(
                title = StartStrings.WELCOME_FEATURE_UTM_TITLE,
                body = StartStrings.WELCOME_FEATURE_UTM_BODY,
            )
            Spacer(modifier = Modifier.height(10.dp))

            // 5. Navigatiemodel & beste route
            WelcomeFeatureSubCard(
                title = StartStrings.WELCOME_FEATURE_NAVIGATION_TITLE,
                body = StartStrings.WELCOME_FEATURE_NAVIGATION_BODY,
            )
            Spacer(modifier = Modifier.height(10.dp))

            // 6. Automatisch updatesysteem (indien ondersteund op dit platform)
            if (showUpdateFeatureSection) {
                WelcomeFeatureSubCard(
                    title = StartStrings.WELCOME_FEATURE_UPDATES_TITLE,
                    body = StartStrings.WELCOME_FEATURE_UPDATES_BODY,
                )
                Spacer(modifier = Modifier.height(10.dp))
            }

            // 7. Waarnemingenbeheer & export
            WelcomeFeatureSubCard(
                title = StartStrings.WELCOME_FEATURE_OBSERVATIONS_TITLE,
                body = StartStrings.WELCOME_FEATURE_OBSERVATIONS_BODY,
                trailingBadge = {
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = colors.tilePendingBg,
                    ) {
                        Text(
                            text = StartStrings.WELCOME_BETA_BADGE,
                            color = colors.orange,
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                            ),
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                        )
                    }
                },
            )
        }

        GlassDivider()

        // Footer met checkbox en sluitknop
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 18.dp, top = 10.dp, end = 18.dp, bottom = 16.dp),
        ) {
            GlassDialogCheckboxRow(
                checked = dontShowAgain,
                onCheckedChange = onDontShowAgainChanged,
                label = StartStrings.WELCOME_DONT_SHOW_AGAIN,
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
internal fun ProtocolReferenceSubCard(
    onOpenProtocolPdf: () -> Unit,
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
            Icon(
                painter = painterResource(GlassIcons.ProtocolPdf),
                contentDescription = null,
                tint = colors.cyanBright,
                modifier = Modifier.size(20.dp),
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = StartStrings.WELCOME_PROTOCOL_SOURCE_TITLE,
                color = colors.cyanBright,
                style = MaterialTheme.typography.titleSmall.copy(
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                ),
                modifier = Modifier.weight(1f),
            )
            Spacer(modifier = Modifier.width(8.dp))
            GlassBadge(
                text = StartStrings.WELCOME_PROTOCOL_BADGE_PDF,
                style = GlassBadgeStyle.IMPROVED,
            )
        }

        Spacer(modifier = Modifier.height(6.dp))

        Text(
            text = StartStrings.WELCOME_PROTOCOL_SOURCE_BODY,
            color = colors.subtitleText,
            style = MaterialTheme.typography.bodySmall.copy(
                fontSize = 13.sp,
                lineHeight = 18.sp,
            ),
        )

        Spacer(modifier = Modifier.height(10.dp))

        GlassOutlinedButton(
            text = StartStrings.WELCOME_PROTOCOL_OPEN_PDF_BUTTON,
            onClick = onOpenProtocolPdf,
            minHeight = GlassDimensions.PreferredButtonHeight,
            modifier = Modifier.fillMaxWidth(),
            leadingIcon = {
                Icon(
                    painter = painterResource(GlassIcons.ProtocolPdf),
                    contentDescription = StartStrings.PROTOCOL_PDF_BUTTON_DESC,
                    tint = colors.cyanBright,
                    modifier = Modifier.size(18.dp),
                )
            },
        )
    }
}

@Composable
private fun WelcomeFeatureSubCard(
    title: String,
    body: String,
    modifier: Modifier = Modifier,
    trailingBadge: (@Composable () -> Unit)? = null,
    extraContent: (@Composable () -> Unit)? = null,
) {
    val colors = AthenaGlassTheme.colors
    GlassSubCard(
        modifier = modifier.fillMaxWidth(),
        contentPadding = PaddingValues(13.dp),
    ) {
        if (trailingBadge != null) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = title,
                    color = colors.cyanBright,
                    style = MaterialTheme.typography.titleSmall.copy(
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                    ),
                    modifier = Modifier.weight(1f),
                )
                Spacer(modifier = Modifier.width(8.dp))
                trailingBadge()
            }
        } else {
            Text(
                text = title,
                color = colors.cyanBright,
                style = MaterialTheme.typography.titleSmall.copy(
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                ),
            )
        }

        Spacer(modifier = Modifier.height(4.dp))

        Text(
            text = body,
            color = colors.subtitleText,
            style = MaterialTheme.typography.bodySmall.copy(
                fontSize = 13.sp,
                lineHeight = 18.sp,
            ),
        )

        extraContent?.invoke()
    }
}

@Composable
internal fun GlassDialogCheckboxRow(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
) {
    val colors = AthenaGlassTheme.colors
    val interactionSource = remember { MutableInteractionSource() }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = GlassDimensions.MinTouchTarget)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                role = Role.Checkbox,
                onClick = { onCheckedChange(!checked) },
            ),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Checkbox(
            checked = checked,
            onCheckedChange = null,
            colors = CheckboxDefaults.colors(
                checkedColor = colors.cyanBright,
                uncheckedColor = colors.cyanBright,
                checkmarkColor = colors.onPrimary,
            ),
        )
        Spacer(modifier = Modifier.width(10.dp))
        Text(
            text = label,
            color = colors.subtitleText,
            style = MaterialTheme.typography.bodySmall.copy(
                fontSize = 13.sp,
                lineHeight = 18.sp,
            ),
            modifier = Modifier.weight(1f),
        )
    }
}

package be.npmiddenkust.athena.feature.start

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import be.npmiddenkust.athena.designsystem.AthenaGlassTheme
import be.npmiddenkust.athena.designsystem.GlassBackdrops
import be.npmiddenkust.athena.designsystem.GlassCard
import be.npmiddenkust.athena.designsystem.GlassConfirmDialog
import be.npmiddenkust.athena.designsystem.GlassDimensions
import be.npmiddenkust.athena.designsystem.GlassIcons
import be.npmiddenkust.athena.designsystem.GlassOutlinedButton
import be.npmiddenkust.athena.designsystem.GlassPrimaryButton
import be.npmiddenkust.athena.designsystem.GlassProgressDialog
import be.npmiddenkust.athena.designsystem.GlassSecondaryButton
import be.npmiddenkust.athena.designsystem.NightVisionRedScrim
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.painterResource

/**
 * Multiplatform startscherm (`StartScreen`), 1-op-1 gebaseerd op `activity_start.xml` en `StartActivity.kt`:
 * - 3-laags achtergrond (`steenuil.webp` centerCrop met blur + fitCenter + `overlayBgStrong`)
 * - Optionele update-knop (`GlassOutlinedButton`) met rode `!`-badge (uitgeschakeld op iOS via `uiState.isUpdateFeatureSupported`)
 * - Titel ("Welkom bij Athena") en subtitel
 * - Centrale `GlassCard` (hoekradius 24dp, `cardBg`, `cyanStroke` 1dp, padding 20dp) met:
 *   1. Profielsamenvatting (status + rol)
 *   2. "Start navigatie" (`GlassSecondaryButton` met richtingsbord-icoon)
 *   3. "Start protocol" (`GlassPrimaryButton`)
 *   4. "Overzichtskaart & waarnemingen" (`GlassSecondaryButton`)
 *   5. "Totaalkaart openen" (`GlassSecondaryButton`, enkel zichtbaar voor `Projectverantwoordelijke`)
 *   6. "Administratie & Export" / "Administratie & Totaalkaart" (`GlassSecondaryButton`)
 *   7. "App afsluiten" (`GlassOutlinedButton`)
 * - Top-actie-iconen (56dp glazen knoppen):
 *   - Links: Welkom-info (`ic_welcome_info`), Wat is nieuw (`ic_whats_new` + ongelezen `!`-badge), Protocol-PDF (`ic_protocol_pdf`)
 *   - Rechts: Instellingen (`ic_settings`)
 * - Zwevende dialogen: `WelcomeGuideDialog`, `WhatsNewDialog`, update-bevestigingsdialoog (`GlassConfirmDialog`) en voortgangsdialoog (`GlassProgressDialog`).
 */
@Composable
fun StartScreen(
    uiState: StartUiState,
    onWelcomeInfoClick: () -> Unit,
    onWhatsNewInfoClick: () -> Unit,
    onOpenProtocolPdfClick: () -> Unit,
    onSettingsClick: () -> Unit,
    onCheckUpdatesClick: () -> Unit,
    onStartNavigationClick: () -> Unit,
    onStartProtocolClick: () -> Unit,
    onOpenOverviewAndObservationsClick: () -> Unit,
    onOpenCoordinatorMapClick: () -> Unit,
    onOpenAdministrationClick: () -> Unit,
    onExitAppClick: () -> Unit,
    onWelcomeDontShowAgainChanged: (Boolean) -> Unit,
    onDismissWelcomeDialog: () -> Unit,
    onWhatsNewDismissedChanged: (Boolean) -> Unit,
    onDismissWhatsNewDialog: () -> Unit,
    onConfirmUpdateDownload: (StartUpdatePromptInfo) -> Unit,
    onDismissUpdatePrompt: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = AthenaGlassTheme.colors
    val owlPainter = painterResource(GlassBackdrops.Steenuil)
    val scrollState = rememberScrollState()

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(colors.backdropBottom),
    ) {
        // Laag 1a: Gevulde vervaagde achtergrond
        Image(
            painter = owlPainter,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .fillMaxSize()
                .alpha(0.9f)
                .blur(GlassDimensions.BackdropBlurPhone),
        )

        // Laag 1b: Scherpe gecentreerde steenuil
        Image(
            painter = owlPainter,
            contentDescription = null,
            contentScale = ContentScale.Fit,
            modifier = Modifier
                .fillMaxSize()
                .alpha(0.9f),
        )

        // Laag 2: Sterke glass-scrim
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(colors.overlayBgStrong),
        )

        // Laag 3: Voorgrond met systemBarsPadding
        Box(
            modifier = Modifier
                .fillMaxSize()
                .systemBarsPadding(),
        ) {
            // Scrollbare hoofdinhoud (gecentreerd wanneer scherm hoog genoeg is)
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(scrollState)
                    .padding(start = 20.dp, top = 84.dp, end = 20.dp, bottom = 24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                // Optionele update-knop + badge (alleen op platformen met eigen updater, bv. Android; uit op iOS)
                if (uiState.isUpdateFeatureSupported) {
                    Box(
                        modifier = Modifier.padding(bottom = 8.dp),
                    ) {
                        GlassOutlinedButton(
                            text = StartStrings.CHECK_FOR_UPDATES,
                            onClick = onCheckUpdatesClick,
                            enabled = !uiState.isClosingApp,
                            leadingIcon = {
                                Icon(
                                    painter = painterResource(GlassIcons.Sync),
                                    contentDescription = null,
                                    tint = colors.cyanBright,
                                    modifier = Modifier.size(20.dp),
                                )
                            },
                        )

                        if (uiState.hasUpdateAvailableBadge) {
                            StartAlertBadge(
                                containerColor = colors.red,
                                borderColor = null,
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .offset(x = 4.dp, y = (-4).dp),
                            )
                        }
                    }
                }

                // Schermtitel
                Text(
                    text = StartStrings.START_TITLE,
                    color = colors.titleText,
                    textAlign = TextAlign.Center,
                    style = MaterialTheme.typography.displaySmall.copy(
                        fontSize = 28.sp,
                        fontWeight = FontWeight.Bold,
                    ),
                    modifier = Modifier.padding(bottom = 4.dp),
                )

                // Scherm-subtitel
                Text(
                    text = StartStrings.START_SUBTITLE,
                    color = colors.subtitleText,
                    textAlign = TextAlign.Center,
                    style = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.sp),
                    modifier = Modifier.padding(bottom = 18.dp),
                )

                // Centrale GlassCard met profielsamenvatting en actieknoppen
                GlassCard(
                    modifier = Modifier.fillMaxWidth(),
                    cornerRadius = 24.dp,
                    borderWidth = 1.dp,
                    borderColor = colors.cyanStroke,
                    containerColor = colors.cardBg,
                    contentPadding = PaddingValues(20.dp),
                ) {
                    Text(
                        text = uiState.profileSummary,
                        color = colors.subtitleText,
                        textAlign = TextAlign.Center,
                        style = MaterialTheme.typography.bodyLarge.copy(
                            fontSize = 15.sp,
                            lineHeight = 21.sp,
                        ),
                        modifier = Modifier.fillMaxWidth(),
                    )

                    Spacer(modifier = Modifier.height(20.dp))

                    // 1. Start navigatie
                    GlassSecondaryButton(
                        text = StartStrings.START_NAVIGATION_BUTTON,
                        onClick = onStartNavigationClick,
                        enabled = !uiState.isClosingApp,
                        minHeight = 52.dp,
                        modifier = Modifier.fillMaxWidth(),
                        leadingIcon = {
                            Image(
                                painter = painterResource(GlassIcons.MenuDirections),
                                contentDescription = null,
                                modifier = Modifier.size(22.dp),
                            )
                        },
                    )

                    Spacer(modifier = Modifier.height(10.dp))

                    // 2. Start protocol
                    GlassPrimaryButton(
                        text = StartStrings.START_PROTOCOL_BUTTON,
                        onClick = onStartProtocolClick,
                        enabled = !uiState.isClosingApp,
                        minHeight = 52.dp,
                        modifier = Modifier.fillMaxWidth(),
                    )

                    Spacer(modifier = Modifier.height(10.dp))

                    // 3. Overzichtskaart & waarnemingen
                    GlassSecondaryButton(
                        text = StartStrings.START_OPEN_OVERVIEW_AND_OBSERVATIONS,
                        onClick = onOpenOverviewAndObservationsClick,
                        enabled = !uiState.isClosingApp,
                        minHeight = 52.dp,
                        modifier = Modifier.fillMaxWidth(),
                    )

                    // 4. Totaalkaart openen (enkel voor Projectverantwoordelijke)
                    if (uiState.isCoordinator) {
                        Spacer(modifier = Modifier.height(10.dp))
                        GlassSecondaryButton(
                            text = StartStrings.START_OPEN_COORDINATOR_TOTAL_MAP,
                            onClick = onOpenCoordinatorMapClick,
                            enabled = !uiState.isClosingApp,
                            minHeight = 52.dp,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    // 5. Administratie & Export / Administratie & Totaalkaart
                    GlassSecondaryButton(
                        text = uiState.administrationButtonLabel,
                        onClick = onOpenAdministrationClick,
                        enabled = !uiState.isClosingApp,
                        minHeight = 52.dp,
                        modifier = Modifier.fillMaxWidth(),
                    )

                    Spacer(modifier = Modifier.height(10.dp))

                    // 6. App afsluiten
                    GlassOutlinedButton(
                        text = uiState.exitButtonLabel,
                        onClick = onExitAppClick,
                        enabled = !uiState.isClosingApp,
                        minHeight = 52.dp,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }

            // Top-actie-iconen: links (Welkom-info, Wat is nieuw + badge, Protocol-PDF) & rechts (Instellingen)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.TopCenter)
                    .padding(16.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top,
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    StartTopActionFab(
                        icon = GlassIcons.WelcomeInfo,
                        contentDescription = StartStrings.WELCOME_INFO_BUTTON_DESC,
                        enabled = !uiState.isClosingApp,
                        onClick = onWelcomeInfoClick,
                    )

                    Box {
                        StartTopActionFab(
                            icon = GlassIcons.WhatsNew,
                            contentDescription = StartStrings.WHATS_NEW_BUTTON_DESC,
                            enabled = !uiState.isClosingApp,
                            onClick = onWhatsNewInfoClick,
                        )
                        if (uiState.hasUnreadWhatsNewBadge) {
                            StartAlertBadge(
                                containerColor = colors.cyanStroke,
                                borderColor = colors.cyanBright,
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .offset(x = 4.dp, y = (-4).dp),
                            )
                        }
                    }

                    StartTopActionFab(
                        icon = GlassIcons.ProtocolPdf,
                        contentDescription = StartStrings.PROTOCOL_PDF_BUTTON_DESC,
                        enabled = !uiState.isClosingApp,
                        onClick = onOpenProtocolPdfClick,
                    )
                }

                StartTopActionFab(
                    icon = GlassIcons.Settings,
                    contentDescription = StartStrings.PROFILE_SETTINGS_DESC,
                    enabled = !uiState.isClosingApp,
                    onClick = onSettingsClick,
                )
            }
        }

        // Roodlicht-nachtzichtscrim indien actief
        NightVisionRedScrim()
    }

    // Zwevende dialogen
    if (uiState.showWelcomeDialog) {
        WelcomeGuideDialog(
            dontShowAgain = uiState.isWelcomeHiddenOnStartup,
            onDontShowAgainChanged = onWelcomeDontShowAgainChanged,
            onOpenProtocolPdf = onOpenProtocolPdfClick,
            onDismiss = onDismissWelcomeDialog,
            showUpdateFeatureSection = uiState.isUpdateFeatureSupported,
        )
    }

    if (uiState.showWhatsNewDialog) {
        WhatsNewDialog(
            releases = uiState.whatsNewReleases,
            isLatestDismissed = uiState.isLatestWhatsNewDismissed,
            onDismissedChanged = onWhatsNewDismissedChanged,
            onOpenProtocolPdf = onOpenProtocolPdfClick,
            onDismiss = onDismissWhatsNewDialog,
        )
    }

    val updatePrompt = uiState.updatePrompt
    if (updatePrompt != null) {
        GlassConfirmDialog(
            title = StartStrings.UPDATE_AVAILABLE_TITLE,
            message = StartStrings.updateAvailableMessage(
                versionName = updatePrompt.versionName,
                buildNumber = updatePrompt.buildNumber,
            ),
            confirmText = StartStrings.UPDATE_DOWNLOAD_INSTALL,
            onConfirm = { onConfirmUpdateDownload(updatePrompt) },
            dismissText = StartStrings.ACTION_LATER,
            onDismiss = onDismissUpdatePrompt,
        )
    }

    val progressMessage = uiState.progressMessage
    if (!progressMessage.isNullOrBlank()) {
        GlassProgressDialog(message = progressMessage)
    }
}

/**
 * Zwevende 56×56dp Glassmorph top-actieknop (vervangt de Material `FloatingActionButton`s uit `activity_start.xml`
 * met exacte M3 FAB-vorm 16dp, `cardBg`, `cyanStroke`-rand en `cyanBright`-icoon).
 */
@Composable
private fun StartTopActionFab(
    icon: DrawableResource,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val colors = AthenaGlassTheme.colors
    val shape = RoundedCornerShape(16.dp)
    val interactionSource = remember { MutableInteractionSource() }

    Surface(
        modifier = modifier
            .size(56.dp)
            .alpha(if (enabled) 1f else 0.45f)
            .clip(shape)
            .clickable(
                enabled = enabled,
                role = Role.Button,
                interactionSource = interactionSource,
                indication = ripple(color = colors.cyanBright.copy(alpha = 0.25f)),
                onClick = onClick,
            ),
        shape = shape,
        color = colors.cardBg,
        border = BorderStroke(1.dp, colors.cyanStroke),
        tonalElevation = 0.dp,
        shadowElevation = 6.dp,
    ) {
        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                painter = painterResource(icon),
                contentDescription = contentDescription,
                tint = colors.cyanBright,
                modifier = Modifier.size(26.dp),
            )
        }
    }
}

/**
 * Ronde 20×20dp `!`-meldingsbadge voor zowel de updateknop als de "Wat is nieuw?"-knop.
 */
@Composable
private fun StartAlertBadge(
    containerColor: Color,
    borderColor: Color?,
    modifier: Modifier = Modifier,
) {
    val colors = AthenaGlassTheme.colors
    Surface(
        modifier = modifier.size(20.dp),
        shape = CircleShape,
        color = containerColor,
        border = borderColor?.let { BorderStroke(1.5.dp, it) },
        tonalElevation = 0.dp,
        shadowElevation = 8.dp,
    ) {
        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = StartStrings.BADGE_EXCLAMATION,
                color = colors.white,
                textAlign = TextAlign.Center,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontSize = 12.sp,
                    lineHeight = 12.sp,
                    fontWeight = FontWeight.Bold,
                ),
            )
        }
    }
}

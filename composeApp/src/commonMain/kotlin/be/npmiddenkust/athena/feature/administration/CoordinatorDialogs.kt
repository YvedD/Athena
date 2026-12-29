package be.npmiddenkust.athena.feature.administration

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import be.npmiddenkust.athena.CoordinatorSubmissionOverview
import be.npmiddenkust.athena.ImportStrategy
import be.npmiddenkust.athena.data.CoordinatorSubmissionEntity
import be.npmiddenkust.athena.designsystem.AthenaGlassTheme
import be.npmiddenkust.athena.designsystem.GlassBadge
import be.npmiddenkust.athena.designsystem.GlassBadgeStyle
import be.npmiddenkust.athena.designsystem.GlassBorders
import be.npmiddenkust.athena.designsystem.GlassDestructiveButton
import be.npmiddenkust.athena.designsystem.GlassDimensions
import be.npmiddenkust.athena.designsystem.GlassDivider
import be.npmiddenkust.athena.designsystem.GlassFloatingDialog
import be.npmiddenkust.athena.designsystem.GlassOutlinedButton
import be.npmiddenkust.athena.designsystem.GlassPrimaryButton
import be.npmiddenkust.athena.designsystem.GlassRadii
import be.npmiddenkust.athena.designsystem.GlassSectionHeader
import be.npmiddenkust.athena.designsystem.GlassSubCard

/**
 * Coördinator-importbevestigingsdialoog 1-op-1 gebaseerd op `dialog_coordinator_import_confirm.xml`:
 * toont wachtrijvoortgang, statusbadge, inkomende/bestaande samenvatting, waarschuwingsbanner
 * en overschrijf-/samenvoeg-/nieuwe-waarnemer-keuze.
 */
@Composable
fun CoordinatorImportConfirmDialog(
    state: ActiveImportDialogState,
    onSelectStrategy: (ImportStrategy) -> Unit,
    onConfirm: () -> Unit,
    onSkip: () -> Unit,
) {
    val colors = AthenaGlassTheme.colors
    val parsed = state.preview.parsed
    val match = state.preview.match
    val existing = match.existingSubmission
    val isPartial = parsed.exportScope.equals(
        CoordinatorSubmissionEntity.SCOPE_PARTIAL,
        ignoreCase = true,
    )
    val matchedByIdentity = match.matchedByIdentity
    val needsStrategyChoice = existing != null && (isPartial || matchedByIdentity)

    val warningText = when {
        existing != null && isPartial && matchedByIdentity ->
            AdministrationStrings.importWarningPartialAndIdentity(existing.observerName)
        existing != null && isPartial ->
            AdministrationStrings.IMPORT_WARNING_PARTIAL
        existing != null && matchedByIdentity ->
            AdministrationStrings.importWarningIdentity(existing.observerName)
        existing == null && isPartial ->
            AdministrationStrings.IMPORT_WARNING_PARTIAL
        else -> null
    }
    val showSafeReplaceNote = existing != null && !isPartial && !matchedByIdentity

    GlassFloatingDialog(
        onDismissRequest = onSkip,
        dismissOnBackPress = true,
        dismissOnClickOutside = false,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState()),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                when {
                    matchedByIdentity -> {
                        Surface(
                            shape = RoundedCornerShape(GlassRadii.Pill),
                            color = colors.tilePendingBg,
                            border = BorderStroke(GlassBorders.Badge, colors.orange),
                            tonalElevation = 0.dp,
                        ) {
                            Text(
                                text = AdministrationStrings.IMPORT_BADGE_IDENTITY_MATCH,
                                color = colors.orange,
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                            )
                        }
                    }
                    existing != null -> {
                        GlassBadge(
                            text = AdministrationStrings.IMPORT_BADGE_UPDATE,
                            style = GlassBadgeStyle.IMPROVED,
                        )
                    }
                    else -> {
                        GlassBadge(
                            text = AdministrationStrings.IMPORT_BADGE_NEW,
                            style = GlassBadgeStyle.NEW,
                        )
                    }
                }
                if (state.queueSize > 1) {
                    Text(
                        text = AdministrationStrings.importQueueProgress(
                            current = state.queueIndex + 1,
                            total = state.queueSize,
                        ),
                        color = colors.subtitleText,
                        style = MaterialTheme.typography.bodySmall,
                        textAlign = TextAlign.End,
                        modifier = Modifier
                            .weight(1f)
                            .padding(start = 8.dp),
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = parsed.observerName,
                color = colors.titleText,
                style = MaterialTheme.typography.titleLarge.copy(
                    fontSize = 19.sp,
                    fontWeight = FontWeight.Bold,
                ),
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = AdministrationStrings.importFileInfo(
                    fileName = parsed.sourceFileName,
                    isPartial = isPartial,
                    exportedDate = AdministrationStrings.formatDateTime(parsed.exportedAtMillis),
                ),
                color = colors.subtitleText,
                style = MaterialTheme.typography.bodySmall,
            )

            // Samenvatting nieuwe inzending
            Spacer(modifier = Modifier.height(12.dp))
            GlassSubCard(modifier = Modifier.fillMaxWidth()) {
                GlassSectionHeader(text = AdministrationStrings.IMPORT_INCOMING_HEADER)
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = AdministrationStrings.importIncomingStats(
                        obs = parsed.observations.size,
                        visits = parsed.stationVisits.size,
                        nullVisits = parsed.nullVisitCount,
                        links = parsed.simultaneousLinks.size,
                        utms = parsed.countedUtmCodes.size,
                    ),
                    color = colors.titleText,
                    style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.sp),
                )
                if (parsed.countedUtmCodes.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = AdministrationStrings.liveUtms(
                            AdministrationStrings.formatUtmPreview(parsed.countedUtmCodes),
                        ),
                        color = colors.subtitleText,
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }

            // Vergelijking met bestaande gegevens
            if (existing != null) {
                Spacer(modifier = Modifier.height(10.dp))
                GlassSubCard(modifier = Modifier.fillMaxWidth()) {
                    GlassSectionHeader(text = AdministrationStrings.IMPORT_EXISTING_HEADER)
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = AdministrationStrings.importExistingStats(
                            name = existing.observerName,
                            obs = existing.observationCount,
                            visits = match.existingStationVisitCount,
                            links = match.existingSimultaneousLinkCount,
                            utms = match.existingCountedUtmCodes.size,
                            updated = AdministrationStrings.formatDateTime(existing.importedAtMillis),
                        ),
                        color = colors.subtitleText,
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }

            // Waarschuwingsbanner
            if (warningText != null) {
                Spacer(modifier = Modifier.height(10.dp))
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(GlassRadii.SubCard),
                    color = colors.tilePendingBg,
                    border = BorderStroke(GlassBorders.SubCard, colors.orange),
                    tonalElevation = 0.dp,
                ) {
                    Text(
                        text = warningText,
                        color = colors.orange,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(12.dp),
                    )
                }
            }

            // Strategiekeuze
            if (needsStrategyChoice) {
                Spacer(modifier = Modifier.height(12.dp))
                GlassSubCard(modifier = Modifier.fillMaxWidth()) {
                    GlassSectionHeader(text = AdministrationStrings.IMPORT_STRATEGY_HEADER)
                    Spacer(modifier = Modifier.height(6.dp))
                    if (isPartial) {
                        ImportStrategyOptionRow(
                            label = AdministrationStrings.IMPORT_STRATEGY_MERGE,
                            selected = state.selectedStrategy == ImportStrategy.MERGE_PARTIAL,
                            onClick = { onSelectStrategy(ImportStrategy.MERGE_PARTIAL) },
                        )
                    }
                    ImportStrategyOptionRow(
                        label = AdministrationStrings.IMPORT_STRATEGY_REPLACE,
                        selected = state.selectedStrategy == ImportStrategy.REPLACE_OBSERVER,
                        onClick = { onSelectStrategy(ImportStrategy.REPLACE_OBSERVER) },
                    )
                    if (matchedByIdentity) {
                        ImportStrategyOptionRow(
                            label = AdministrationStrings.IMPORT_STRATEGY_NEW_OBSERVER,
                            selected = state.selectedStrategy == ImportStrategy.IMPORT_AS_NEW_OBSERVER,
                            onClick = { onSelectStrategy(ImportStrategy.IMPORT_AS_NEW_OBSERVER) },
                        )
                    }
                }
            }

            if (showSafeReplaceNote) {
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = AdministrationStrings.IMPORT_SAFE_REPLACE_NOTE,
                    color = colors.green,
                    style = MaterialTheme.typography.bodySmall,
                )
            }

            Spacer(modifier = Modifier.height(14.dp))
            GlassDivider()
            Spacer(modifier = Modifier.height(12.dp))

            GlassPrimaryButton(
                text = if (existing != null) {
                    AdministrationStrings.IMPORT_CONFIRM_UPDATE_BUTTON
                } else {
                    AdministrationStrings.IMPORT_CONFIRM_BUTTON
                },
                onClick = onConfirm,
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(modifier = Modifier.height(8.dp))
            GlassOutlinedButton(
                text = AdministrationStrings.IMPORT_CANCEL_BUTTON,
                onClick = onSkip,
                minHeight = GlassDimensions.MinTouchTarget,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
private fun ImportStrategyOptionRow(
    label: String,
    selected: Boolean,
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
            color = colors.titleText,
            style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.sp),
            modifier = Modifier.weight(1f),
        )
    }
}

/**
 * Bevestigingsdialoog voor het verwijderen van een geïmporteerde waarnemer
 * (`dialog_coordinator_delete_confirm.xml`).
 */
@Composable
fun CoordinatorDeleteConfirmDialog(
    overview: CoordinatorSubmissionOverview,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = AthenaGlassTheme.colors
    val sub = overview.submission

    GlassFloatingDialog(
        onDismissRequest = onDismiss,
        dismissOnBackPress = true,
        dismissOnClickOutside = true,
    ) {
        Text(
            text = AdministrationStrings.COORDINATOR_DELETE_DIALOG_TITLE,
            color = colors.titleText,
            style = MaterialTheme.typography.titleLarge.copy(
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
            ),
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = AdministrationStrings.deleteDialogMessage(
                name = sub.observerName,
                obs = sub.observationCount,
                visits = overview.stationVisitCount,
                links = overview.simultaneousLinkCount,
            ),
            color = colors.subtitleText,
            style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.sp),
        )
        Spacer(modifier = Modifier.height(14.dp))
        GlassDivider()
        Spacer(modifier = Modifier.height(12.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            GlassOutlinedButton(
                text = AdministrationStrings.ACTION_CANCEL,
                onClick = onDismiss,
                modifier = Modifier.weight(1f),
            )
            GlassDestructiveButton(
                text = AdministrationStrings.COORDINATOR_DELETE_BUTTON,
                onClick = onConfirm,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

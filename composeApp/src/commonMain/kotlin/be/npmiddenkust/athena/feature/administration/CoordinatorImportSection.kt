package be.npmiddenkust.athena.feature.administration

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import be.npmiddenkust.athena.CoordinatorSubmissionOverview
import be.npmiddenkust.athena.SurveyExportFormat
import be.npmiddenkust.athena.data.CoordinatorSubmissionEntity
import be.npmiddenkust.athena.designsystem.AthenaGlassTheme
import be.npmiddenkust.athena.designsystem.GlassBadge
import be.npmiddenkust.athena.designsystem.GlassBadgeStyle
import be.npmiddenkust.athena.designsystem.GlassBorders
import be.npmiddenkust.athena.designsystem.GlassCard
import be.npmiddenkust.athena.designsystem.GlassDestructiveButton
import be.npmiddenkust.athena.designsystem.GlassDimensions
import be.npmiddenkust.athena.designsystem.GlassDivider
import be.npmiddenkust.athena.designsystem.GlassOutlinedButton
import be.npmiddenkust.athena.designsystem.GlassPrimaryButton
import be.npmiddenkust.athena.designsystem.GlassRadii
import be.npmiddenkust.athena.designsystem.GlassSecondaryButton
import be.npmiddenkust.athena.designsystem.GlassSectionHeader
import be.npmiddenkust.athena.designsystem.GlassSubCard

/**
 * Kaart 4 op het Administratiescherm (uitsluitend zichtbaar voor `PROJECT_COORDINATOR`):
 * inzendingen importeren, `Athena/imports` scannen, Totaalkaart openen, geconsolideerde
 * CSV/GeoJSON-export en de lijst van geïmporteerde waarnemers ([SubmissionCard]).
 */
@Composable
fun CoordinatorImportSection(
    submissions: List<CoordinatorSubmissionOverview>,
    canScanImportsFolder: Boolean,
    includeOwnData: Boolean,
    controlsEnabled: Boolean,
    onImportSubmissionsClick: () -> Unit,
    onScanImportsFolderClick: () -> Unit,
    onOpenTotalMapClick: () -> Unit,
    onIncludeOwnDataChanged: (Boolean) -> Unit,
    onExportConsolidatedClick: (SurveyExportFormat) -> Unit,
    onDeleteSubmissionClick: (CoordinatorSubmissionOverview) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = AthenaGlassTheme.colors

    GlassCard(
        modifier = modifier.fillMaxWidth(),
        borderColor = colors.green,
        borderWidth = 1.4.dp,
    ) {
        GlassSectionHeader(
            text = AdministrationStrings.CARD_COORDINATOR_TITLE,
            color = colors.green,
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = AdministrationStrings.CARD_COORDINATOR_SUBTITLE,
            color = colors.subtitleText,
            style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.sp),
        )

        Spacer(modifier = Modifier.height(14.dp))
        GlassPrimaryButton(
            text = AdministrationStrings.COORDINATOR_IMPORT_BUTTON,
            onClick = onImportSubmissionsClick,
            enabled = controlsEnabled,
            minHeight = 52.dp,
            modifier = Modifier.fillMaxWidth(),
        )

        if (canScanImportsFolder) {
            Spacer(modifier = Modifier.height(10.dp))
            GlassSecondaryButton(
                text = AdministrationStrings.COORDINATOR_SCAN_IMPORTS_BUTTON,
                onClick = onScanImportsFolderClick,
                enabled = controlsEnabled,
                modifier = Modifier.fillMaxWidth(),
            )
        }

        Spacer(modifier = Modifier.height(10.dp))
        GlassSecondaryButton(
            text = AdministrationStrings.COORDINATOR_TOTAL_MAP_BUTTON,
            onClick = onOpenTotalMapClick,
            enabled = controlsEnabled,
            modifier = Modifier.fillMaxWidth(),
        )

        // Geconsolideerde export
        Spacer(modifier = Modifier.height(12.dp))
        GlassSubCard(modifier = Modifier.fillMaxWidth()) {
            GlassSectionHeader(text = AdministrationStrings.COORDINATOR_CONSOLIDATED_HEADER)
            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = AdministrationStrings.COORDINATOR_INCLUDE_OWN_DATA,
                    color = colors.titleText,
                    style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.sp),
                    modifier = Modifier.weight(1f),
                )
                Spacer(modifier = Modifier.width(8.dp))
                Switch(
                    checked = includeOwnData,
                    onCheckedChange = onIncludeOwnDataChanged,
                    enabled = controlsEnabled,
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = colors.white,
                        checkedTrackColor = colors.cyanBright,
                        uncheckedThumbColor = colors.subtitleText,
                        uncheckedTrackColor = colors.cardBg,
                        uncheckedBorderColor = colors.cyanStroke,
                    ),
                )
            }
            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                GlassOutlinedButton(
                    text = AdministrationStrings.COORDINATOR_EXPORT_CSV_BUTTON,
                    onClick = { onExportConsolidatedClick(SurveyExportFormat.CSV) },
                    enabled = controlsEnabled,
                    modifier = Modifier.weight(1f),
                )
                GlassOutlinedButton(
                    text = AdministrationStrings.COORDINATOR_EXPORT_GEOJSON_BUTTON,
                    onClick = { onExportConsolidatedClick(SurveyExportFormat.GEOJSON) },
                    enabled = controlsEnabled,
                    modifier = Modifier.weight(1f),
                )
            }
        }

        Spacer(modifier = Modifier.height(14.dp))
        GlassDivider()
        Spacer(modifier = Modifier.height(12.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = AdministrationStrings.COORDINATOR_OBSERVERS_HEADER,
                color = colors.titleText,
                style = MaterialTheme.typography.titleSmall,
                modifier = Modifier.weight(1f),
            )
            if (submissions.isNotEmpty()) {
                val totalObs = submissions.sumOf { it.submission.observationCount }
                GlassBadge(
                    text = AdministrationStrings.observersBadge(submissions.size, totalObs),
                    style = GlassBadgeStyle.IMPROVED,
                )
            }
        }

        Spacer(modifier = Modifier.height(8.dp))
        GlassSubCard(modifier = Modifier.fillMaxWidth()) {
            if (submissions.isEmpty()) {
                Text(
                    text = AdministrationStrings.COORDINATOR_OBSERVERS_EMPTY,
                    color = colors.subtitleText,
                    style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.sp),
                )
            } else {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    submissions.forEach { overview ->
                        SubmissionCard(
                            overview = overview,
                            controlsEnabled = controlsEnabled,
                            onDeleteClick = { onDeleteSubmissionClick(overview) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun SubmissionCard(
    overview: CoordinatorSubmissionOverview,
    controlsEnabled: Boolean,
    onDeleteClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = AthenaGlassTheme.colors
    val sub = overview.submission
    val isPartial = sub.exportScope.equals(
        CoordinatorSubmissionEntity.SCOPE_PARTIAL,
        ignoreCase = true,
    )
    val metaParts = buildList {
        if (sub.observerEmail.isNotBlank()) add(sub.observerEmail)
        if (sub.municipality.isNotBlank()) add(sub.municipality)
        if (sub.sourceFileName.isNotBlank()) add(sub.sourceFileName)
    }

    GlassCard(
        modifier = modifier.fillMaxWidth(),
        cornerRadius = GlassRadii.Panel,
        borderWidth = GlassBorders.SubCard,
        containerColor = colors.tileBg,
        contentPadding = PaddingValues(12.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = sub.observerName,
                color = colors.titleText,
                style = MaterialTheme.typography.titleMedium.copy(
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                ),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .weight(1f)
                    .padding(end = 8.dp),
            )
            if (isPartial) {
                Surface(
                    shape = RoundedCornerShape(GlassRadii.Pill),
                    color = colors.tilePendingBg,
                    border = BorderStroke(GlassBorders.Badge, colors.orange),
                    tonalElevation = 0.dp,
                ) {
                    Text(
                        text = AdministrationStrings.COORDINATOR_SCOPE_PARTIAL_BADGE,
                        color = colors.orange,
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                    )
                }
            } else {
                GlassBadge(
                    text = AdministrationStrings.COORDINATOR_SCOPE_FULL_BADGE,
                    style = GlassBadgeStyle.NEW,
                )
            }
        }

        if (metaParts.isNotEmpty()) {
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = metaParts.joinToString(" • "),
                color = colors.subtitleText,
                style = MaterialTheme.typography.bodySmall,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }

        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = AdministrationStrings.submissionStats(
                utms = overview.countedUtmCodes.size,
                obs = sub.observationCount,
                visits = overview.stationVisitCount,
                links = overview.simultaneousLinkCount,
            ),
            color = colors.titleText,
            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold),
        )

        if (overview.countedUtmCodes.isNotEmpty()) {
            Spacer(modifier = Modifier.height(3.dp))
            Text(
                text = AdministrationStrings.liveUtms(
                    AdministrationStrings.formatUtmPreview(overview.countedUtmCodes),
                ),
                color = colors.subtitleText,
                style = MaterialTheme.typography.labelSmall,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }

        Spacer(modifier = Modifier.height(10.dp))
        GlassDivider()
        Spacer(modifier = Modifier.height(8.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = AdministrationStrings.submissionUpdated(
                    AdministrationStrings.formatDateTime(sub.importedAtMillis),
                ),
                color = colors.subtitleText,
                style = MaterialTheme.typography.labelSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .weight(1f)
                    .padding(end = 8.dp),
            )
            GlassDestructiveButton(
                text = AdministrationStrings.COORDINATOR_DELETE_BUTTON,
                onClick = onDeleteClick,
                enabled = controlsEnabled,
                minHeight = GlassDimensions.MinTouchTarget,
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
            )
        }
    }
}

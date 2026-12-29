package be.npmiddenkust.athena.feature.administration

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import be.npmiddenkust.athena.CoordinatorSubmissionOverview
import be.npmiddenkust.athena.ExportScope
import be.npmiddenkust.athena.ImportStrategy
import be.npmiddenkust.athena.SurveyExportFormat
import be.npmiddenkust.athena.UserRole
import be.npmiddenkust.athena.designsystem.AthenaGlassTheme
import be.npmiddenkust.athena.designsystem.GlassBackdropScaffold
import be.npmiddenkust.athena.designsystem.GlassBackdrops
import be.npmiddenkust.athena.designsystem.GlassBadgeStyle
import be.npmiddenkust.athena.designsystem.GlassDimensions
import be.npmiddenkust.athena.designsystem.GlassProgressDialog
import be.npmiddenkust.athena.designsystem.GlassScreenHeader
import be.npmiddenkust.athena.designsystem.GlassScrimStrength

/**
 * Multiplatform Administratiescherm (`AdministrationScreen`), samengesteld uit de modulaire
 * secties voor profiel & rol, uitwisseling & wetenschappelijke export, coördinatorbeheer
 * en de 3-traps Harde RESET.
 */
@Composable
fun AdministrationScreen(
    uiState: AdministrationUiState,
    onBackClick: () -> Unit,
    onFormChange: ((AdministrationFormState) -> AdministrationFormState) -> Unit,
    onRoleSelected: (UserRole) -> Unit,
    onSaveRoleSettingsClick: () -> Unit,
    onScopeSelected: (ExportScope) -> Unit,
    onYearSelected: (Int?) -> Unit,
    onToggleRound: (Int) -> Unit,
    onToggleUtm: (String) -> Unit,
    onEmailToCoordinatorClick: () -> Unit,
    onSaveExchangeJsonClick: () -> Unit,
    onExportScientificClick: (SurveyExportFormat) -> Unit,
    onImportSubmissionsClick: () -> Unit,
    onScanImportsFolderClick: () -> Unit,
    onOpenTotalMapClick: () -> Unit,
    onIncludeOwnDataChanged: (Boolean) -> Unit,
    onExportConsolidatedClick: (SurveyExportFormat) -> Unit,
    onRequestDeleteSubmission: (CoordinatorSubmissionOverview) -> Unit,
    onSelectImportStrategy: (ImportStrategy) -> Unit,
    onConfirmImportItem: () -> Unit,
    onSkipImportItem: () -> Unit,
    onConfirmDeleteSubmission: () -> Unit,
    onDismissDeleteSubmission: () -> Unit,
    onRequestHardResetClick: () -> Unit,
    onAdvanceHardResetStep: () -> Unit,
    onDismissHardResetDialog: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = AthenaGlassTheme.colors
    val isTablet = AthenaGlassTheme.isTabletLayout
    val controlsEnabled = !uiState.isBusy
    val scrollState = rememberScrollState()

    LaunchedEffect(uiState.scrollToTopToken) {
        if (uiState.scrollToTopToken > 0) {
            scrollState.animateScrollTo(0)
        }
    }

    GlassBackdropScaffold(
        backdropResource = GlassBackdrops.Steenuil,
        backdropBlurRadius = GlassDimensions.BackdropBlurPhone,
        scrimStrength = GlassScrimStrength.STRONG,
        maxContentWidth = GlassDimensions.TabletFormMaxWidth,
        header = {
            GlassScreenHeader(
                title = AdministrationStrings.TITLE,
                subtitle = if (uiState.isPersistedCoordinator) {
                    AdministrationStrings.SUBTITLE_COORDINATOR
                } else {
                    AdministrationStrings.SUBTITLE_OBSERVER
                },
                onBackClick = onBackClick,
                backLabel = AdministrationStrings.ACTION_BACK,
                badgeText = if (uiState.isPersistedCoordinator) {
                    AdministrationStrings.ROLE_BADGE_COORDINATOR
                } else {
                    AdministrationStrings.ROLE_BADGE_OBSERVER
                },
                badgeStyle = if (uiState.isPersistedCoordinator) {
                    GlassBadgeStyle.NEW
                } else {
                    GlassBadgeStyle.IMPROVED
                },
            )
        },
        modifier = modifier,
    ) {
        if (uiState.isLoading) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(24.dp),
                contentAlignment = Alignment.Center,
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    CircularProgressIndicator(color = colors.cyanBright)
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = AdministrationStrings.LOADING,
                        color = colors.subtitleText,
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }
        } else if (isTablet) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(scrollState)
                    .padding(start = 16.dp, top = 16.dp, end = 16.dp, bottom = 28.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                    verticalAlignment = Alignment.Top,
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        RoleProfileSection(
                            form = uiState.form,
                            controlsEnabled = controlsEnabled,
                            onFormChange = onFormChange,
                            onRoleSelected = onRoleSelected,
                            onSaveClick = onSaveRoleSettingsClick,
                        )

                        if (uiState.isPersistedCoordinator) {
                            CoordinatorImportSection(
                                submissions = uiState.coordinatorSubmissions,
                                canScanImportsFolder = uiState.canScanImportsFolder,
                                includeOwnData = uiState.includeOwnDataInCoordinatorExport,
                                controlsEnabled = controlsEnabled,
                                onImportSubmissionsClick = onImportSubmissionsClick,
                                onScanImportsFolderClick = onScanImportsFolderClick,
                                onOpenTotalMapClick = onOpenTotalMapClick,
                                onIncludeOwnDataChanged = onIncludeOwnDataChanged,
                                onExportConsolidatedClick = onExportConsolidatedClick,
                                onDeleteSubmissionClick = onRequestDeleteSubmission,
                            )
                        }
                    }

                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        ExchangeAndExportSection(
                            uiState = uiState,
                            controlsEnabled = controlsEnabled,
                            onScopeSelected = onScopeSelected,
                            onYearSelected = onYearSelected,
                            onToggleRound = onToggleRound,
                            onToggleUtm = onToggleUtm,
                            onEmailClick = onEmailToCoordinatorClick,
                            onSaveExchangeJsonClick = onSaveExchangeJsonClick,
                            onExportScientificClick = onExportScientificClick,
                        )

                        if (uiState.isHardResetSupported) {
                            HardResetSection(
                                controlsEnabled = controlsEnabled,
                                onRequestHardResetClick = onRequestHardResetClick,
                            )
                        }
                    }
                }
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(scrollState)
                    .padding(start = 16.dp, top = 16.dp, end = 16.dp, bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                RoleProfileSection(
                    form = uiState.form,
                    controlsEnabled = controlsEnabled,
                    onFormChange = onFormChange,
                    onRoleSelected = onRoleSelected,
                    onSaveClick = onSaveRoleSettingsClick,
                )

                ExchangeAndExportSection(
                    uiState = uiState,
                    controlsEnabled = controlsEnabled,
                    onScopeSelected = onScopeSelected,
                    onYearSelected = onYearSelected,
                    onToggleRound = onToggleRound,
                    onToggleUtm = onToggleUtm,
                    onEmailClick = onEmailToCoordinatorClick,
                    onSaveExchangeJsonClick = onSaveExchangeJsonClick,
                    onExportScientificClick = onExportScientificClick,
                )

                if (uiState.isPersistedCoordinator) {
                    CoordinatorImportSection(
                        submissions = uiState.coordinatorSubmissions,
                        canScanImportsFolder = uiState.canScanImportsFolder,
                        includeOwnData = uiState.includeOwnDataInCoordinatorExport,
                        controlsEnabled = controlsEnabled,
                        onImportSubmissionsClick = onImportSubmissionsClick,
                        onScanImportsFolderClick = onScanImportsFolderClick,
                        onOpenTotalMapClick = onOpenTotalMapClick,
                        onIncludeOwnDataChanged = onIncludeOwnDataChanged,
                        onExportConsolidatedClick = onExportConsolidatedClick,
                        onDeleteSubmissionClick = onRequestDeleteSubmission,
                    )
                }

                if (uiState.isHardResetSupported) {
                    HardResetSection(
                        controlsEnabled = controlsEnabled,
                        onRequestHardResetClick = onRequestHardResetClick,
                    )
                }
            }
        }
    }

    // Coördinator-importbevestigingsdialoog
    uiState.activeImportDialog?.let { activeImport ->
        CoordinatorImportConfirmDialog(
            state = activeImport,
            onSelectStrategy = onSelectImportStrategy,
            onConfirm = onConfirmImportItem,
            onSkip = onSkipImportItem,
        )
    }

    // Verwijderbevestiging waarnemer
    uiState.deleteConfirmTarget?.let { target ->
        CoordinatorDeleteConfirmDialog(
            overview = target,
            onConfirm = onConfirmDeleteSubmission,
            onDismiss = onDismissDeleteSubmission,
        )
    }

    // 3-traps Harde RESET bevestigingsdialoog
    uiState.hardResetDialog?.let { hardResetState ->
        HardResetConfirmDialog(
            state = hardResetState,
            onAdvanceStep = onAdvanceHardResetStep,
            onDismiss = onDismissHardResetDialog,
        )
    }

    // Voortgangsdialoog bij langdurige operaties
    uiState.progressMessage?.let { message ->
        GlassProgressDialog(message = message)
    }
}

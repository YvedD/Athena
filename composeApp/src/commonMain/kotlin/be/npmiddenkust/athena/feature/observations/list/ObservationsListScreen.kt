package be.npmiddenkust.athena.feature.observations.list

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items as gridItems
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import be.npmiddenkust.athena.designsystem.AthenaGlassTheme
import be.npmiddenkust.athena.designsystem.GlassBackdrops
import be.npmiddenkust.athena.designsystem.GlassBackdropScaffold
import be.npmiddenkust.athena.designsystem.GlassChip
import be.npmiddenkust.athena.designsystem.GlassConfirmDialog
import be.npmiddenkust.athena.designsystem.GlassDimensions
import be.npmiddenkust.athena.designsystem.GlassDropdown
import be.npmiddenkust.athena.designsystem.GlassOutlinedButton
import be.npmiddenkust.athena.designsystem.GlassProgressDialog
import be.npmiddenkust.athena.designsystem.GlassRadii
import be.npmiddenkust.athena.designsystem.GlassScrimStrength
import be.npmiddenkust.athena.designsystem.GlassSecondaryButton
import be.npmiddenkust.athena.designsystem.GlassSubCard
import be.npmiddenkust.athena.designsystem.GlassTextField

/**
 * Multiplatform Waarnemingenlijst (`ObservationsListScreen`), gebaseerd op
 * `activity_observations.xml` en `fragment_observations.xml`.
 *
 * Wanneer [showTopBarAndBackdrop] `true` is (standaard bij `ObservationsActivity` / standalone),
 * toont het scherm de volledige [GlassBackdropScaffold] met terugknop en vervaagde steenuil-achtergrond.
 * Wanneer [showTopBarAndBackdrop] `false` is (ingebed in een bestaand tab-/fragmentkader),
 * wordt alleen de lijst- en filterinhoud gerenderd.
 */
@Composable
fun ObservationsListScreen(
    uiState: ObservationsListUiState,
    onExportCsvClick: () -> Unit,
    onExportGeoJsonClick: () -> Unit,
    onOpenAdministrationClick: () -> Unit,
    onFilterModeSelected: (ObservationRecordFilterMode) -> Unit,
    onSearchQueryChanged: (String) -> Unit,
    onYearFilterSelected: (Int?) -> Unit,
    onRoundFilterSelected: (Int?) -> Unit,
    onUtmBlockFilterSelected: (String?) -> Unit,
    onClearAllFiltersClick: () -> Unit,
    onManageItemClick: (ObservationListItemUi) -> Unit,
    onRequestDeleteItemClick: (ObservationListItemUi) -> Unit,
    onConfirmDeleteClick: () -> Unit,
    onDismissDeleteDialog: () -> Unit,
    modifier: Modifier = Modifier,
    showTopBarAndBackdrop: Boolean = true,
    onBackClick: (() -> Unit)? = null,
) {
    if (showTopBarAndBackdrop) {
        GlassBackdropScaffold(
            title = ObservationsListStrings.TITLE,
            subtitle = ObservationsListStrings.SUBTITLE,
            onBackClick = onBackClick,
            backLabel = ObservationsListStrings.ACTION_BACK,
            backdropResource = GlassBackdrops.Steenuil,
            backdropBlurRadius = GlassDimensions.BackdropBlurPhone,
            scrimStrength = GlassScrimStrength.STRONG,
            maxContentWidth = GlassDimensions.TabletFormMaxWidth,
            modifier = modifier,
        ) {
            ObservationsListBody(
                uiState = uiState,
                onExportCsvClick = onExportCsvClick,
                onExportGeoJsonClick = onExportGeoJsonClick,
                onOpenAdministrationClick = onOpenAdministrationClick,
                onFilterModeSelected = onFilterModeSelected,
                onSearchQueryChanged = onSearchQueryChanged,
                onYearFilterSelected = onYearFilterSelected,
                onRoundFilterSelected = onRoundFilterSelected,
                onUtmBlockFilterSelected = onUtmBlockFilterSelected,
                onClearAllFiltersClick = onClearAllFiltersClick,
                onManageItemClick = onManageItemClick,
                onRequestDeleteItemClick = onRequestDeleteItemClick,
            )
        }
    } else {
        ObservationsListBody(
            uiState = uiState,
            onExportCsvClick = onExportCsvClick,
            onExportGeoJsonClick = onExportGeoJsonClick,
            onOpenAdministrationClick = onOpenAdministrationClick,
            onFilterModeSelected = onFilterModeSelected,
            onSearchQueryChanged = onSearchQueryChanged,
            onYearFilterSelected = onYearFilterSelected,
            onRoundFilterSelected = onRoundFilterSelected,
            onUtmBlockFilterSelected = onUtmBlockFilterSelected,
            onClearAllFiltersClick = onClearAllFiltersClick,
            onManageItemClick = onManageItemClick,
            onRequestDeleteItemClick = onRequestDeleteItemClick,
            modifier = modifier,
        )
    }

    uiState.pendingDeletion?.let { pending ->
        val isVisit = pending is PendingRecordDeletion.StationVisit
        GlassConfirmDialog(
            title = if (isVisit) {
                ObservationsListStrings.VISIT_DELETE_TITLE
            } else {
                ObservationsListStrings.OBS_DELETE_TITLE
            },
            message = if (isVisit) {
                ObservationsListStrings.VISIT_DELETE_MESSAGE
            } else {
                ObservationsListStrings.OBS_DELETE_MESSAGE
            },
            confirmText = ObservationsListStrings.ACTION_DELETE,
            dismissText = ObservationsListStrings.ACTION_CANCEL,
            destructive = true,
            onConfirm = onConfirmDeleteClick,
            onDismiss = onDismissDeleteDialog,
        )
    }

    uiState.progressMessage?.let { msg ->
        GlassProgressDialog(message = msg)
    }
}

@Composable
private fun ObservationsListBody(
    uiState: ObservationsListUiState,
    onExportCsvClick: () -> Unit,
    onExportGeoJsonClick: () -> Unit,
    onOpenAdministrationClick: () -> Unit,
    onFilterModeSelected: (ObservationRecordFilterMode) -> Unit,
    onSearchQueryChanged: (String) -> Unit,
    onYearFilterSelected: (Int?) -> Unit,
    onRoundFilterSelected: (Int?) -> Unit,
    onUtmBlockFilterSelected: (String?) -> Unit,
    onClearAllFiltersClick: () -> Unit,
    onManageItemClick: (ObservationListItemUi) -> Unit,
    onRequestDeleteItemClick: (ObservationListItemUi) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = AthenaGlassTheme.colors
    val isTablet = AthenaGlassTheme.isTabletLayout
    val exportEnabled = !uiState.isExporting && uiState.progressMessage == null

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 14.dp),
    ) {
        // Export CSV & GeoJSON + Administratie knoppenrij
        if (isTablet) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                GlassOutlinedButton(
                    text = ObservationsListStrings.EXPORT_CSV,
                    onClick = onExportCsvClick,
                    enabled = exportEnabled,
                    minHeight = GlassDimensions.MinTouchTarget,
                    modifier = Modifier.weight(1f),
                )
                GlassOutlinedButton(
                    text = ObservationsListStrings.EXPORT_GEOJSON,
                    onClick = onExportGeoJsonClick,
                    enabled = exportEnabled,
                    minHeight = GlassDimensions.MinTouchTarget,
                    modifier = Modifier.weight(1f),
                )
                GlassSecondaryButton(
                    text = ObservationsListStrings.OPEN_ADMINISTRATION,
                    onClick = onOpenAdministrationClick,
                    minHeight = GlassDimensions.MinTouchTarget,
                    modifier = Modifier.weight(1.2f),
                )
            }
        } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                GlassOutlinedButton(
                    text = ObservationsListStrings.EXPORT_CSV,
                    onClick = onExportCsvClick,
                    enabled = exportEnabled,
                    minHeight = GlassDimensions.MinTouchTarget,
                    modifier = Modifier.weight(1f),
                )
                GlassOutlinedButton(
                    text = ObservationsListStrings.EXPORT_GEOJSON,
                    onClick = onExportGeoJsonClick,
                    enabled = exportEnabled,
                    minHeight = GlassDimensions.MinTouchTarget,
                    modifier = Modifier.weight(1f),
                )
            }

            Spacer(modifier = Modifier.height(8.dp))

            GlassSecondaryButton(
                text = ObservationsListStrings.OPEN_ADMINISTRATION,
                onClick = onOpenAdministrationClick,
                minHeight = GlassDimensions.MinTouchTarget,
                modifier = Modifier.fillMaxWidth(),
            )
        }

        Spacer(modifier = Modifier.height(12.dp))

        // Filterpaneel (type-chips, jaar/ronde/UTM-filters en vrije zoekbalk)
        ObservationsFilterCard(
            uiState = uiState,
            onFilterModeSelected = onFilterModeSelected,
            onSearchQueryChanged = onSearchQueryChanged,
            onYearFilterSelected = onYearFilterSelected,
            onRoundFilterSelected = onRoundFilterSelected,
            onUtmBlockFilterSelected = onUtmBlockFilterSelected,
            onClearAllFiltersClick = onClearAllFiltersClick,
        )

        if (!uiState.emptyStateMessage.isNullOrBlank()) {
            Text(
                text = uiState.emptyStateMessage,
                color = colors.titleText,
                style = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.sp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 16.dp, start = 12.dp, end = 12.dp, bottom = 12.dp),
            )
        } else if (isTablet) {
            LazyVerticalGrid(
                columns = GridCells.Fixed(2),
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .padding(top = 12.dp),
                contentPadding = PaddingValues(bottom = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                gridItems(
                    items = uiState.items,
                    key = { "${it.isStationVisit}_${it.id}" },
                ) { item ->
                    ObservationListItemCard(
                        item = item,
                        onManageClick = { onManageItemClick(item) },
                        onDeleteClick = { onRequestDeleteItemClick(item) },
                    )
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .padding(top = 12.dp),
                contentPadding = PaddingValues(bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                items(
                    items = uiState.items,
                    key = { "${it.isStationVisit}_${it.id}" },
                ) { item ->
                    ObservationListItemCard(
                        item = item,
                        onManageClick = { onManageItemClick(item) },
                        onDeleteClick = { onRequestDeleteItemClick(item) },
                    )
                }
            }
        }
    }
}

@Composable
private fun ObservationsFilterCard(
    uiState: ObservationsListUiState,
    onFilterModeSelected: (ObservationRecordFilterMode) -> Unit,
    onSearchQueryChanged: (String) -> Unit,
    onYearFilterSelected: (Int?) -> Unit,
    onRoundFilterSelected: (Int?) -> Unit,
    onUtmBlockFilterSelected: (String?) -> Unit,
    onClearAllFiltersClick: () -> Unit,
) {
    val colors = AthenaGlassTheme.colors
    val isTablet = AthenaGlassTheme.isTabletLayout
    val yearOptions: List<Int?> = listOf(null) + uiState.availableYears
    val utmOptions: List<String?> = listOf(null) + uiState.availableUtmBlocks
    val roundOptions: List<Int?> = listOf(null, 1, 2, 3)

    GlassSubCard(
        cornerRadius = GlassRadii.Panel,
        contentPadding = PaddingValues(10.dp),
    ) {
        if (isTablet) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    GlassChip(
                        text = ObservationsListStrings.FILTER_OBSERVATIONS,
                        selected = uiState.filterMode == ObservationRecordFilterMode.OBSERVATIONS,
                        onClick = { onFilterModeSelected(ObservationRecordFilterMode.OBSERVATIONS) },
                    )
                    GlassChip(
                        text = ObservationsListStrings.FILTER_STATION_VISITS,
                        selected = uiState.filterMode == ObservationRecordFilterMode.STATION_VISITS,
                        onClick = { onFilterModeSelected(ObservationRecordFilterMode.STATION_VISITS) },
                    )
                }
                GlassTextField(
                    value = uiState.searchQuery,
                    onValueChange = onSearchQueryChanged,
                    placeholder = ObservationsListStrings.SEARCH_HINT,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    modifier = Modifier.weight(1f),
                    trailingIcon = if (uiState.searchQuery.isNotEmpty()) {
                        {
                            Box(
                                modifier = Modifier
                                    .clickable { onSearchQueryChanged("") }
                                    .padding(10.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = "✕",
                                    color = colors.subtitleText,
                                    style = MaterialTheme.typography.bodyMedium.copy(
                                        fontWeight = FontWeight.Bold,
                                    ),
                                )
                            }
                        }
                    } else {
                        null
                    },
                )
            }

            if (uiState.availableYears.isNotEmpty() || uiState.availableUtmBlocks.isNotEmpty()) {
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    GlassDropdown(
                        items = yearOptions,
                        selectedItem = uiState.selectedYear,
                        onItemSelected = onYearFilterSelected,
                        itemLabel = { year ->
                            year?.toString() ?: ObservationsListStrings.FILTER_ALL_YEARS
                        },
                        placeholder = ObservationsListStrings.FILTER_ALL_YEARS,
                        modifier = Modifier.weight(0.75f),
                    )
                    GlassDropdown(
                        items = utmOptions,
                        selectedItem = uiState.selectedUtmBlock,
                        onItemSelected = onUtmBlockFilterSelected,
                        itemLabel = { utm ->
                            utm ?: ObservationsListStrings.FILTER_ALL_UTM
                        },
                        placeholder = ObservationsListStrings.FILTER_ALL_UTM,
                        modifier = Modifier.weight(0.95f),
                    )
                    Row(
                        modifier = Modifier
                            .weight(1.3f)
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        roundOptions.forEach { round ->
                            GlassChip(
                                text = ObservationsListStrings.roundChipLabel(round),
                                selected = uiState.selectedRound == round,
                                onClick = { onRoundFilterSelected(round) },
                            )
                        }
                        if (uiState.hasActiveExtraFilters) {
                            GlassChip(
                                text = ObservationsListStrings.FILTER_RESET,
                                selected = false,
                                onClick = onClearAllFiltersClick,
                            )
                        }
                    }
                }
            }
        } else {
            // Recordtype-chips (Waarnemingen vs Nulwaarnemingen / Standplaatsen)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                GlassChip(
                    text = ObservationsListStrings.FILTER_OBSERVATIONS,
                    selected = uiState.filterMode == ObservationRecordFilterMode.OBSERVATIONS,
                    onClick = { onFilterModeSelected(ObservationRecordFilterMode.OBSERVATIONS) },
                )
                GlassChip(
                    text = ObservationsListStrings.FILTER_STATION_VISITS,
                    selected = uiState.filterMode == ObservationRecordFilterMode.STATION_VISITS,
                    onClick = { onFilterModeSelected(ObservationRecordFilterMode.STATION_VISITS) },
                )
            }

            // Jaar- & UTM-dropdowns (zodra er records in de database zitten)
            if (uiState.availableYears.isNotEmpty() || uiState.availableUtmBlocks.isNotEmpty()) {
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    GlassDropdown(
                        items = yearOptions,
                        selectedItem = uiState.selectedYear,
                        onItemSelected = onYearFilterSelected,
                        itemLabel = { year ->
                            year?.toString() ?: ObservationsListStrings.FILTER_ALL_YEARS
                        },
                        placeholder = ObservationsListStrings.FILTER_ALL_YEARS,
                        modifier = Modifier.weight(0.9f),
                    )
                    GlassDropdown(
                        items = utmOptions,
                        selectedItem = uiState.selectedUtmBlock,
                        onItemSelected = onUtmBlockFilterSelected,
                        itemLabel = { utm ->
                            utm ?: ObservationsListStrings.FILTER_ALL_UTM
                        },
                        placeholder = ObservationsListStrings.FILTER_ALL_UTM,
                        modifier = Modifier.weight(1.1f),
                    )
                }

                Spacer(modifier = Modifier.height(8.dp))

                // Telronde-filterchips (+ snelknop om actieve filters te wissen)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    roundOptions.forEach { round ->
                        GlassChip(
                            text = ObservationsListStrings.roundChipLabel(round),
                            selected = uiState.selectedRound == round,
                            onClick = { onRoundFilterSelected(round) },
                        )
                    }
                    if (uiState.hasActiveExtraFilters) {
                        GlassChip(
                            text = ObservationsListStrings.FILTER_RESET,
                            selected = false,
                            onClick = onClearAllFiltersClick,
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            // Vrij zoekveld met wis-actie
            GlassTextField(
                value = uiState.searchQuery,
                onValueChange = onSearchQueryChanged,
                placeholder = ObservationsListStrings.SEARCH_HINT,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                trailingIcon = if (uiState.searchQuery.isNotEmpty()) {
                    {
                        Box(
                            modifier = Modifier
                                .clickable { onSearchQueryChanged("") }
                                .padding(10.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = "✕",
                                color = colors.subtitleText,
                                style = MaterialTheme.typography.bodyMedium.copy(
                                    fontWeight = FontWeight.Bold,
                                ),
                            )
                        }
                    }
                } else {
                    null
                },
            )
        }
    }
}

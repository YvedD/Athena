package be.npmiddenkust.athena.feature.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import be.npmiddenkust.athena.UserRole
import be.npmiddenkust.athena.designsystem.AthenaGlassTheme
import be.npmiddenkust.athena.designsystem.GlassBackdrops
import be.npmiddenkust.athena.designsystem.GlassBackdropScaffold
import be.npmiddenkust.athena.designsystem.GlassBadge
import be.npmiddenkust.athena.designsystem.GlassBadgeStyle
import be.npmiddenkust.athena.designsystem.GlassCard
import be.npmiddenkust.athena.designsystem.GlassChip
import be.npmiddenkust.athena.designsystem.GlassConfirmDialog
import be.npmiddenkust.athena.designsystem.GlassDimensions
import be.npmiddenkust.athena.designsystem.GlassDivider
import be.npmiddenkust.athena.designsystem.GlassOutlinedButton
import be.npmiddenkust.athena.designsystem.GlassPrimaryButton
import be.npmiddenkust.athena.designsystem.GlassProgressDialog
import be.npmiddenkust.athena.designsystem.GlassScrimStrength
import be.npmiddenkust.athena.designsystem.GlassSecondaryButton
import be.npmiddenkust.athena.designsystem.GlassSectionHeader
import be.npmiddenkust.athena.designsystem.GlassTextField

/**
 * Multiplatform Instellingenscherm (`SettingsScreen`), gebaseerd op `activity_settings.xml`
 * en `SettingsActivity.kt`, uitgebreid met directe profielbewerking (`ProfileSettingsDialog`),
 * offline kaartcache-beheer en opslagmapstatus (`Documents/Athena`).
 */
@Composable
fun SettingsScreen(
    uiState: SettingsUiState,
    onBackClick: () -> Unit,
    onPickUtmOnMapClick: () -> Unit,
    onManualUtmInputChanged: (String) -> Unit,
    onAddManualUtmBlockClick: () -> Unit,
    onRemoveUtmBlockClick: (String) -> Unit,
    onUpdateHomeLocationClick: () -> Unit,
    onPickHomeOnMapClick: (Double?, Double?) -> Unit,
    onDismissHomeDialog: () -> Unit,
    onUseAddressForHomeClick: () -> Unit,
    onConfirmGpsHomeProposal: (HomeLocationDialogState.GpsProposal) -> Unit,
    onRequestCurrentGpsForHomeClick: () -> Unit,
    onEditProfileClick: () -> Unit,
    onDismissProfileDialog: () -> Unit,
    onProfileFormChange: ((ProfileFormState) -> ProfileFormState) -> Unit,
    onSaveProfileClick: () -> Unit,
    onOpenAdminProfileClick: () -> Unit,
    onDownloadOfflineCacheClick: () -> Unit,
    onCancelOfflineCacheDownloadClick: () -> Unit,
    onRequestClearOfflineCacheClick: () -> Unit,
    onConfirmClearOfflineCache: () -> Unit,
    onDismissClearOfflineCacheDialog: () -> Unit,
    onPickStorageClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = AthenaGlassTheme.colors
    val isTablet = AthenaGlassTheme.isTabletLayout
    val controlsEnabled = !uiState.isBusy && !uiState.offlineCache.isDownloading

    GlassBackdropScaffold(
        title = SettingsStrings.TITLE,
        subtitle = SettingsStrings.SUBTITLE,
        onBackClick = onBackClick,
        backLabel = SettingsStrings.ACTION_BACK,
        backdropResource = GlassBackdrops.Steenuil,
        backdropBlurRadius = GlassDimensions.BackdropBlurPhone,
        scrimStrength = GlassScrimStrength.STRONG,
        maxContentWidth = GlassDimensions.TabletFormMaxWidth,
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
                        text = SettingsStrings.LOADING_PROGRESS,
                        color = colors.subtitleText,
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }
        } else if (isTablet) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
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
                        UtmBlocksSettingsCard(
                            assignedBlocks = uiState.sortedAssignedBlocks,
                            manualUtmInput = uiState.manualUtmInput,
                            manualUtmError = uiState.manualUtmError,
                            controlsEnabled = controlsEnabled,
                            onPickUtmOnMapClick = onPickUtmOnMapClick,
                            onManualUtmInputChanged = onManualUtmInputChanged,
                            onAddManualUtmBlockClick = onAddManualUtmBlockClick,
                            onRemoveUtmBlockClick = onRemoveUtmBlockClick,
                        )

                        ProfileSettingsCard(
                            uiState = uiState,
                            controlsEnabled = controlsEnabled,
                            onEditProfileClick = onEditProfileClick,
                            onOpenAdminProfileClick = onOpenAdminProfileClick,
                        )
                    }

                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        HomeLocationSettingsCard(
                            uiState = uiState,
                            controlsEnabled = controlsEnabled,
                            onUpdateHomeLocationClick = onUpdateHomeLocationClick,
                            onPickHomeOnMapClick = onPickHomeOnMapClick,
                        )

                        if (uiState.isOfflineCacheSupported) {
                            OfflineCacheSettingsCard(
                                cacheState = uiState.offlineCache,
                                controlsEnabled = controlsEnabled,
                                onDownloadClick = onDownloadOfflineCacheClick,
                                onCancelDownloadClick = onCancelOfflineCacheDownloadClick,
                                onClearClick = onRequestClearOfflineCacheClick,
                            )
                        }

                        if (uiState.storageStatus != SettingsStorageStatus.UNKNOWN) {
                            StorageSettingsCard(
                                storageStatus = uiState.storageStatus,
                                isManualPickerSupported = uiState.isManualStoragePickerSupported,
                                controlsEnabled = controlsEnabled,
                                onPickStorageClick = onPickStorageClick,
                            )
                        }
                    }
                }
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(start = 16.dp, top = 14.dp, end = 16.dp, bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                // KAART 1: Toegewezen UTM-hokken (1 x 1 km)
                UtmBlocksSettingsCard(
                    assignedBlocks = uiState.sortedAssignedBlocks,
                    manualUtmInput = uiState.manualUtmInput,
                    manualUtmError = uiState.manualUtmError,
                    controlsEnabled = controlsEnabled,
                    onPickUtmOnMapClick = onPickUtmOnMapClick,
                    onManualUtmInputChanged = onManualUtmInputChanged,
                    onAddManualUtmBlockClick = onAddManualUtmBlockClick,
                    onRemoveUtmBlockClick = onRemoveUtmBlockClick,
                )

                // KAART 2: Vertrekplaats Thuis
                HomeLocationSettingsCard(
                    uiState = uiState,
                    controlsEnabled = controlsEnabled,
                    onUpdateHomeLocationClick = onUpdateHomeLocationClick,
                    onPickHomeOnMapClick = onPickHomeOnMapClick,
                )

                // KAART 3: Persoonsgegevens & rol
                ProfileSettingsCard(
                    uiState = uiState,
                    controlsEnabled = controlsEnabled,
                    onEditProfileClick = onEditProfileClick,
                    onOpenAdminProfileClick = onOpenAdminProfileClick,
                )

                // KAART 4: Offline kaartcache-beheer
                if (uiState.isOfflineCacheSupported) {
                    OfflineCacheSettingsCard(
                        cacheState = uiState.offlineCache,
                        controlsEnabled = controlsEnabled,
                        onDownloadClick = onDownloadOfflineCacheClick,
                        onCancelDownloadClick = onCancelOfflineCacheDownloadClick,
                        onClearClick = onRequestClearOfflineCacheClick,
                    )
                }

                // KAART 5: Opslagmap (Documents/Athena)
                if (uiState.storageStatus != SettingsStorageStatus.UNKNOWN) {
                    StorageSettingsCard(
                        storageStatus = uiState.storageStatus,
                        isManualPickerSupported = uiState.isManualStoragePickerSupported,
                        controlsEnabled = controlsEnabled,
                        onPickStorageClick = onPickStorageClick,
                    )
                }
            }
        }
    }

    // Dialogen
    uiState.profileDialogState?.let { formState ->
        ProfileSettingsDialog(
            formState = formState,
            isBusy = uiState.isBusy,
            onFormChange = onProfileFormChange,
            onSaveClick = onSaveProfileClick,
            onDismissRequest = onDismissProfileDialog,
        )
    }

    uiState.homeLocationDialog?.let { dialogState ->
        HomeLocationOptionsDialog(
            dialogState = dialogState,
            onUseAddressClick = onUseAddressForHomeClick,
            onConfirmGpsProposal = onConfirmGpsHomeProposal,
            onRequestCurrentGpsClick = onRequestCurrentGpsForHomeClick,
            onPickOnMapClick = onPickHomeOnMapClick,
            onDismissRequest = onDismissHomeDialog,
        )
    }

    if (uiState.offlineCache.showClearConfirmDialog) {
        GlassConfirmDialog(
            title = SettingsStrings.CACHE_CLEAR_CONFIRM_TITLE,
            message = SettingsStrings.CACHE_CLEAR_CONFIRM_MESSAGE,
            confirmText = SettingsStrings.CACHE_CLEAR_CONFIRM_ACTION,
            dismissText = SettingsStrings.ACTION_CANCEL,
            destructive = true,
            onConfirm = onConfirmClearOfflineCache,
            onDismiss = onDismissClearOfflineCacheDialog,
        )
    }

    uiState.progressMessage?.let { progressMsg ->
        GlassProgressDialog(message = progressMsg)
    }
}

@Composable
private fun UtmBlocksSettingsCard(
    assignedBlocks: List<String>,
    manualUtmInput: String,
    manualUtmError: String?,
    controlsEnabled: Boolean,
    onPickUtmOnMapClick: () -> Unit,
    onManualUtmInputChanged: (String) -> Unit,
    onAddManualUtmBlockClick: () -> Unit,
    onRemoveUtmBlockClick: (String) -> Unit,
) {
    val colors = AthenaGlassTheme.colors
    GlassCard {
        GlassSectionHeader(text = SettingsStrings.UTM_TITLE)
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = SettingsStrings.UTM_DESCRIPTION,
            color = colors.subtitleText,
            style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.sp),
        )
        Spacer(modifier = Modifier.height(14.dp))
        GlassPrimaryButton(
            text = SettingsStrings.UTM_PICK_ON_MAP_BUTTON,
            onClick = onPickUtmOnMapClick,
            enabled = controlsEnabled,
            modifier = Modifier.fillMaxWidth(),
        )

        if (assignedBlocks.isNotEmpty()) {
            Spacer(modifier = Modifier.height(12.dp))
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                assignedBlocks.forEach { code ->
                    val label = SettingsStrings.formatUtmChipLabel(code)
                    GlassChip(
                        text = label,
                        selected = true,
                        enabled = controlsEnabled,
                        onClick = { onRemoveUtmBlockClick(code) },
                        trailingIcon = {
                            Text(
                                text = "✕",
                                color = colors.cyanBright,
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold,
                                ),
                            )
                        },
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = if (assignedBlocks.isEmpty()) {
                SettingsStrings.UTM_NONE_ASSIGNED
            } else {
                SettingsStrings.utmAssignedCount(assignedBlocks.size)
            },
            color = colors.cyanBright,
            style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.sp),
        )

        Spacer(modifier = Modifier.height(14.dp))
        GlassDivider()
        Spacer(modifier = Modifier.height(12.dp))

        Text(
            text = SettingsStrings.UTM_MANUAL_LABEL,
            color = colors.subtitleText,
            style = MaterialTheme.typography.bodySmall.copy(
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
            ),
        )
        Spacer(modifier = Modifier.height(8.dp))
        GlassTextField(
            value = manualUtmInput,
            onValueChange = onManualUtmInputChanged,
            label = SettingsStrings.UTM_HINT,
            isError = manualUtmError != null,
            supportingText = manualUtmError,
            enabled = controlsEnabled,
            keyboardOptions = KeyboardOptions(
                capitalization = KeyboardCapitalization.Characters,
                autoCorrectEnabled = false,
                imeAction = ImeAction.Done,
            ),
            keyboardActions = KeyboardActions(onDone = { onAddManualUtmBlockClick() }),
        )
        Spacer(modifier = Modifier.height(10.dp))
        GlassOutlinedButton(
            text = SettingsStrings.UTM_ADD_BUTTON,
            onClick = onAddManualUtmBlockClick,
            enabled = controlsEnabled,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun HomeLocationSettingsCard(
    uiState: SettingsUiState,
    controlsEnabled: Boolean,
    onUpdateHomeLocationClick: () -> Unit,
    onPickHomeOnMapClick: (Double?, Double?) -> Unit,
) {
    val colors = AthenaGlassTheme.colors
    GlassCard {
        GlassSectionHeader(text = SettingsStrings.HOME_TITLE)
        Spacer(modifier = Modifier.height(8.dp))
        val home = uiState.profile.homeLocation
        Text(
            text = if (home == null) {
                SettingsStrings.HOME_PROMPT
            } else {
                SettingsStrings.homeLocationSavedStatus(home)
            },
            color = colors.titleText,
            style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.sp),
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = SettingsStrings.HOME_INTRO,
            color = colors.subtitleText,
            style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp),
        )
        Spacer(modifier = Modifier.height(14.dp))
        GlassSecondaryButton(
            text = if (home == null) {
                SettingsStrings.HOME_SAVE_BUTTON
            } else {
                SettingsStrings.HOME_UPDATE_BUTTON
            },
            onClick = onUpdateHomeLocationClick,
            enabled = controlsEnabled,
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(modifier = Modifier.height(10.dp))
        GlassOutlinedButton(
            text = SettingsStrings.HOME_PICK_ON_MAP_BUTTON,
            onClick = { onPickHomeOnMapClick(null, null) },
            enabled = controlsEnabled,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun ProfileSettingsCard(
    uiState: SettingsUiState,
    controlsEnabled: Boolean,
    onEditProfileClick: () -> Unit,
    onOpenAdminProfileClick: () -> Unit,
) {
    val colors = AthenaGlassTheme.colors
    GlassCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            GlassSectionHeader(text = SettingsStrings.PROFILE_CARD_TITLE)
            GlassBadge(
                text = if (uiState.profile.role == UserRole.PROJECT_COORDINATOR) {
                    SettingsStrings.ROLE_BADGE_COORDINATOR
                } else {
                    SettingsStrings.ROLE_BADGE_OBSERVER
                },
                style = if (uiState.isProfileComplete) {
                    GlassBadgeStyle.OK
                } else {
                    GlassBadgeStyle.IMPROVED
                },
            )
        }
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = SettingsStrings.buildProfileCardSummary(uiState.profile),
            color = if (uiState.isProfileComplete) colors.subtitleText else colors.orange,
            style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.sp),
        )
        Spacer(modifier = Modifier.height(12.dp))
        GlassSecondaryButton(
            text = SettingsStrings.EDIT_PROFILE_BUTTON,
            onClick = onEditProfileClick,
            enabled = controlsEnabled,
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(modifier = Modifier.height(10.dp))
        GlassOutlinedButton(
            text = SettingsStrings.OPEN_ADMIN_PROFILE_BUTTON,
            onClick = onOpenAdminProfileClick,
            enabled = controlsEnabled,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun OfflineCacheSettingsCard(
    cacheState: OfflineCacheUiState,
    controlsEnabled: Boolean,
    onDownloadClick: () -> Unit,
    onCancelDownloadClick: () -> Unit,
    onClearClick: () -> Unit,
) {
    val colors = AthenaGlassTheme.colors
    GlassCard {
        GlassSectionHeader(text = SettingsStrings.CACHE_TITLE)
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = SettingsStrings.CACHE_DESCRIPTION,
            color = colors.subtitleText,
            style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp),
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = if (cacheState.isDownloading) {
                SettingsStrings.cacheProgress(cacheState.downloadedTiles, cacheState.totalTiles)
            } else {
                SettingsStrings.formatCacheSize(cacheState.cacheSizeBytes)
            },
            color = colors.cyanBright,
            style = MaterialTheme.typography.bodyMedium.copy(
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
            ),
        )
        Spacer(modifier = Modifier.height(12.dp))
        if (cacheState.isDownloading) {
            GlassOutlinedButton(
                text = SettingsStrings.CACHE_CANCEL_BUTTON,
                onClick = onCancelDownloadClick,
                modifier = Modifier.fillMaxWidth(),
            )
        } else {
            GlassSecondaryButton(
                text = SettingsStrings.CACHE_DOWNLOAD_BUTTON,
                onClick = onDownloadClick,
                enabled = controlsEnabled,
                modifier = Modifier.fillMaxWidth(),
            )
            if (cacheState.cacheSizeBytes > 0L) {
                Spacer(modifier = Modifier.height(10.dp))
                GlassOutlinedButton(
                    text = SettingsStrings.CACHE_CLEAR_BUTTON,
                    onClick = onClearClick,
                    enabled = controlsEnabled,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

@Composable
private fun StorageSettingsCard(
    storageStatus: SettingsStorageStatus,
    isManualPickerSupported: Boolean,
    controlsEnabled: Boolean,
    onPickStorageClick: () -> Unit,
) {
    val colors = AthenaGlassTheme.colors
    val isReady = storageStatus == SettingsStorageStatus.READY
    GlassCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            GlassSectionHeader(text = SettingsStrings.STORAGE_TITLE)
            GlassBadge(
                text = if (isReady) {
                    SettingsStrings.STORAGE_BADGE_READY
                } else {
                    SettingsStrings.STORAGE_BADGE_REQUIRED
                },
                style = if (isReady) GlassBadgeStyle.OK else GlassBadgeStyle.ERROR,
            )
        }
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = if (isReady) {
                SettingsStrings.STORAGE_READY_DESC
            } else {
                SettingsStrings.STORAGE_REQUIRED_DESC
            },
            color = if (isReady) colors.subtitleText else colors.orange,
            style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp),
        )
        if (isManualPickerSupported) {
            Spacer(modifier = Modifier.height(12.dp))
            GlassOutlinedButton(
                text = SettingsStrings.STORAGE_PICK_BUTTON,
                onClick = onPickStorageClick,
                enabled = controlsEnabled,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

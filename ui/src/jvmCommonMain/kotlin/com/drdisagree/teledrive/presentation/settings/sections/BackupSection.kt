// Modified for bambooedisk. See NOTICE for upstream attribution and changes.
package com.drdisagree.teledrive.presentation.settings.sections

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.DataUsage
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.DriveFolderUpload
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.PowerSettingsNew
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.drdisagree.teledrive.core.permissions.AppPermission
import com.drdisagree.teledrive.core.permissions.PermissionChecker
import com.drdisagree.teledrive.presentation.common.UiText
import com.drdisagree.teledrive.presentation.components.BackupFolderChecklist
import com.drdisagree.teledrive.presentation.components.ChoiceDialog
import com.drdisagree.teledrive.presentation.components.ConfirmDialog
import com.drdisagree.teledrive.presentation.components.backupFolderName
import com.drdisagree.teledrive.presentation.components.glass.GlassAlertDialog
import com.drdisagree.teledrive.presentation.platform.LocalPermissionRequester
import com.drdisagree.teledrive.presentation.platform.LocalPlatformCapabilities
import com.drdisagree.teledrive.presentation.settings.BackupFolderDialog
import com.drdisagree.teledrive.presentation.settings.DividedSwitch
import com.drdisagree.teledrive.presentation.settings.SettingsClickRow
import com.drdisagree.teledrive.presentation.settings.SettingsGroup
import com.drdisagree.teledrive.presentation.settings.SettingsSectionTitle
import com.drdisagree.teledrive.presentation.settings.SettingsSwitchRow
import com.drdisagree.teledrive.presentation.settings.SettingsUiState
import com.drdisagree.teledrive.presentation.settings.SettingsViewModel
import com.drdisagree.teledrive.resources.Res
import com.drdisagree.teledrive.resources.backup_folder_choose
import com.drdisagree.teledrive.resources.backup_folder_enable
import com.drdisagree.teledrive.resources.backup_folder_keep_versions
import com.drdisagree.teledrive.resources.backup_folder_permission_required
import com.drdisagree.teledrive.resources.backup_folder_remove_message
import com.drdisagree.teledrive.resources.backup_folder_replace
import com.drdisagree.teledrive.resources.backup_folder_subtitle
import com.drdisagree.teledrive.resources.backup_interval_labels
import com.drdisagree.teledrive.resources.backup_interval_with_sweep
import com.drdisagree.teledrive.resources.backup_size_limit_labels
import com.drdisagree.teledrive.resources.common_cancel
import com.drdisagree.teledrive.resources.common_save
import com.drdisagree.teledrive.resources.settings_automatic_backup
import com.drdisagree.teledrive.resources.settings_back_new_files_instantly
import com.drdisagree.teledrive.resources.settings_back_new_media_instantly
import com.drdisagree.teledrive.resources.settings_backup_folders_title
import com.drdisagree.teledrive.resources.settings_backup_interval
import com.drdisagree.teledrive.resources.settings_delete_after_upload
import com.drdisagree.teledrive.resources.settings_delete_after_upload_confirm
import com.drdisagree.teledrive.resources.settings_delete_after_upload_summary
import com.drdisagree.teledrive.resources.settings_delete_after_upload_turn_on
import com.drdisagree.teledrive.resources.settings_exclusions
import com.drdisagree.teledrive.resources.settings_files_folders_skipped_backup
import com.drdisagree.teledrive.resources.settings_group_rules
import com.drdisagree.teledrive.resources.settings_group_schedule
import com.drdisagree.teledrive.resources.settings_no_folders_selected
import com.drdisagree.teledrive.resources.settings_only_charging
import com.drdisagree.teledrive.resources.settings_remove
import com.drdisagree.teledrive.resources.settings_remove_backup_folder
import com.drdisagree.teledrive.resources.settings_skip_files_larger_than
import com.drdisagree.teledrive.resources.settings_start_with_computer
import com.drdisagree.teledrive.resources.settings_start_with_computer_summary
import com.drdisagree.teledrive.resources.settings_uploads_new_files_soon
import com.drdisagree.teledrive.resources.settings_uploads_photos_videos_soon
import com.drdisagree.teledrive.resources.settings_wi_fi_only
import com.drdisagree.teledrive.resources.settings_wi_fi_only_summary
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.koinInject

@Composable
internal fun BackupSection(
    state: SettingsUiState,
    viewModel: SettingsViewModel,
    onOpenExclusions: () -> Unit,
    status: @Composable (onChooseFolders: () -> Unit) -> Unit = {}
) {
    val prefs = state.preferences
    val capabilities = LocalPlatformCapabilities.current
    var folderToRemove by remember { mutableStateOf<String?>(null) }
    var folderToEdit by remember { mutableStateOf<String?>(null) }
    val drive by viewModel.currentDrive.collectAsStateWithLifecycle()
    val backupFolders = drive?.backupFolders.orEmpty().ifEmpty { prefs.backupFolders }
    val pausedFolders = drive?.pausedBackupFolders.orEmpty()
    val permissionChecker = koinInject<PermissionChecker>()
    val permissionRequester = LocalPermissionRequester.current
    val media = listOf(AppPermission.MEDIA_IMAGES, AppPermission.MEDIA_VIDEO)
    fun canReadFolders() = !capabilities.requiresPermissions ||
        permissionChecker.hasAllFilesAccess() || media.all(permissionChecker::isGranted)

    var editingChatId by remember { mutableStateOf<Long?>(null) }
    var enableOnSave by remember { mutableStateOf(false) }
    var originalFolders by remember { mutableStateOf(emptySet<String>()) }
    var selectedFolders by remember { mutableStateOf(emptySet<String>()) }
    fun openFolderSelection(enable: Boolean) {
        val chatId = drive?.chatId ?: return
        fun open() {
            originalFolders = backupFolders
            selectedFolders = backupFolders
            enableOnSave = enable
            editingChatId = chatId
        }
        if (canReadFolders()) open()
        else permissionRequester.request(media) {
            if (canReadFolders()) open()
            else viewModel.notify(UiText.Resource(Res.string.backup_folder_permission_required))
        }
    }

    editingChatId?.takeIf { it == drive?.chatId }?.let { chatId ->
        GlassAlertDialog(
            onDismissRequest = { editingChatId = null },
            title = { Text(stringResource(Res.string.backup_folder_choose)) },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    BackupFolderChecklist(
                        selectedFolders,
                        onSelectionChanged = { path, selected ->
                            selectedFolders = if (selected) selectedFolders + path else selectedFolders - path
                        },
                        initialPaths = originalFolders
                    )
                }
            },
            confirmButton = {
                TextButton(
                    enabled = !enableOnSave || (selectedFolders - pausedFolders).isNotEmpty(),
                    onClick = {
                        if (canReadFolders() || (!enableOnSave && (selectedFolders - originalFolders).isEmpty())) {
                            viewModel.applyBackupFolders(chatId, originalFolders, selectedFolders, enableOnSave)
                            editingChatId = null
                        } else {
                            viewModel.notify(UiText.Resource(Res.string.backup_folder_permission_required))
                        }
                    }
                ) {
                    Text(stringResource(if (enableOnSave) Res.string.backup_folder_enable else Res.string.common_save))
                }
            },
            dismissButton = {
                TextButton(onClick = { editingChatId = null }) { Text(stringResource(Res.string.common_cancel)) }
            }
        )
    }

    var showIntervalDialog by remember { mutableStateOf(false) }
    var showSizeLimitDialog by remember { mutableStateOf(false) }
    var confirmDeleteAfterUpload by remember { mutableStateOf(false) }

    if (showIntervalDialog) {
        ChoiceDialog(
            title = stringResource(Res.string.settings_backup_interval),
            options = intervalOptions.map { it to intervalLabel(it) },
            selected = prefs.backupIntervalHours,
            onSelect = { hours ->
                showIntervalDialog = false
                viewModel.update { it.copy(backupIntervalHours = hours) }
            },
            onDismiss = { showIntervalDialog = false }
        )
    }
    if (showSizeLimitDialog) {
        ChoiceDialog(
            title = stringResource(Res.string.settings_skip_files_larger_than),
            options = sizeLimitOptions.map { it to sizeLimitLabel(it) },
            selected = prefs.backupMaxFileSizeMb,
            onSelect = { limit ->
                showSizeLimitDialog = false
                viewModel.update { it.copy(backupMaxFileSizeMb = limit) }
            },
            onDismiss = { showSizeLimitDialog = false }
        )
    }

    if (confirmDeleteAfterUpload) {
        ConfirmDialog(
            title = stringResource(Res.string.settings_delete_after_upload_confirm),
            message = stringResource(Res.string.settings_delete_after_upload_summary),
            confirmLabel = stringResource(Res.string.settings_delete_after_upload_turn_on),
            onConfirm = {
                confirmDeleteAfterUpload = false
                viewModel.update { it.copy(deleteAfterUpload = true) }
            },
            onDismiss = { confirmDeleteAfterUpload = false },
            destructive = true
        )
    }

    val replacingFolders by viewModel.replacingBackupFolders.collectAsStateWithLifecycle()

    folderToEdit?.let { folder ->
        BackupFolderDialog(
            title = backupFolderName(folder),
            replacing = folder in replacingFolders,
            onSelectReplacing = { replacing ->
                folderToEdit = null
                viewModel.setBackupFolderReplacing(folder, replacing)
            },
            onRemove = {
                folderToEdit = null
                folderToRemove = folder
            },
            onDismiss = {
                folderToEdit = null
            }
        )
    }

    folderToRemove?.let { folder ->
        ConfirmDialog(
            title = stringResource(Res.string.settings_remove_backup_folder),
            message = stringResource(Res.string.backup_folder_remove_message, folder),
            confirmLabel = stringResource(Res.string.settings_remove),
            destructive = true,
            onConfirm = {
                folderToRemove = null
                viewModel.removeBackupFolder(folder)
            },
            onDismiss = { folderToRemove = null }
        )
    }

    status { openFolderSelection(enable = false) }

    SettingsGroup(stringResource(Res.string.settings_group_schedule)) {
        add {
            SettingsSwitchRow(
                icon = Icons.Filled.DriveFolderUpload,
                title = stringResource(Res.string.settings_automatic_backup),
                checked = prefs.autoBackupEnabled,
                onChange = { value ->
                    if (value) openFolderSelection(enable = true)
                    else viewModel.update { it.copy(autoBackupEnabled = false) }
                }
            )
        }
        add(visible = prefs.autoBackupEnabled) {
            SettingsSwitchRow(
                icon = Icons.Filled.Bolt,
                title = stringResource(
                    if (capabilities.supportsBackupConditions) {
                        Res.string.settings_back_new_media_instantly
                    } else {
                        Res.string.settings_back_new_files_instantly
                    }
                ),
                subtitle = stringResource(
                    if (capabilities.supportsBackupConditions) {
                        Res.string.settings_uploads_photos_videos_soon
                    } else {
                        Res.string.settings_uploads_new_files_soon
                    }
                ),
                checked = prefs.instantBackupEnabled,
                onChange = { value ->
                    viewModel.update { it.copy(instantBackupEnabled = value) }
                }
            )
        }
        add(visible = prefs.autoBackupEnabled && capabilities.supportsStartWithComputer) {
            SettingsSwitchRow(
                icon = Icons.Filled.PowerSettingsNew,
                title = stringResource(Res.string.settings_start_with_computer),
                subtitle = stringResource(Res.string.settings_start_with_computer_summary),
                checked = prefs.startWithComputer,
                onChange = { value ->
                    viewModel.update { it.copy(startWithComputer = value) }
                }
            )
        }
        add(visible = prefs.autoBackupEnabled) {
            SettingsClickRow(
                icon = Icons.Filled.Schedule,
                title = stringResource(Res.string.settings_backup_interval),
                subtitle = if (prefs.instantBackupEnabled) {
                    stringResource(
                        Res.string.backup_interval_with_sweep,
                        intervalLabel(prefs.backupIntervalHours)
                    )
                } else {
                    intervalLabel(prefs.backupIntervalHours)
                },
                onClick = { showIntervalDialog = true }
            )
        }
    }
    SettingsGroup(stringResource(Res.string.settings_group_rules)) {
        add(visible = capabilities.supportsBackupConditions) {
            SettingsSwitchRow(
                icon = Icons.Filled.Wifi,
                title = stringResource(Res.string.settings_wi_fi_only),
                subtitle = stringResource(Res.string.settings_wi_fi_only_summary),
                checked = prefs.backupWifiOnly,
                onChange = { value -> viewModel.update { it.copy(backupWifiOnly = value) } }
            )
        }
        add(visible = capabilities.supportsBackupConditions) {
            SettingsSwitchRow(
                icon = Icons.Filled.BatteryChargingFull,
                title = stringResource(Res.string.settings_only_charging),
                checked = prefs.backupChargingOnly,
                onChange = { value ->
                    viewModel.update { it.copy(backupChargingOnly = value) }
                }
            )
        }
        add {
            SettingsClickRow(
                icon = Icons.Filled.DataUsage,
                title = stringResource(Res.string.settings_skip_files_larger_than),
                subtitle = sizeLimitLabel(prefs.backupMaxFileSizeMb),
                onClick = { showSizeLimitDialog = true }
            )
        }
        add {
            SettingsSwitchRow(
                icon = Icons.Filled.DeleteSweep,
                title = stringResource(Res.string.settings_delete_after_upload),
                subtitle = stringResource(Res.string.settings_delete_after_upload_summary),
                checked = prefs.deleteAfterUpload,
                onChange = { value ->
                    if (value) {
                        confirmDeleteAfterUpload = true
                    } else {
                        viewModel.update { it.copy(deleteAfterUpload = false) }
                    }
                }
            )
        }
        add {
            SettingsClickRow(
                icon = Icons.Filled.Block,
                title = stringResource(Res.string.settings_exclusions),
                subtitle = stringResource(Res.string.settings_files_folders_skipped_backup),
                onClick = onOpenExclusions
            )
        }
    }
    SettingsSectionTitle(stringResource(Res.string.settings_backup_folders_title))

    if (prefs.autoBackupEnabled && (backupFolders - pausedFolders).isEmpty()) {
        Surface(
            shape = MaterialTheme.shapes.extraLarge,
            color = MaterialTheme.colorScheme.errorContainer,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 4.dp)
        ) {
            Text(
                text = stringResource(Res.string.settings_no_folders_selected),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onErrorContainer,
                modifier = Modifier.padding(16.dp)
            )
        }
        Spacer(Modifier.height(8.dp))
    }

    SettingsGroup {
        add {
            SettingsClickRow(
                icon = Icons.Filled.CreateNewFolder,
                title = stringResource(Res.string.backup_folder_choose),
                onClick = { openFolderSelection(enable = false) }
            )
        }
        backupFolders.forEach { folder ->
            add {
                SettingsClickRow(
                    icon = Icons.Filled.Folder,
                    title = backupFolderName(folder),
                    subtitle = backupFolderSubtitle(folder, folder in replacingFolders),
                    onClick = { folderToEdit = folder },
                    trailing = {
                        DividedSwitch(
                            checked = folder !in pausedFolders,
                            contentDescription = backupFolderName(folder),
                            onCheckedChange = { on ->
                                viewModel.setBackupFolderPaused(folder, paused = !on)
                            }
                        )
                    }
                )
            }
        }
    }
}

@Composable
private fun backupFolderSubtitle(path: String, replacing: Boolean): String =
    stringResource(
        Res.string.backup_folder_subtitle,
        path,
        stringResource(
            if (replacing) Res.string.backup_folder_replace else Res.string.backup_folder_keep_versions
        )
    )

private val intervalOptions = listOf(1, 2, 4, 6, 12, 24, 48)

@Composable
private fun intervalLabel(hours: Int): String =
    labelFor(Res.array.backup_interval_labels, intervalOptions, hours) { "$it h" }

private val sizeLimitOptions = listOf(0, 100, 500, 1000, 2000, 4000)

@Composable
private fun sizeLimitLabel(mb: Int): String =
    labelFor(Res.array.backup_size_limit_labels, sizeLimitOptions, mb) { "$it MB" }

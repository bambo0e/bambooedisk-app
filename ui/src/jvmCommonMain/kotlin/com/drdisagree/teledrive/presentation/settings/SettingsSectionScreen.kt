// Modified for bambooedisk. See NOTICE for upstream attribution and changes.
package com.drdisagree.teledrive.presentation.settings

import androidx.compose.material3.SnackbarHostState
import com.drdisagree.teledrive.presentation.home.HomeViewModel
import com.drdisagree.teledrive.resources.home_cancel_backup_title
import com.drdisagree.teledrive.resources.home_cancel_backup_action
import com.drdisagree.teledrive.resources.home_queued_uploads_discarded_files
import com.drdisagree.teledrive.presentation.home.components.BackupCard
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.drdisagree.teledrive.presentation.common.CollectSnackbarMessages
import com.drdisagree.teledrive.presentation.components.BlockingProgressDialog
import com.drdisagree.teledrive.presentation.components.ConfirmDialog
import com.drdisagree.teledrive.presentation.components.glass.GlassSnackbarHost
import com.drdisagree.teledrive.presentation.platform.LocalDeleteConsentLauncher
import com.drdisagree.teledrive.presentation.platform.LocalFileRevealer
import com.drdisagree.teledrive.presentation.platform.LocalFileSharer
import com.drdisagree.teledrive.presentation.settings.sections.AccountSection
import com.drdisagree.teledrive.presentation.settings.sections.AdvancedSection
import com.drdisagree.teledrive.presentation.settings.sections.AppearanceSection
import com.drdisagree.teledrive.presentation.settings.sections.BackupSection
import com.drdisagree.teledrive.presentation.settings.sections.NotificationsSection
import com.drdisagree.teledrive.presentation.settings.sections.PlaybackSection
import com.drdisagree.teledrive.presentation.settings.sections.SecuritySection
import com.drdisagree.teledrive.presentation.settings.sections.StorageSection
import com.drdisagree.teledrive.resources.Res
import com.drdisagree.teledrive.resources.settings_debug_log_reveal_failed
import com.drdisagree.teledrive.resources.settings_files_stay_telegram_channel
import com.drdisagree.teledrive.resources.settings_log
import com.drdisagree.teledrive.resources.settings_log_telegram
import com.drdisagree.teledrive.resources.settings_logging_out
import com.drdisagree.teledrive.resources.settings_share_debug_log
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel

@Composable
fun SettingsSectionScreen(
    section: SettingsSectionType,
    onOpenChannels: () -> Unit,
    onBack: () -> Unit,
    onOpenExclusions: () -> Unit,
    onOpenProxy: () -> Unit,
    onLoggedOut: () -> Unit,
    onOpenTransfers: () -> Unit = {},
    viewModel: SettingsViewModel = koinViewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    var confirmLogout by remember(section) { mutableStateOf(false) }

    val deleteConsentLauncher = LocalDeleteConsentLauncher.current

    CollectSnackbarMessages(viewModel.messages, snackbarHostState)
    val fileSharer = LocalFileSharer.current
    val fileRevealer = LocalFileRevealer.current
    val logChooserTitle = stringResource(Res.string.settings_share_debug_log)
    val revealFailed = stringResource(Res.string.settings_debug_log_reveal_failed)
    LaunchedEffect(Unit) {
        viewModel.shareRequests.collect { request ->
            if (fileRevealer == null) {
                fileSharer.share(request.paths, request.mimeType, logChooserTitle)
            } else if (request.paths.none(fileRevealer::reveal)) {
                snackbarHostState.showSnackbar(revealFailed)
            }
        }
    }
    LaunchedEffect(Unit) {
        viewModel.deleteConsentRequests.collect { request ->
            deleteConsentLauncher.launch(request) { granted ->
                if (granted) viewModel.freeUpSpace()
            }
        }
    }

    SettingsPage(
        title = stringResource(section.titleRes),
        onBack = onBack,
        loading = state.loading,
        snackbarHost = { GlassSnackbarHost(snackbarHostState) }
    ) {
        when (section) {
            SettingsSectionType.ACCOUNT -> AccountSection(
                onPickChannel = onOpenChannels,
                state = state,
                viewModel = viewModel,
                onLogout = { confirmLogout = true }
            )

            SettingsSectionType.BACKUP -> {
                val backup: HomeViewModel = koinViewModel()
                val status by backup.uiState.collectAsStateWithLifecycle()
                val scanning by backup.scanning.collectAsStateWithLifecycle()
                var cancelId by remember { mutableStateOf<String?>(null) }
                CollectSnackbarMessages(backup.messages, snackbarHostState)
                cancelId?.let { id ->
                    com.drdisagree.teledrive.presentation.components.ConfirmDialog(
                        title = stringResource(Res.string.home_cancel_backup_title),
                        message = stringResource(Res.string.home_queued_uploads_discarded_files),
                        confirmLabel = stringResource(Res.string.home_cancel_backup_action),
                        destructive = true,
                        onConfirm = {
                            cancelId = null
                            backup.cancelBackup(id)
                        },
                        onDismiss = { cancelId = null }
                    )
                }
                BackupSection(state = state, viewModel = viewModel, onOpenExclusions = onOpenExclusions) { chooseFolders ->
                    if (!status.loading) {
                        Column(Modifier.padding(horizontal = 16.dp)) {
                            BackupCard(
                                status, scanning, chooseFolders, backup::scanNow, backup::backUpPending,
                                backup::pauseBackup, backup::resumeBackup, { cancelId = it },
                                onOpenTransfers, backup::retryFailedTransfers
                            )
                        }
                    }
                }
            }

            SettingsSectionType.STORAGE -> StorageSection(
                state = state,
                viewModel = viewModel
            )

            SettingsSectionType.PERMISSIONS ->
                PermissionsSection(viewModel.permissionChecker)

            SettingsSectionType.SECURITY -> SecuritySection(state, viewModel)
            SettingsSectionType.APPEARANCE -> AppearanceSection(state, viewModel)
            SettingsSectionType.PLAYBACK -> PlaybackSection(state, viewModel)
            SettingsSectionType.NOTIFICATIONS -> NotificationsSection(state, viewModel)
            SettingsSectionType.ADVANCED -> AdvancedSection(
                state = state,
                viewModel = viewModel,
                onOpenProxy = onOpenProxy
            )
            SettingsSectionType.ABOUT -> AboutSection()
        }
    }

    val loggingOut by viewModel.loggingOut.collectAsStateWithLifecycle()
    if (loggingOut) {
        BlockingProgressDialog(message = stringResource(Res.string.settings_logging_out))
    } else if (confirmLogout) {
        ConfirmDialog(
            title = stringResource(Res.string.settings_log_telegram),
            message = stringResource(Res.string.settings_files_stay_telegram_channel),
            confirmLabel = stringResource(Res.string.settings_log),
            destructive = true,
            onConfirm = {
                confirmLogout = false
                viewModel.logout(onLoggedOut)
            },
            onDismiss = { confirmLogout = false }
        )
    }
}

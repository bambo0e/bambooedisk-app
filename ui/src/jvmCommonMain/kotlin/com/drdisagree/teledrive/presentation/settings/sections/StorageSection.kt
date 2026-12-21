package com.drdisagree.teledrive.presentation.settings.sections

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountTree
import androidx.compose.material.icons.filled.AutoDelete
import androidx.compose.material.icons.filled.CleaningServices
import androidx.compose.material.icons.filled.ClearAll
import androidx.compose.material.icons.filled.HideImage
import androidx.compose.material.icons.filled.SdStorage
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.drdisagree.teledrive.presentation.common.Formatters
import com.drdisagree.teledrive.presentation.components.ChoiceDialog
import com.drdisagree.teledrive.presentation.components.ConfirmDialog
import com.drdisagree.teledrive.presentation.platform.LocalDownloadLocationConfigurable
import com.drdisagree.teledrive.presentation.settings.DesktopSaveSettings
import com.drdisagree.teledrive.presentation.settings.SettingsSectionTitle
import com.drdisagree.teledrive.presentation.settings.SettingsClickRow
import com.drdisagree.teledrive.presentation.settings.SettingsGroup
import com.drdisagree.teledrive.presentation.settings.SettingsSliderRow
import com.drdisagree.teledrive.presentation.settings.SettingsSwitchRow
import com.drdisagree.teledrive.presentation.settings.SettingsUiState
import com.drdisagree.teledrive.presentation.settings.SettingsViewModel
import com.drdisagree.teledrive.resources.Res
import com.drdisagree.teledrive.resources.common_clear
import com.drdisagree.teledrive.resources.common_free_space
import com.drdisagree.teledrive.resources.settings_auto_clear_trash
import com.drdisagree.teledrive.resources.settings_cache_current_size
import com.drdisagree.teledrive.resources.settings_cache_limit
import com.drdisagree.teledrive.resources.settings_cached_previews_thumbnails_temporary
import com.drdisagree.teledrive.resources.settings_clear_cache_action
import com.drdisagree.teledrive.resources.settings_clear_cache_title
import com.drdisagree.teledrive.resources.settings_clear_thumbnails_action
import com.drdisagree.teledrive.resources.settings_clear_thumbnails_title
import com.drdisagree.teledrive.resources.settings_free_up_none
import com.drdisagree.teledrive.resources.settings_free_up_space_title
import com.drdisagree.teledrive.resources.settings_free_up_subtitle
import com.drdisagree.teledrive.resources.settings_gallery_previews_regenerated_browse
import com.drdisagree.teledrive.resources.settings_group_files
import com.drdisagree.teledrive.resources.settings_group_space
import com.drdisagree.teledrive.resources.settings_keep_folder_structure
import com.drdisagree.teledrive.resources.settings_keep_folder_structure_summary
import com.drdisagree.teledrive.resources.settings_local_copies_files_already
import com.drdisagree.teledrive.resources.trash_clear_labels
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun StorageSection(
    state: SettingsUiState,
    viewModel: SettingsViewModel
) {
    val prefs = state.preferences
    val reclaimable by viewModel.reclaimableBytes.collectAsStateWithLifecycle()
    var dialog by remember { mutableStateOf<StorageDialog?>(null) }
    fun openDialog(next: StorageDialog) {
        if (dialog == null) dialog = next
    }

    when (dialog) {
        StorageDialog.CLEAR_CACHE -> ConfirmDialog(
            title = stringResource(Res.string.settings_clear_cache_title),
            message = stringResource(Res.string.settings_cached_previews_thumbnails_temporary),
            confirmLabel = stringResource(Res.string.settings_clear_cache_action),
            onConfirm = {
                dialog = null
                viewModel.clearCache()
            },
            onDismiss = { dialog = null }
        )

        StorageDialog.CLEAR_THUMBNAILS -> ConfirmDialog(
            title = stringResource(Res.string.settings_clear_thumbnails_title),
            message = stringResource(Res.string.settings_gallery_previews_regenerated_browse),
            confirmLabel = stringResource(Res.string.common_clear),
            onConfirm = {
                dialog = null
                viewModel.clearThumbnails()
            },
            onDismiss = { dialog = null }
        )

        StorageDialog.FREE_UP_SPACE -> ConfirmDialog(
            title = stringResource(
                Res.string.settings_free_up_space_title,
                Formatters.bytes(reclaimable)
            ),
            message = stringResource(Res.string.settings_local_copies_files_already),
            confirmLabel = stringResource(Res.string.common_free_space),
            destructive = true,
            onConfirm = {
                dialog = null
                viewModel.freeUpSpace()
            },
            onDismiss = { dialog = null }
        )

        StorageDialog.TRASH_RETENTION -> ChoiceDialog(
            title = stringResource(Res.string.settings_auto_clear_trash),
            options = trashDayOptions.map { it to trashDaysLabel(it) },
            selected = prefs.trashAutoClearDays,
            onSelect = { days ->
                dialog = null
                viewModel.update { it.copy(trashAutoClearDays = days) }
            },
            onDismiss = { dialog = null }
        )

        null -> Unit
    }

    val desktop = LocalDownloadLocationConfigurable.current
    if (desktop) {
        SettingsSectionTitle("Сохранение на компьютер")
        Box(Modifier.padding(horizontal = 16.dp)) {
            DesktopSaveSettings(viewModel)
        }
    }
    SettingsGroup(stringResource(Res.string.settings_group_files)) {
        add(visible = !desktop) {
            SettingsSwitchRow(
                icon = Icons.Filled.AccountTree,
                title = stringResource(Res.string.settings_keep_folder_structure),
                subtitle = stringResource(Res.string.settings_keep_folder_structure_summary),
                checked = prefs.keepFolderStructure,
                onChange = { value ->
                    viewModel.update { it.copy(keepFolderStructure = value) }
                }
            )
        }
    }
    SettingsGroup(stringResource(Res.string.settings_group_space)) {
        add {
            SettingsClickRow(
                icon = Icons.Filled.CleaningServices,
                title = stringResource(Res.string.common_free_space),
                subtitle = if (reclaimable > 0) {
                    stringResource(
                        Res.string.settings_free_up_subtitle,
                        Formatters.bytes(reclaimable)
                    )
                } else {
                    stringResource(Res.string.settings_free_up_none)
                },
                onClick = {
                    if (reclaimable > 0) {
                        openDialog(StorageDialog.FREE_UP_SPACE)
                    } else {
                        viewModel.reportNothingToFree()
                    }
                }
            )
        }
        add {
            SettingsClickRow(
                icon = Icons.Filled.ClearAll,
                title = stringResource(Res.string.settings_clear_cache_action),
                subtitle = stringResource(
                    Res.string.settings_cache_current_size,
                    Formatters.bytes(state.cacheStats.totalBytes)
                ),
                onClick = { openDialog(StorageDialog.CLEAR_CACHE) }
            )
        }
        add {
            SettingsClickRow(
                icon = Icons.Filled.HideImage,
                title = stringResource(Res.string.settings_clear_thumbnails_action),
                subtitle = Formatters.bytes(state.cacheStats.thumbnailBytes),
                onClick = { openDialog(StorageDialog.CLEAR_THUMBNAILS) }
            )
        }
        add {
            SettingsSliderRow(
                icon = Icons.Filled.SdStorage,
                title = stringResource(Res.string.settings_cache_limit),
                value = prefs.maxCacheSizeMb / 256,
                range = 1..16,
                onChange = { value ->
                    viewModel.update { it.copy(maxCacheSizeMb = value * 256) }
                },
                valueLabel = { Formatters.bytes(it * 256L * 1024 * 1024) }
            )
        }
        add {
            SettingsClickRow(
                icon = Icons.Filled.AutoDelete,
                title = stringResource(Res.string.settings_auto_clear_trash),
                subtitle = trashDaysLabel(prefs.trashAutoClearDays),
                onClick = { openDialog(StorageDialog.TRASH_RETENTION) }
            )
        }
    }
}

private enum class StorageDialog { CLEAR_CACHE, CLEAR_THUMBNAILS, FREE_UP_SPACE, TRASH_RETENTION }

private val trashDayOptions = listOf(0, 1, 7, 30, 90, 365)

@Composable
private fun trashDaysLabel(days: Int): String =
    labelFor(Res.array.trash_clear_labels, trashDayOptions, days) { "$it d" }

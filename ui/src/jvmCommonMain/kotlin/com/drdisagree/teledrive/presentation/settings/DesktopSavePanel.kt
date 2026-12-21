package com.drdisagree.teledrive.presentation.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountTree
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.drdisagree.teledrive.core.files.DesktopDownloadLayout
import com.drdisagree.teledrive.domain.model.UserPreferences
import com.drdisagree.teledrive.domain.repository.SettingsRepository
import com.drdisagree.teledrive.presentation.components.FocusRingHost
import com.drdisagree.teledrive.presentation.components.GroupedList
import com.drdisagree.teledrive.presentation.platform.LocalDownloadLocationConfigurable
import com.drdisagree.teledrive.presentation.platform.LocalFolderPicker
import com.drdisagree.teledrive.presentation.platform.LocalOpenDownloadFolder
import com.drdisagree.teledrive.presentation.platform.PickResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.koin.compose.koinInject
import org.koin.compose.viewmodel.koinViewModel

@Composable
fun DesktopSavePanel(onDismiss: () -> Unit) {
    if (!LocalDownloadLocationConfigurable.current) return

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            modifier = Modifier.widthIn(max = 600.dp),
            shape = MaterialTheme.shapes.extraLarge,
            color = MaterialTheme.colorScheme.surfaceContainerHigh
        ) {
            FocusRingHost {
                Column(
                    Modifier.fillMaxWidth().padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text("Куда сохранять", style = MaterialTheme.typography.headlineSmall)
                    Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) {
                        DesktopSaveSettings(koinViewModel<SettingsViewModel>())
                    }
                    Button(onClick = onDismiss, modifier = Modifier.align(Alignment.End)) {
                        Text("Готово")
                    }
                }
            }
        }
    }
}

@Composable
internal fun DesktopSaveSettings(viewModel: SettingsViewModel) {
    val repository = koinInject<SettingsRepository>()
    val preferences by repository.preferences.collectAsStateWithLifecycle(initialValue = null)
    val prefs = preferences ?: return
    val folderPicker = LocalFolderPicker.current
    val openFolder = LocalOpenDownloadFolder.current
    val scope = rememberCoroutineScope()
    var error by remember { mutableStateOf<String?>(null) }
    var choosing by remember { mutableStateOf(false) }

    DesktopSaveOptions(
        preferences = prefs,
        choosing = choosing,
        onChoose = {
            choosing = true
            folderPicker.pick { result ->
                scope.launch {
                    choosing = false
                    error = null
                    when (result) {
                        is PickResult.Picked -> viewModel.update { it.copy(desktopDownloadRoot = result.path) }
                        PickResult.Unreadable -> error = "Не удалось выбрать папку."
                        PickResult.Canceled -> Unit
                    }
                }
            }
        },
        onOpen = {
            scope.launch {
                val opened = withContext(Dispatchers.IO) {
                    openFolder(DesktopDownloadLayout.root(prefs).path)
                }
                error = if (opened) null else "Не удалось открыть папку. Проверьте путь и доступ."
            }
        },
        onReset = {
            error = null
            viewModel.update { it.copy(desktopDownloadRoot = null, downloadDirectory = null) }
        },
        onGroup = { checked -> viewModel.update { it.copy(desktopGroupDownloads = checked) } },
        onKeepFolders = { checked -> viewModel.update { it.copy(desktopKeepFolderStructure = checked) } },
        error = error
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun DesktopSaveOptions(
    preferences: UserPreferences,
    onChoose: () -> Unit,
    onOpen: () -> Unit,
    onReset: () -> Unit,
    onGroup: (Boolean) -> Unit,
    onKeepFolders: (Boolean) -> Unit,
    error: String? = null,
    modifier: Modifier = Modifier,
    choosing: Boolean = false
) {
    val root = DesktopDownloadLayout.root(preferences)
    val layout = when {
        preferences.desktopGroupDownloads && preferences.desktopKeepFolderStructure ->
            "По типам и как на диске"
        preferences.desktopGroupDownloads -> "По типам"
        preferences.desktopKeepFolderStructure -> "Как на диске"
        else -> "В одну папку"
    }
    Column(
        modifier = modifier.fillMaxWidth().testTag("desktop-save-options"),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Surface(
            shape = MaterialTheme.shapes.large,
            color = MaterialTheme.colorScheme.surfaceContainer
        ) {
            Column(
                Modifier.fillMaxWidth().padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text("Папка загрузок", style = MaterialTheme.typography.titleMedium)
                SavePath(root.path, "desktop-save-root")
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = onChoose, enabled = !choosing) { Text("Выбрать папку") }
                    TextButton(onClick = onOpen, enabled = !choosing) { Text("Открыть папку") }
                    if (preferences.desktopDownloadRoot != null || preferences.downloadDirectory != null) {
                        TextButton(onClick = onReset, enabled = !choosing) { Text("По умолчанию") }
                    }
                }
                error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            }
        }

        GroupedList(horizontalPadding = 0.dp) {
            add {
                SettingsSwitchRow(
                    title = "Группировать по типам",
                    subtitle = "Фото, Видео, Документы, Аудио, Архивы, Книги, Приложения и Другое",
                    icon = Icons.Filled.Folder,
                    checked = preferences.desktopGroupDownloads,
                    onChange = onGroup
                )
            }
            add {
                SettingsSwitchRow(
                    title = "Сохранять вложенные папки",
                    subtitle = "Повторять путь к файлу на диске",
                    icon = Icons.Filled.AccountTree,
                    checked = preferences.desktopKeepFolderStructure,
                    onChange = onKeepFolders
                )
            }
        }

        Surface(
            shape = MaterialTheme.shapes.large,
            color = MaterialTheme.colorScheme.secondaryContainer
        ) {
            Column(
                Modifier.fillMaxWidth().padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(layout, style = MaterialTheme.typography.titleSmall)
                Text(
                    "Пример для файла из папки «Поездки/Алтай»",
                    style = MaterialTheme.typography.bodyMedium
                )
                SavePath(DesktopDownloadLayout.example(preferences).path, "desktop-save-example")
            }
        }
    }
}

@Composable
private fun SavePath(path: String, tag: String) {
    SelectionContainer {
        Text(
            text = path,
            modifier = Modifier.fillMaxWidth().testTag(tag),
            style = MaterialTheme.typography.bodyMedium.copy(lineBreak = LineBreak.Paragraph)
        )
    }
}

package com.drdisagree.teledrive.presentation.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.drdisagree.teledrive.presentation.platform.LocalFolderPicker
import com.drdisagree.teledrive.presentation.platform.PickResult
import com.drdisagree.teledrive.presentation.platform.StandardFolderOption
import com.drdisagree.teledrive.presentation.platform.StandardFolderPaths
import com.drdisagree.teledrive.resources.Res
import com.drdisagree.teledrive.resources.backup_folder_recursive
import com.drdisagree.teledrive.resources.settings_add_another_folder
import com.drdisagree.teledrive.resources.settings_folder_unreadable
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.koinInject

@Composable
internal fun BackupFolderChecklist(
    selected: Set<String>,
    onSelectionChanged: (String, Boolean) -> Unit,
    enabled: Boolean = true,
    initialPaths: Set<String> = emptySet()
) {
    val paths = koinInject<StandardFolderPaths>()
    val options by produceState(emptyList<StandardFolderOption>(), paths) {
        value = withContext(Dispatchers.IO) { paths.backupOptions() }
    }
    val picker = LocalFolderPicker.current
    val scope = rememberCoroutineScope()
    var pickedPaths by remember { mutableStateOf(emptySet<String>()) }
    var unreadable by remember { mutableStateOf(false) }
    val optionsByPath = options.associateBy { it.path }
    val allPaths = optionsByPath.keys + initialPaths + pickedPaths + selected

    Text(stringResource(Res.string.backup_folder_recursive), style = MaterialTheme.typography.bodyMedium)
    for (path in allPaths) {
        val label = optionsByPath[path]?.let { stringResource(it.label) }
            ?: backupFolderName(path)
        val checked = path in selected
        Row(
            modifier = Modifier.fillMaxWidth().toggleable(
                value = checked,
                enabled = enabled,
                role = Role.Checkbox,
                onValueChange = { onSelectionChanged(path, it) }
            ).padding(vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Checkbox(checked, onCheckedChange = null, enabled = enabled)
            Column(Modifier.padding(start = 12.dp)) {
                Text(label, style = MaterialTheme.typography.bodyLarge)
                Text(path, style = MaterialTheme.typography.bodySmall)
            }
        }
    }
    TextButton(
        enabled = enabled,
        onClick = {
            picker.pick { result ->
                scope.launch {
                    when (result) {
                        PickResult.Canceled -> Unit
                        PickResult.Unreadable -> unreadable = true
                        is PickResult.Picked -> {
                            val path = withContext(Dispatchers.IO) {
                                runCatching {
                                    File(result.path).absoluteFile.normalize()
                                        .takeIf { it.isDirectory && it.canRead() }?.path
                                }.getOrNull()
                            }
                            unreadable = path == null
                            if (path != null) {
                                pickedPaths = pickedPaths + path
                                onSelectionChanged(path, true)
                            }
                        }
                    }
                }
            }
        }
    ) {
        Text(stringResource(Res.string.settings_add_another_folder))
    }
    if (unreadable) {
        Text(stringResource(Res.string.settings_folder_unreadable), color = MaterialTheme.colorScheme.error)
    }
}

internal fun backupFolderName(path: String): String = File(path).name.ifEmpty { path }

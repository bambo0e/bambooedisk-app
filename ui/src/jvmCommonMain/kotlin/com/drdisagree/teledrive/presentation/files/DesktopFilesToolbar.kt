package com.drdisagree.teledrive.presentation.files

import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.drdisagree.teledrive.domain.model.FileCategory
import com.drdisagree.teledrive.presentation.components.IconTooltip
import com.drdisagree.teledrive.presentation.components.iconFor
import com.drdisagree.teledrive.presentation.components.label
import com.drdisagree.teledrive.resources.*
import org.jetbrains.compose.resources.stringResource

private val types = listOf(null, FileCategory.IMAGE, FileCategory.VIDEO, FileCategory.DOCUMENT,
    FileCategory.AUDIO, FileCategory.ARCHIVE, FileCategory.BOOK, FileCategory.APP, FileCategory.OTHER)

@Composable
private fun typeName(type: FileCategory?) = when (type) {
    null -> stringResource(Res.string.pc_files_all)
    FileCategory.IMAGE -> stringResource(Res.string.nav_gallery)
    else -> type.label()
}

private enum class ToolbarMenu { UPLOAD, ACTIONS, TYPES }

@Composable
private fun MenuAnchor(
    icon: ImageVector,
    label: String,
    expanded: Boolean,
    onExpandedChange: (Boolean) -> Unit,
    entries: List<Pair<String, () -> Unit>>,
    primary: Boolean = false
) {
    Box {
        if (primary) {
            Button(onClick = { onExpandedChange(!expanded) }, contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)) {
                Icon(icon, null, Modifier.size(18.dp))
                Text(label, Modifier.padding(horizontal = 6.dp), maxLines = 1, overflow = TextOverflow.Ellipsis)
                Icon(Icons.Default.ArrowDropDown, null, Modifier.size(18.dp))
            }
        } else {
            IconTooltip(label) {
                IconButton(onClick = { onExpandedChange(!expanded) }) { Icon(icon, label) }
            }
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { onExpandedChange(false) }) {
            entries.forEach { (title, action) ->
                DropdownMenuItem(
                    text = { Text(title) },
                    onClick = {
                        onExpandedChange(false)
                        action()
                    }
                )
            }
        }
    }
}

@Composable
internal fun DesktopFilesToolbar(
    state: FilesUiState,
    onCategory: (FileCategory?) -> Unit,
    onFiles: () -> Unit,
    onFolder: () -> Unit,
    onCreate: () -> Unit,
    onNote: () -> Unit,
    onDestination: () -> Unit,
    onSave: () -> Unit,
    onReveal: (() -> Unit)?
) {
    BoxWithConstraints(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
        val availableWidth = maxWidth
        val width = availableWidth.value / LocalDensity.current.fontScale.coerceAtLeast(1f)
        val more = stringResource(Res.string.pc_files_more)
        val create = stringResource(Res.string.files_new_folder)
        val destination = stringResource(Res.string.pc_files_destination)
        val save = state.folderInSelection || state.capabilities.canDownload
        val compact = width < 590
        var menu by remember(compact, state.selectionMode, state.category, state.folderId) {
            mutableStateOf<ToolbarMenu?>(null)
        }
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(if (compact) Modifier.weight(1f) else Modifier) {
                    if (state.selectionMode && (save || onReveal != null)) {
                        Button(onClick = if (save) onSave else requireNotNull(onReveal)) {
                            Icon(if (save) Icons.Default.Download else Icons.Default.FolderOpen, null, Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(
                                stringResource(if (save) Res.string.pc_files_save else Res.string.pc_files_reveal),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    } else {
                        MenuAnchor(
                            Icons.Default.Upload,
                            stringResource(Res.string.pc_files_upload),
                            expanded = menu == ToolbarMenu.UPLOAD,
                            onExpandedChange = { menu = if (it) ToolbarMenu.UPLOAD else null },
                            entries = listOf(
                                stringResource(Res.string.files_add_files) to onFiles,
                                stringResource(Res.string.files_add_folder) to onFolder
                            ),
                            primary = true
                        )
                    }
                }
                if (!compact) {
                    TextButton(onClick = onCreate) {
                        Icon(Icons.Default.CreateNewFolder, null, Modifier.size(18.dp))
                        Text(create, Modifier.padding(start = 6.dp))
                    }
                    val note = stringResource(Res.string.note_new)
                    IconTooltip(note) {
                        IconButton(onClick = onNote) { Icon(Icons.Default.EditNote, note) }
                    }
                    Spacer(Modifier.weight(1f))
                    TextButton(onClick = onDestination) {
                        Icon(Icons.Default.FolderOpen, null, Modifier.size(18.dp))
                        Text(destination, Modifier.padding(start = 6.dp))
                    }
                } else {
                    MenuAnchor(
                        Icons.Default.MoreVert,
                        more,
                        expanded = menu == ToolbarMenu.ACTIONS,
                        onExpandedChange = { menu = if (it) ToolbarMenu.ACTIONS else null },
                        entries = listOf(
                            create to onCreate,
                            destination to onDestination,
                            stringResource(Res.string.note_new) to onNote
                        )
                    )
                }
            }
            if (state.folderId == null) {
                val count = ((width - 48) / 123).toInt().coerceIn(1, types.size)
                val visible = types.take(count).toMutableList()
                if (state.category !in visible) visible[visible.lastIndex] = state.category
                Row(
                    modifier = Modifier.padding(bottom = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val chipWidth = ((availableWidth - 48.dp - (2 * visible.size).dp) / visible.size)
                        .coerceIn(48.dp, 160.dp)
                    visible.forEach { type ->
                        val active = state.category == type
                        Surface(selected = active, onClick = { onCategory(type) },
                            modifier = Modifier.widthIn(max = chipWidth),
                            shape = MaterialTheme.shapes.large,
                            color = if (active) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surface,
                            contentColor = if (active) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onSurface) {
                            Row(
                                Modifier.heightIn(min = 48.dp).padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(type?.let { iconFor(it) } ?: Icons.Default.Folder, null, Modifier.size(17.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    typeName(type),
                                    style = MaterialTheme.typography.labelLarge,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                    if (visible.size < types.size) {
                        MenuAnchor(
                            Icons.Default.MoreHoriz,
                            stringResource(Res.string.pc_files_types),
                            expanded = menu == ToolbarMenu.TYPES,
                            onExpandedChange = { menu = if (it) ToolbarMenu.TYPES else null },
                            entries = types.filterNot { it in visible }.map { type ->
                                typeName(type) to { onCategory(type) }
                            }
                        )
                    }
                }
            }
        }
    }
}

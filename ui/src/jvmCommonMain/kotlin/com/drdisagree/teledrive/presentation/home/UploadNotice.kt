// Modified for bambooedisk. See NOTICE for upstream attribution and changes.
package com.drdisagree.teledrive.presentation.home

import androidx.compose.runtime.*
import androidx.compose.animation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.drdisagree.teledrive.domain.model.BackupHold
import com.drdisagree.teledrive.domain.model.BackupSessionStatus
import com.drdisagree.teledrive.resources.*
import org.jetbrains.compose.resources.stringResource
import com.drdisagree.teledrive.data.local.dao.UploadQueue
import kotlinx.coroutines.delay

internal const val UPLOAD_SUCCESS_MILLIS = 3_000L

internal class UploadCompletion {
    private var previous: UploadQueue? = null
    private var cancelled = false

    fun update(queue: UploadQueue): Boolean {
        val before = previous
        previous = queue
        if (before == null || before.unresolved == 0) {
            cancelled = false
            return false
        }
        val completed = queue.completed - before.completed
        val removed = before.unresolved - queue.unresolved
        if (queue.cancelled > before.cancelled || removed > completed) cancelled = true
        return queue.unresolved == 0 && queue.awaitingSave == 0 && !cancelled && completed > 0
    }
}

@Composable
internal fun rememberUploadSuccess(driveId: Long?, queue: UploadQueue?): Boolean {
    val completion = remember(driveId, queue != null) { UploadCompletion() }
    var token by remember(driveId) { mutableIntStateOf(0) }
    var success by remember(driveId) { mutableStateOf(false) }
    LaunchedEffect(driveId, queue) {
        if (queue == null || queue.unresolved > 0 || queue.awaitingSave > 0) success = false
        if (queue != null && completion.update(queue)) {
            success = true
            token++
        }
    }
    LaunchedEffect(driveId, token) {
        if (token > 0) {
            delay(UPLOAD_SUCCESS_MILLIS)
            success = false
        }
    }
    return success && queue != null && queue.unresolved == 0 && queue.awaitingSave == 0
}

@Composable
internal fun UploadNotice(
    state: HomeUiState,
    queue: UploadQueue?,
    success: Boolean,
    saving: Boolean,
    onSave: () -> Unit,
    onPause: (String) -> Unit,
    onResume: (String) -> Unit,
    onResumeUploads: () -> Unit,
    onCancel: (String) -> Unit,
    onOpenTransfers: () -> Unit,
    onRetry: () -> Unit
) {
    val visible = success || (queue != null && (queue.unresolved + queue.awaitingSave > 0))
    var lastQueue by remember { mutableStateOf(UploadQueue()) }
    var lastSuccess by remember { mutableStateOf(false) }
    if (visible) {
        lastQueue = queue ?: UploadQueue()
        lastSuccess = success
    }
    AnimatedVisibility(
        visible = visible,
        enter = expandVertically() + fadeIn(),
        exit = shrinkVertically() + fadeOut()
    ) {
        Card(Modifier.fillMaxWidth().padding(top = 16.dp), shape = MaterialTheme.shapes.extraLarge) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                val session = state.activeBackup
                val paused = lastQueue.paused > 0 || session?.status == BackupSessionStatus.PAUSED
                val hold = state.backupHold.takeIf { session != null && !paused }
                val title = when {
                    lastSuccess -> Res.string.home_upload_complete
                    paused && lastQueue.running == 0 -> Res.string.home_backup_paused
                    hold == BackupHold.CHARGER && lastQueue.running == 0 -> Res.string.home_backup_waiting_charger
                    hold == BackupHold.WIFI && lastQueue.running == 0 -> Res.string.home_backup_waiting_wifi
                    lastQueue.running > 0 -> Res.string.home_upload_running
                    lastQueue.queued > 0 -> Res.string.home_upload_queued
                    lastQueue.failed == 0 && lastQueue.awaitingSave > 0 -> Res.string.home_upload_awaiting_save
                    else -> Res.string.home_upload_problem
                }
                Text(stringResource(title), style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
                if (!lastSuccess) {
                    if (lastQueue.active > 0 && !paused && hold == null) {
                        if (lastQueue.totalBytes > 0) {
                            LinearProgressIndicator(
                                progress = { (lastQueue.doneBytes.toFloat() / lastQueue.totalBytes).coerceIn(0f, 1f) },
                                modifier = Modifier.fillMaxWidth()
                            )
                        } else {
                            LinearProgressIndicator(Modifier.fillMaxWidth())
                        }
                    }
                    if (lastQueue.failed > 0) {
                        Text(stringResource(Res.string.home_failed_count, lastQueue.failed),
                            color = MaterialTheme.colorScheme.error)
                    }
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (paused) {
                            Button(onClick = {
                                if (session?.status == BackupSessionStatus.PAUSED) onResume(session.id)
                                else onResumeUploads()
                            }) { Text(stringResource(Res.string.common_resume)) }
                        }
                        if (lastQueue.failed > 0) {
                            Button(onClick = onRetry) { Text(stringResource(Res.string.common_retry)) }
                        }
                        if (lastQueue.awaitingSave > 0 || state.localOnlyCount > 0) {
                            OutlinedButton(onClick = onSave, enabled = !saving) {
                                Text(stringResource(Res.string.common_save))
                            }
                        }
                        if (session != null) {
                            if (!paused && lastQueue.active > 0) {
                                TextButton(onClick = { onPause(session.id) }) {
                                    Text(stringResource(Res.string.common_pause))
                                }
                            }
                            TextButton(onClick = { onCancel(session.id) }) {
                                Text(stringResource(Res.string.common_cancel))
                            }
                        }
                        TextButton(onClick = onOpenTransfers) {
                            Text(stringResource(Res.string.home_transfer_history))
                        }
                    }
                }
            }
        }
    }
}

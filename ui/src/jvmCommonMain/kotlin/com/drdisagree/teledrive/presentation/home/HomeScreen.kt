// Modified for bambooedisk. See NOTICE for upstream attribution and changes.
package com.drdisagree.teledrive.presentation.home

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.FolderOff
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.drdisagree.teledrive.domain.model.FileCategory
import com.drdisagree.teledrive.domain.model.FileSortField
import com.drdisagree.teledrive.domain.model.SortDirection
import com.drdisagree.teledrive.presentation.collection.CollectionType
import com.drdisagree.teledrive.presentation.common.CollectSnackbarMessages
import com.drdisagree.teledrive.presentation.common.add
import com.drdisagree.teledrive.presentation.components.BottomBarSnackbarHost
import com.drdisagree.teledrive.presentation.components.ConfirmDialog
import com.drdisagree.teledrive.presentation.components.EmptyState
import com.drdisagree.teledrive.presentation.components.FileThumbnail
import com.drdisagree.teledrive.presentation.components.FolderGlyph
import com.drdisagree.teledrive.presentation.components.HorizontalScrollbar
import com.drdisagree.teledrive.presentation.components.PermissionWarningCard
import com.drdisagree.teledrive.presentation.components.VerticalScrollbar
import com.drdisagree.teledrive.presentation.components.glass.GlassScaffold
import com.drdisagree.teledrive.presentation.components.horizontalBleed
import com.drdisagree.teledrive.presentation.components.horizontalFadingEdges
import com.drdisagree.teledrive.presentation.components.keyboardCollection
import com.drdisagree.teledrive.presentation.components.keyboardCollectionItem
import com.drdisagree.teledrive.presentation.components.rememberKeyboardCollection
import com.drdisagree.teledrive.presentation.home.components.CollectionLinks
import com.drdisagree.teledrive.presentation.home.components.HomeSearch
import com.drdisagree.teledrive.presentation.home.components.HomeTopBar
import com.drdisagree.teledrive.presentation.home.components.PendingSyncCard
import com.drdisagree.teledrive.presentation.home.components.SectionHeader
import com.drdisagree.teledrive.presentation.home.components.StorageCard
import com.drdisagree.teledrive.presentation.navigation.LocalBottomBarInset
import com.drdisagree.teledrive.presentation.platform.LocalPermissionRequester
import com.drdisagree.teledrive.presentation.platform.LocalPlatformCapabilities
import com.drdisagree.teledrive.presentation.preview.PreviewSequence
import com.drdisagree.teledrive.resources.Res
import com.drdisagree.teledrive.resources.files_add_files
import com.drdisagree.teledrive.resources.files_back_import_appear
import com.drdisagree.teledrive.resources.files_nothing_here_yet
import com.drdisagree.teledrive.resources.home_cancel_backup_action
import com.drdisagree.teledrive.resources.home_cancel_backup_title
import com.drdisagree.teledrive.resources.home_queued_uploads_discarded_files
import com.drdisagree.teledrive.resources.home_section_favorites
import com.drdisagree.teledrive.resources.home_section_recent
import com.drdisagree.teledrive.resources.home_section_storage
import com.drdisagree.teledrive.resources.home_see_all
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun HomeScreen(
    onOpenFile: (String, PreviewSequence) -> Unit,
    onOpenFolder: (String) -> Unit,
    onOpenTransfers: () -> Unit,
    onOpenTrash: () -> Unit,
    onOpenChannels: () -> Unit,
    onOpenCollection: (CollectionType) -> Unit,
    onOpenAllFiles: () -> Unit,
    onOpenCategory: (FileCategory) -> Unit,
    onOpenSearch: () -> Unit,
    onOpenSecuritySettings: () -> Unit,
    viewModel: HomeViewModel = koinViewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val sections by viewModel.sections.collectAsStateWithLifecycle()
    val account by viewModel.account.collectAsStateWithLifecycle()
    val driveCount by viewModel.driveCount.collectAsStateWithLifecycle()
    val scanning by viewModel.scanning.collectAsStateWithLifecycle()
    val pendingSync by viewModel.pendingSync.collectAsStateWithLifecycle()
    var shownSync by remember { mutableStateOf(pendingSync) }
    if (pendingSync.visible) shownSync = pendingSync
    val lifecycleOwner = LocalLifecycleOwner.current
    val permissionRequester = LocalPermissionRequester.current
    val snapshot by viewModel.uploadQueue.collectAsStateWithLifecycle()
    val driveId = state.activeChannel?.chatId
    val uploads = snapshot?.takeIf { !state.loading && it.first == driveId }?.second
    val success = rememberUploadSuccess(driveId, uploads)

    val lockedFiles by viewModel.lockedFilesPrompt.collectAsStateWithLifecycle()
    var confirmCancelBackup by remember(driveId) { mutableStateOf<String?>(null) }
    if (lockedFiles > 0 && confirmCancelBackup == null) {
        EncryptedFilesDialog(
            count = lockedFiles,
            onOpenSettings = {
                viewModel.dismissLockedFilesPrompt()
                onOpenSecuritySettings()
            },
            onDismiss = viewModel::dismissLockedFilesPrompt
        )
    }

    confirmCancelBackup?.let { sessionId ->
        ConfirmDialog(
            title = stringResource(Res.string.home_cancel_backup_title),
            message = stringResource(Res.string.home_queued_uploads_discarded_files),
            confirmLabel = stringResource(Res.string.home_cancel_backup_action),
            destructive = true,
            onConfirm = {
                confirmCancelBackup = null
                viewModel.cancelBackup(sessionId)
            },
            onDismiss = { confirmCancelBackup = null }
        )
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) viewModel.refreshPermissions()
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val snackbarHostState = remember { SnackbarHostState() }
    val status = rememberConnectionStatus(
        offline = state.offline,
        connection = state.connection,
        known = !state.loading,
        claimFirstConnect = viewModel::claimFirstConnect
    )
    CollectSnackbarMessages(viewModel.messages, snackbarHostState)

    GlassScaffold(
        snackbarHost = { BottomBarSnackbarHost(snackbarHostState) },
        topBar = {
            HomeTopBar(
                account, state.activeChannel, status, driveCount > 1, state.appLockEnabled,
                onOpenChannels, viewModel::cycleDrive, viewModel::lockNow
            )
        }
    ) { padding ->
        if (state.loading) {
            HomeSkeleton(
                modifier = Modifier.fillMaxWidth().wrapContentWidth().widthIn(max = HOME_WIDTH),
                sections = sections,
                contentPadding = padding.add(
                    horizontal = 16.dp,
                    top = 8.dp,
                    bottom = 24.dp + LocalBottomBarInset.current
                )
            )
            return@GlassScaffold
        }
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
            val homeListState = rememberLazyListState()
            LazyColumn(
                state = homeListState,
                modifier = Modifier.widthIn(max = HOME_WIDTH).fillMaxSize(),
                contentPadding = padding.add(
                    horizontal = 16.dp,
                    top = 8.dp,
                    bottom = 24.dp + LocalBottomBarInset.current
                ),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                item(key = "search") {
                    Column {
                        HomeSearch(onOpenSearch)
                        key(driveId) {
                            UploadNotice(
                                state, uploads, success, scanning, viewModel::backUpPending,
                                viewModel::pauseBackup, viewModel::resumeBackup, viewModel::resumeUploads,
                                { confirmCancelBackup = it }, onOpenTransfers, viewModel::retryFailedUploads
                            )
                        }
                    }
                }
                if (state.missingPermissions.isNotEmpty()) {
                    item(key = "permissions") {
                        Column(Modifier.animateItem()) {
                            PermissionWarningCard(
                                missing = state.missingPermissions,
                                onGrant = {
                                    permissionRequester.request(state.missingPermissions) {
                                        viewModel.refreshPermissions()
                                    }
                                }
                            )
                        }
                    }
                }
                if (pendingSync.visible) {
                    item(key = "pending-sync") {
                        Column(Modifier.animateItem()) {
                            PendingSyncCard(pending = shownSync, onSyncNow = viewModel::syncNow)
                        }
                    }
                }
                if (state.favoriteFolders.isNotEmpty()) {
                    item(key = "favorites") {
                        Column(Modifier.animateItem()) {
                            SectionHeader(
                                title = stringResource(Res.string.home_section_favorites),
                                actionLabel = stringResource(Res.string.home_see_all),
                                onAction = { onOpenCollection(CollectionType.FAVORITES) }
                            )
                            Spacer(Modifier.height(4.dp))
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                state.favoriteFolders.take(5).forEach { folder ->
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(MaterialTheme.shapes.medium)
                                            .clickable(role = Role.Button) { onOpenFolder(folder.id) }
                                            .padding(vertical = 8.dp, horizontal = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        FolderGlyph(icon = folder.icon)
                                        Spacer(Modifier.width(12.dp))
                                        Text(
                                            folder.name,
                                            style = MaterialTheme.typography.bodyLarge,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
                if (state.showRecentSection && state.recentFiles.isNotEmpty()) {
                    item(key = "recent") {
                        Column(Modifier.animateItem()) {
                            SectionHeader(stringResource(Res.string.home_section_recent))
                            Spacer(Modifier.height(8.dp))
                            val recentState = rememberLazyListState()
                            val recentKeyboard = rememberKeyboardCollection(recentState, horizontal = true)
                            Column(Modifier.horizontalBleed(16.dp)) {
                                LazyRow(
                                    state = recentState,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    contentPadding = PaddingValues(horizontal = 16.dp),
                                    modifier = Modifier
                                        .horizontalFadingEdges(recentState, 24.dp)
                                        .keyboardCollection(
                                            recentKeyboard,
                                            state.recentFiles.size,
                                            label = stringResource(Res.string.home_section_recent)
                                        )
                                ) {
                                    itemsIndexed(state.recentFiles, key = { _, it -> it.id }) { index, file ->
                                        Column(
                                            modifier = Modifier
                                                .keyboardCollectionItem(recentKeyboard, index)
                                                .width(112.dp)
                                                .clip(MaterialTheme.shapes.large)
                                                .background(MaterialTheme.colorScheme.surfaceContainer)
                                                .clickable(role = Role.Button) {
                                                    onOpenFile(
                                                        file.id,
                                                        PreviewSequence(
                                                            sortField = FileSortField.DATE_ADDED,
                                                            sortDirection = SortDirection.DESCENDING
                                                        )
                                                    )
                                                }
                                                .padding(6.dp)
                                        ) {
                                            FileThumbnail(
                                                file = file,
                                                contentDescription = null,
                                                modifier = Modifier
                                                    .size(100.dp)
                                                    .clip(MaterialTheme.shapes.medium)
                                            )
                                            Spacer(Modifier.height(6.dp))
                                            Text(
                                                text = file.name,
                                                style = MaterialTheme.typography.bodySmall,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.padding(horizontal = 2.dp)
                                            )
                                        }
                                    }
                                }
                                HorizontalScrollbar(
                                    recentState,
                                    Modifier.padding(start = 16.dp, top = 6.dp, end = 16.dp)
                                )
                            }
                        }
                    }
                }
                if (state.storage.any { it.totalBytes > 0 }) {
                    item(key = "storage") {
                        Column(Modifier.animateItem()) {
                            SectionHeader(stringResource(Res.string.home_section_storage))
                            Spacer(Modifier.height(8.dp))
                            StorageCard(
                                slices = state.storage,
                                onOpenAllFiles = onOpenAllFiles,
                                onOpenCategory = onOpenCategory,
                                modifier = Modifier.focusable(
                                    enabled = LocalPlatformCapabilities.current.usesRemoteControl
                                )
                            )
                        }
                    }
                }
                if (state.totalFiles == 0 && !state.rebuilding && state.favoriteFolders.isEmpty()) {
                    item(key = "empty") {
                        Column(Modifier.animateItem()) {
                            EmptyState(
                                icon = Icons.Outlined.FolderOff,
                                title = stringResource(Res.string.files_nothing_here_yet),
                                description = stringResource(Res.string.files_back_import_appear),
                                actionLabel = stringResource(Res.string.files_add_files),
                                onAction = onOpenAllFiles
                            )
                        }
                    }
                }
                item(key = "collections") {
                    Column(Modifier.animateItem()) {
                        CollectionLinks(
                            showArchived = state.showArchivedSection,
                            showHidden = state.showHiddenSection,
                            activeTransferCount = state.activeTransferCount,
                            offlineBytes = state.offlineBytes,
                            onOpenCollection = onOpenCollection,
                            onOpenTransfers = onOpenTransfers,
                            onOpenTrash = onOpenTrash
                        )
                    }
                }
            }
            VerticalScrollbar(homeListState, PaddingValues(top = padding.calculateTopPadding(), bottom = padding.calculateBottomPadding()))
        }
    }
}

private val HOME_WIDTH = 920.dp

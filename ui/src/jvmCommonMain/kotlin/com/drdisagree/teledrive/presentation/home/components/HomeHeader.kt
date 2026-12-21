// Modified for bambooedisk. See NOTICE for upstream attribution and changes.
package com.drdisagree.teledrive.presentation.home.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.IconButton
import androidx.compose.material3.TopAppBar
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.platform.LocalDensity
import com.drdisagree.teledrive.presentation.components.IconTooltip
import com.drdisagree.teledrive.core.telegram.TelegramUser
import com.drdisagree.teledrive.domain.model.DriveChannel
import com.drdisagree.teledrive.presentation.home.ConnectionStatus
import com.drdisagree.teledrive.presentation.components.ConnectionDot
import com.drdisagree.teledrive.presentation.components.DriveAvatarSwitcher
import com.drdisagree.teledrive.presentation.components.glassAwareTopAppBarColors
import com.drdisagree.teledrive.presentation.components.controlFocusOutline
import com.drdisagree.teledrive.presentation.theme.BambooAcid
import com.drdisagree.teledrive.resources.home_open_drives
import com.drdisagree.teledrive.resources.home_lock_app
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.drdisagree.teledrive.presentation.theme.BambooBlue
import com.drdisagree.teledrive.resources.Res
import com.drdisagree.teledrive.resources.app_search_files
import com.drdisagree.teledrive.resources.bambooe
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource

@Composable
@OptIn(ExperimentalMaterial3Api::class)
internal fun HomeTopBar(
    account: TelegramUser?,
    drive: DriveChannel?,
    status: ConnectionStatus?,
    canCycle: Boolean,
    lockEnabled: Boolean,
    onOpenChannels: () -> Unit,
    onCycle: (Int) -> Unit,
    onLock: () -> Unit
) {
    TopAppBar(
        colors = glassAwareTopAppBarColors(),
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Row(
                    Modifier.background(BambooBlue, MaterialTheme.shapes.medium)
                        .padding(horizontal = 10.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Image(painterResource(Res.drawable.bambooe), "bambooe", Modifier.width(86.dp))
                    Text("Disk", style = MaterialTheme.typography.titleLarge,
                        fontSize = with(LocalDensity.current) { 21.dp.toSp() },
                        lineHeight = with(LocalDensity.current) { 24.dp.toSp() }, fontWeight = FontWeight.SemiBold,
                        color = BambooAcid, maxLines = 1)
                }
                if (status != null) {
                    val label = stringResource(status.labelRes)
                    IconTooltip(label) {
                        ConnectionDot(status.indicator, Modifier.padding(start = 6.dp).semantics { contentDescription = label })
                    }
                }
                BoxWithConstraints(Modifier.weight(1f).padding(start = 6.dp)) {
                    if (maxWidth >= 80.dp) {
                        Text(
                            text = status?.let { stringResource(it.labelRes) } ?: drive?.label.orEmpty(),
                            style = MaterialTheme.typography.bodyMedium,
                            maxLines = 1, overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        },
        actions = {
            if (lockEnabled) {
                IconButton(onClick = onLock, modifier = Modifier.size(48.dp)) {
                    Icon(Icons.Filled.Lock, stringResource(Res.string.home_lock_app))
                }
            }
            val label = stringResource(Res.string.home_open_drives)
            IconButton(onClick = onOpenChannels, modifier = Modifier.padding(end = 4.dp).size(48.dp)) {
                DriveAvatarSwitcher(
                    driveId = drive?.chatId, account = account, canCycle = canCycle && drive != null,
                    onCycle = onCycle, size = 38.dp,
                    contentDescription = drive?.let { "$label, ${it.displayName}" } ?: label
                )
            }
        }
    )
}

@Composable
internal fun HomeSearch(onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .controlFocusOutline(CircleShape)
            .clickable(role = Role.Button, onClick = onClick)
            .heightIn(min = 52.dp)
            .padding(horizontal = 18.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(Icons.Outlined.Search, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
        Text(
            text = stringResource(Res.string.app_search_files),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(start = 12.dp)
        )
    }
}

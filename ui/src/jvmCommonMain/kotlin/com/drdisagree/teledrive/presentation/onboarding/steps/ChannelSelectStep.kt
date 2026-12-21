// Modified for bambooedisk. See NOTICE for upstream attribution and changes.
package com.drdisagree.teledrive.presentation.onboarding.steps

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.material.icons.Icons
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.drdisagree.teledrive.domain.model.DriveChannel
import com.drdisagree.teledrive.presentation.common.UiText
import com.drdisagree.teledrive.presentation.common.resolve
import com.drdisagree.teledrive.presentation.components.ChannelAvatar
import com.drdisagree.teledrive.resources.Res
import com.drdisagree.teledrive.resources.common_try_again
import com.drdisagree.teledrive.resources.onboarding_channel_empty
import com.drdisagree.teledrive.resources.onboarding_channel_files_in_channel
import com.drdisagree.teledrive.resources.onboarding_choose_drive
import com.drdisagree.teledrive.resources.onboarding_continue
import com.drdisagree.teledrive.resources.onboarding_drive_created_desc
import com.drdisagree.teledrive.resources.onboarding_drive_ready
import com.drdisagree.teledrive.resources.onboarding_opening
import com.drdisagree.teledrive.resources.onboarding_pick_drive_desc
import com.drdisagree.teledrive.resources.onboarding_single_drive_desc
import org.jetbrains.compose.resources.stringResource
import com.drdisagree.teledrive.presentation.onboarding.components.OnboardingPage
import com.drdisagree.teledrive.presentation.onboarding.components.BigButton
import androidx.compose.material.icons.filled.CloudQueue

/** Show creation, selection or recovery without writing to a channel until confirmed. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun ChannelSelectStep(
    channels: List<DriveChannel>,
    selectedChatId: Long?,
    justCreated: Boolean,
    working: Boolean,
    error: UiText?,
    onSelect: (Long) -> Unit,
    onRetry: () -> Unit,
    onCreate: () -> Unit,
    onContinue: () -> Unit
) {
    OnboardingPage(
        icon = Icons.Filled.CloudQueue,
        title = when {
            channels.isEmpty() && working -> "Подключаем диск…"
            channels.isEmpty() && error == null -> "Личный диск"
            channels.isEmpty() -> "Не удалось открыть диск"

            justCreated -> stringResource(Res.string.onboarding_drive_ready)
            else -> stringResource(Res.string.onboarding_choose_drive)
        },
        description = when {
            channels.isEmpty() && working -> "Проверяем ваши диски в Telegram."
            channels.isEmpty() && error != null -> error.resolve()
            channels.isEmpty() -> "Создадим закрытый канал «bambooedisk» в вашем Telegram. Не добавляйте подписчиков и не удаляйте сообщения с файлами. Папки и альбомы появятся в приложении."

            justCreated -> stringResource(Res.string.onboarding_drive_created_desc)

            channels.size > 1 -> stringResource(Res.string.onboarding_pick_drive_desc)

            else -> stringResource(Res.string.onboarding_single_drive_desc)
        }
    ) {
        channels.forEach { channel ->
            val selected = channel.chatId == selectedChatId
            val single = channels.size == 1
            val colors = MaterialTheme.colorScheme
            val container = if (selected) colors.secondaryContainer else colors.surfaceContainer
            val foreground = if (selected) colors.onSecondaryContainer else colors.onSurface
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 8.dp)
                    .clip(MaterialTheme.shapes.extraLarge)
                    .background(container)
                    .selectable(
                        selected = selected,
                        enabled = !single && !working,
                        role = Role.RadioButton,
                        onClick = { onSelect(channel.chatId) }
                    )
                    .padding(horizontal = 16.dp, vertical = 14.dp)
            ) {
                if (single) {
                    ChannelAvatar(channel = channel, size = 40.dp)
                } else {
                    RadioButton(
                        selected = selected,
                        onClick = null,
                        enabled = !working,
                        colors = RadioButtonDefaults.colors(
                            selectedColor = foreground,
                            unselectedColor = foreground,
                            disabledSelectedColor = foreground,
                            disabledUnselectedColor = foreground
                        )
                    )
                }
                Column(modifier = Modifier.padding(start = 12.dp)) {
                    Text(
                        text = channel.displayName,
                        style = MaterialTheme.typography.titleMedium,
                        color = foreground,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = if (channel.remoteFileCount == 0) {
                            stringResource(Res.string.onboarding_channel_empty)
                        } else {
                            stringResource(Res.string.onboarding_channel_files_in_channel, channel.remoteFileCount)
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = foreground
                    )
                }
            }
        }
        Spacer(Modifier.height(16.dp))
        if (channels.isEmpty()) {
            BigButton(
                label = when {
                    working -> "Подключение…"
                    error != null -> "Повторить поиск"
                    else -> "Создать личный диск"
                },
                onClick = if (error == null) onCreate else onRetry,
                enabled = !working, loading = working
            )
            return@OnboardingPage
        }
        if (error != null) Text(error.resolve(), color = MaterialTheme.colorScheme.error)
        BigButton(
            label = stringResource(
                if (working) Res.string.onboarding_opening else Res.string.onboarding_continue
            ),
            onClick = onContinue,
            enabled = selectedChatId != null && !working,
            loading = working
        )
    }
}

// Modified for bambooedisk. See NOTICE for upstream attribution and changes.
package com.drdisagree.teledrive.presentation.onboarding.steps

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.drdisagree.teledrive.core.permissions.AppPermission
import com.drdisagree.teledrive.core.permissions.PermissionChecker
import com.drdisagree.teledrive.presentation.components.BackupFolderChecklist
import com.drdisagree.teledrive.presentation.onboarding.OnboardingUiState
import com.drdisagree.teledrive.presentation.onboarding.components.BigButton
import com.drdisagree.teledrive.presentation.onboarding.components.OnboardingPage
import com.drdisagree.teledrive.presentation.onboarding.components.SectionLabel
import com.drdisagree.teledrive.presentation.onboarding.components.ToggleCard
import com.drdisagree.teledrive.presentation.platform.LocalPlatformCapabilities
import org.koin.compose.koinInject

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun BackupSetupStep(
    state: OnboardingUiState,
    onFolder: (String, Boolean) -> Unit,
    onAutoBackup: (Boolean) -> Unit,
    onWifiOnly: (Boolean) -> Unit,
    onFinish: (Boolean) -> Unit,
    finishing: Boolean
) {
    val capabilities = LocalPlatformCapabilities.current
    val checker = koinInject<PermissionChecker>()
    val drive = state.channels.firstOrNull { it.chatId == state.selectedChatId }
    val ready = if (state.channelCreated) "Личный диск создан" else "Диск подключён"
    val driveName = drive?.title ?: "bambooedisk"
    OnboardingPage(
        icon = Icons.Filled.CloudDone,
        title = ready,
        description = "Канал «$driveName» хранит файлы. В разделе «Фото» снимки появятся по датам, а в «Файлах» сохранятся исходные папки."
    ) {
        ToggleCard("Автозагрузка из папок", state.autoBackupEnabled, onAutoBackup, enabled = !finishing)
        if (state.autoBackupEnabled && state.backupAccessReady) {
            Spacer(Modifier.height(12.dp))
            SectionLabel("Что копировать")
            BackupFolderChecklist(state.backupFolders, onFolder, enabled = !finishing)
            if (state.backupConditionsAvailable) {
                Spacer(Modifier.height(8.dp))
                ToggleCard("Только безлимитная сеть (обычно Wi-Fi)", state.wifiOnly, onWifiOnly, enabled = !finishing)
            }
            Spacer(Modifier.height(12.dp))
            Text(
                if (state.backupFolders.isEmpty()) "Выберите хотя бы одну папку."
                else "Скопируем имеющиеся и новые файлы из выбранных папок. Оригиналы останутся на устройстве.",
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Spacer(Modifier.height(12.dp))
        Text(
            if (drive?.encryptUploads == true) "Шифрование загрузок включено."
            else "Шифрование перед отправкой можно включить в настройках диска. Для этого сначала откройте диск без автозагрузки.",
            style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(24.dp))
        BigButton(
            label = when {
                finishing -> "Открываем диск…"
                state.autoBackupEnabled && !state.backupAccessReady -> "Разрешить доступ"
                state.autoBackupEnabled -> "Включить и открыть диск"
                else -> "Открыть диск"
            },
            onClick = {
                onFinish(
                    !capabilities.requiresPermissions || checker.hasAllFilesAccess() ||
                        (checker.isGranted(AppPermission.MEDIA_IMAGES) && checker.isGranted(AppPermission.MEDIA_VIDEO))
                )
            },
            enabled = !finishing && (!state.autoBackupEnabled || !state.backupAccessReady ||
                state.backupFolders.isNotEmpty()),
            loading = finishing
        )
    }
}

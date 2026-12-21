// Modified for bambooedisk. See NOTICE for upstream attribution and changes.
package com.drdisagree.teledrive.presentation.onboarding.steps

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material.icons.Icons
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.drdisagree.teledrive.core.permissions.AppPermission
import com.drdisagree.teledrive.core.permissions.PermissionChecker
import com.drdisagree.teledrive.presentation.platform.LocalPermissionRequester
import org.koin.compose.koinInject
import com.drdisagree.teledrive.presentation.onboarding.components.OnboardingPage
import com.drdisagree.teledrive.presentation.onboarding.components.BigButton
import androidx.compose.material.icons.filled.Photo

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun PermissionsStep(working: Boolean, onResolved: () -> Unit, onSkip: () -> Unit) {
    var denied by rememberSaveable { mutableStateOf(false) }
    val checker = koinInject<PermissionChecker>()
    val requester = LocalPermissionRequester.current
    val media = listOf(AppPermission.MEDIA_IMAGES, AppPermission.MEDIA_VIDEO)
    fun allowed() = checker.hasAllFilesAccess() || media.all { checker.isGranted(it) }

    OnboardingPage(
        icon = Icons.Filled.Photo,
        title = "Доступ к фото и видео",
        description = if (denied) "Доступ ограничен. Можно открыть диск сейчас и настроить автозагрузку позже."
            else "Разрешите чтение фото и видео, чтобы выбрать папки. Уведомления нужны для показа прогресса."
    ) {
        BigButton(
            label = if (working) "Открываем…" else if (denied) "Проверить доступ" else "Разрешить и выбрать папки",
            enabled = !working, loading = working,
            onClick = {
                if (allowed()) onResolved()
                else requester.request(media + AppPermission.NOTIFICATIONS) {
                    if (allowed()) onResolved() else denied = true
                }
            }
        )
        Spacer(Modifier.height(8.dp))
        OutlinedButton(onClick = onSkip, enabled = !working, modifier = Modifier.fillMaxWidth()) {
            Text("Открыть без автозагрузки")
        }
    }
}

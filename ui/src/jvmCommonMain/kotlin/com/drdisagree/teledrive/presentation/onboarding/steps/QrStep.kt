// Modified for bambooedisk. See NOTICE for upstream attribution and changes.
package com.drdisagree.teledrive.presentation.onboarding.steps

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.drdisagree.teledrive.presentation.common.UiText
import com.drdisagree.teledrive.presentation.common.resolve
import com.drdisagree.teledrive.presentation.components.QrCode
import com.drdisagree.teledrive.presentation.onboarding.SPINNER_SIZE
import com.drdisagree.teledrive.presentation.onboarding.SPINNER_STROKE
import com.drdisagree.teledrive.presentation.onboarding.components.BigButton
import com.drdisagree.teledrive.presentation.onboarding.components.OnboardingPage
import com.drdisagree.teledrive.presentation.onboarding.components.QrInstruction
import com.drdisagree.teledrive.presentation.platform.LocalPlatformCapabilities
import com.drdisagree.teledrive.presentation.platform.LocalTelegramLinkOpener
import com.drdisagree.teledrive.resources.Res
import com.drdisagree.teledrive.resources.onboarding_qr_code_description
import com.drdisagree.teledrive.resources.onboarding_qr_confirm_instead
import com.drdisagree.teledrive.resources.onboarding_qr_open_failed
import com.drdisagree.teledrive.resources.onboarding_qr_open_telegram
import com.drdisagree.teledrive.resources.onboarding_qr_same_device_description
import com.drdisagree.teledrive.resources.onboarding_qr_scan_instead
import com.drdisagree.teledrive.resources.onboarding_qr_step_1
import com.drdisagree.teledrive.resources.onboarding_qr_step_2
import com.drdisagree.teledrive.resources.onboarding_qr_step_3
import com.drdisagree.teledrive.resources.onboarding_qr_title
import com.drdisagree.teledrive.resources.onboarding_qr_use_phone
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun QrStep(
    working: Boolean,
    error: UiText?,
    link: String?,
    onRetry: () -> Unit,
    onOpenProxy: () -> Unit,
    onCancel: () -> Unit
) {
    // A Telegram link is required for both scanning and same-device confirmation.
    val activeLink = link?.takeIf { it.isNotBlank() && error == null }
    val opener = LocalTelegramLinkOpener.current
    val mobile = !LocalPlatformCapabilities.current.usesPointerSelection
    val canConfirmHere = activeLink != null && mobile && opener.canOpenTelegram
    var preferScan by rememberSaveable { mutableStateOf(false) }
    val confirmHere = canConfirmHere && !preferScan
    val loading = activeLink == null && working && error == null

    OnboardingPage(
        icon = Icons.Filled.QrCode2,
        title = when {
            confirmHere -> "Подтвердите вход"
            activeLink == null && !loading -> "Не удалось получить QR-код"
            mobile && loading -> "Вход через Telegram"
            else -> stringResource(Res.string.onboarding_qr_title)
        },
        description = when {
            confirmHere -> stringResource(Res.string.onboarding_qr_same_device_description)
            activeLink == null && !loading -> error?.resolve() ?: "Запросите новый код или войдите по номеру телефона."
            else -> ""
        }
    ) {
        when {
            loading -> {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(Modifier.size(SPINNER_SIZE), strokeWidth = SPINNER_STROKE)
                    Spacer(Modifier.width(12.dp))
                    Text(
                        if (mobile) "Подключаемся к Telegram…" else "Получаем QR-код от Telegram…",
                        style = MaterialTheme.typography.bodyLarge
                    )
                }
            }

            activeLink == null -> {
                BigButton("Повторить попытку", onClick = onRetry)
                TextButton(onClick = onOpenProxy, modifier = Modifier.align(Alignment.CenterHorizontally)) {
                    Text("Настроить подключение")
                }
            }

            confirmHere -> {
                var openFailed by remember(activeLink) { mutableStateOf(false) }
                BigButton(
                    label = stringResource(Res.string.onboarding_qr_open_telegram),
                    onClick = { openFailed = !opener.open(activeLink) }
                )
                if (openFailed) {
                    Spacer(Modifier.height(12.dp))
                    Text(
                        text = stringResource(Res.string.onboarding_qr_open_failed),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }

            else -> {
                Surface(
                    color = Color.White,
                    shape = MaterialTheme.shapes.large,
                    modifier = Modifier.align(Alignment.CenterHorizontally).widthIn(max = 264.dp).fillMaxWidth()
                ) {
                    Box(Modifier.padding(16.dp)) {
                        QrCode(
                            content = activeLink,
                            contentDescription = stringResource(Res.string.onboarding_qr_code_description),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
                Spacer(Modifier.height(14.dp))
                QrInstruction(1, stringResource(Res.string.onboarding_qr_step_1))
                QrInstruction(2, stringResource(Res.string.onboarding_qr_step_2))
                QrInstruction(3, stringResource(Res.string.onboarding_qr_step_3))
            }
        }

        Spacer(Modifier.height(8.dp))
        if (canConfirmHere) {
            TextButton(
                onClick = { preferScan = !preferScan },
                modifier = Modifier.align(Alignment.CenterHorizontally)
            ) {
                Text(
                    stringResource(
                        if (confirmHere) Res.string.onboarding_qr_scan_instead
                        else Res.string.onboarding_qr_confirm_instead
                    )
                )
            }
        }
        TextButton(onClick = onCancel, modifier = Modifier.align(Alignment.CenterHorizontally)) {
            Text(stringResource(Res.string.onboarding_qr_use_phone))
        }
    }
}

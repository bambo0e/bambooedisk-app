// Modified for bambooedisk. See NOTICE for upstream attribution and changes.
package com.drdisagree.teledrive.presentation.onboarding.steps

import androidx.compose.material.icons.Icons
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import com.drdisagree.teledrive.core.telegram.CodeDeliveryChannel
import com.drdisagree.teledrive.presentation.common.UiText
import com.drdisagree.teledrive.resources.Res
import com.drdisagree.teledrive.resources.onboarding_code
import com.drdisagree.teledrive.resources.onboarding_enter_code
import com.drdisagree.teledrive.resources.onboarding_resend_code
import com.drdisagree.teledrive.resources.onboarding_verify
import org.jetbrains.compose.resources.stringResource
import com.drdisagree.teledrive.presentation.onboarding.components.OnboardingPage
import com.drdisagree.teledrive.presentation.onboarding.components.OnboardingField
import com.drdisagree.teledrive.presentation.onboarding.components.ErrorAndAction
import androidx.compose.material.icons.filled.Sms

@Composable
internal fun CodeStep(
    working: Boolean,
    error: UiText?,
    phoneNumber: String,
    channel: CodeDeliveryChannel,
    codeLength: Int?,
    onSubmit: (String) -> Unit,
    onResend: () -> Unit
) {
    var code by remember { mutableStateOf("") }
    val textCode = channel == CodeDeliveryChannel.SMS_PHRASE || channel == CodeDeliveryChannel.SMS_WORD
    val expectedLength = codeLength?.takeIf { it > 0 && !textCode }
    val canSubmit = code.isNotBlank() && (expectedLength == null || code.length == expectedLength)
    val submit = { onSubmit(code) }
    OnboardingPage(
        icon = Icons.Filled.Sms,
        title = stringResource(Res.string.onboarding_enter_code),
        description = codeDeliveryText(channel, phoneNumber)
    ) {
        OnboardingField(
            value = code,
            onChange = { input ->
                code = if (textCode) input else input.filter(Char::isDigit).let {
                    if (expectedLength != null) it.take(expectedLength) else it
                }
            },
            label = stringResource(Res.string.onboarding_code),
            verificationCode = true,
            keyboardType = if (textCode) KeyboardType.Text else KeyboardType.NumberPassword,
            enabled = !working,
            onSubmit = { if (!working && canSubmit) submit() }
        )
        ErrorAndAction(
            working = working,
            error = error,
            actionLabel = stringResource(Res.string.onboarding_verify),
            enabled = canSubmit,
            onAction = submit
        )
        TextButton(
            onClick = onResend,
            enabled = !working,
            modifier = Modifier.align(Alignment.CenterHorizontally)
        ) { Text(stringResource(Res.string.onboarding_resend_code)) }
    }
}

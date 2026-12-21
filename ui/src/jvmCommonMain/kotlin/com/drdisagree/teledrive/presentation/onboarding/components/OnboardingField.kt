// Modified for bambooedisk. See NOTICE for upstream attribution and changes.
package com.drdisagree.teledrive.presentation.onboarding.components

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.drdisagree.teledrive.presentation.components.dpadExit
import com.drdisagree.teledrive.presentation.theme.credentialTextStyle

@Composable
internal fun OnboardingField(
    value: String,
    onChange: (String) -> Unit,
    label: String,
    supportingText: String? = null,
    keyboardType: KeyboardType = KeyboardType.Text,
    password: Boolean = false,
    enabled: Boolean = true,
    prefix: String? = null,
    verificationCode: Boolean = keyboardType == KeyboardType.NumberPassword,
    onSubmit: (() -> Unit)? = null
) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        shape = MaterialTheme.shapes.large,
        enabled = enabled,
        textStyle = if (password || verificationCode) credentialTextStyle() else MaterialTheme.typography.bodyLarge,
        label = { Text(label) },
        prefix = prefix?.let {
            {
                Text(text = it, modifier = Modifier.padding(end = PREFIX_GAP))
            }
        },
        supportingText = supportingText?.let { { Text(it) } },
        singleLine = true,
        keyboardOptions = KeyboardOptions(
            keyboardType = keyboardType,
            imeAction = if (onSubmit == null) ImeAction.Default else ImeAction.Done
        ),
        keyboardActions = if (onSubmit == null) {
            KeyboardActions.Default
        } else {
            KeyboardActions(onDone = { onSubmit() })
        },
        visualTransformation = if (password) {
            PasswordVisualTransformation()
        } else {
            VisualTransformation.None
        },
        modifier = Modifier.fillMaxWidth().dpadExit().onPreviewKeyEvent { event ->
            val submit = onSubmit
            if (enabled && submit != null && (event.key == Key.Enter || event.key == Key.NumPadEnter)) {
                if (event.type == KeyEventType.KeyUp) submit()
                true
            } else {
                false
            }
        }
    )
}

private val PREFIX_GAP = 4.dp

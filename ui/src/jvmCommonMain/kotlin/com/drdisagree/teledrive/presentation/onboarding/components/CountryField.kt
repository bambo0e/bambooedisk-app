package com.drdisagree.teledrive.presentation.onboarding.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.drdisagree.teledrive.domain.model.Country
import com.drdisagree.teledrive.presentation.components.dpadExit
import com.drdisagree.teledrive.resources.Res
import com.drdisagree.teledrive.resources.onboarding_country
import org.jetbrains.compose.resources.stringResource
import com.drdisagree.teledrive.presentation.onboarding.SPINNER_SIZE
import com.drdisagree.teledrive.presentation.onboarding.SPINNER_STROKE
import androidx.compose.material.icons.filled.ArrowDropDown

@Composable
internal fun CountryField(
    country: Country?,
    loading: Boolean,
    enabled: Boolean,
    onClick: () -> Unit
) {
    val fieldLabel = stringResource(Res.string.onboarding_country)
    val fieldDescription = country?.name?.let { "$fieldLabel, $it" } ?: fieldLabel
    val interactions = remember { MutableInteractionSource() }
    val hovered = interactions.collectIsHoveredAsState().value
    val pressed = interactions.collectIsPressedAsState().value
    val container = when {
        pressed -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f)
        hovered -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f)
        else -> Color.Transparent
    }
    Box {
        OutlinedTextField(
            value = country?.name.orEmpty(),
            onValueChange = {},
            readOnly = true,
            enabled = enabled,
            interactionSource = interactions,
            shape = MaterialTheme.shapes.large,
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = container,
                unfocusedContainerColor = container
            ),
            label = { Text(fieldLabel) },
            trailingIcon = {
                if (loading) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(SPINNER_SIZE),
                        strokeWidth = SPINNER_STROKE
                    )
                } else {
                    Icon(Icons.Filled.ArrowDropDown, contentDescription = null)
                }
            },
            singleLine = true,
            modifier = Modifier
                .fillMaxWidth()
                .focusProperties { canFocus = false }
                .clearAndSetSemantics {}.dpadExit()
        )
        Box(
            modifier = Modifier
                .matchParentSize()
                .clickable(
                    enabled = enabled,
                    interactionSource = interactions,
                    indication = null,
                    role = Role.DropdownList,
                    onClick = onClick
                )
                .semantics { contentDescription = fieldDescription }
        )
    }
}

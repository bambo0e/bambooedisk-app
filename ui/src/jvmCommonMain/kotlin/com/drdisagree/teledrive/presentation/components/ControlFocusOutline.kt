package com.drdisagree.teledrive.presentation.components

import androidx.compose.foundation.border
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.dp

/** Place before the interactive modifier so it observes that control's focus target. */
@Composable
internal fun Modifier.controlFocusOutline(shape: Shape): Modifier {
    var focused by remember { mutableStateOf(false) }
    val outline = if (focused) Modifier.border(2.dp, MaterialTheme.colorScheme.primary, shape) else Modifier
    return this.then(outline).onFocusChanged { focused = it.isFocused }
}

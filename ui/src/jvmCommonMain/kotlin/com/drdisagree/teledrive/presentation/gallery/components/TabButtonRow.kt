package com.drdisagree.teledrive.presentation.gallery.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.ToggleButtonColors
import androidx.compose.material3.ToggleButtonDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.drdisagree.teledrive.presentation.components.glass.GlassBackdrop
import com.drdisagree.teledrive.presentation.components.glass.GlassStyles
import com.drdisagree.teledrive.presentation.components.glass.liquidGlass
import com.drdisagree.teledrive.presentation.gallery.GalleryTab
import org.jetbrains.compose.resources.stringResource

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun TabButtonRow(
    selected: GalleryTab,
    onSelect: (GalleryTab) -> Unit,
    backdrop: GlassBackdrop?,
    compact: Boolean
) {
    Row(
        modifier = if (compact) Modifier else Modifier.fillMaxWidth().height(IntrinsicSize.Min),
        horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween)
    ) {
        GalleryTab.entries.forEachIndexed { index, tab ->
            val checked = tab == selected
            ToggleButton(
                checked = checked,
                onCheckedChange = { onSelect(tab) },
                shapes = when (index) {
                    0 -> ButtonGroupDefaults.connectedLeadingButtonShapes()
                    GalleryTab.entries.lastIndex ->
                        ButtonGroupDefaults.connectedTrailingButtonShapes()

                    else -> ButtonGroupDefaults.connectedMiddleButtonShapes()
                },
                contentPadding = PaddingValues(
                    horizontal = if (compact) COMPACT_TAB_PADDING else 4.dp,
                    vertical = if (compact) 10.dp else 6.dp
                ),
                colors = if (backdrop != null) {
                    translucentToggleColors()
                } else {
                    ToggleButtonDefaults.toggleButtonColors()
                },
                modifier = (if (compact) Modifier else Modifier.weight(1f).fillMaxHeight()).heightIn(min = 48.dp).then(
                    if (backdrop != null && checked) {
                        Modifier.liquidGlass(
                            backdrop,
                            GlassStyles.indicator(MaterialTheme.colorScheme.secondaryContainer)
                        )
                    } else {
                        Modifier
                    }
                )
            ) {
                Text(
                    text = stringResource(tab.labelRes),
                    style = MaterialTheme.typography.labelLarge,
                    maxLines = if (compact) 1 else 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun translucentToggleColors(): ToggleButtonColors {
    val colors = ToggleButtonDefaults.toggleButtonColors()
    return colors.copy(
        containerColor = colors.containerColor.copy(alpha = TAB_ALPHA),
        checkedContainerColor = Color.Transparent,
        checkedContentColor = MaterialTheme.colorScheme.onSecondaryContainer
    )
}

private val COMPACT_TAB_PADDING = 24.dp
private const val TAB_ALPHA = 0.4f

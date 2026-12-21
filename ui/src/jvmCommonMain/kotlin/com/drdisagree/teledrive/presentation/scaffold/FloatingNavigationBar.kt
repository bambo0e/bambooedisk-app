// Modified for bambooedisk. See NOTICE for upstream attribution and changes.
package com.drdisagree.teledrive.presentation.scaffold

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.sp
import org.jetbrains.compose.resources.stringResource
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.drdisagree.teledrive.presentation.components.glass.GlassBackdrop
import com.drdisagree.teledrive.presentation.components.glass.GlassStyles
import com.drdisagree.teledrive.presentation.components.glass.liquidGlass
import com.drdisagree.teledrive.presentation.navigation.BottomBarMargin
import com.drdisagree.teledrive.presentation.navigation.TopLevelDestination
import com.drdisagree.teledrive.presentation.navigation.floatingBarHeight

@Composable
internal fun FloatingNavigationBar(
    backdrop: GlassBackdrop?,
    selectedIndex: Int,
    onNavigate: (TopLevelDestination) -> Unit
) {
    val entries = TopLevelDestination.entries
    val position by animateFloatAsState(
        targetValue = selectedIndex.toFloat(),
        animationSpec = tween(150),
        label = "navigationPosition"
    )
    val direction = if (LocalLayoutDirection.current == LayoutDirection.Rtl) -1 else 1
    val indicator = MaterialTheme.colorScheme.secondaryContainer
    val contentHeight = floatingBarHeight() - BottomBarMargin * 2
    NavigationBarContainer(backdrop) {
        BoxWithConstraints(Modifier.height(contentHeight).padding(5.dp), contentAlignment = Alignment.Center) {
            // Use one integer pixel width for the moving indicator and every tab, including in RTL.
            val slotPixels = constraints.maxWidth / entries.size
            val density = LocalDensity.current
            val slotWidth = with(density) { slotPixels.toDp() }
            val label = MaterialTheme.typography.labelMedium
            val measurer = rememberTextMeasurer()
            val widest = entries.maxOf {
                measurer.measure(stringResource(it.labelRes), style = label, softWrap = false).size.width
            }.coerceAtLeast(1)
            val available = slotPixels - with(density) { 10.dp.roundToPx() }
            val ratio = (available.toFloat() / widest).coerceIn(0.65f, 1f)
            val fittedLabel = label.copy(fontSize = (label.fontSize.value * ratio).sp)
            Box(Modifier.width(slotWidth * entries.size).fillMaxHeight()) {
                // Equal slots keep the hit targets stationary through selection and font changes.
                Box(
                    Modifier
                        .align(Alignment.CenterStart)
                        .width(slotWidth)
                        .fillMaxHeight()
                        .graphicsLayer {
                            translationX = direction * position * size.width
                        }
                        .then(
                            if (backdrop != null) {
                                Modifier.liquidGlass(backdrop, GlassStyles.indicator(indicator))
                            } else {
                                Modifier.background(indicator, CircleShape)
                            }
                        )
                )
                Row(Modifier.fillMaxSize().selectableGroup()) {
                    entries.forEachIndexed { index, destination ->
                        NavigationPillItem(
                            destination = destination,
                            labelStyle = fittedLabel,
                            selected = index == selectedIndex,
                            onClick = { if (index != selectedIndex) onNavigate(destination) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }
    }
}

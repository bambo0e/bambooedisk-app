package com.drdisagree.teledrive.presentation.navigation

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Added to scroll padding instead of resizing the screen, so showing the bar never moves the
 * viewport.
 */
val LocalBottomBarInset = compositionLocalOf { 0.dp }

/**
 * Resolved once per screen, so a route change never retimes the padding of a screen on its way out.
 */
val LocalBottomBarHeight = compositionLocalOf { 0.dp }

/** 12dp margin, the 64dp bar, and another 12dp margin. */
val BottomBarHeight: Dp = 88.dp

internal val BottomBarMargin = 12.dp

@Composable
internal fun floatingBarHeight(): Dp {
    val lineHeight = MaterialTheme.typography.labelMedium.lineHeight
    val labelHeight = with(LocalDensity.current) {
        (if (lineHeight.isSp) lineHeight else 16.sp).toDp()
    }
    // Two lines, a 22 dp icon, insets and room for the font's rounded pixel metrics.
    val contentHeight = (36.dp + labelHeight * 2).coerceAtLeast(BottomBarHeight - BottomBarMargin * 2)
    return contentHeight + BottomBarMargin * 2
}

/** Scaffold already parks a FAB above the system inset with its own margin. */
val FabBottomBarInset: Dp
    @Composable get() = (LocalBottomBarInset.current - 20.dp).coerceAtLeast(0.dp)

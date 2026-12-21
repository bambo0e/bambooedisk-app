// Modified for bambooedisk. See NOTICE for upstream attribution and changes.
package com.drdisagree.teledrive.presentation.onboarding.components

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import com.drdisagree.teledrive.presentation.onboarding.PAGE_PADDING

@Composable
internal fun OnboardingPage(
    icon: ImageVector? = null,
    iconPainter: Painter? = null,
    title: String,
    description: String,
    content: @Composable ColumnScope.() -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = PAGE_PADDING, vertical = PAGE_VERTICAL_PADDING)
    ) {
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val textWidth = maxWidth.value / LocalDensity.current.fontScale
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (textWidth >= 215 && (icon != null || iconPainter != null)) {
                    HeroShape(icon = icon, iconPainter = iconPainter)
                    Spacer(Modifier.width(16.dp))
                }
                StepTitle(title = title, description = description)
            }
        }
        Spacer(Modifier.height(20.dp))
        content()
    }
}

private val PAGE_VERTICAL_PADDING = 20.dp

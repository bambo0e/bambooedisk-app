// Modified for bambooedisk. See NOTICE for upstream attribution and changes.
package com.drdisagree.teledrive.presentation.theme

import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontSynthesis
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.drdisagree.teledrive.resources.Res
import com.drdisagree.teledrive.resources.bamboo_display_regular
import com.drdisagree.teledrive.resources.bamboo_display_semibold
import com.drdisagree.teledrive.resources.inter_tight
import org.jetbrains.compose.resources.Font

// Use a face with distinct symbols for secrets and verification codes. The surrounding
// labels and hints still inherit Bamboo Display from MaterialTheme.
@Composable
internal fun credentialTextStyle(): TextStyle {
    val font = Font(Res.font.inter_tight)
    return MaterialTheme.typography.bodyLarge.copy(fontFamily = remember(font) { FontFamily(font) })
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun bambooTypography(): Typography {
    val regular = Font(Res.font.bamboo_display_regular, FontWeight.Normal)
    val semiBold = Font(Res.font.bamboo_display_semibold, FontWeight.SemiBold)
    return remember(regular, semiBold) {
        typography(FontFamily(regular, semiBold))
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
private fun typography(display: FontFamily): Typography {
    val base = Typography()

    // Compose falls back per glyph to platform fonts for scripts and emoji missing from
    // these two faces. A third weight here would change face matching, not glyph fallback.
    // The condensed faces need a little more room at control sizes.
    fun TextStyle.bamboo(weight: FontWeight, size: TextUnit = fontSize) = copy(
        fontFamily = display,
        fontWeight = weight,
        fontSynthesis = FontSynthesis.None,
        fontSize = size,
        letterSpacing = if (size < 20.sp) 0.018.em else 0.006.em
    )

    val regular = FontWeight.Normal
    val semiBold = FontWeight.SemiBold
    return base.copy(
        displayLarge = base.displayLarge.bamboo(regular),
        displayLargeEmphasized = base.displayLargeEmphasized.bamboo(semiBold),
        displayMedium = base.displayMedium.bamboo(regular),
        displayMediumEmphasized = base.displayMediumEmphasized.bamboo(semiBold),
        displaySmall = base.displaySmall.bamboo(regular),
        displaySmallEmphasized = base.displaySmallEmphasized.bamboo(semiBold),
        headlineLarge = base.headlineLarge.bamboo(regular),
        headlineLargeEmphasized = base.headlineLargeEmphasized.bamboo(semiBold),
        headlineMedium = base.headlineMedium.bamboo(regular),
        headlineMediumEmphasized = base.headlineMediumEmphasized.bamboo(semiBold),
        headlineSmall = base.headlineSmall.bamboo(regular),
        headlineSmallEmphasized = base.headlineSmallEmphasized.bamboo(semiBold),
        titleLarge = base.titleLarge.bamboo(semiBold),
        titleLargeEmphasized = base.titleLargeEmphasized.bamboo(semiBold),
        titleMedium = base.titleMedium.bamboo(regular, 17.sp),
        titleMediumEmphasized = base.titleMediumEmphasized.bamboo(semiBold, 17.sp),
        titleSmall = base.titleSmall.bamboo(regular, 15.sp),
        titleSmallEmphasized = base.titleSmallEmphasized.bamboo(semiBold, 15.sp),
        bodyLarge = base.bodyLarge.bamboo(regular),
        bodyLargeEmphasized = base.bodyLargeEmphasized.bamboo(semiBold),
        bodyMedium = base.bodyMedium.bamboo(regular),
        bodyMediumEmphasized = base.bodyMediumEmphasized.bamboo(semiBold),
        bodySmall = base.bodySmall.bamboo(regular),
        bodySmallEmphasized = base.bodySmallEmphasized.bamboo(semiBold),
        labelLarge = base.labelLarge.bamboo(regular, 15.sp),
        labelLargeEmphasized = base.labelLargeEmphasized.bamboo(semiBold, 15.sp),
        labelMedium = base.labelMedium.bamboo(regular, 13.sp),
        labelMediumEmphasized = base.labelMediumEmphasized.bamboo(semiBold, 13.sp),
        labelSmall = base.labelSmall.bamboo(regular, 12.sp),
        labelSmallEmphasized = base.labelSmallEmphasized.bamboo(semiBold, 12.sp)
    )
}

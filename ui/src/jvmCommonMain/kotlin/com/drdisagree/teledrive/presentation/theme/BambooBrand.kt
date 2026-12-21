// Modified for bambooedisk. See NOTICE for upstream attribution and changes.
package com.drdisagree.teledrive.presentation.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import com.drdisagree.teledrive.resources.Res
import com.drdisagree.teledrive.resources.bamboo_display
import org.jetbrains.compose.resources.Font

// bambooe-sites.ru — the same paper, ink, blue and acid as the bambo0e header.
internal val BambooBlue = Color(0xFF4452FF)
internal val BambooAcid = Color(0xFFD7FF43)
internal val BambooPaper = Color(0xFFF2F0E8)
internal val BambooInk = Color(0xFF111827)
private val Bright = Color(0xFFFBFAF6)
private val Soft = Color(0xFF3F4858)

@Composable
internal fun bambooDisplay() = FontFamily(Font(Res.font.bamboo_display))

internal fun bambooScheme(dark: Boolean): ColorScheme = if (dark) darkColorScheme(
    primary = Color(0xFFBBC1FF), onPrimary = BambooInk,
    primaryContainer = Color(0xFF343EBD), onPrimaryContainer = Color.White,
    secondary = BambooAcid, onSecondary = BambooInk,
    // Selected file rows also contain onSurface text and secondary status icons.
    // Keep the fill dark so they stay readable next to the lime selection marker.
    secondaryContainer = Color(0xFF303F21), onSecondaryContainer = BambooAcid,
    tertiary = Color(0xFFD2EB88), onTertiary = BambooInk,
    tertiaryContainer = Color(0xFF344322), onTertiaryContainer = BambooPaper,
    background = Color(0xFF101827), onBackground = BambooPaper,
    surface = Color(0xFF101827), onSurface = BambooPaper, surfaceTint = Color.Transparent,
    surfaceVariant = Color(0xFF283247), onSurfaceVariant = Color(0xFFC9CFDB),
    outline = Color(0xFF919BB0), outlineVariant = Color(0xFF374153),
    surfaceContainerLowest = Color(0xFF0A101A), surfaceContainerLow = Color(0xFF182234),
    surfaceContainer = Color(0xFF1F2A40), surfaceContainerHigh = Color(0xFF29354B),
    surfaceContainerHighest = Color(0xFF344158),
    inverseSurface = BambooPaper, inverseOnSurface = BambooInk, inversePrimary = BambooBlue
) else lightColorScheme(
    primary = BambooBlue, onPrimary = Color.White,
    primaryContainer = Color(0xFFDFE2FF), onPrimaryContainer = Color(0xFF222DAE),
    secondary = Color(0xFF2C38D0), onSecondary = Color.White,
    secondaryContainer = BambooAcid, onSecondaryContainer = BambooInk,
    tertiary = Color(0xFF3C5800), onTertiary = Color.White,
    tertiaryContainer = Color(0xFFE2FBA1), onTertiaryContainer = BambooInk,
    background = BambooPaper, onBackground = BambooInk,
    surface = BambooPaper, onSurface = BambooInk, surfaceTint = Color.Transparent,
    surfaceVariant = Color(0xFFE7E6DF), onSurfaceVariant = Soft,
    outline = Color(0xFF767978), outlineVariant = Color(0xFFC9C8C1),
    surfaceContainerLowest = Color.White, surfaceContainerLow = Bright,
    surfaceContainer = Color(0xFFFBFAF6), surfaceContainerHigh = Color(0xFFEDECE5),
    surfaceContainerHighest = Color(0xFFE4E3DB),
    inverseSurface = BambooInk, inverseOnSurface = BambooPaper, inversePrimary = BambooAcid
)

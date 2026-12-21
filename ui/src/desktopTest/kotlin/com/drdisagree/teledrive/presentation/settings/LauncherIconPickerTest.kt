package com.drdisagree.teledrive.presentation.settings

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.drdisagree.teledrive.domain.model.LauncherIcon
import com.drdisagree.teledrive.domain.model.ThemeColor
import com.drdisagree.teledrive.presentation.platform.LauncherIconOptions
import com.drdisagree.teledrive.presentation.theme.TeleDriveTheme
import com.drdisagree.teledrive.resources.Res
import com.drdisagree.teledrive.resources.settings_app_icon_note_android
import com.drdisagree.teledrive.resources.settings_app_icon_note_desktop
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalTestApi::class)
class LauncherIconPickerTest {
    @get:Rule val rule = createComposeRule()

    @Test fun narrowPhoneLargeText() = verifyPicker(280, 2f, desktop = false)
    @Test fun wideDesktop() = verifyPicker(960, 1f, desktop = true)
    @Test fun compactDesktopLargeText() = verifyPicker(480, 1.5f, desktop = true)

    private fun verifyPicker(width: Int, fontScale: Float, desktop: Boolean) {
        val options = object : LauncherIconOptions {
            override val icons = LauncherIcon.entries.filter { !desktop || it != LauncherIcon.MONET }
            override val note = if (desktop) Res.string.settings_app_icon_note_desktop
                else Res.string.settings_app_icon_note_android
            override val exportsIcon = desktop
            @Composable override fun Preview(icon: LauncherIcon, modifier: Modifier) = Box(modifier)
        }
        val label = "Матовое стекло"
        val labels = options.icons.associateWith { if (it == LauncherIcon.GLASS) label else it.name }
        val selected = mutableStateOf(LauncherIcon.GLASS)
        rule.setContent {
            CompositionLocalProvider(LocalDensity provides Density(1f, fontScale)) {
                TeleDriveTheme(darkTheme = desktop, themeColor = ThemeColor.BAMBOO) {
                    Box(Modifier.width(width.dp)) {
                        LauncherIconPicker(options, labels, selected.value) { selected.value = it }
                    }
                }
            }
        }
        rule.onNodeWithText(label).assertIsDisplayed().assertIsSelected()
        val results = mutableListOf<TextLayoutResult>()
        rule.onNodeWithText(label, useUnmergedTree = true)
            .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(results) }
        val layout = results.single()
        assertFalse(layout.didOverflowHeight)
        for (line in 0 until layout.lineCount) assertFalse(layout.isLineEllipsized(line))
        rule.onNode(hasScrollToIndexAction()).performScrollToIndex(options.icons.lastIndex)
        val last = options.icons.last()
        rule.onNodeWithText(last.name).assertIsDisplayed().performClick().assertIsSelected()
        assertEquals(last, selected.value)
    }
}

package com.drdisagree.teledrive.presentation.scaffold

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ProvidableCompositionLocal
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLocaleList
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.intl.Locale
import androidx.compose.ui.text.intl.LocaleList
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.drdisagree.teledrive.presentation.navigation.TopLevelDestination
import com.drdisagree.teledrive.presentation.settings.SettingsClickRow
import com.drdisagree.teledrive.presentation.settings.SettingsGroup
import com.drdisagree.teledrive.presentation.theme.TeleDriveTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalTestApi::class)
class ShellControlPolishTest {
    @get:Rule val rule = createComposeRule()
    private val savedLocale = java.util.Locale.getDefault()

    @org.junit.After fun restoreLocale() = java.util.Locale.setDefault(savedLocale)

    @Test
    fun narrowNavigationKeepsTargetsAndLabelsAtLargeFontScale() {
        java.util.Locale.setDefault(java.util.Locale.forLanguageTag("ru"))
        rule.setContent {
            CompositionLocalProvider(
                (LocalLocaleList as ProvidableCompositionLocal<LocaleList>) provides LocaleList(Locale("ru")),
                LocalDensity provides Density(1f, 1.65f)
            ) {
                TeleDriveTheme(darkTheme = false) {
                    var selected by remember { mutableIntStateOf(TopLevelDestination.HOME.ordinal) }
                    Box(Modifier.width(320.dp)) {
                        FloatingNavigationBar(null, selected) { selected = it.ordinal }
                    }
                }
            }
        }

        val settings = rule.onNodeWithText("Настройки").assertIsDisplayed()
        val before = settings.fetchSemanticsNode().boundsInRoot
        settings.assertHeightIsAtLeast(48.dp).assertWidthIsAtLeast(48.dp)
        settings.requestFocus().assertIsFocused().performClick().assertIsSelected()
        assertEquals(before, settings.fetchSemanticsNode().boundsInRoot)

        val layouts = mutableListOf<TextLayoutResult>()
        rule.onNodeWithText("Настройки", useUnmergedTree = true)
            .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
        val layout = layouts.single()
        assertEquals("Keep the full Russian label on one line", 1, layout.lineCount)
        assertFalse(
            "Settings label overflows ${layout.size} across ${layout.lineCount} lines " +
                "(width=${layout.didOverflowWidth}, height=${layout.didOverflowHeight})",
            layout.hasVisualOverflow
        )
    }

    @Test
    fun informationalSettingsRowHasNoClickAndActionRetainsKeyboardFocus() {
        var clicks = 0
        rule.setContent {
            MaterialTheme {
                Column(Modifier.width(320.dp)) {
                    SettingsGroup {
                        add { SettingsClickRow("Information", onClick = null) }
                        add { SettingsClickRow("Action", onClick = { clicks++ }) }
                    }
                }
            }
        }

        rule.onNodeWithText("Information").assert(hasClickAction().not())
        rule.onNodeWithText("Action")
            .assertHeightIsAtLeast(48.dp)
            .requestFocus()
            .assertIsFocused()
            .performClick()
        rule.runOnIdle { assertEquals(1, clicks) }
    }
}

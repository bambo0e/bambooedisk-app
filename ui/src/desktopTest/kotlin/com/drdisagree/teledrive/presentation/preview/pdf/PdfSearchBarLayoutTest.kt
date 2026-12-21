package com.drdisagree.teledrive.presentation.preview.pdf

import androidx.compose.foundation.layout.width
import androidx.compose.material3.Surface
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ProvidableCompositionLocal
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLocaleList
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.text.intl.Locale
import androidx.compose.ui.text.intl.LocaleList
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.drdisagree.teledrive.domain.model.ThemeColor
import com.drdisagree.teledrive.presentation.theme.TeleDriveTheme
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalTestApi::class)
class PdfSearchBarLayoutTest {
    @get:Rule val rule = createComposeRule()
    private val savedLocale = java.util.Locale.getDefault()

    @After fun resetLocale() = java.util.Locale.setDefault(savedLocale)

    @Test fun narrowSearchKeepsAUsableFieldAndBothMatchButtons() {
        java.util.Locale.setDefault(java.util.Locale.forLanguageTag("ru"))
        var query by mutableStateOf("")
        var match by mutableStateOf(1)
        var visible by mutableStateOf(true)
        rule.setContent {
            CompositionLocalProvider(
                (LocalLocaleList as ProvidableCompositionLocal<LocaleList>) provides LocaleList(Locale("ru")),
                LocalDensity provides Density(1f, 1.4f)
            ) {
                TeleDriveTheme(darkTheme = true, themeColor = ThemeColor.BAMBOO) {
                    Surface(Modifier.width(270.dp)) {
                        if (visible) {
                            PdfSearchBar(
                                query = query,
                                onQueryChange = { query = it },
                                matchLabel = if (query.isBlank()) null else "$match из 8",
                                hasMatches = query.isNotBlank(),
                                onPrevious = { match-- },
                                onNext = { match++ },
                                onClose = { visible = false }
                            )
                        }
                    }
                }
            }
        }

        val input = rule.onNode(hasSetTextAction()).assertIsDisplayed().assertIsFocused()
        input.performTextInput("смета")
        assertTrue(input.fetchSemanticsNode().boundsInRoot.width >= 180f)
        val next = rule.onNodeWithContentDescription("Следующее совпадение").assertIsDisplayed()
        assertTrue(next.fetchSemanticsNode().boundsInRoot.top >= input.fetchSemanticsNode().boundsInRoot.bottom)
        next.performClick()
        rule.onNodeWithText("2 из 8").assertIsDisplayed()
        rule.onNodeWithContentDescription("Предыдущее совпадение").performClick()
        rule.onNodeWithContentDescription("Закрыть поиск").performClick()
        input.assertDoesNotExist()
        rule.runOnIdle { assertEquals(1, match) }
    }
}

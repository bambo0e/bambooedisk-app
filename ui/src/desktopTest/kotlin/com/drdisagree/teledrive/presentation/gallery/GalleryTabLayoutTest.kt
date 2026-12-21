package com.drdisagree.teledrive.presentation.gallery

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
import com.drdisagree.teledrive.presentation.gallery.components.GalleryTabSelector
import com.drdisagree.teledrive.presentation.platform.LocalPlatformCapabilities
import com.drdisagree.teledrive.presentation.platform.PlatformCapabilities
import com.drdisagree.teledrive.presentation.theme.TeleDriveTheme
import com.drdisagree.teledrive.testing.unused
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalTestApi::class)
class GalleryTabLayoutTest {
    @get:Rule val rule = createComposeRule()
    private val savedLocale = java.util.Locale.getDefault()

    @After fun resetLocale() = java.util.Locale.setDefault(savedLocale)

    @Test fun allTabsStayReachableAcrossWindowAndTouchLayouts() {
        java.util.Locale.setDefault(java.util.Locale.forLanguageTag("ru"))
        var desktop by mutableStateOf(true)
        var width by mutableStateOf(350.dp)
        var selected by mutableStateOf(GalleryTab.ALL)
        rule.setContent {
            val platform = object : PlatformCapabilities by unused() {
                override val usesPointerSelection = desktop
            }
            CompositionLocalProvider(
                (LocalLocaleList as ProvidableCompositionLocal<LocaleList>) provides LocaleList(Locale("ru")),
                LocalDensity provides Density(1f, 1.5f),
                LocalPlatformCapabilities provides platform
            ) {
                TeleDriveTheme(darkTheme = false, themeColor = ThemeColor.BAMBOO) {
                    Surface(Modifier.width(width)) {
                        GalleryTabSelector(selected, onSelect = { selected = it })
                    }
                }
            }
        }

        val labels = listOf("Все", "Фотографии", "Видео", "Альбомы")
        for (label in labels) {
            val tab = rule.onNodeWithText(label).assertIsDisplayed()
            assertTrue(tab.fetchSemanticsNode().boundsInRoot.height >= 48f)
            tab.performClick().assertIsOn()
        }
        rule.runOnIdle { width = 900.dp }
        rule.onNodeWithText("Альбомы").assertIsOn()
        rule.onNodeWithText("Видео").performClick().assertIsOn()
        rule.runOnIdle {
            width = 320.dp
            desktop = false
        }
        rule.onNodeWithText("Видео").assertIsOn()
        rule.onNodeWithText("Фотографии").performClick().assertIsOn()
    }
}

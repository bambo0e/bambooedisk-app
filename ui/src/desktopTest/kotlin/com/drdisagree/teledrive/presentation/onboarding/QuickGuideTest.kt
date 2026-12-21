package com.drdisagree.teledrive.presentation.onboarding

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ProvidableCompositionLocal
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLocaleList
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.text.intl.Locale
import androidx.compose.ui.text.intl.LocaleList
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.drdisagree.teledrive.domain.model.ThemeColor
import com.drdisagree.teledrive.presentation.theme.TeleDriveTheme
import java.awt.image.BufferedImage
import java.io.File
import javax.imageio.ImageIO
import org.junit.After
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalTestApi::class)
class QuickGuideTest {
    @get:Rule val rule = createComposeRule()
    private val savedLocale = java.util.Locale.getDefault()
    private val visible = mutableStateOf(true)

    @After fun restoreLocale() = java.util.Locale.setDefault(savedLocale)

    // Measure the dialog content directly, with room for window margins on both sides.
    private fun show(width: Int, height: Int, dark: Boolean, fontScale: Float = 1f) {
        java.util.Locale.setDefault(java.util.Locale.forLanguageTag("ru"))
        rule.setContent {
            CompositionLocalProvider(
                (LocalLocaleList as ProvidableCompositionLocal<LocaleList>) provides LocaleList(Locale("ru")),
                LocalDensity provides Density(1f, fontScale)
            ) {
                TeleDriveTheme(darkTheme = dark, themeColor = ThemeColor.BAMBOO) {
                    Box(
                        Modifier.size(width.dp, height.dp).testTag("viewport")
                            .background(MaterialTheme.colorScheme.background).padding(24.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        if (visible.value) {
                            QuickGuide(onDismiss = { visible.value = false }, modifier = Modifier.testTag("guide"))
                        }
                    }
                }
            }
        }
        rule.onNodeWithText("Личный канал Telegram").assertIsDisplayed()
        rule.onNodeWithText("Шаг 1 из 3").assertIsDisplayed()
    }

    private fun screenshot(name: String) {
        val map = rule.onNodeWithTag("viewport").captureToImage().toPixelMap()
        val out = BufferedImage(map.width, map.height, BufferedImage.TYPE_INT_ARGB)
        for (y in 0 until map.height) for (x in 0 until map.width) out.setRGB(x, y, map[x, y].toArgb())
        val dir = File("build/reports/bamboo").apply { mkdirs() }
        ImageIO.write(out, "png", File(dir, "guide-$name.png"))
    }

    private fun next() = rule.onNodeWithText("Дальше").assertIsDisplayed().performClick()

    @Test fun phoneShowsBothViewsAndFinishesWithoutExtraPrompts() {
        show(360, 740, dark = false)
        screenshot("phone-channel")
        next()
        rule.onNodeWithText("Фото и файлы").assertIsDisplayed()
        rule.onNodeWithText("Загрузить файлы", substring = true).assertIsDisplayed()
        screenshot("phone-files")
        next()
        rule.onNodeWithText("Автозагрузка по желанию").assertIsDisplayed()
        rule.onNodeWithText("По умолчанию автозагрузка выключена", substring = true).assertIsDisplayed()
        screenshot("phone-backup")
        rule.onNodeWithText("Понятно").performClick()
        rule.onNodeWithTag("guide").assertDoesNotExist()
    }

    @Test fun narrowPhoneCanScrollLargeTextAndSkipFromSecondPage() {
        show(320, 480, dark = true, fontScale = 1.5f)
        screenshot("phone-large")
        rule.onNodeWithText("Не добавляйте", substring = true).performScrollTo().assertIsDisplayed()
        next()
        rule.onNodeWithText("Фото и файлы").assertIsDisplayed()
        rule.onNodeWithText("Загрузить файлы", substring = true).performScrollTo().assertIsDisplayed()
        screenshot("phone-large-scrolled")
        rule.onNodeWithText("Пропустить").assertIsDisplayed().performClick()
        rule.onNodeWithTag("guide").assertDoesNotExist()
    }

    @Test fun desktopCanSkipImmediatelyReopenAndReturnToFirstPage() {
        show(1000, 740, dark = true)
        screenshot("windows")
        rule.onNodeWithText("Пропустить").performClick()
        rule.onNodeWithTag("guide").assertDoesNotExist()
        rule.runOnIdle { visible.value = true }
        rule.onNodeWithText("Шаг 1 из 3").assertIsDisplayed()
        next()
        rule.onNodeWithContentDescription("Назад").performClick()
        rule.onNodeWithText("Личный канал Telegram").assertIsDisplayed()
    }

    @Test fun shortDesktopWindowKeepsControlsVisibleWithLargeText() {
        show(640, 360, dark = false, fontScale = 1.4f)
        next()
        next()
        rule.onNodeWithText("Шаг 3 из 3").assertIsDisplayed()
        rule.onNodeWithText("Автозагрузка по желанию").assertIsDisplayed()
        screenshot("windows-large")
        rule.onNodeWithText("Выбор можно изменить", substring = true).performScrollTo().assertIsDisplayed()
        rule.onNodeWithText("Понятно").assertIsDisplayed().performClick()
        rule.onNodeWithTag("guide").assertDoesNotExist()
    }
}

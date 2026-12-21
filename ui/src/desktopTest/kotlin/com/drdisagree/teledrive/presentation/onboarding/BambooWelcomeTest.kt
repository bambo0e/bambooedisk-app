// Modified for bambooedisk. See NOTICE for upstream attribution and changes.
package com.drdisagree.teledrive.presentation.onboarding

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.drdisagree.teledrive.domain.model.ThemeColor
import com.drdisagree.teledrive.presentation.onboarding.components.StepHeader
import com.drdisagree.teledrive.presentation.onboarding.steps.WelcomeStep
import com.drdisagree.teledrive.presentation.theme.TeleDriveTheme
import com.drdisagree.teledrive.presentation.theme.BambooBlue
import java.awt.image.BufferedImage
import java.io.File
import javax.imageio.ImageIO
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalTestApi::class)
class BambooWelcomeTest {
    @get:Rule val rule = createComposeRule()
    private var action: String? = null

    private fun show(desktop: Boolean, connected: Boolean, fontScale: Float = 1f) {
        rule.setContent {
            CompositionLocalProvider(LocalDensity provides Density(1f, fontScale)) {
                TeleDriveTheme(darkTheme = false, themeColor = ThemeColor.BAMBOO) {
                    Screen(desktop, connected)
                }
            }
        }
        rule.waitForIdle()
        rule.onNodeWithContentDescription("bambooedisk").assertExists()
        rule.onNodeWithText("API ID").assertDoesNotExist()
        rule.onNodeWithText("API hash").assertDoesNotExist()
    }

    @Composable
    private fun Screen(desktop: Boolean, connected: Boolean) {
        val width = if (desktop) 1000.dp else 360.dp
        Surface(color = BambooBlue, modifier = Modifier.size(width, 740.dp).testTag("screen")) {
            Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
                StepHeader(OnboardingStep.WELCOME, preview = !connected)
                Column(
                    Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.Center
                ) {
                    WelcomeStep(OnboardingUiState(), { action = "qr" }, { action = "phone" },
                        { action = "proxy" }, connected = connected, desktop = desktop)
                }
            }
        }
    }

    private fun layout(text: String): TextLayoutResult {
        val results = mutableListOf<TextLayoutResult>()
        rule.onNodeWithText(text, substring = true, useUnmergedTree = true)
            .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(results) }
        return results.single().also { result ->
            // On desktop the paragraph width can include unused space outside a wrapping Text.
            assertFalse(text, result.didOverflowHeight)
            for (line in 0 until result.lineCount) {
                assertFalse(text, result.isLineEllipsized(line))
                assertTrue(text, result.getLineRight(line) - result.getLineLeft(line) <= result.size.width + 0.5f)
            }
        }
    }

    private fun screenshot(name: String) {
        val map = rule.onNodeWithTag("screen").captureToImage().toPixelMap()
        val out = BufferedImage(map.width, map.height, BufferedImage.TYPE_INT_ARGB)
        for (y in 0 until map.height) for (x in 0 until map.width) out.setRGB(x, y, map[x, y].toArgb())
        val dir = File("build/reports/bamboo").apply { mkdirs() }
        ImageIO.write(out, "png", File(dir, "$name.png"))
    }

    @Test fun desktopSignInOffersQrAndPhoneWithoutKeys() {
        show(desktop = true, connected = true)
        screenshot("windows-login")
        rule.onNodeWithText("Войти по QR-коду").performClick()
        assertEquals("qr", action)
        rule.onNodeWithText("Войти по номеру телефона").performClick()
        assertEquals("phone", action)
    }

    @Test fun compactSignInOffersTelegram() {
        show(desktop = false, connected = true)
        screenshot("compact-login")
        rule.onNodeWithText("Войти через Telegram").performClick()
        assertEquals("qr", action)
    }

    @Test fun desktopExampleHasBothViewsAndNeverSignsIn() {
        show(desktop = true, connected = false)
        screenshot("windows-preview")
        rule.onNodeWithText("Войти по QR-коду").assertDoesNotExist()
        rule.onNodeWithText("Файлы").performClick()
        rule.onNodeWithText("Pictures / Поход").performClick()
        rule.onNodeWithContentDescription("В горах").performClick()
        rule.onNodeWithText("Показать в «Фото»").performClick()
        rule.onNodeWithText("Сегодня").assertExists()
        assertEquals(null, action)
    }

    @Test fun compactExampleOpensTheSamePictureInBothViews() {
        show(desktop = false, connected = false)
        screenshot("compact-welcome")
        val title = layout("Фото и файлы")
        assertEquals(2, title.lineCount)
        assertEquals(FontWeight.SemiBold, title.layoutInput.style.fontWeight)
        assertEquals(title.layoutInput.style.fontFamily, layout("Демоверсия без входа").layoutInput.style.fontFamily)
        assertEquals(title.layoutInput.style.fontFamily, layout("Создайте личный диск").layoutInput.style.fontFamily)
        assertEquals(1, layout("Посмотреть пример диска").lineCount)
        rule.onNodeWithText("Посмотреть пример диска").performScrollTo().performClick()
        screenshot("compact-preview")
        rule.onNodeWithContentDescription("Рассвет").performClick()
        rule.onNodeWithText("Открыть папку").performClick()
        rule.onNodeWithText("DCIM / Camera").assertExists()
        rule.onNodeWithContentDescription("Рассвет").assertExists()
        rule.onNodeWithContentDescription("Закрыть пример").performClick()
        rule.onNodeWithText("Демоверсия без входа").assertExists()
        assertEquals(null, action)
    }

    @Test fun compactPreviewWithLargerTextKeepsActionsAccessible() {
        show(desktop = false, connected = false, fontScale = 1.3f)
        layout("Фото и файлы")
        assertEquals(1, layout("Посмотреть пример диска").lineCount)
        screenshot("compact-welcome-large")
        rule.onNodeWithText("Посмотреть пример диска").performScrollTo().performClick()
        layout("Пример диска")
        layout("Файлы")
        rule.onNodeWithText("Файлы").performScrollTo().performClick()
        rule.onNodeWithText("Pictures / Поход").performScrollTo().assertIsDisplayed()
        screenshot("compact-files-large")
    }
}

package com.drdisagree.teledrive.presentation.onboarding

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ProvidableCompositionLocal
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLocaleList
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.intl.Locale
import androidx.compose.ui.text.intl.LocaleList
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.drdisagree.teledrive.domain.model.DriveChannel
import com.drdisagree.teledrive.domain.model.ThemeColor
import com.drdisagree.teledrive.presentation.common.UiText
import com.drdisagree.teledrive.presentation.onboarding.components.StepHeader
import com.drdisagree.teledrive.presentation.onboarding.steps.ChannelSelectStep
import com.drdisagree.teledrive.presentation.platform.LocalPlatformCapabilities
import com.drdisagree.teledrive.presentation.platform.PlatformCapabilities
import com.drdisagree.teledrive.presentation.theme.TeleDriveTheme
import com.drdisagree.teledrive.presentation.theme.bambooScheme
import com.drdisagree.teledrive.testing.unused
import java.awt.image.BufferedImage
import java.io.File
import javax.imageio.ImageIO
import org.junit.After
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalTestApi::class)
class BambooDriveScreenTest {
    @get:Rule val rule = createComposeRule()
    private val savedLocale = java.util.Locale.getDefault()
    private var action: String? = null

    @After fun resetLocale() = java.util.Locale.setDefault(savedLocale)

    @Test fun createdDriveUsesReadableColorsOnOldDarkLime() {
        val old = bambooScheme(true).copy(
            secondaryContainer = Color(0xFFD7FF43), onSecondaryContainer = Color(0xFF111827)
        )
        checkCreated(old, "old-dark-lime")
    }

    @Test fun createdDriveInDarkTheme() = checkCreated(bambooScheme(true), "dark")
    @Test fun createdDriveInLightTheme() = checkCreated(bambooScheme(false), "light")

    @Test fun narrowPhoneLargeTextShowsFullOpeningLabel() {
        val colors = bambooScheme(true)
        show(colors, width = 320, height = 640, scale = 1.6f, created = true, working = true)
        verifyText("Диск готов")
        verifyText("Файлы будут храниться в закрытом канале Telegram.")
        verifyContrast("Пока нет файлов", colors.secondaryContainer)
        verifyContrast("Открываем диск…", colors.primary)
        rule.onNodeWithText("Открываем диск…").assertIsNotEnabled()
        screenshot("drive-opening-compact-large")
    }

    @Test fun multipleDrivesKeepSelectionReadableInCustomScheme() {
        val custom = darkColorScheme(
            secondaryContainer = Color(0xFFF9BDBD), onSecondaryContainer = Color(0xFF382020),
            surfaceContainer = Color(0xFF282631), onSurface = Color(0xFFF4EFF6)
        )
        show(custom, height = 490, channels = listOf(drive(1, "bambooedisk", 0), drive(2, "Поездки", 21)))
        verifyContrast("bambooedisk", custom.secondaryContainer)
        verifyContrast("Пока нет файлов", custom.secondaryContainer)
        verifyContrast("Поездки", custom.surfaceContainer)
        verifyContrast("Файлов на диске: 21", custom.surfaceContainer)
        rule.onNodeWithText("bambooedisk").assertIsSelected()
        rule.onNodeWithText("Поездки").assertIsNotSelected().performClick()
        assertEquals("select:2", action)
        verifyText("Продолжить")
        screenshot("drive-select-multiple-custom")
    }

    @Test fun existingDriveCanOpenAndErrorIsVisible() {
        show(bambooScheme(false), error = "Не удалось подключиться")
        rule.onNodeWithText("Диск готов").assertDoesNotExist()
        verifyText("Не удалось подключиться")
        rule.onNodeWithText("Продолжить").performClick()
        assertEquals("continue", action)
        screenshot("drive-existing-error")
    }

    @Test fun failedDiscoveryCanRetry() {
        show(bambooScheme(true), channels = emptyList(), error = "Нет соединения")
        verifyText("Нет соединения")
        rule.onNodeWithText("Повторить поиск").performClick()
        assertEquals("retry", action)
    }

    private fun checkCreated(colors: ColorScheme, suffix: String) {
        show(colors, created = true, working = true)
        verifyText("Диск готов")
        verifyText("Файлы будут храниться в закрытом канале Telegram.")
        verifyContrast("bambooedisk", colors.secondaryContainer)
        verifyContrast("Пока нет файлов", colors.secondaryContainer)
        verifyContrast("Открываем диск…", colors.primary)
        val button = rule.onNodeWithText("Открываем диск…").assertIsDisplayed().assertIsNotEnabled()
        button.performTouchInput { click() }
        assertNull(action)
        screenshot("drive-opening-$suffix")
    }

    private fun show(
        colors: ColorScheme,
        width: Int = 720,
        height: Int = 418,
        scale: Float = 1f,
        channels: List<DriveChannel> = listOf(drive(1, "bambooedisk", 0)),
        created: Boolean = false,
        working: Boolean = false,
        error: String? = null
    ) {
        java.util.Locale.setDefault(java.util.Locale.forLanguageTag("ru"))
        val platform = object : PlatformCapabilities by unused() {
            override val usesRemoteControl = false
        }
        rule.setContent {
            CompositionLocalProvider(
                (LocalLocaleList as ProvidableCompositionLocal<LocaleList>) provides LocaleList(Locale("ru")),
                LocalDensity provides Density(1f, scale),
                LocalPlatformCapabilities provides platform
            ) {
                TeleDriveTheme(themeColor = ThemeColor.BAMBOO, darkTheme = colors.background.luminance() < 0.5f) {
                    MaterialTheme(colorScheme = colors, typography = MaterialTheme.typography) {
                        Surface(Modifier.size(width.dp, height.dp).testTag("drive-screen")) {
                            Column(Modifier.fillMaxSize()) {
                                StepHeader(OnboardingStep.CHANNEL_SELECT, preview = false)
                                OnboardingViewport(OnboardingStep.CHANNEL_SELECT, false, Modifier.weight(1f)) {
                                    ChannelSelectStep(
                                        channels, channels.firstOrNull()?.chatId, created, working,
                                        error?.let { UiText.Plain(it) },
                                        { action = "select:$it" }, { action = "retry" }, {}, { action = "continue" }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    private fun drive(id: Long, name: String, files: Int) =
        DriveChannel(id, name, files, files, 0, emptySet(), photoPath = null,
            isActive = false, isIndexed = true, lastOpenedAt = 0)

    private fun verifyText(label: String, scroll: Boolean = false): TextLayoutResult {
        val node = rule.onNodeWithText(label, useUnmergedTree = true)
        if (scroll) node.performScrollTo()
        node.assertIsDisplayed()
        val layouts = mutableListOf<TextLayoutResult>()
        node.performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
        return layouts.single().also { layout ->
            assertFalse(label, layout.didOverflowHeight)
            for (line in 0 until layout.lineCount) {
                assertFalse(label, layout.isLineEllipsized(line))
                assertTrue(label, layout.getLineRight(line) - layout.getLineLeft(line) <= layout.size.width + 0.5f)
            }
        }
    }

    private fun verifyContrast(label: String, background: Color, scroll: Boolean = false) {
        val text = verifyText(label, scroll).layoutInput.style.color
        assertNotEquals(label, Color.Unspecified, text)
        val values = listOf(text.luminance(), background.luminance()).sorted()
        val ratio = (values.last() + 0.05f) / (values.first() + 0.05f)
        assertTrue("$label has $ratio:1 contrast", ratio >= 4.5f)
    }

    private fun screenshot(name: String) {
        val map = rule.onNodeWithTag("drive-screen").captureToImage().toPixelMap()
        val out = BufferedImage(map.width, map.height, BufferedImage.TYPE_INT_ARGB)
        for (y in 0 until map.height) for (x in 0 until map.width) out.setRGB(x, y, map[x, y].toArgb())
        val dir = File("build/reports/bamboo").apply { mkdirs() }
        ImageIO.write(out, "png", File(dir, "$name.png"))
    }
}

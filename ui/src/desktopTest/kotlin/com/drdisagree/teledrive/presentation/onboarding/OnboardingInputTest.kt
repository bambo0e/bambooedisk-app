package com.drdisagree.teledrive.presentation.onboarding

import androidx.compose.foundation.layout.size
import androidx.compose.material3.Surface
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLocaleList
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.text.intl.Locale
import androidx.compose.ui.text.intl.LocaleList
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.drdisagree.teledrive.core.telegram.CodeDeliveryChannel
import com.drdisagree.teledrive.domain.model.Country
import com.drdisagree.teledrive.domain.model.ThemeColor
import com.drdisagree.teledrive.presentation.common.UiText
import com.drdisagree.teledrive.presentation.onboarding.components.CountryField
import com.drdisagree.teledrive.presentation.onboarding.components.ToggleCard
import com.drdisagree.teledrive.presentation.onboarding.steps.CodeStep
import com.drdisagree.teledrive.presentation.onboarding.steps.PasswordStep
import com.drdisagree.teledrive.presentation.theme.TeleDriveTheme
import java.awt.image.BufferedImage
import java.io.File
import javax.imageio.ImageIO
import org.junit.After
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalTestApi::class)
class OnboardingInputTest {
    @get:Rule val rule = createComposeRule()
    private val savedLocale = java.util.Locale.getDefault()

    @After fun restoreLocale() = java.util.Locale.setDefault(savedLocale)

    private fun scene(width: Int, dark: Boolean, fontScale: Float, content: @Composable () -> Unit) {
        java.util.Locale.setDefault(java.util.Locale.forLanguageTag("ru"))
        rule.setContent {
            CompositionLocalProvider(
                (LocalLocaleList as ProvidableCompositionLocal<LocaleList>) provides LocaleList(Locale("ru")),
                LocalDensity provides Density(1f, fontScale)
            ) {
                TeleDriveTheme(darkTheme = dark, themeColor = ThemeColor.BAMBOO) {
                    Surface(Modifier.size(width.dp, 600.dp).testTag("onboarding-input")) {
                        OnboardingViewport(OnboardingStep.PHONE, false, content = content)
                    }
                }
            }
        }
    }

    private fun capture(name: String) {
        val map = rule.onNodeWithTag("onboarding-input").captureToImage().toPixelMap()
        val image = BufferedImage(map.width, map.height, BufferedImage.TYPE_INT_ARGB)
        for (y in 0 until map.height) for (x in 0 until map.width) image.setRGB(x, y, map[x, y].toArgb())
        val dir = File("build/reports/bamboo").apply { mkdirs() }
        ImageIO.write(image, "png", File(dir, "$name.png"))
    }

    @Test fun numericCodeRequiresAllDigitsAndEnterSubmitsOnce() {
        var working by mutableStateOf(false)
        val submissions = mutableListOf<String>()
        scene(720, false, 1f) {
            CodeStep(working, null, "+10000000000", CodeDeliveryChannel.SMS, 5,
                onSubmit = {
                    submissions.add(it)
                    working = true
                },
                onResend = {}
            )
        }
        val field = rule.onNode(hasSetTextAction()).performClick()
        field.assertIsFocused().performTextInput("12a")
        rule.onNodeWithText("Подтвердить").assertIsNotEnabled()
        field.performKeyInput { pressKey(Key.Enter) }
        rule.runOnIdle { assertTrue(submissions.isEmpty()) }
        field.performTextInput("3459")
        rule.onNodeWithText("Подтвердить").assertIsEnabled()
        capture("onboarding-code-light-focused")
        field.performKeyInput { pressKey(Key.Enter) }
        rule.onNodeWithText("Подтвердить").assertIsNotEnabled()
        rule.runOnIdle { assertEquals(listOf("12345"), submissions) }
    }

    @Test fun passwordIsMaskedAndCanBeSubmittedInNarrowDarkLayout() {
        val value = "synthetic-password"
        var submitted: String? = null
        scene(320, true, 1.6f) {
            PasswordStep(false, UiText.Plain("Неверный пароль"), null, onSubmit = { submitted = it })
        }
        val field = rule.onNode(hasSetTextAction()).performScrollTo().performClick()
        field.performTextInput(value)
        field.assert(SemanticsMatcher.keyIsDefined(androidx.compose.ui.semantics.SemanticsProperties.Password))
        // InputText includes the raw IME buffer. EditableText is what the field displays.
        val displayed = field.fetchSemanticsNode().config[androidx.compose.ui.semantics.SemanticsProperties.EditableText]
        assertEquals("•".repeat(value.length), displayed.text)
        val button = rule.onNodeWithText("Войти").performScrollTo().assertIsDisplayed()
        capture("onboarding-password-compact-dark")
        button.performClick()
        rule.runOnIdle { assertEquals(value, submitted) }
    }

    @Test fun countrySelectorShowsFocusAndAcceptsKeyboardActivation() {
        var opened = false
        scene(520, false, 1f) {
            CountryField(Country("RU", "Россия", "7"), loading = false, enabled = true) { opened = true }
        }
        val country = rule.onNodeWithContentDescription("Страна, Россия")
        country.requestFocus().assertIsFocused()
        country.performMouseInput { moveTo(center) }
        capture("onboarding-country-focus-hover")
        country.performKeyInput { pressKey(Key.Enter) }
        rule.runOnIdle { assertTrue(opened) }
    }

    @Test fun backupToggleRemainsCheckedAndCannotChangeWhileFinishing() {
        var enabled by mutableStateOf(true)
        var checked by mutableStateOf(false)
        scene(320, true, 1.6f) {
            ToggleCard("Автозагрузка из папок", checked, { checked = it }, enabled = enabled)
        }
        val toggle = rule.onNodeWithText("Автозагрузка из папок")
        toggle.assertIsOff().performClick().assertIsOn()
        rule.runOnIdle { enabled = false }
        toggle.assertIsOn().assertIsNotEnabled()
        capture("onboarding-backup-toggle-dark")
    }
}

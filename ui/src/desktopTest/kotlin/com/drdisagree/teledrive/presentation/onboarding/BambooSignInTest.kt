package com.drdisagree.teledrive.presentation.onboarding

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ProvidableCompositionLocal
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLocaleList
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.text.intl.Locale
import androidx.compose.ui.text.intl.LocaleList
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.drdisagree.teledrive.domain.model.Country
import com.drdisagree.teledrive.domain.model.ThemeColor
import com.drdisagree.teledrive.presentation.common.UiText
import com.drdisagree.teledrive.presentation.onboarding.components.StepHeader
import com.drdisagree.teledrive.presentation.onboarding.steps.PhoneStep
import com.drdisagree.teledrive.presentation.onboarding.steps.QrStep
import com.drdisagree.teledrive.presentation.platform.LocalPlatformCapabilities
import com.drdisagree.teledrive.presentation.platform.LocalTelegramLinkOpener
import com.drdisagree.teledrive.presentation.platform.PlatformCapabilities
import com.drdisagree.teledrive.presentation.platform.TelegramLinkOpener
import com.drdisagree.teledrive.presentation.theme.TeleDriveTheme
import com.drdisagree.teledrive.testing.unused
import java.awt.image.BufferedImage
import java.io.File
import javax.imageio.ImageIO
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalTestApi::class)
class BambooSignInTest {
    private val savedLocale = java.util.Locale.getDefault()

    @After fun restoreLocale() = java.util.Locale.setDefault(savedLocale)

    @get:Rule val rule = createComposeRule()
    private var action: String? = null
    private val sampleLink = "tg://login?token=example-only"
    private val progress = SemanticsMatcher.keyIsDefined(SemanticsProperties.ProgressBarRangeInfo)

    private fun show(
        desktop: Boolean = true,
        height: Int = 760,
        qr: Boolean = true,
        content: @Composable () -> Unit
    ) {
        val platform = object : PlatformCapabilities by unused() {
            override val usesPointerSelection = desktop
            override val usesRemoteControl = false
        }
        val opener = object : TelegramLinkOpener {
            override val canOpenTelegram = true
            override fun open(link: String): Boolean {
                action = link
                return true
            }
        }
        // Desktop stringResource also reads the JVM locale, as in TeleDriveApp.
        java.util.Locale.setDefault(java.util.Locale.forLanguageTag("ru"))
        rule.setContent {
            CompositionLocalProvider(
                (LocalLocaleList as ProvidableCompositionLocal<LocaleList>) provides LocaleList(Locale("ru")),
                LocalDensity provides Density(1f, 1f),
                LocalPlatformCapabilities provides platform,
                LocalTelegramLinkOpener provides opener
            ) {
                TeleDriveTheme(darkTheme = false, themeColor = ThemeColor.BAMBOO) {
                    val width = if (desktop) 1186.dp else 360.dp
                    Surface(Modifier.size(width, height.dp).testTag("screen")) {
                        Column(Modifier.fillMaxSize()) {
                            StepHeader(OnboardingStep.PHONE, preview = false)
                            OnboardingViewport(OnboardingStep.PHONE, qr, Modifier.weight(1f), content)
                        }
                    }
                }
            }
        }
        rule.waitForIdle()
    }

    @Composable
    private fun Qr(working: Boolean = false, link: String? = null, error: UiText? = null) {
        QrStep(
            working = working,
            link = link,
            error = error,
            onRetry = { action = "retry" },
            onOpenProxy = { action = "proxy" },
            onCancel = { action = "phone" }
        )
    }

    private fun scrollRange() = rule
        .onNode(SemanticsMatcher.keyIsDefined(SemanticsProperties.VerticalScrollAxisRange))
        .fetchSemanticsNode().config[SemanticsProperties.VerticalScrollAxisRange].maxValue()

    private fun checkNoCode() {
        rule.onNodeWithContentDescription("QR-код для входа").assertDoesNotExist()
        rule.onNodeWithText("Ожидание сканирования").assertDoesNotExist()
        rule.onNodeWithText("Откройте Telegram на другом устройстве").assertDoesNotExist()
        rule.onNodeWithText("Подтвердить в Telegram").assertDoesNotExist()
        rule.onNodeWithText("Подтвердить на этом телефоне").assertDoesNotExist()
    }

    private fun screenshot(name: String) {
        val map = rule.onNodeWithTag("screen").captureToImage().toPixelMap()
        val out = BufferedImage(map.width, map.height, BufferedImage.TYPE_INT_ARGB)
        for (y in 0 until map.height) for (x in 0 until map.width) out.setRGB(x, y, map[x, y].toArgb())
        val dir = File("build/reports/bamboo").apply { mkdirs() }
        ImageIO.write(out, "png", File(dir, "$name.png"))
    }

    @Test fun windowsShowsOneLoadingIndicatorBeforeQrArrives() {
        show { Qr(working = true) }
        checkNoCode()
        rule.onAllNodes(progress).assertCountEquals(1)
        rule.onNodeWithText("Получаем QR-код от Telegram…").assertIsDisplayed()
        screenshot("windows-qr-loading")
        rule.onNodeWithText("Использовать номер телефона").performClick()
        assertEquals("phone", action)
    }

    @Test fun windowsCanRetryOrChangeConnectionAfterAnError() {
        show { Qr(error = UiText.Plain("Не удалось подключиться к Telegram.")) }
        checkNoCode()
        rule.onAllNodes(progress).assertCountEquals(0)
        screenshot("windows-qr-error")
        rule.onNodeWithText("Повторить попытку").performClick()
        assertEquals("retry", action)
        rule.onNodeWithText("Настроить подключение").performClick()
        assertEquals("proxy", action)
        rule.onNodeWithText("Использовать номер телефона").performClick()
        assertEquals("phone", action)
    }

    @Test fun windowsShowsCodeAndInstructionsTogetherWithoutScrolling() {
        show { Qr(link = sampleLink) }
        rule.onNodeWithContentDescription("QR-код для входа").assertIsDisplayed()
        rule.onNodeWithText("Откройте Telegram на другом устройстве").assertIsDisplayed()
        rule.onNodeWithText("Подтвердить на этом телефоне").assertDoesNotExist()
        rule.onAllNodes(progress).assertCountEquals(0)
        rule.onNodeWithText("Использовать номер телефона").assertIsDisplayed()
        assertEquals(0f, scrollRange(), 0f)
        screenshot("windows-qr")
    }

    @Test fun smallWindowsCanScrollToThePhoneAlternative() {
        show(height = 360) { Qr(link = sampleLink) }
        assertTrue(scrollRange() > 0f)
        rule.onNodeWithText("Использовать номер телефона").performScrollTo().assertIsDisplayed().performClick()
        assertEquals("phone", action)
    }

    @Test fun mobileConfirmsTheLinkOrSwitchesToScanning() {
        show(desktop = false) { Qr(link = sampleLink) }
        rule.onNodeWithContentDescription("QR-код для входа").assertDoesNotExist()
        rule.onNodeWithText("Подтвердить в Telegram").performClick()
        assertEquals(sampleLink, action)
        rule.onNodeWithText("Отсканировать с другого устройства").performClick()
        rule.onNodeWithContentDescription("QR-код для входа").assertIsDisplayed()
    }

    @Test fun windowsPhoneFormFitsWithCountryAndConnectionSettings() {
        val country = Country("RU", "Россия", "7")
        show(qr = false) {
            PhoneStep(
                working = false, error = null, registrationRequired = false,
                countries = listOf(country), selectedCountry = country, countryLoadState = CountryLoadState.READY,
                onLoadCountries = {}, onSelectCountry = {}, onUseQrCode = { action = "qr" },
                onOpenProxy = {}, onSubmit = {}
            )
        }
        rule.onNodeWithText("Отправить код").assertIsDisplayed()
        assertEquals(0f, scrollRange(), 0f)
        screenshot("windows-phone")
        rule.onNodeWithText("Вход по QR-коду").performClick()
        assertEquals("qr", action)
    }
}

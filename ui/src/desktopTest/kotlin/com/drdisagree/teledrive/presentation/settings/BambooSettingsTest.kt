package com.drdisagree.teledrive.presentation.settings

import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.Surface
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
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
import com.drdisagree.teledrive.domain.model.ThemeColor
import com.drdisagree.teledrive.presentation.platform.LocalPlatformCapabilities
import com.drdisagree.teledrive.presentation.platform.PlatformCapabilities
import com.drdisagree.teledrive.presentation.theme.TeleDriveTheme
import com.drdisagree.teledrive.testing.unused
import java.awt.image.BufferedImage
import java.io.File
import javax.imageio.ImageIO
import org.junit.After
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalTestApi::class)
class BambooSettingsTest {
    @get:Rule val rule = createComposeRule()
    private val savedLocale = java.util.Locale.getDefault()
    private var opened: SettingsSectionType? = null

    @After fun restoreLocale() = java.util.Locale.setDefault(savedLocale)

    private fun show(
        width: Int,
        dark: Boolean,
        scale: Float = 1f,
        desktop: Boolean = false,
        content: @Composable () -> Unit = {
            SettingsScreen(onBack = null, onOpenSection = { opened = it })
        }
    ) {
        java.util.Locale.setDefault(java.util.Locale.forLanguageTag("ru"))
        val platform = object : PlatformCapabilities by unused() {
            override val supportsAutoBackup = true
            override val supportsNotificationSettings = !desktop
            override val requiresPermissions = !desktop
            override val usesPointerSelection = desktop
            override val usesRemoteControl = false
        }
        rule.setContent {
            CompositionLocalProvider(
                (LocalLocaleList as ProvidableCompositionLocal<LocaleList>) provides LocaleList(Locale("ru")),
                LocalDensity provides Density(1f, scale),
                LocalPlatformCapabilities provides platform
            ) {
                TeleDriveTheme(darkTheme = dark, themeColor = ThemeColor.BAMBOO) {
                    Surface(Modifier.size(width.dp, 720.dp).testTag("settings"), content = content)
                }
            }
        }
        rule.waitForIdle()
    }

    private fun screenshot(name: String) {
        val map = rule.onNodeWithTag("settings").captureToImage().toPixelMap()
        val out = BufferedImage(map.width, map.height, BufferedImage.TYPE_INT_ARGB)
        for (y in 0 until map.height) for (x in 0 until map.width) out.setRGB(x, y, map[x, y].toArgb())
        val dir = File("build/reports/bamboo").apply { mkdirs() }
        ImageIO.write(out, "png", File(dir, "settings-$name.png"))
    }

    private fun checkText(text: String) {
        val results = mutableListOf<TextLayoutResult>()
        rule.onNodeWithText(text, useUnmergedTree = true)
            .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(results) }
        val layout = results.single()
        assertFalse(text, layout.didOverflowHeight)
        for (line in 0 until layout.lineCount) {
            assertFalse(text, layout.isLineEllipsized(line))
            assertTrue(text, layout.getLineRight(line) - layout.getLineLeft(line) <= layout.size.width + 0.5f)
        }
    }

    @Test fun phoneKeepsAllSectionsAndReopensTheGuide() {
        show(width = 360, dark = false)
        screenshot("phone")
        rule.onNodeWithText("Уведомления").assertExists()
        rule.onNodeWithText("Разрешения").assertExists()
        rule.onNodeWithText("Краткий гид").performScrollTo().performClick()
        rule.onNodeWithText("Личный канал Telegram").assertExists()
        rule.onNodeWithText("Пропустить").performClick()
        rule.onNodeWithText("Личный канал Telegram").assertDoesNotExist()
        assertNull(opened)
        screenshot("phone-help")
        rule.onNodeWithText("О приложении").performScrollTo().performClick()
        assertEquals(SettingsSectionType.ABOUT, opened)
    }

    @Test fun smallPhoneWithLargerFontWrapsLongLabels() {
        show(width = 320, dark = true, scale = 1.4f)
        checkText("Резервное копирование")
        checkText("Хранилище, уведомления, батарея")
        screenshot("phone-large-text")
        rule.onNodeWithText("Резервное копирование").performClick()
        assertEquals(SettingsSectionType.BACKUP, opened)
    }

    @Test fun wideDesktopShowsTwoColumnsAndHidesMobileOnlyRows() {
        show(width = 1000, dark = true, desktop = true)
        rule.onNodeWithText("Уведомления").assertDoesNotExist()
        rule.onNodeWithText("Разрешения").assertDoesNotExist()
        val account = rule.onNodeWithText("Аккаунт").fetchSemanticsNode().boundsInRoot
        val security = rule.onNodeWithText("Безопасность").fetchSemanticsNode().boundsInRoot
        assertTrue(security.left > account.right)
        screenshot("windows")
        rule.onNodeWithText("Безопасность").performClick()
        assertEquals(SettingsSectionType.SECURITY, opened)
    }

    @Test fun windowedDesktopAtLargeScaleKeepsOtherGroupsReachable() {
        show(width = 820, dark = false, scale = 1.3f, desktop = true)
        checkText("Воспроизведение")
        screenshot("windows-large-text")
        rule.onNodeWithText("Дополнительно").performScrollTo().performClick()
        assertEquals(SettingsSectionType.ADVANCED, opened)
    }

    @Test fun folderSettingsAndBackupSwitchKeepSeparateActions() {
        var openedFolder = false
        show(width = 360, dark = true) {
            var selected by remember { mutableStateOf(false) }
            SettingsPage(title = "Резервное копирование", onBack = {}) {
                SettingsGroup("Папки") {
                    add {
                        SettingsClickRow(
                            title = "Камера",
                            onClick = { openedFolder = true },
                            trailing = {
                                DividedSwitch(
                                    checked = selected,
                                    contentDescription = "Камера",
                                    onCheckedChange = { selected = it }
                                )
                            }
                        )
                    }
                }
            }
        }
        val toggle = rule.onNodeWithContentDescription("Камера")
        toggle.assertIsOff().performClick().assertIsOn()
        assertFalse(openedFolder)
        rule.onNodeWithText("Камера").performClick()
        assertTrue(openedFolder)
        toggle.assertIsOn()
    }

    @Test fun switchHasOneTargetAndRespectsDisabledState() {
        var changed = 0
        show(width = 320, dark = false, scale = 1.3f) {
            var checked by remember { mutableStateOf(false) }
            SettingsPage(title = "Резервное копирование", onBack = {}) {
                SettingsGroup("Правила") {
                    add {
                        SettingsSwitchRow(
                            title = "Только по Wi-Fi", icon = Icons.Filled.Wifi,
                            subtitle = "Загружать файлы при подключении к Wi-Fi",
                            checked = checked, onChange = {
                                checked = it
                                changed++
                            }
                        )
                    }
                    add {
                        SettingsSwitchRow(
                            title = "При зарядке", checked = false, enabled = false,
                            onChange = { error("Disabled") }
                        )
                    }
                }
            }
        }
        checkText("Резервное копирование")
        rule.onAllNodes(isToggleable()).assertCountEquals(2)
        rule.onNodeWithText("Только по Wi-Fi").assertIsOff().performClick().assertIsOn()
        rule.onNodeWithText("При зарядке").assertIsNotEnabled()
        assertEquals(1, changed)
        screenshot("switches-large-text")
    }
}

package com.drdisagree.teledrive.presentation.settings

import androidx.compose.foundation.layout.width
import androidx.compose.material3.Surface
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.dp
import com.drdisagree.teledrive.core.files.DesktopDownloadLayout
import com.drdisagree.teledrive.domain.model.ThemeColor
import com.drdisagree.teledrive.domain.model.UserPreferences
import com.drdisagree.teledrive.presentation.theme.TeleDriveTheme
import java.awt.image.BufferedImage
import java.io.File
import javax.imageio.ImageIO
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalTestApi::class)
class DesktopSaveOptionsTest {
    @get:Rule val rule = createComposeRule()

    @Test
    fun longRootWrapsAndBothSwitchesUpdateTheActualLayoutExample() {
        val root = File(File.listRoots().first(), "Загрузки/Длинная-папка-для-проверки-отображения-пути/Отпуск")
        var prefs by mutableStateOf(UserPreferences(desktopDownloadRoot = root.path))
        var choosing by mutableStateOf(false)
        var choseFolder = false
        var openedFolder = false
        rule.setContent {
            TeleDriveTheme(darkTheme = true, themeColor = ThemeColor.BAMBOO) {
                Surface(Modifier.width(360.dp)) {
                    DesktopSaveOptions(
                        preferences = prefs,
                        choosing = choosing,
                        onChoose = {
                            choseFolder = true
                            choosing = true
                        },
                        onOpen = { openedFolder = true },
                        onReset = { prefs = prefs.copy(desktopDownloadRoot = null) },
                        onGroup = { prefs = prefs.copy(desktopGroupDownloads = it) },
                        onKeepFolders = { prefs = prefs.copy(desktopKeepFolderStructure = it) }
                    )
                }
            }
        }

        rule.onNodeWithTag("desktop-save-root").assertTextEquals(root.path)
        rule.onNodeWithText("По типам").assertIsDisplayed()
        rule.onNodeWithText("Сохранять вложенные папки").performClick().assertIsOn()
        rule.onNodeWithText("По типам и как на диске").assertIsDisplayed()
        rule.onNodeWithTag("desktop-save-example").assertTextEquals(DesktopDownloadLayout.example(prefs).path)
        screenshot()
        rule.onNodeWithText("Группировать по типам").performClick().assertIsOff()
        rule.onNodeWithText("Как на диске").assertIsDisplayed()
        rule.onNodeWithText("Сохранять вложенные папки").performClick().assertIsOff()
        rule.onNodeWithText("В одну папку").assertIsDisplayed()

        val layout = mutableListOf<TextLayoutResult>()
        rule.onNodeWithTag("desktop-save-root").performSemanticsAction(SemanticsActions.GetTextLayoutResult) {
            it(layout)
        }
        assertTrue(layout.single().lineCount > 1)
        assertFalse(layout.single().hasVisualOverflow)
        rule.onNodeWithText("Выбрать папку").performClick().assertIsNotEnabled()
        rule.onNodeWithText("Открыть папку").assertIsNotEnabled()
        rule.runOnIdle { choosing = false }
        rule.onNodeWithText("Открыть папку").performClick()
        rule.onNodeWithText("По умолчанию").performClick()
        assertTrue(choseFolder)
        assertTrue(openedFolder)
        assertNull(prefs.desktopDownloadRoot)
    }

    private fun screenshot() {
        val pixels = rule.onNodeWithTag("desktop-save-options").captureToImage().toPixelMap()
        val image = BufferedImage(pixels.width, pixels.height, BufferedImage.TYPE_INT_ARGB)
        for (y in 0 until pixels.height) {
            for (x in 0 until pixels.width) image.setRGB(x, y, pixels[x, y].toArgb())
        }
        val report = File("build/reports/bamboo").apply { mkdirs() }
        ImageIO.write(image, "png", report.resolve("desktop-save-panel.png"))
    }
}

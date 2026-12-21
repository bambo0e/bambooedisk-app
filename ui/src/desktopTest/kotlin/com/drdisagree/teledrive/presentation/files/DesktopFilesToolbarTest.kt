package com.drdisagree.teledrive.presentation.files

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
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
import com.drdisagree.teledrive.domain.model.*
import com.drdisagree.teledrive.presentation.components.FileListItem
import com.drdisagree.teledrive.presentation.components.FolderRow
import com.drdisagree.teledrive.presentation.components.SelectionCapabilities
import com.drdisagree.teledrive.presentation.theme.TeleDriveTheme
import java.awt.image.BufferedImage
import java.io.File
import javax.imageio.ImageIO
import org.junit.After
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalTestApi::class)
class DesktopFilesToolbarTest {
    @get:Rule val rule = createComposeRule()
    private val locale = java.util.Locale.getDefault()
    @After fun resetLanguage() = java.util.Locale.setDefault(locale)
    private var state by mutableStateOf(FilesUiState())
    private var action = ""

    private fun scene(width: Int, dark: Boolean, scale: Float) {
        java.util.Locale.setDefault(java.util.Locale.forLanguageTag("ru"))
        rule.setContent {
            CompositionLocalProvider(
                (LocalLocaleList as ProvidableCompositionLocal<LocaleList>) provides LocaleList(Locale("ru")),
                LocalDensity provides Density(1f, scale)
            ) {
                TeleDriveTheme(darkTheme = dark, themeColor = ThemeColor.BAMBOO) {
                    Surface(Modifier.size(width.dp, 720.dp).testTag("files")) {
                        Column {
                            Text("Файлы", Modifier.padding(20.dp), style = MaterialTheme.typography.headlineSmall)
                            DesktopFilesToolbar(state, onCategory = { state = FilesUiState(category = it) },
                                onFiles = { action = "files" }, onFolder = { action = "folder" },
                                onCreate = { action = "create" }, onNote = { action = "note" },
                                onDestination = { action = "settings" }, onSave = { action = "save" },
                                onReveal = if (state.revealPath != null) ({ action = "reveal" }) else null)
                            HorizontalDivider()
                            if (state.category == null) {
                                listOf("Проекты", "Семейный архив", "Поездки").forEachIndexed { index, name ->
                                    FolderRow(DriveFolder(name, null, name, false, false, false,
                                        trashedAt = null, createdAt = 0, modifiedAt = 0, fileCount = 8 + index), {})
                                }
                            }
                            if (state.category == null || state.category == FileCategory.DOCUMENT) {
                                listOf("План поездки.docx", "Бюджет.xlsx", "Заметки.txt").forEach { name ->
                                    val file = DriveFile(name, null, name, 93200, "application/octet-stream",
                                        FileCategory.DOCUMENT, null, null, 1, 1, null, null, BackupState.BACKED_UP,
                                        false, false, false, isEncrypted = false, width = null, height = null,
                                        durationMs = null, trashedAt = null, createdAt = 0, modifiedAt = 1768000000000L, addedAt = 0)
                                    FileListItem(file, name in state.selection, state.selectionMode,
                                        onClick = { state = state.copy(selection = setOf(name),
                                            capabilities = SelectionCapabilities.of(listOf(file))) }, onLongClick = {})
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    private fun capture(name: String) {
        val map = rule.onNodeWithTag("files").captureToImage().toPixelMap()
        val image = BufferedImage(map.width, map.height, BufferedImage.TYPE_INT_ARGB)
        for (y in 0 until map.height) for (x in 0 until map.width) image.setRGB(x, y, map[x,y].toArgb())
        ImageIO.write(image, "png", File(File("build/reports/bamboo").apply { mkdirs() }, "$name.png"))
    }

    private fun click(label: String) = rule.onNodeWithText(label).assertIsDisplayed().performClick()

    @Test fun desktopActions() {
        scene(1100, false, 1f)
        capture("files-wide")
        click("Загрузить на диск")
        click("Загрузить папку")
        rule.runOnIdle { assertEquals("folder", action) }
        click("Новая папка")
        rule.runOnIdle { assertEquals("create", action) }
        click("Куда сохранять")
        rule.runOnIdle { assertEquals("settings", action) }
        click("Фото")
        rule.runOnIdle {
            assertFalse(state.previewSequence.filterByFolder)
            assertEquals(listOf(FileCategory.IMAGE), state.previewSequence.categories)
        }
        click("Документы")
        click("Бюджет.xlsx")
        capture("files-save")
        click("Сохранить на ПК")
        rule.runOnIdle {
            assertEquals("save", action)
            state = state.copy(capabilities = SelectionCapabilities(), revealPath = "sample")
        }
        click("Показать в папке")
        rule.runOnIdle { assertEquals("reveal", action) }
        click("Все файлы")
        rule.runOnIdle { assertTrue(state.previewSequence.filterByFolder) }
    }

    @Test fun narrowWindow() {
        scene(470, true, 1.4f)
        capture("files-narrow-dark")
        rule.onNodeWithContentDescription("Другие типы файлов").performClick()
        click("Документы")
        click("План поездки.docx")
        rule.onNodeWithText("Сохранить на ПК").assertIsDisplayed()
        capture("files-narrow-selected")

        val more = rule.onNodeWithContentDescription("Ещё")
        more.performClick()
        click("Куда сохранять")
        rule.runOnIdle {
            assertEquals("settings", action)
            state = FilesUiState(category = FileCategory.DOCUMENT)
        }
        rule.onNodeWithText("Куда сохранять").assertDoesNotExist()
        rule.onNodeWithText("Загрузить на диск").assertIsDisplayed()
    }
}

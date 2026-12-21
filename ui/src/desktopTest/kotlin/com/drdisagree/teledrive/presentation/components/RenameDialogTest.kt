package com.drdisagree.teledrive.presentation.components

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import com.drdisagree.teledrive.domain.model.ThemeColor
import com.drdisagree.teledrive.presentation.theme.TeleDriveTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalTestApi::class)
class RenameDialogTest {
    @get:Rule val rule = createComposeRule()

    @Test fun folderTakesFocusAndRejectsWhitespaceBeforeEnter() {
        val saved = mutableListOf<String>()
        rule.setContent {
            TeleDriveTheme(darkTheme = true, themeColor = ThemeColor.BAMBOO) {
                RenameDialog("Новая папка", "", "Создать", { saved += it }, {})
            }
        }
        val field = rule.onNode(hasSetTextAction()).assertIsFocused()
        val confirm = rule.onNodeWithText("Создать").assertIsNotEnabled()
        field.performTextInput("   ")
        field.performImeAction()
        confirm.assertIsNotEnabled()
        rule.runOnIdle { assertEquals(0, saved.size) }
        field.performTextInput("Каталог ")
        confirm.assertIsEnabled()
        field.performKeyInput { pressKey(Key.Enter) }
        rule.runOnIdle { assertEquals(listOf("Каталог"), saved) }
    }

    @Test fun renameButtonOnlyAcceptsChanges() {
        val saved = mutableListOf<String>()
        rule.setContent {
            TeleDriveTheme(darkTheme = false, themeColor = ThemeColor.BAMBOO) {
                RenameDialog("Имя файла", "Фото.jpg", "Переименовать", { saved += it }, {})
            }
        }
        rule.onNodeWithText("Переименовать").assertIsNotEnabled()
        rule.onNode(hasSetTextAction()).performTextReplacement("Новое фото.jpg")
        rule.onNodeWithText("Переименовать").assertIsEnabled().performClick()
        rule.runOnIdle { assertEquals(listOf("Новое фото.jpg"), saved) }
    }
}

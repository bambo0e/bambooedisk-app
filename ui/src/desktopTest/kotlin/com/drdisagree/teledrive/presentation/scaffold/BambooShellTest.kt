// Modified for bambooedisk. See NOTICE for upstream attribution and changes.
package com.drdisagree.teledrive.presentation.scaffold

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.FolderOff
import com.drdisagree.teledrive.presentation.components.EmptyState
import com.drdisagree.teledrive.resources.files_nothing_here_yet
import com.drdisagree.teledrive.resources.files_back_import_appear
import com.drdisagree.teledrive.resources.files_add_files
import org.jetbrains.compose.resources.stringResource
import androidx.compose.material3.Surface
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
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
import com.drdisagree.teledrive.presentation.home.HomeUiState
import com.drdisagree.teledrive.presentation.home.UploadNotice
import com.drdisagree.teledrive.data.local.dao.UploadQueue
import com.drdisagree.teledrive.presentation.home.components.CollectionLinks
import com.drdisagree.teledrive.presentation.home.components.HomeSearch
import com.drdisagree.teledrive.presentation.home.components.HomeTopBar
import com.drdisagree.teledrive.core.telegram.TelegramUser
import com.drdisagree.teledrive.domain.model.DriveChannel
import com.drdisagree.teledrive.presentation.home.ConnectionStatus
import com.drdisagree.teledrive.presentation.components.ConnectionIndicator
import com.drdisagree.teledrive.resources.Res
import com.drdisagree.teledrive.resources.home_status_connected
import com.drdisagree.teledrive.presentation.navigation.TopLevelDestination
import com.drdisagree.teledrive.presentation.theme.TeleDriveTheme
import com.drdisagree.teledrive.presentation.theme.credentialTextStyle
import java.awt.image.BufferedImage
import java.io.File
import javax.imageio.ImageIO
import org.junit.After
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalTestApi::class)
class BambooShellTest {
    @get:Rule val rule = createComposeRule()
    private val savedLocale = java.util.Locale.getDefault()

    @After fun resetLanguage() = java.util.Locale.setDefault(savedLocale)

    @Test fun smallPhone() = checkLayout(320, 640, 1f, dark = false)
    @Test fun phoneLargeText() = checkLayout(360, 740, 1.5f, dark = true)
    @Test fun windows() = checkLayout(1000, 720, 1f, dark = true)
    @Test fun shortWindowLargeText() = checkLayout(680, 360, 1.4f, dark = false)

    private fun checkLayout(width: Int, height: Int, scale: Float, dark: Boolean) {
        val rail = width >= 600
        var opened = ""
        val selected = mutableStateOf(TopLevelDestination.HOME)
        java.util.Locale.setDefault(java.util.Locale.forLanguageTag("ru"))
        rule.setContent {
            CompositionLocalProvider(
                (LocalLocaleList as ProvidableCompositionLocal<LocaleList>) provides LocaleList(Locale("ru")),
                LocalDensity provides Density(1f, scale)
            ) {
                TeleDriveTheme(darkTheme = dark, themeColor = ThemeColor.BAMBOO) {
                    val type = MaterialTheme.typography
                    assertEquals(type.titleLarge.fontFamily, type.bodyLarge.fontFamily)
                    assertEquals(type.bodyLarge.fontFamily, type.labelMedium.fontFamily)
                    assertNotEquals(type.bodyLarge.fontFamily, credentialTextStyle().fontFamily)
                    Surface(Modifier.size(width.dp, height.dp).testTag("shell")) {
                        Row {
                            if (rail) MainNavigationRail(selected.value, height >= 480) { selected.value = it }
                            Column(
                                Modifier.weight(1f).fillMaxHeight().verticalScroll(rememberScrollState())
                                    .padding(horizontal = 16.dp, vertical = 12.dp),
                                verticalArrangement = Arrangement.spacedBy(16.dp)
                            ) {
                                HomeTopBar(
                                    TelegramUser(1, "Тест", "", null, "", false),
                                    DriveChannel(2, "bambooedisk Поездки", 8, 8, 100L, emptySet(),
                                        photoPath = null, isActive = true, isIndexed = true, lastOpenedAt = 0),
                                    ConnectionStatus(ConnectionIndicator.CONNECTED, Res.string.home_status_connected),
                                    canCycle = true, lockEnabled = true, onOpenChannels = { opened = "drives" },
                                    onCycle = {}, onLock = { opened = "lock" }
                                )
                                Column {
                                    HomeSearch { opened = "search" }
                                    UploadNotice(
                                        HomeUiState(loading = false), UploadQueue(), false, true,
                                        {}, {}, {}, {}, {}, {}, {}
                                    )
                                }
                                EmptyState(
                                    icon = Icons.Outlined.FolderOff,
                                    title = stringResource(Res.string.files_nothing_here_yet),
                                    description = stringResource(Res.string.files_back_import_appear),
                                    actionLabel = stringResource(Res.string.files_add_files),
                                    onAction = {}
                                )
                                CollectionLinks(false, false, 0, 0L, {}, {}, {})
                                if (!rail) Spacer(Modifier.height(88.dp))
                            }
                        }
                        if (!rail) Box(contentAlignment = Alignment.BottomCenter) {
                            FloatingNavigationBar(null, selected.value.ordinal) { selected.value = it }
                        }
                    }
                }
            }
        }
        val labels = listOf("Главная", "Файлы", "Фото", "Настройки")
        labels.forEach { label ->
            val item = rule.onNodeWithText(label)
            if (rail) item.performScrollTo()
            item.assertIsDisplayed().assertHeightIsAtLeast(48.dp).assertWidthIsAtLeast(48.dp)
            val layout = mutableListOf<TextLayoutResult>()
            rule.onNodeWithText(label, useUnmergedTree = true)
                .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layout) }
            assertFalse(label, layout.single().isLineEllipsized(0))
            assertFalse(label, layout.single().didOverflowHeight)
        }
        rule.onNodeWithText("Главная").assertIsSelected()
        rule.onNodeWithText("Здесь пока ничего нет").assertIsDisplayed()
        rule.onNodeWithText("Загружено").assertDoesNotExist()
        rule.onNodeWithText("Сканирование", substring = true).assertDoesNotExist()
        screenshot("shell-idle-${width}dp")
        val avatar = rule.onNodeWithContentDescription("Сменить диск", substring = true)
        val brand = rule.onNodeWithText("Disk")
        brand.assertIsDisplayed()
        val middle = brand.fetchSemanticsNode().boundsInRoot.center.y
        val bounds = avatar.fetchSemanticsNode().boundsInRoot
        assertTrue(middle in bounds.top..bounds.bottom)
        assertTrue("Header must not expand", bounds.bottom <= 80f)
        avatar.performClick()
        assertEquals("drives", opened)
        rule.onNodeWithContentDescription("Заблокировать").performClick()
        assertEquals("lock", opened)
        rule.onNodeWithText("Поиск файлов").performClick()
        assertEquals("search", opened)
        rule.onNodeWithText("Фото").performClick().assertIsSelected()
        assertEquals(TopLevelDestination.GALLERY, selected.value)
    }

    private fun screenshot(name: String) {
        val map = rule.onNodeWithTag("shell").captureToImage().toPixelMap()
        val image = BufferedImage(map.width, map.height, BufferedImage.TYPE_INT_ARGB)
        for (y in 0 until map.height) for (x in 0 until map.width) image.setRGB(x, y, map[x, y].toArgb())
        val dir = File("build/reports/bamboo").apply { mkdirs() }
        ImageIO.write(image, "png", File(dir, "$name.png"))
    }
}

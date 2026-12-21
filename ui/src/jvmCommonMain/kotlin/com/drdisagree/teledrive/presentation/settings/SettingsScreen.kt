// Modified for bambooedisk. See NOTICE for upstream attribution and changes.
package com.drdisagree.teledrive.presentation.settings

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import com.drdisagree.teledrive.presentation.onboarding.QuickGuideDialog
import com.drdisagree.teledrive.presentation.platform.LocalPlatformCapabilities
import com.drdisagree.teledrive.presentation.settings.components.SectionRow
import com.drdisagree.teledrive.resources.Res
import com.drdisagree.teledrive.resources.quick_guide_title
import com.drdisagree.teledrive.resources.settings
import com.drdisagree.teledrive.resources.settings_guide_summary
import com.drdisagree.teledrive.resources.settings_index_app
import com.drdisagree.teledrive.resources.settings_index_drive
import com.drdisagree.teledrive.resources.settings_index_help
import com.drdisagree.teledrive.resources.settings_index_system
import org.jetbrains.compose.resources.stringResource

@Composable
fun SettingsScreen(
    onBack: (() -> Unit)?,
    onOpenSection: (SettingsSectionType) -> Unit
) {
    var showGuide by rememberSaveable { mutableStateOf(false) }
    if (showGuide) QuickGuideDialog(onDismiss = { showGuide = false })

    SettingsPage(title = stringResource(Res.string.settings), onBack = onBack, overview = true) {
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            // Keep at least 400 dp per column, with more room for enlarged system text.
            if (maxWidth >= 800.dp * LocalDensity.current.fontScale.coerceAtLeast(1f)) {
                Row {
                    Column(Modifier.weight(1f)) { DriveAndAppGroups(onOpenSection) }
                    Column(Modifier.weight(1f)) { SystemAndHelpGroups(onOpenSection) { showGuide = true } }
                }
            } else {
                Column {
                    DriveAndAppGroups(onOpenSection)
                    SystemAndHelpGroups(onOpenSection) { showGuide = true }
                }
            }
        }
    }
}

@Composable
private fun DriveAndAppGroups(onOpenSection: (SettingsSectionType) -> Unit) {
    val capabilities = LocalPlatformCapabilities.current
    SettingsGroup(stringResource(Res.string.settings_index_drive)) {
        add { SectionRow(SettingsSectionType.ACCOUNT, onOpenSection) }
        add(visible = capabilities.supportsAutoBackup) {
            SectionRow(SettingsSectionType.BACKUP, onOpenSection)
        }
        add { SectionRow(SettingsSectionType.STORAGE, onOpenSection) }
    }
    SettingsGroup(stringResource(Res.string.settings_index_app)) {
        add { SectionRow(SettingsSectionType.APPEARANCE, onOpenSection) }
        add { SectionRow(SettingsSectionType.PLAYBACK, onOpenSection) }
        add(visible = capabilities.supportsNotificationSettings) {
            SectionRow(SettingsSectionType.NOTIFICATIONS, onOpenSection)
        }
    }
}

@Composable
private fun SystemAndHelpGroups(
    onOpenSection: (SettingsSectionType) -> Unit,
    onOpenGuide: () -> Unit
) {
    val capabilities = LocalPlatformCapabilities.current
    SettingsGroup(stringResource(Res.string.settings_index_system)) {
        add { SectionRow(SettingsSectionType.SECURITY, onOpenSection) }
        add(visible = capabilities.requiresPermissions) {
            SectionRow(SettingsSectionType.PERMISSIONS, onOpenSection)
        }
        add { SectionRow(SettingsSectionType.ADVANCED, onOpenSection) }
    }
    SettingsGroup(stringResource(Res.string.settings_index_help)) {
        add {
            SectionRow(
                title = stringResource(Res.string.quick_guide_title),
                subtitle = stringResource(Res.string.settings_guide_summary),
                icon = Icons.AutoMirrored.Filled.MenuBook,
                highlighted = true,
                onClick = onOpenGuide
            )
        }
        add { SectionRow(SettingsSectionType.ABOUT, onOpenSection) }
    }
}

// Modified for bambooedisk. See NOTICE for upstream attribution and changes.
package com.drdisagree.teledrive.presentation.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.Language
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import org.jetbrains.compose.resources.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.drdisagree.teledrive.resources.Res
import com.drdisagree.teledrive.resources.about_section_project
import com.drdisagree.teledrive.resources.about_tagline
import com.drdisagree.teledrive.resources.about_version
import com.drdisagree.teledrive.resources.app_name
import com.drdisagree.teledrive.core.update.AppLinks
import com.drdisagree.teledrive.presentation.platform.LocalAppIcon
import com.drdisagree.teledrive.presentation.platform.LocalAppVersion
import com.drdisagree.teledrive.presentation.platform.LocalUrlOpener

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun AboutSection() {
    val urlOpener = LocalUrlOpener.current

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp, vertical = 16.dp)
    ) {
        LocalAppIcon.current(
            Modifier
                .size(88.dp)
                .clip(MaterialTheme.shapes.extraLarge)
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = stringResource(Res.string.app_name),
            style = MaterialTheme.typography.headlineSmall,
            color = MaterialTheme.colorScheme.onSurface
        )
        Text(
            text = stringResource(Res.string.about_version, LocalAppVersion.current),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.primary
        )
        Text(
            text = stringResource(Res.string.about_tagline),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
    }

    SettingsSectionTitle(stringResource(Res.string.about_section_project))
    SettingsGroup {
        add {
            SettingsClickRow(
                title = "bambo0e",
                icon = Icons.Filled.Language,
                subtitle = "bambooe-sites.ru",
                onClick = { urlOpener.open("https://bambooe-sites.ru/") }
            )
        }
        add {
            SettingsClickRow(
                title = "TeleDrive · Mahmud0808",
                icon = Icons.Filled.Code,
                subtitle = "Исходный проект · Apache License 2.0",
                onClick = { urlOpener.open(AppLinks.REPOSITORY) }
            )
        }
    }
}

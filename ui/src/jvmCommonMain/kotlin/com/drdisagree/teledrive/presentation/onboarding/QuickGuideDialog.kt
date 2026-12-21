package com.drdisagree.teledrive.presentation.onboarding

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AddCircle
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.drdisagree.teledrive.presentation.components.FocusRingHost
import com.drdisagree.teledrive.presentation.components.VerticalScrollbar
import com.drdisagree.teledrive.presentation.components.verticalFadingEdges
import com.drdisagree.teledrive.presentation.theme.BambooAcid
import com.drdisagree.teledrive.presentation.theme.BambooBlue
import com.drdisagree.teledrive.resources.*
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun QuickGuideDialog(onDismiss: () -> Unit) {
    Dialog(onDismissRequest = onDismiss) {
        QuickGuide(onDismiss = onDismiss)
    }
}

private enum class GuidePage { CHANNEL, FILES, BACKUP }

/** Reopening from Settings always starts at the beginning and cannot change backup or sign-in. */
@Composable
internal fun QuickGuide(onDismiss: () -> Unit, modifier: Modifier = Modifier) {
    var index by rememberSaveable { mutableIntStateOf(0) }
    val page = GuidePage.entries[index]
    val last = index == GuidePage.entries.lastIndex
    val colors = MaterialTheme.colorScheme
    Surface(
        modifier = modifier.widthIn(max = 440.dp).fillMaxWidth(),
        color = colors.surfaceContainerLow,
        shape = MaterialTheme.shapes.extraLarge
    ) {
        FocusRingHost {
            Column(Modifier.fillMaxWidth().background(BambooBlue).padding(horizontal = 20.dp, vertical = 12.dp)) {
                Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.weight(1f)) {
                        Image(painterResource(Res.drawable.bambooe), null, Modifier.width(116.dp))
                    }
                    if (!last) {
                        TextButton(onClick = onDismiss, modifier = Modifier.heightIn(min = 48.dp)) {
                            Text(stringResource(Res.string.quick_guide_skip), color = Color.White)
                        }
                    }
                }
                Row(Modifier.padding(vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    repeat(GuidePage.entries.size) { step ->
                        Box(Modifier.weight(1f).height(4.dp).background(
                            if (step <= index) BambooAcid else Color.White.copy(alpha = .32f), CircleShape
                        ))
                    }
                }
            }
            key(page) {
                val scroll = rememberScrollState()
                Box(Modifier.weight(1f, fill = false)) {
                    Column(
                        Modifier.verticalFadingEdges(scroll, length = 20.dp).verticalScroll(scroll).padding(20.dp)
                            .semantics { liveRegion = LiveRegionMode.Polite },
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        GuideText(page)
                    }
                    VerticalScrollbar(scroll)
                }
            }
            Row(
                Modifier.fillMaxWidth().padding(start = 12.dp, end = 16.dp, bottom = 16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (index > 0) {
                    IconButton(onClick = { index = page.ordinal - 1 }, modifier = Modifier.size(48.dp)) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(Res.string.common_back))
                    }
                } else {
                    Spacer(Modifier.width(8.dp))
                }
                Text(
                    stringResource(Res.string.quick_guide_step, index + 1, GuidePage.entries.size),
                    modifier = Modifier.weight(1f),
                    color = colors.onSurfaceVariant,
                    style = MaterialTheme.typography.labelMedium
                )
                Button(
                    onClick = { if (last) onDismiss() else index = page.ordinal + 1 },
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text(stringResource(if (last) Res.string.quick_guide_done else Res.string.quick_guide_next))
                }
            }
        }
    }
}

@Composable
private fun GuideText(page: GuidePage) {
    val colors = MaterialTheme.colorScheme
    val text = MaterialTheme.typography
    val title = when (page) {
        GuidePage.CHANNEL -> Res.string.quick_guide_channel_title
        GuidePage.FILES -> Res.string.quick_guide_files_title
        GuidePage.BACKUP -> Res.string.quick_guide_backup_title
    }
    Text(
        stringResource(title), style = text.headlineSmall, fontWeight = FontWeight.SemiBold,
        color = colors.onSurface, modifier = Modifier.semantics { heading() }
    )
    val body = when (page) {
        GuidePage.CHANNEL -> stringResource(Res.string.quick_guide_channel_body)
        GuidePage.FILES -> stringResource(
            Res.string.quick_guide_files_body, stringResource(Res.string.nav_gallery), stringResource(Res.string.nav_files)
        )
        GuidePage.BACKUP -> stringResource(Res.string.quick_guide_backup_body)
    }
    Text(body, style = text.bodyLarge, color = colors.onSurface)
    val hint = when (page) {
        GuidePage.CHANNEL -> stringResource(Res.string.quick_guide_channel_hint)
        GuidePage.FILES -> stringResource(
            Res.string.quick_guide_files_hint, stringResource(Res.string.nav_files), stringResource(Res.string.files_add_files)
        )
        GuidePage.BACKUP -> stringResource(
            Res.string.quick_guide_backup_hint, stringResource(Res.string.nav_settings),
            stringResource(Res.string.settings_section_backup_title)
        )
    }
    val icon = when (page) {
        GuidePage.CHANNEL -> Icons.Rounded.Lock
        GuidePage.FILES -> Icons.Rounded.AddCircle
        GuidePage.BACKUP -> Icons.Rounded.Settings
    }
    Row(
        Modifier.fillMaxWidth().background(colors.surfaceContainerHigh, MaterialTheme.shapes.large).padding(14.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Icon(icon, null, tint = colors.primary, modifier = Modifier.size(20.dp))
        Text(hint, style = text.bodyMedium, color = colors.onSurfaceVariant)
    }
}

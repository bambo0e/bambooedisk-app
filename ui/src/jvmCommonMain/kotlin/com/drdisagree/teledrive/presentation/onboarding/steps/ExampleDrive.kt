package com.drdisagree.teledrive.presentation.onboarding.steps

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

private data class Sample(val name: String, val date: String, val folder: String, val colors: List<Color>)

private val samples = listOf(
    Sample("Рассвет", "Сегодня", "DCIM / Camera", listOf(Color(0xFFFFB499), Color(0xFFFFEDB1), Color(0xFFC57470), Color(0xFF583A52))),
    Sample("В горах", "Сегодня", "Pictures / Поход", listOf(Color(0xFF589CD5), Color(0xFFD8FBFF), Color(0xFF627FAD), Color(0xFF203551))),
    Sample("Сосны", "Сегодня", "DCIM / Camera", listOf(Color(0xFF69C7C2), Color(0xFFEBFFBC), Color(0xFF4FAD91), Color(0xFF09554D))),
    Sample("Озеро", "Вчера", "Pictures / Поход", listOf(Color(0xFF7FBCED), Color(0xFFE9F9EF), Color(0xFF348BA3), Color(0xFF124059))),
    Sample("Долина", "Вчера", "Pictures / Поход", listOf(Color(0xFFFFC46F), Color(0xFFFFF1C4), Color(0xFFCC8246), Color(0xFF773E39))),
    Sample("Сумерки", "Вчера", "DCIM / Camera", listOf(Color(0xFF484584), Color(0xFFFF9DB4), Color(0xFF855481), Color(0xFF282C53)))
)

/** Illustrations only. Opening a sample never touches a real file or a Telegram session. */
@Composable
internal fun ExampleDrive(onClose: (() -> Unit)? = null) {
    var files by rememberSaveable { mutableStateOf(false) }
    var folder by rememberSaveable { mutableStateOf<String?>(null) }
    var current by rememberSaveable { mutableStateOf<String?>(null) }
    val selected = samples.find { it.name == current }
    val colors = MaterialTheme.colorScheme
    val text = MaterialTheme.typography
    Surface(color = colors.surfaceContainerLow, shape = RoundedCornerShape(32.dp)) {
        Column(Modifier.fillMaxWidth().padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (selected != null || folder != null) {
                    IconButton(onClick = { if (selected != null) current = null else folder = null }) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Назад")
                    }
                }
                Text(selected?.name ?: folder ?: "Пример диска", style = text.titleLarge,
                    fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                if (onClose != null) {
                    IconButton(onClick = onClose) { Icon(Icons.Rounded.Close, "Закрыть пример") }
                }
            }
            if (selected != null) {
                Landscape(selected, Modifier.fillMaxWidth().aspectRatio(1.3f))
                Text(selected.name + ".jpg  ·  " + selected.date, style = text.titleMedium)
                Text(selected.folder, style = text.bodyMedium, color = colors.onSurfaceVariant)
                OutlinedButton(onClick = {
                    files = !files
                    folder = if (files) selected.folder else null
                    current = null
                }) {
                    Text(if (files) "Показать в «Фото»" else "Открыть папку")
                }
            } else {
                if (folder == null) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(!files, { files = false }, { Text("Фото") },
                            leadingIcon = { Icon(Icons.Rounded.PhotoLibrary, null, Modifier.size(18.dp)) })
                        FilterChip(files, { files = true }, { Text("Файлы") },
                            leadingIcon = { Icon(Icons.Rounded.FolderOpen, null, Modifier.size(18.dp)) })
                    }
                }
                val groups = samples.groupBy { if (files) it.folder else it.date }
                for ((name, entries) in groups) {
                    if (folder != null && name != folder) continue
                    if (files && folder == null) {
                        Surface(onClick = { folder = name }, color = colors.surfaceContainerHigh,
                            shape = MaterialTheme.shapes.large) {
                            Row(Modifier.fillMaxWidth().padding(16.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                Icon(Icons.Rounded.Folder, null, tint = colors.primary)
                                Column(Modifier.weight(1f)) {
                                    Text(name, style = text.titleMedium)
                                    Text("3 фото", style = text.bodyMedium, color = colors.onSurfaceVariant)
                                }
                                Icon(Icons.Rounded.ChevronRight, null)
                            }
                        }
                    } else {
                        if (folder == null) Text(name, style = text.titleSmall)
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            entries.forEach { item ->
                                Landscape(item, Modifier.weight(1f).aspectRatio(1f).clip(RoundedCornerShape(14.dp))
                                    .clickable { current = item.name })
                            }
                        }
                    }
                }
            }
            Text("В примере шесть рисунков. В «Фото» они сгруппированы по дате, в «Файлах» — по папкам.",
                style = text.bodyMedium, color = colors.onSurfaceVariant)
        }
    }
}

@Composable
private fun Landscape(sample: Sample, modifier: Modifier) {
    val index = samples.indexOf(sample)
    val (sky, glow, ridge, ink) = sample.colors
    Canvas(modifier.clip(RoundedCornerShape(14.dp)).semantics { contentDescription = sample.name }) {
        val w = size.width
        val h = size.height
        val x = w * if (index % 2 == 0) .68f else .31f
        drawRect(Brush.verticalGradient(listOf(sky, glow), endY = .7f * h))
        drawCircle(Color(0xFFFFFBD7), .105f * h, Offset(x, .29f * h))
        val peak = if (index % 2 == 0) .28f else .7f
        drawPath(Path().apply {
            moveTo(0f, .52f*h)
            lineTo(.19f*w, .48f*h)
            lineTo(peak*w, .32f*h)
            lineTo((peak+.2f)*w, .51f*h)
            lineTo(.88f*w, .43f*h)
            lineTo(w, .49f*h)
            lineTo(w, h)
            lineTo(0f, h)
            close()
        }, ridge)
        if (index == 1 || index == 3) {
            drawPath(Path().apply {
                moveTo(peak*w, .32f*h)
                lineTo((peak-.30f)*w, .415f*h)
                lineTo((peak-.05f)*w, .4f*h)
                lineTo((peak+.1f)*w, .415f*h)
                close()
            }, Color.White.copy(alpha = .8f))
        }
        drawRect(Brush.verticalGradient(listOf(glow, ridge), .62f*h, h), Offset(0f, .62f*h), Size(w, .38f*h))
        repeat(5) { n ->
            drawLine(glow, Offset(x - n*w*.021f, (.64f+n*.036f)*h),
                Offset(x + n*w*.018f, (.64f+n*.036f)*h), .014f*h)
        }
        drawPath(Path().apply {
            moveTo(0f, .53f*h)
            quadraticTo(.15f*w, .72f*h, .55f*w, .88f*h)
            quadraticTo(.8f*w, .78f*h, w, .68f*h)
            lineTo(w, h)
            lineTo(0f, h)
            close()
        }, ink)
        for (i in 0..8) {
            val t = (i % 5) * .056f
            val cx = w * if (i < 5) t else 1f - t
            val base = h * if (i < 5) .64f + t else .74f + t
            val height = (.11f + (i*3 + index*2) % 7 * .036f) * h
            drawPath(Path().apply {
                moveTo(cx, base - height)
                lineTo(cx - .18f*height, base)
                lineTo(cx + .18f*height, base)
                close()
            }, ink)
        }
    }
}

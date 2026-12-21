// Modified for bambooedisk. See NOTICE for upstream attribution and changes.
package com.drdisagree.teledrive.presentation.onboarding.steps

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.drdisagree.teledrive.presentation.common.resolve
import com.drdisagree.teledrive.presentation.onboarding.OnboardingUiState
import com.drdisagree.teledrive.presentation.onboarding.bambooIdentity
import com.drdisagree.teledrive.presentation.platform.LocalPlatformCapabilities
import com.drdisagree.teledrive.presentation.theme.*

@Composable
internal fun WelcomeStep(
    state: OnboardingUiState,
    onQr: () -> Unit,
    onPhone: () -> Unit,
    onOpenProxy: () -> Unit,
    connected: Boolean = bambooIdentity != null,
    desktop: Boolean = LocalPlatformCapabilities.current.usesPointerSelection
) {
    var details by rememberSaveable { mutableStateOf(false) }
    BoxWithConstraints(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        val wide = maxWidth >= 860.dp
        if (details) {
            Box(Modifier.widthIn(max = 570.dp).padding(12.dp)) {
                ExampleDrive(onClose = { details = false })
            }
        } else {
            Row(
                Modifier.widthIn(max = if (wide) 1020.dp else 540.dp).fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(Modifier.weight(1f)) {
                    WelcomeActions(state, onQr, onPhone, onOpenProxy, connected, desktop, wide) { details = true }
                }
                if (wide) {
                    Box(Modifier.weight(1f).padding(24.dp)) { ExampleDrive() }
                }
            }
        }
    }
}

@Composable
private fun WelcomeActions(
    state: OnboardingUiState,
    onQr: () -> Unit,
    onPhone: () -> Unit,
    onOpenProxy: () -> Unit,
    connected: Boolean,
    desktop: Boolean,
    wide: Boolean,
    onExplore: () -> Unit
) {
    val text = MaterialTheme.typography
    Column(Modifier.fillMaxWidth().padding(24.dp)) {
        DiskTitle()
        Spacer(Modifier.height(20.dp))
        Text("Фото и файлы в\u00A0личном канале\u00A0Telegram", style = text.headlineSmall,
            color = Color.White, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(24.dp))
        Benefit(Icons.Rounded.FolderOpen, "Создайте личный диск или откройте существующий.")
        Benefit(Icons.Rounded.PhotoLibrary, "Ищите снимки по датам и папкам. Автозагрузка — по желанию.")
        Benefit(Icons.Rounded.Devices, "Откройте тот же диск на телефоне и компьютере.")
        Spacer(Modifier.height(20.dp))
        if (!connected) {
            PrimaryAction(if (wide) "Развернуть пример диска" else "Посмотреть пример диска",
                Icons.Rounded.ArrowOutward, onExplore)
            Spacer(Modifier.height(18.dp))
            Text("Демоверсия без входа", style = text.titleSmall, color = BambooAcid)
            Text("Telegram не подключён. Пример работает без доступа к вашим файлам.",
                style = text.bodyMedium, color = Color.White)
        } else {
            state.error?.let {
                Text(it.resolve(), style = text.bodyMedium, color = Color.White)
                Spacer(Modifier.height(12.dp))
            }
            PrimaryAction(
                if (state.working) "Подключаемся…" else if (desktop) "Войти по QR-коду" else "Войти через Telegram",
                if (desktop) Icons.Rounded.QrCode2 else Icons.Rounded.ArrowOutward, onQr, state.working
            )
            TextButton(onClick = onPhone, enabled = !state.working, modifier = Modifier.fillMaxWidth()) {
                Text("Войти по номеру телефона", color = Color.White, style = text.titleMedium)
            }
            Spacer(Modifier.height(10.dp))
            Text("bambooedisk использует Telegram API. Завершить сеанс можно в Telegram в разделе «Устройства».",
                style = text.bodyMedium, color = BambooPaper)
            TextButton(onClick = onOpenProxy, enabled = !state.working,
                contentPadding = PaddingValues(0.dp)) {
                Text("Настроить подключение", color = BambooAcid, style = text.labelLarge)
            }
        }
    }
}

@Composable
private fun PrimaryAction(label: String, icon: ImageVector, onClick: () -> Unit, busy: Boolean = false) {
    Button(
        onClick = onClick, enabled = !busy, shape = CircleShape,
        colors = ButtonDefaults.buttonColors(
            containerColor = BambooAcid, contentColor = BambooInk,
            disabledContainerColor = BambooPaper, disabledContentColor = BambooInk
        ),
        modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp),
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 13.dp)
    ) {
        Text(label, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.Center, modifier = Modifier.weight(1f, fill = false))
        Spacer(Modifier.width(14.dp))
        if (busy) CircularProgressIndicator(Modifier.size(20.dp), color = BambooInk, strokeWidth = 2.dp)
        else Icon(icon, null, Modifier.size(22.dp))
    }
}

@Composable
private fun Benefit(icon: ImageVector, note: String) {
    Row(Modifier.padding(vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, tint = BambooAcid, modifier = Modifier.size(24.dp))
        Text(note, style = MaterialTheme.typography.bodyLarge, color = Color.White)
    }
}

/** The two O's are the paired eyes in the bambo0e wordmark. Keep one accessible name. */
@Composable
private fun DiskTitle() {
    val font = bambooDisplay()
    BoxWithConstraints(Modifier.fillMaxWidth().clearAndSetSemantics {
        heading()
        contentDescription = "bambooedisk"
    }) {
        val em = maxWidth / 4.90f
        val titleSize = with(LocalDensity.current) { em.toSp() }
        val style = TextStyle(fontFamily = font, fontSize = titleSize, lineHeight = titleSize,
            letterSpacing = 0.sp, color = BambooPaper)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("BAMB", style = style, softWrap = false, maxLines = 1)
            Canvas(Modifier.size(em * 1.17f, em)) {
                val w = size.width / 430f
                val h = size.height / 345f
                fun eye(x: Float, y: Float, rx: Float, ry: Float, color: Color) {
                    drawOval(color, Offset((x-rx)*w, (y-ry)*h), Size(2*rx*w, 2*ry*h))
                }
                drawPath(Path().apply {
                    moveTo(72*w, 75*h); lineTo(40*w, 37*h); lineTo(58*w, 26*h); lineTo(85*w, 69*h); close()
                    moveTo(100*w, 61*h); lineTo(90*w, 7*h); lineTo(112*w, 6*h); lineTo(111*w, 60*h); close()
                    moveTo(58*w, 96*h); lineTo(14*w, 76*h); lineTo(23*w, 59*h); lineTo(64*w, 85*h); close()
                }, BambooAcid)
                eye(123f, 207f, 105f, 116f, BambooAcid)
                eye(305f, 166f, 108f, 149f, BambooAcid)
                eye(135f, 211f, 53.55f, 74.24f, BambooInk)
                eye(317f, 170f, 55.08f, 95.36f, BambooInk)
                eye(151f, 175f, 13f, 17f, BambooPaper)
                eye(333f, 124f, 13f, 17f, BambooPaper)
            }
            Text("EDISK", style = style, softWrap = false, maxLines = 1)
        }
    }
}

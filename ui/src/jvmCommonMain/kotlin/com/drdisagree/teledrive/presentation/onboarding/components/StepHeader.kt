// Modified for bambooedisk. See NOTICE for upstream attribution and changes.
package com.drdisagree.teledrive.presentation.onboarding.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.drdisagree.teledrive.presentation.onboarding.OnboardingStep
import com.drdisagree.teledrive.presentation.onboarding.isBambooPreview
import com.drdisagree.teledrive.presentation.theme.BambooAcid
import com.drdisagree.teledrive.presentation.theme.BambooBlue
import com.drdisagree.teledrive.resources.Res
import com.drdisagree.teledrive.resources.bambooe
import org.jetbrains.compose.resources.painterResource

@Composable
internal fun StepHeader(
    step: OnboardingStep,
    modifier: Modifier = Modifier,
    preview: Boolean = isBambooPreview
) {
    val index = when (step) {
        OnboardingStep.CHANNEL_SELECT -> 1
        OnboardingStep.PERMISSIONS, OnboardingStep.BACKUP_SETUP, OnboardingStep.DONE -> 2
        else -> 0
    }
    val labels = listOf("Вход", "Диск", "Фото")
    BoxWithConstraints(modifier.fillMaxWidth().background(BambooBlue), contentAlignment = Alignment.Center) {
        val compact = maxWidth < 620.dp
        Row(Modifier.widthIn(max = 1020.dp).fillMaxWidth().heightIn(min = if (compact) 62.dp else 82.dp)
            .padding(horizontal = 24.dp), verticalAlignment = Alignment.CenterVertically) {
            Image(painterResource(Res.drawable.bambooe), "bambo0e",
                Modifier.width(if (compact) 112.dp else 148.dp))
            Spacer(Modifier.weight(1f))
            if (preview) {
                Text("Демоверсия", color = BambooAcid, style = MaterialTheme.typography.titleSmall)
            } else if (compact) {
                Text("${labels[index]}  ·  ${index + 1} из 3", color = Color.White,
                    style = MaterialTheme.typography.titleSmall)
            } else {
                Row(horizontalArrangement = Arrangement.spacedBy(30.dp)) {
                    labels.forEachIndexed { i, label ->
                        Column {
                            Text("${i + 1}   $label", color = Color.White,
                                style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Medium)
                            Spacer(Modifier.height(6.dp))
                            Box(Modifier.width(58.dp).height(2.dp)
                                .background(if (i == index) BambooAcid else Color.Transparent))
                        }
                    }
                }
            }
        }
    }
}

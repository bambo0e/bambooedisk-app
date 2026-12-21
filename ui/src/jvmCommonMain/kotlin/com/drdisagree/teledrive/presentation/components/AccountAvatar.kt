package com.drdisagree.teledrive.presentation.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.Dp
import coil3.compose.AsyncImage
import com.drdisagree.teledrive.core.telegram.TelegramUser

@Composable
internal fun AccountAvatar(account: TelegramUser?, size: Dp, description: String?) {
    Box(Modifier.size(size).clip(CircleShape).background(MaterialTheme.colorScheme.primaryContainer),
        contentAlignment = Alignment.Center) {
        Icon(Icons.Filled.Person, description, tint = MaterialTheme.colorScheme.onPrimaryContainer)
        account?.photoPath?.takeIf { it.isNotBlank() }?.let { path ->
            key(account.id, path) {
                AsyncImage(model = path, contentDescription = null, contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize())
            }
        }
    }
}

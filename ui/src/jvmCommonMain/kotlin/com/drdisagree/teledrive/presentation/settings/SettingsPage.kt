// Modified for bambooedisk. See NOTICE for upstream attribution and changes.
package com.drdisagree.teledrive.presentation.settings

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.drdisagree.teledrive.presentation.components.IconTooltip
import com.drdisagree.teledrive.presentation.components.LoadingState
import com.drdisagree.teledrive.presentation.components.VerticalScrollbar
import com.drdisagree.teledrive.presentation.components.glass.GlassScaffold
import com.drdisagree.teledrive.presentation.components.glass.GlassToolbarItem
import com.drdisagree.teledrive.presentation.components.glass.GlassToolbarTitle
import com.drdisagree.teledrive.presentation.components.liftedTopAppBarColors
import com.drdisagree.teledrive.presentation.components.rememberToolbarLift
import com.drdisagree.teledrive.presentation.navigation.LocalBottomBarInset
import com.drdisagree.teledrive.resources.Res
import com.drdisagree.teledrive.resources.common_back
import org.jetbrains.compose.resources.stringResource

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SettingsPage(
    title: String,
    onBack: (() -> Unit)?,
    overview: Boolean = false,
    loading: Boolean = false,
    snackbarHost: @Composable () -> Unit = {},
    content: @Composable () -> Unit
) {
    val scrollState = rememberScrollState()
    val lifted by rememberToolbarLift(scrollState)
    val pageWidth = if (overview) 920.dp else 720.dp
    GlassScaffold(
        snackbarHost = snackbarHost,
        topBar = {
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
                TopAppBar(
                    modifier = Modifier.widthIn(max = pageWidth),
                    colors = liftedTopAppBarColors(lifted),
                    title = {
                        GlassToolbarTitle {
                            Text(
                                title,
                                style = if (overview) {
                                    MaterialTheme.typography.headlineMedium
                                } else {
                                    MaterialTheme.typography.titleLarge
                                },
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.semantics { heading() }
                            )
                        }
                    },
                    navigationIcon = {
                        if (onBack != null) {
                            GlassToolbarItem {
                                val back = stringResource(Res.string.common_back)
                                IconTooltip(label = back) {
                                    IconButton(onClick = onBack) {
                                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = back)
                                    }
                                }
                            }
                        }
                    }
                )
            }
        }
    ) { padding ->
        if (loading) {
            LoadingState(modifier = Modifier.padding(padding))
            return@GlassScaffold
        }
        val direction = LocalLayoutDirection.current
        val top = padding.calculateTopPadding()
        val bottom = padding.calculateBottomPadding() + LocalBottomBarInset.current
        Box(
            Modifier.fillMaxSize().padding(
                start = padding.calculateStartPadding(direction),
                end = padding.calculateEndPadding(direction)
            )
        ) {
            Column(
                modifier = Modifier.fillMaxSize().verticalScroll(scrollState),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Spacer(Modifier.height(top + if (overview) 0.dp else 8.dp))
                Column(Modifier.widthIn(max = pageWidth).fillMaxWidth()) { content() }
                Spacer(Modifier.height(bottom + 24.dp))
            }
            VerticalScrollbar(scrollState, PaddingValues(top = top, bottom = bottom))
        }
    }
}

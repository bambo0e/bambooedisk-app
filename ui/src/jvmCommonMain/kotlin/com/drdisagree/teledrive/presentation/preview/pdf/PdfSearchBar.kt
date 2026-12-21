package com.drdisagree.teledrive.presentation.preview.pdf

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.drdisagree.teledrive.presentation.components.IconTooltip
import com.drdisagree.teledrive.resources.Res
import com.drdisagree.teledrive.resources.preview_pdf_close_search
import com.drdisagree.teledrive.resources.preview_pdf_next_match
import com.drdisagree.teledrive.resources.preview_pdf_previous_match
import com.drdisagree.teledrive.resources.preview_pdf_search
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun PdfSearchBar(
    query: String,
    onQueryChange: (String) -> Unit,
    matchLabel: String?,
    hasMatches: Boolean,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    val focusRequester = remember { FocusRequester() }
    Surface(
        modifier = modifier,
        shape = MaterialTheme.shapes.extraLarge,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        shadowElevation = 3.dp
    ) {
        BoxWithConstraints {
            val compact = maxWidth < 400.dp * LocalDensity.current.fontScale.coerceAtLeast(1f)
            Column {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    PdfSearchField(query, onQueryChange, hasMatches, onPrevious, onNext, onClose, focusRequester)
                    if (compact) {
                        PdfCloseSearchButton(onClose)
                    } else {
                        PdfSearchMatches(matchLabel, hasMatches, onPrevious, onNext)
                        PdfCloseSearchButton(onClose)
                    }
                }
                if (compact && matchLabel != null) {
                    Row(
                        Modifier.fillMaxWidth().padding(start = 12.dp, end = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        PdfSearchMatches(matchLabel, hasMatches, onPrevious, onNext)
                    }
                }
            }
        }
    }
}

@Composable
private fun RowScope.PdfSearchField(
    query: String,
    onQueryChange: (String) -> Unit,
    hasMatches: Boolean,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onClose: () -> Unit,
    focusRequester: FocusRequester
) {
    LaunchedEffect(focusRequester) { focusRequester.requestFocus() }
    TextField(
        value = query,
        onValueChange = onQueryChange,
        singleLine = true,
        placeholder = { Text(stringResource(Res.string.preview_pdf_search)) },
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        keyboardActions = KeyboardActions(onSearch = { if (hasMatches) onNext() }),
        colors = TextFieldDefaults.colors(
            focusedContainerColor = Color.Transparent,
            unfocusedContainerColor = Color.Transparent,
            focusedIndicatorColor = Color.Transparent,
            unfocusedIndicatorColor = Color.Transparent
        ),
        modifier = Modifier
            .weight(1f)
            .focusRequester(focusRequester)
            .onPreviewKeyEvent { event ->
                if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                when (event.key) {
                    Key.Enter, Key.NumPadEnter -> {
                        if (hasMatches) {
                            if (event.isShiftPressed) onPrevious() else onNext()
                        }
                        true
                    }

                    Key.Escape -> {
                        onClose()
                        true
                    }

                    else -> false
                }
            }
    )
}

@Composable
private fun RowScope.PdfSearchMatches(
    matchLabel: String?,
    hasMatches: Boolean,
    onPrevious: () -> Unit,
    onNext: () -> Unit
) {
    matchLabel?.let {
        Text(
            text = it,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(0.65f, fill = false).padding(horizontal = 4.dp)
        )
    }
    val previousLabel = stringResource(Res.string.preview_pdf_previous_match)
    IconTooltip(previousLabel) {
        IconButton(onClick = onPrevious, enabled = hasMatches) {
            Icon(Icons.Filled.KeyboardArrowUp, contentDescription = previousLabel)
        }
    }
    val nextLabel = stringResource(Res.string.preview_pdf_next_match)
    IconTooltip(nextLabel) {
        IconButton(onClick = onNext, enabled = hasMatches) {
            Icon(Icons.Filled.KeyboardArrowDown, contentDescription = nextLabel)
        }
    }
}

@Composable
private fun PdfCloseSearchButton(onClose: () -> Unit) {
    val label = stringResource(Res.string.preview_pdf_close_search)
    IconTooltip(label) {
        IconButton(onClick = onClose) {
            Icon(Icons.Filled.Close, contentDescription = label)
        }
    }
}

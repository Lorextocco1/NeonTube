package com.example.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.SearchHistoryManager

@Composable
fun FloatingSearchBar(
    modifier: Modifier = Modifier,
    hasActiveSearch: Boolean = false,
    onClearSearch: () -> Unit = {},
    onSearch: (String) -> Unit
) {
    var text by remember { mutableStateOf("") }
    val focusManager = LocalFocusManager.current
    val context = LocalContext.current
    
    var isFocused by remember { mutableStateOf(false) }
    var searchHistory by remember { mutableStateOf(SearchHistoryManager.getHistory(context)) }
    
    val focusRequester = remember { FocusRequester() }

    LaunchedEffect(hasActiveSearch) {
        if (!hasActiveSearch && !isFocused && text.isNotEmpty()) {
            text = ""
        }
    }
    
    val showHistory = isFocused && searchHistory.isNotEmpty()
    val primary = MaterialTheme.colorScheme.primary
    val secondary = MaterialTheme.colorScheme.secondary
    val barShape = RoundedCornerShape(24.dp)

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp, vertical = 16.dp)
            .diffusedNeonBoxGlow(
                startColor = primary,
                endColor = secondary,
                cornerRadius = 24.dp,
                glowRadius = if (isFocused) 20.dp else 16.dp,
                glowAlpha = if (isFocused) 0.34f else 0.25f,
                shadowAlpha = 0.62f,
                shadowOffsetY = 6.dp
            )
            .clip(barShape)
            .background(MaterialTheme.colorScheme.surface)
            .neonSurfaceSheen(
                primary = primary,
                secondary = secondary,
                sheenAlpha = 0.06f,
                accentAlpha = if (isFocused) 0.11f else 0.07f
            )
            .border(
                width = if (isFocused) 1.3.dp else 1.1.dp,
                brush = neonRimBrush(
                    primary = primary,
                    secondary = secondary,
                    topAlpha = if (isFocused) 0.85f else 0.68f,
                    bottomAlpha = if (isFocused) 0.52f else 0.38f
                ),
                shape = barShape
            )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Default.Search,
                contentDescription = "Cerca",
                tint = MaterialTheme.colorScheme.primary
            )
            Spacer(modifier = Modifier.width(12.dp))
            Box(modifier = Modifier.weight(1f)) {
                if (text.isEmpty()) {
                    Text(
                        text = "Cerca su NeonTube...",
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                        style = MaterialTheme.typography.bodyLarge
                    )
                }
                BasicTextField(
                    value = text,
                    onValueChange = { text = it },
                    textStyle = MaterialTheme.typography.bodyLarge.copy(color = MaterialTheme.colorScheme.onSurface),
                    singleLine = true,
                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(
                        onSearch = {
                            focusManager.clearFocus()
                            if (text.isNotBlank()) {
                                SearchHistoryManager.addSearch(context, text)
                                searchHistory = SearchHistoryManager.getHistory(context)
                                onSearch(text)
                            }
                        }
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .focusRequester(focusRequester)
                        .onFocusChanged { 
                            isFocused = it.isFocused
                            if (it.isFocused) {
                                searchHistory = SearchHistoryManager.getHistory(context)
                            }
                        }
                )
            }
            if (text.isNotEmpty() || isFocused || hasActiveSearch) {
                IconButton(
                    onClick = {
                        if (text.isNotEmpty()) {
                            text = ""
                            if (hasActiveSearch && !isFocused) {
                                focusManager.clearFocus()
                                onClearSearch()
                            }
                        } else {
                            focusManager.clearFocus()
                            if (hasActiveSearch) {
                                onClearSearch()
                            }
                        }
                    },
                    modifier = Modifier.size(24.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "Cancella",
                        tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f),
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }
        
        AnimatedVisibility(
            visible = showHistory,
            enter = expandVertically() + fadeIn(),
            exit = shrinkVertically() + fadeOut()
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f))
                searchHistory.forEach { historyItem ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                text = historyItem
                                focusManager.clearFocus()
                                SearchHistoryManager.addSearch(context, historyItem)
                                searchHistory = SearchHistoryManager.getHistory(context)
                                onSearch(historyItem)
                            }
                            .padding(horizontal = 20.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.History,
                            contentDescription = "Cronologia",
                            tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f),
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(16.dp))
                        Text(
                            text = historyItem,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(
                            onClick = {
                                SearchHistoryManager.removeSearch(context, historyItem)
                                searchHistory = SearchHistoryManager.getHistory(context)
                            },
                            modifier = Modifier.size(24.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "Rimuovi",
                                tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f),
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
            }
        }
    }
}

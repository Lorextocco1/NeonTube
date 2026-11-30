package com.example.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.PlaylistPlay
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.VideoMock

@Composable
fun PlaylistQueueDropdown(
    playlistTitle: String,
    playlist: List<VideoMock>,
    currentIndex: Int,
    onSelectItem: (Int, VideoMock) -> Unit,
    modifier: Modifier = Modifier
) {
    if (playlist.isEmpty()) return

    var isExpanded by remember { mutableStateOf(false) }
    val safeIndex = currentIndex.coerceIn(0, playlist.lastIndex)
    val currentItem = playlist[safeIndex]
    val primary = MaterialTheme.colorScheme.primary
    val secondary = MaterialTheme.colorScheme.secondary
    val listState = rememberLazyListState()

    LaunchedEffect(isExpanded, safeIndex) {
        if (isExpanded && safeIndex in playlist.indices) {
            listState.animateScrollToItem(safeIndex)
        }
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp)
            .testTag("playlist_queue_dropdown"),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Collapsed / Header card with current playing video preview
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .diffusedNeonBoxGlow(
                    startColor = primary,
                    endColor = secondary,
                    cornerRadius = 16.dp,
                    glowRadius = if (isExpanded) 13.dp else 9.dp,
                    glowAlpha = if (isExpanded) 0.30f else 0.20f,
                    shadowAlpha = 0.46f,
                    shadowOffsetY = 3.dp
                )
                .clip(RoundedCornerShape(16.dp))
                .background(
                    color = MaterialTheme.colorScheme.surface,
                    shape = RoundedCornerShape(16.dp)
                )
                .neonSurfaceSheen(primary, secondary, sheenAlpha = 0.05f, accentAlpha = 0.08f)
                .border(
                    width = 1.dp,
                    brush = neonRimBrush(
                        primary,
                        secondary,
                        topAlpha = if (isExpanded) 0.78f else 0.52f,
                        bottomAlpha = 0.28f
                    ),
                    shape = RoundedCornerShape(16.dp)
                )
                .clickable { isExpanded = !isExpanded }
                .padding(14.dp)
                .testTag("playlist_queue_dropdown_toggle")
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.PlaylistPlay,
                            contentDescription = "Playlist",
                            tint = primary,
                            modifier = Modifier.size(22.dp)
                        )
                        Text(
                            text = playlistTitle.ifBlank { stringResource(R.string.playlist_queue_default_title) },
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        Box(
                            modifier = Modifier
                                .background(
                                    color = primary.copy(alpha = 0.18f),
                                    shape = RoundedCornerShape(12.dp)
                                )
                                .padding(horizontal = 8.dp, vertical = 2.dp)
                        ) {
                            Text(
                                text = "${safeIndex + 1} / ${playlist.size}",
                                style = MaterialTheme.typography.labelSmall,
                                color = primary,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }

                    Spacer(modifier = Modifier.width(8.dp))

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = stringResource(
                                if (isExpanded) R.string.playlist_queue_collapse else R.string.playlist_queue_expand
                            ),
                            style = MaterialTheme.typography.labelMedium,
                            color = primary
                        )
                        Icon(
                            imageVector = if (isExpanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                            contentDescription = stringResource(
                                if (isExpanded) R.string.playlist_queue_collapse else R.string.playlist_queue_expand
                            ),
                            tint = primary,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }

                // Collapsed preview of the currently playing video
                if (!isExpanded) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                                shape = RoundedCornerShape(12.dp)
                            )
                            .padding(8.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .width(64.dp)
                                .height(36.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(Color.Black)
                        ) {
                            if (currentItem.thumbnailUrl.isNotBlank()) {
                                AsyncImage(
                                    model = currentItem.thumbnailUrl,
                                    contentDescription = currentItem.title,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Default.MusicNote,
                                    contentDescription = null,
                                    tint = primary,
                                    modifier = Modifier
                                        .align(Alignment.Center)
                                        .size(18.dp)
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(Color.Black.copy(alpha = 0.3f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.PlayArrow,
                                    contentDescription = null,
                                    tint = primary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }

                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(
                                text = stringResource(R.string.playlist_queue_now_playing),
                                style = MaterialTheme.typography.labelSmall,
                                color = secondary,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = currentItem.title,
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            val subtitle = buildString {
                                if (currentItem.author.isNotBlank()) append(currentItem.author)
                                if (currentItem.duration.isNotBlank()) {
                                    if (isNotEmpty()) append(" • ")
                                    append(currentItem.duration)
                                }
                            }
                            if (subtitle.isNotBlank()) {
                                Text(
                                    text = subtitle,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        }

        // Expanded playlist items list
        if (isExpanded) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .diffusedNeonBoxGlow(
                        startColor = primary,
                        endColor = secondary,
                        cornerRadius = 18.dp,
                        glowRadius = 12.dp,
                        glowAlpha = 0.26f,
                        shadowAlpha = 0.50f,
                        shadowOffsetY = 4.dp
                    )
                    .clip(RoundedCornerShape(18.dp))
                    .background(
                        color = MaterialTheme.colorScheme.surface,
                        shape = RoundedCornerShape(18.dp)
                    )
                    .neonSurfaceSheen(primary, secondary, sheenAlpha = 0.045f, accentAlpha = 0.07f)
                    .border(
                        width = 1.dp,
                        brush = neonRimBrush(primary, secondary, topAlpha = 0.68f, bottomAlpha = 0.30f),
                        shape = RoundedCornerShape(18.dp)
                    )
                    .padding(12.dp)
            ) {
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 380.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    itemsIndexed(
                        items = playlist,
                        key = { idx, item -> "pl_q_${idx}_${item.id}" }
                    ) { index, item ->
                        val isCurrent = index == safeIndex
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 58.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(
                                    color = if (isCurrent) {
                                        primary.copy(alpha = 0.16f)
                                    } else {
                                        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.25f)
                                    }
                                )
                                .border(
                                    width = if (isCurrent) 1.dp else 0.5.dp,
                                    color = if (isCurrent) {
                                        primary.copy(alpha = 0.78f)
                                    } else {
                                        primary.copy(alpha = 0.14f)
                                    },
                                    shape = RoundedCornerShape(12.dp)
                                )
                                .clickable { onSelectItem(index, item) }
                                .padding(horizontal = 10.dp, vertical = 8.dp)
                                .testTag("playlist_queue_item_$index"),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Box(
                                modifier = Modifier.width(24.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                if (isCurrent) {
                                    Box(
                                        modifier = Modifier
                                            .size(22.dp)
                                            .diffusedNeonCircleGlow(
                                                glowColor = primary,
                                                glowRadius = 6.dp,
                                                glowAlpha = 0.40f,
                                                shadowAlpha = 0.25f
                                            )
                                            .clip(CircleShape)
                                            .background(primary.copy(alpha = 0.24f)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.PlayArrow,
                                            contentDescription = stringResource(R.string.playlist_queue_now_playing),
                                            tint = primary,
                                            modifier = Modifier.size(15.dp)
                                        )
                                    }
                                } else {
                                    Text(
                                        text = "${index + 1}",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        fontWeight = FontWeight.SemiBold,
                                        textAlign = TextAlign.Center
                                    )
                                }
                            }

                            Box(
                                modifier = Modifier
                                    .width(76.dp)
                                    .height(44.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(Color.Black)
                            ) {
                                if (item.thumbnailUrl.isNotBlank()) {
                                    AsyncImage(
                                        model = item.thumbnailUrl,
                                        contentDescription = item.title,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                } else {
                                    Icon(
                                        imageVector = Icons.Default.MusicNote,
                                        contentDescription = null,
                                        tint = primary,
                                        modifier = Modifier
                                            .align(Alignment.Center)
                                            .size(20.dp)
                                    )
                                }

                                if (item.duration.isNotBlank()) {
                                    Row(
                                        modifier = Modifier
                                            .align(Alignment.BottomEnd)
                                            .padding(3.dp)
                                            .background(Color.Black.copy(alpha = 0.78f), RoundedCornerShape(4.dp))
                                            .padding(horizontal = 4.dp, vertical = 1.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                                    ) {
                                        if (item.isMusic) {
                                            Icon(
                                                imageVector = Icons.Default.MusicNote,
                                                contentDescription = null,
                                                tint = primary,
                                                modifier = Modifier.size(9.dp)
                                            )
                                        }
                                        Text(
                                            text = item.duration,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = Color.White
                                        )
                                    }
                                } else if (item.isMusic) {
                                    Box(
                                        modifier = Modifier
                                            .align(Alignment.BottomEnd)
                                            .padding(3.dp)
                                            .background(Color.Black.copy(alpha = 0.78f), RoundedCornerShape(4.dp))
                                            .padding(3.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.MusicNote,
                                            contentDescription = null,
                                            tint = primary,
                                            modifier = Modifier.size(10.dp)
                                        )
                                    }
                                }
                            }

                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Text(
                                    text = item.title,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Medium,
                                    color = if (isCurrent) primary else MaterialTheme.colorScheme.onSurface,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    if (item.author.isNotBlank()) {
                                        Text(
                                            text = item.author,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f, fill = false)
                                        )
                                    }
                                    if (isCurrent) {
                                        Text(
                                            text = stringResource(R.string.playlist_queue_now_playing),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = secondary,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

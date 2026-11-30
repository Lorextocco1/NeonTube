package com.example.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.PlaylistAdd
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.VideoMock
import com.example.data.ChannelAvatarResolver
import com.example.utils.ShareUtils
import com.example.viewmodel.LocalDownloadState
import com.example.viewmodel.LocalLibraryState

private val ShortCardShape = RoundedCornerShape(16.dp)
private val ShortBadgeShape = RoundedCornerShape(8.dp)
private val ShortChannelChipShape = RoundedCornerShape(10.dp)
private val ShortBottomScrimBrush = Brush.verticalGradient(
    0.0f to Color.Transparent,
    0.28f to Color.Black.copy(alpha = 0.24f),
    0.65f to Color.Black.copy(alpha = 0.68f),
    1.0f to Color.Black.copy(alpha = 0.94f)
)

@Composable
fun ShortItem(
    video: VideoMock,
    modifier: Modifier = Modifier,
    onClick: () -> Unit = {},
    onChannelClick: () -> Unit = {}
) {
    val context = LocalContext.current
    val libraryState = LocalLibraryState.current
    val downloadState = LocalDownloadState.current
    val isOfflineItem = video.id.startsWith("offline://")
    val isSaved = libraryState.watchLaterIds.contains(video.id)

    val primary = MaterialTheme.colorScheme.primary
    val secondary = MaterialTheme.colorScheme.secondary
    val resolvedAvatarUrl = remember(video.avatarUrl, video.channelUrl, video.author) {
        ChannelAvatarResolver.normalizeUrl(video.avatarUrl)
            .ifBlank { ChannelAvatarResolver.lookupCached(video.channelUrl, video.author) }
    }
    var avatarLoadFailed by remember(resolvedAvatarUrl) { mutableStateOf(false) }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .aspectRatio(9f / 15f)
            .diffusedNeonBoxGlow(
                startColor = secondary,
                endColor = primary,
                cornerRadius = 16.dp,
                glowRadius = 10.dp,
                glowAlpha = 0.24f,
                shadowAlpha = 0.52f,
                shadowOffsetY = 4.dp
            )
            .clip(ShortCardShape)
            .background(MaterialTheme.colorScheme.surface)
            .border(
                width = 1.dp,
                brush = neonRimBrush(secondary, primary, topAlpha = 0.68f, bottomAlpha = 0.30f),
                shape = ShortCardShape
            )
            .clickable { onClick() }
            .testTag("short_item_card")
    ) {
        AsyncImage(
            model = video.thumbnailUrl,
            contentDescription = video.title,
            modifier = Modifier.fillMaxSize(),
            contentScale = ContentScale.Crop
        )

        if (video.id.isNotBlank() && !video.isPlaylist) {
            Column(
                modifier = Modifier.align(Alignment.TopStart),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                if (!isOfflineItem) {
                    IconButton(
                        onClick = { ShareUtils.shareContent(context, url = video.id, title = video.title) },
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("short_share_button")
                    ) {
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .diffusedNeonCircleGlow(
                                    glowColor = primary,
                                    glowRadius = 8.dp,
                                    glowAlpha = 0.26f,
                                    shadowAlpha = 0.45f
                                )
                                .clip(CircleShape)
                                .background(Color.Black.copy(alpha = 0.68f))
                                .border(
                                    width = 0.8.dp,
                                    brush = neonRimBrush(primary, secondary, topAlpha = 0.78f, bottomAlpha = 0.32f),
                                    shape = CircleShape
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.Share,
                                contentDescription = stringResource(R.string.share_action),
                                tint = Color.White,
                                modifier = Modifier.size(17.dp)
                            )
                        }
                    }
                }

                IconButton(
                    onClick = {
                        if (isOfflineItem) {
                            downloadState.onOpenOfflinePlaylistPicker(video.id.removePrefix("offline://"))
                        } else {
                            libraryState.onOpenAddToPlaylist(video)
                        }
                    },
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("short_add_to_playlist_button")
                ) {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .diffusedNeonCircleGlow(
                                glowColor = secondary,
                                glowRadius = 8.dp,
                                glowAlpha = 0.26f,
                                shadowAlpha = 0.45f
                            )
                            .clip(CircleShape)
                            .background(Color.Black.copy(alpha = 0.68f))
                            .border(
                                width = 0.8.dp,
                                brush = neonRimBrush(secondary, primary, topAlpha = 0.78f, bottomAlpha = 0.32f),
                                shape = CircleShape
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.PlaylistAdd,
                            contentDescription = stringResource(R.string.add_to_playlist_cd),
                            tint = Color.White,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }

        // Top-end Shorts badge
        Row(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(8.dp)
                .background(Color.Black.copy(alpha = 0.72f), ShortBadgeShape)
                .border(
                    width = 0.8.dp,
                    color = MaterialTheme.colorScheme.secondary.copy(alpha = 0.7f),
                    shape = ShortBadgeShape
                )
                .padding(horizontal = 6.dp, vertical = 3.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Icon(
                imageVector = Icons.Default.Bolt,
                contentDescription = stringResource(R.string.short_badge),
                tint = MaterialTheme.colorScheme.secondary,
                modifier = Modifier.size(12.dp)
            )
            Text(
                text = stringResource(R.string.short_badge),
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = Color.White
            )
        }

        // Bottom gradient scrim + metadata
        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .background(ShortBottomScrimBrush)
                .padding(horizontal = 10.dp, vertical = 10.dp)
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = video.title,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = Color.White,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .clip(ShortChannelChipShape)
                                .then(
                                    if (video.channelUrl.isNotEmpty()) {
                                        Modifier.clickable { onChannelClick() }
                                    } else {
                                        Modifier
                                    }
                                )
                                .padding(vertical = 4.dp, horizontal = 2.dp)
                        ) {
                            if (resolvedAvatarUrl.isNotEmpty() && !avatarLoadFailed) {
                                AsyncImage(
                                    model = resolvedAvatarUrl,
                                    contentDescription = video.author,
                                    modifier = Modifier
                                        .size(24.dp)
                                        .border(
                                            width = 1.dp,
                                            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.6f),
                                            shape = CircleShape
                                        )
                                        .clip(CircleShape),
                                    contentScale = ContentScale.Crop,
                                    onError = { avatarLoadFailed = true }
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                            } else {
                                Box(
                                    modifier = Modifier
                                        .size(24.dp)
                                        .clip(CircleShape)
                                        .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = video.author.take(1).uppercase(),
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                                Spacer(modifier = Modifier.width(6.dp))
                            }
                            Text(
                                text = video.author,
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White.copy(alpha = 0.9f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        if (video.views.isNotEmpty()) {
                            Text(
                                text = video.views,
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White.copy(alpha = 0.65f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    if (video.id.isNotBlank()) {
                        IconButton(
                            onClick = { libraryState.onToggleWatchLater(video) },
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("short_watch_later_button")
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(34.dp)
                                    .diffusedNeonCircleGlow(
                                        glowColor = if (isSaved) primary else secondary,
                                        glowRadius = if (isSaved) 10.dp else 7.dp,
                                        glowAlpha = if (isSaved) 0.42f else 0.20f,
                                        shadowAlpha = 0.42f
                                    )
                                    .clip(CircleShape)
                                    .background(
                                        if (isSaved) primary.copy(alpha = 0.22f)
                                        else Color.Black.copy(alpha = 0.54f)
                                    )
                                    .border(
                                        width = 0.8.dp,
                                        color = if (isSaved) primary.copy(alpha = 0.85f) else Color.White.copy(alpha = 0.24f),
                                        shape = CircleShape
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = if (isSaved) Icons.Filled.Bookmark else Icons.Outlined.BookmarkBorder,
                                    contentDescription = stringResource(
                                        if (isSaved) R.string.watch_later_saved else R.string.watch_later_save
                                    ),
                                    tint = if (isSaved) {
                                        primary
                                    } else {
                                        Color.White.copy(alpha = 0.92f)
                                    },
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

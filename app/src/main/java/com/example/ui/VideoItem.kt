package com.example.ui

import android.content.res.Configuration
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.PlaylistAdd
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.DownloadDone
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.PlaylistPlay
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.ThumbDown
import androidx.compose.material.icons.filled.ThumbUp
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
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.VideoMock
import com.example.data.ChannelAvatarResolver
import com.example.downloads.DownloadTarget
import com.example.utils.ShareUtils
import com.example.viewmodel.LocalDownloadState
import com.example.viewmodel.LocalLibraryState

private val VideoCardShape = RoundedCornerShape(16.dp)
private val LandscapeThumbShape = RoundedCornerShape(topStart = 16.dp, bottomStart = 16.dp)
private val PortraitThumbShape = RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp)
private val PlaylistStartShape = RoundedCornerShape(topStart = 16.dp)
private val DurationBadgeShape = RoundedCornerShape(6.dp)
private val ChannelChipShape = RoundedCornerShape(12.dp)
private val ThumbnailBottomScrimBrush = Brush.verticalGradient(
    0.0f to Color.Transparent,
    0.65f to Color.Transparent,
    1.0f to Color.Black.copy(alpha = 0.36f)
)

@Composable
fun VideoItem(
    video: VideoMock,
    modifier: Modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
    forcePortraitLayout: Boolean = false,
    onClick: () -> Unit = {},
    onChannelClick: () -> Unit = {}
) {
    val configuration = LocalConfiguration.current
    val context = LocalContext.current
    val isLandscape = !forcePortraitLayout && configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
    val libraryState = LocalLibraryState.current
    val downloadState = LocalDownloadState.current
    val isOfflineItem = video.id.startsWith("offline://")
    val isLocalCustomPlaylist = video.id.startsWith(com.example.data.LOCAL_CUSTOM_PLAYLIST_PREFIX)
    val canOnlineInteract = video.id.isNotBlank() && !isOfflineItem && !isLocalCustomPlaylist
    val canAddToPlaylist = video.id.isNotBlank() && !video.isPlaylist && !isLocalCustomPlaylist && !video.isChannel
    val showAnyAction = canOnlineInteract || canAddToPlaylist
    val onOpenPlaylistPicker: () -> Unit = {
        if (isOfflineItem) {
            downloadState.onOpenOfflinePlaylistPicker(video.id.removePrefix("offline://"))
        } else {
            libraryState.onOpenAddToPlaylist(video)
        }
    }
    val isSaved = if (video.isPlaylist) {
        libraryState.savedPlaylistIds.contains(video.id)
    } else {
        libraryState.watchLaterIds.contains(video.id)
    }
    val isDownloaded = if (video.isPlaylist) {
        downloadState.downloadedPlaylistUrls.contains(video.id)
    } else {
        downloadState.downloadedVideoUrls.contains(video.id)
    }

    val primary = MaterialTheme.colorScheme.primary
    val secondary = MaterialTheme.colorScheme.secondary
    val resolvedAvatarUrl = remember(video.avatarUrl, video.channelUrl, video.author) {
        ChannelAvatarResolver.normalizeUrl(video.avatarUrl)
            .ifBlank { ChannelAvatarResolver.lookupCached(video.channelUrl, video.author) }
    }
    var avatarLoadFailed by remember(resolvedAvatarUrl) { mutableStateOf(false) }

    Box(
        modifier = modifier
            .diffusedNeonBoxGlow(
                startColor = primary,
                endColor = secondary,
                cornerRadius = 16.dp,
                glowRadius = 10.dp,
                glowAlpha = 0.22f,
                shadowAlpha = 0.50f,
                shadowOffsetY = 4.dp
            )
            .clip(VideoCardShape)
            .background(MaterialTheme.colorScheme.surface)
            .neonSurfaceSheen(primary, secondary, sheenAlpha = 0.045f, accentAlpha = 0.07f)
            .border(
                width = 1.dp,
                brush = neonRimBrush(primary, secondary, topAlpha = 0.62f, bottomAlpha = 0.28f),
                shape = VideoCardShape
            )
            .clickable { onClick() }
    ) {
        if (isLandscape) {
            Row(modifier = Modifier.fillMaxWidth()) {
                Box(modifier = Modifier.weight(0.45f)) {
                    AsyncImage(
                        model = video.thumbnailUrl,
                        contentDescription = "Copertina per ${video.title}",
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(16f / 9f)
                            .clip(LandscapeThumbShape),
                        contentScale = ContentScale.Crop
                    )
                    Box(
                        modifier = Modifier
                            .matchParentSize()
                            .background(ThumbnailBottomScrimBrush)
                    )
                    
                    if (video.isPlaylist) {
                        Box(
                            modifier = Modifier.matchParentSize()
                        ) {
                            val gradientColor = MaterialTheme.colorScheme.background.copy(alpha = 0.9f)
                            Box(
                            modifier = Modifier
                                .fillMaxHeight()
                                .fillMaxWidth(0.4f)
                                .align(Alignment.CenterStart)
                                .clip(LandscapeThumbShape)
                                .background(
                                    Brush.horizontalGradient(
                                        colors = listOf(gradientColor, Color.Transparent)
                                    )
                                )
                            )
                            Column(
                                modifier = Modifier
                                    .align(Alignment.CenterStart)
                                    .padding(start = 16.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Icon(
                                    imageVector = Icons.Default.PlaylistPlay,
                                    contentDescription = "Playlist",
                                    tint = Color.White,
                                    modifier = Modifier.size(32.dp)
                                )
                                Text(
                                    text = "${video.videoCount}",
                                    color = Color.White,
                                    style = MaterialTheme.typography.titleMedium
                                )
                            }
                        }
                    } else if (video.duration.isNotEmpty()) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .padding(8.dp)
                                .background(Color.Black.copy(alpha = 0.82f), DurationBadgeShape)
                                .border(
                                    width = 0.6.dp,
                                    color = primary.copy(alpha = 0.45f),
                                    shape = DurationBadgeShape
                                )
                                .padding(horizontal = 6.dp, vertical = 2.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                if (video.isMusic) {
                                    Icon(
                                        imageVector = Icons.Default.MusicNote,
                                        contentDescription = "Musica",
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(12.dp).padding(end = 2.dp)
                                    )
                                }
                                Text(
                                    text = video.duration,
                                    color = Color.White,
                                    style = MaterialTheme.typography.labelSmall
                                )
                            }
                        }
                    }
                }
                
                Column(
                    modifier = Modifier
                        .weight(0.55f)
                        .padding(horizontal = 16.dp, vertical = 12.dp)
                ) {
                    Text(
                        text = video.title,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(modifier = Modifier.height(8.dp))

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .clip(ChannelChipShape)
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
                                contentDescription = "Avatar di ${video.author}",
                                modifier = Modifier
                                    .size(28.dp)
                                    .clip(CircleShape),
                                contentScale = ContentScale.Crop,
                                onError = { avatarLoadFailed = true }
                            )
                        } else {
                            Box(
                                modifier = Modifier
                                    .size(28.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.2f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = video.author.take(1).uppercase(),
                                    color = MaterialTheme.colorScheme.primary,
                                    style = MaterialTheme.typography.labelMedium
                                )
                            }
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = video.author,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.8f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    Spacer(modifier = Modifier.height(4.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = video.views,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        if (showAnyAction) {
                            VideoCardActionButtons(
                                video = video,
                                isSaved = isSaved,
                                isDownloaded = isDownloaded,
                                canOnlineInteract = canOnlineInteract,
                                canAddToPlaylist = canAddToPlaylist,
                                onAddToPlaylist = onOpenPlaylistPicker,
                                onShare = { ShareUtils.shareContent(context, url = video.id, title = video.title) },
                                onRequestDownload = {
                                    downloadState.onRequestDownload(
                                        if (video.isPlaylist) {
                                            DownloadTarget.Playlist(
                                                playlistUrl = video.id,
                                                title = video.title,
                                                author = video.author,
                                                thumbnailUrl = video.thumbnailUrl,
                                                avatarUrl = video.avatarUrl,
                                                videoCount = video.videoCount,
                                                channelUrl = video.channelUrl
                                            )
                                        } else {
                                            DownloadTarget.SingleVideo(
                                                videoUrl = video.id,
                                                title = video.title,
                                                author = video.author,
                                                thumbnailUrl = video.thumbnailUrl,
                                                avatarUrl = video.avatarUrl,
                                                isShort = video.isShort,
                                                duration = video.duration,
                                                views = video.views,
                                                channelUrl = video.channelUrl
                                            )
                                        }
                                    )
                                },
                                onToggleSave = {
                                    if (video.isPlaylist) {
                                        libraryState.onToggleSavedPlaylist(video)
                                    } else {
                                        libraryState.onToggleWatchLater(video)
                                    }
                                }
                            )
                        }
                    }
                }
            }
        } else {
            Column(modifier = Modifier.fillMaxWidth()) {
                Box {
                    AsyncImage(
                        model = video.thumbnailUrl,
                        contentDescription = "Copertina per ${video.title}",
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(16f / 9f)
                            .clip(PortraitThumbShape),
                        contentScale = ContentScale.Crop
                    )
                    Box(
                        modifier = Modifier
                            .matchParentSize()
                            .background(ThumbnailBottomScrimBrush)
                    )
                    
                    if (video.isPlaylist) {
                        Box(
                            modifier = Modifier.matchParentSize()
                        ) {
                            val gradientColor = MaterialTheme.colorScheme.background.copy(alpha = 0.9f)
                            Box(
                                modifier = Modifier
                                    .fillMaxHeight()
                                    .fillMaxWidth(0.4f)
                                    .align(Alignment.CenterStart)
                                    .clip(PlaylistStartShape)
                                    .background(
                                        Brush.horizontalGradient(
                                            colors = listOf(gradientColor, Color.Transparent)
                                        )
                                    )
                            )
                            Column(
                                modifier = Modifier
                                    .align(Alignment.CenterStart)
                                    .padding(start = 16.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Icon(
                                    imageVector = Icons.Default.PlaylistPlay,
                                    contentDescription = "Playlist",
                                    tint = Color.White,
                                    modifier = Modifier.size(32.dp)
                                )
                                Text(
                                    text = "${video.videoCount}",
                                    color = Color.White,
                                    style = MaterialTheme.typography.titleMedium
                                )
                            }
                        }
                    } else if (video.duration.isNotEmpty()) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .padding(8.dp)
                                .background(Color.Black.copy(alpha = 0.82f), DurationBadgeShape)
                                .border(
                                    width = 0.6.dp,
                                    color = primary.copy(alpha = 0.45f),
                                    shape = DurationBadgeShape
                                )
                                .padding(horizontal = 6.dp, vertical = 2.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                if (video.isMusic) {
                                    Icon(
                                        imageVector = Icons.Default.MusicNote,
                                        contentDescription = "Musica",
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(12.dp).padding(end = 2.dp)
                                    )
                                }
                                Text(
                                    text = video.duration,
                                    color = Color.White,
                                    style = MaterialTheme.typography.labelSmall
                                )
                            }
                        }
                    }
                }
                
                Spacer(modifier = Modifier.height(12.dp))
                
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp)
                        .padding(bottom = if (showAnyAction) 4.dp else 12.dp)
                ) {
                    val avatarModifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .then(
                            if (video.channelUrl.isNotEmpty()) {
                                Modifier.clickable { onChannelClick() }
                            } else {
                                Modifier
                            }
                        )
                    if (resolvedAvatarUrl.isNotEmpty() && !avatarLoadFailed) {
                        AsyncImage(
                            model = resolvedAvatarUrl,
                            contentDescription = "Avatar di ${video.author}",
                            modifier = avatarModifier,
                            contentScale = ContentScale.Crop,
                            onError = { avatarLoadFailed = true }
                        )
                    } else {
                        Box(
                            modifier = avatarModifier
                                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.2f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = video.author.take(1).uppercase(),
                                color = MaterialTheme.colorScheme.primary,
                                style = MaterialTheme.typography.titleMedium
                            )
                        }
                    }

                    Spacer(modifier = Modifier.width(12.dp))

                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = video.title,
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "${video.author} • ${video.views}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
                        )
                    }
                }

                if (video.likes.isNotEmpty() || video.dislikes.isNotEmpty() || showAnyAction) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 12.dp, end = 6.dp, bottom = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            if (video.likes.isNotEmpty()) {
                                Icon(
                                    imageVector = Icons.Default.ThumbUp,
                                    contentDescription = "Mi piace",
                                    tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f),
                                    modifier = Modifier.size(14.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = video.likes,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
                                )
                            }

                            if (video.likes.isNotEmpty() && video.dislikes.isNotEmpty()) {
                                Spacer(modifier = Modifier.width(16.dp))
                            }

                            if (video.dislikes.isNotEmpty()) {
                                Icon(
                                    imageVector = Icons.Default.ThumbDown,
                                    contentDescription = "Non mi piace",
                                    tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f),
                                    modifier = Modifier.size(14.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = video.dislikes,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
                                )
                            }
                        }

                        if (showAnyAction) {
                            VideoCardActionButtons(
                                video = video,
                                isSaved = isSaved,
                                isDownloaded = isDownloaded,
                                canOnlineInteract = canOnlineInteract,
                                canAddToPlaylist = canAddToPlaylist,
                                onAddToPlaylist = onOpenPlaylistPicker,
                                onShare = { ShareUtils.shareContent(context, url = video.id, title = video.title) },
                                onRequestDownload = {
                                    downloadState.onRequestDownload(
                                        if (video.isPlaylist) {
                                            DownloadTarget.Playlist(
                                                playlistUrl = video.id,
                                                title = video.title,
                                                author = video.author,
                                                thumbnailUrl = video.thumbnailUrl,
                                                avatarUrl = video.avatarUrl,
                                                videoCount = video.videoCount,
                                                channelUrl = video.channelUrl
                                            )
                                        } else {
                                            DownloadTarget.SingleVideo(
                                                videoUrl = video.id,
                                                title = video.title,
                                                author = video.author,
                                                thumbnailUrl = video.thumbnailUrl,
                                                avatarUrl = video.avatarUrl,
                                                isShort = video.isShort,
                                                duration = video.duration,
                                                views = video.views,
                                                channelUrl = video.channelUrl
                                            )
                                        }
                                    )
                                },
                                onToggleSave = {
                                    if (video.isPlaylist) {
                                        libraryState.onToggleSavedPlaylist(video)
                                    } else {
                                        libraryState.onToggleWatchLater(video)
                                    }
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun VideoCardActionButtons(
    video: VideoMock,
    isSaved: Boolean,
    isDownloaded: Boolean,
    canOnlineInteract: Boolean,
    canAddToPlaylist: Boolean,
    onAddToPlaylist: () -> Unit,
    onShare: () -> Unit,
    onRequestDownload: () -> Unit,
    onToggleSave: () -> Unit
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        if (canAddToPlaylist) {
            IconButton(
                onClick = onAddToPlaylist,
                modifier = Modifier
                    .size(48.dp)
                    .testTag("video_add_to_playlist_button")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.PlaylistAdd,
                    contentDescription = stringResource(R.string.add_to_playlist_cd),
                    tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.78f)
                )
            }
        }
        if (canOnlineInteract) {
            IconButton(
                onClick = onShare,
                modifier = Modifier
                    .size(48.dp)
                    .testTag(if (video.isPlaylist) "playlist_share_button" else "video_share_button")
            ) {
                Icon(
                    imageVector = Icons.Default.Share,
                    contentDescription = stringResource(
                        if (video.isPlaylist) R.string.share_playlist else R.string.share_action
                    ),
                    tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.78f)
                )
            }
            IconButton(
                onClick = onRequestDownload,
                modifier = Modifier
                    .size(48.dp)
                    .testTag(if (video.isPlaylist) "playlist_download_button" else "video_download_button")
            ) {
                Icon(
                    imageVector = if (isDownloaded) Icons.Default.DownloadDone else Icons.Default.Download,
                    contentDescription = if (video.isPlaylist) "Scarica playlist" else "Scarica video",
                    tint = if (isDownloaded) {
                        MaterialTheme.colorScheme.secondary
                    } else {
                        MaterialTheme.colorScheme.onSurface.copy(alpha = 0.78f)
                    }
                )
            }
            IconButton(
                onClick = onToggleSave,
                modifier = Modifier
                    .size(48.dp)
                    .testTag(if (video.isPlaylist) "playlist_save_button" else "video_watch_later_button")
            ) {
                Icon(
                    imageVector = if (isSaved) Icons.Filled.Bookmark else Icons.Outlined.BookmarkBorder,
                    contentDescription = stringResource(
                        when {
                            video.isPlaylist && isSaved -> R.string.playlist_saved
                            video.isPlaylist -> R.string.playlist_save
                            isSaved -> R.string.watch_later_saved
                            else -> R.string.watch_later_save
                        }
                    ),
                    tint = if (isSaved) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurface.copy(alpha = 0.78f)
                    }
                )
            }
        }
    }
}

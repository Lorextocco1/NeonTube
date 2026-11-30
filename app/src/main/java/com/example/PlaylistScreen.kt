package com.example

import android.content.res.Configuration
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.DownloadDone
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.PlaylistPlay
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import coil.compose.AsyncImage
import com.example.downloads.DownloadTarget
import com.example.ui.diffusedNeonBoxGlow
import com.example.ui.diffusedNeonCircleGlow
import com.example.ui.neonRimBrush
import com.example.ui.neonSurfaceSheen
import com.example.utils.ShareUtils
import com.example.viewmodel.LocalDownloadState
import com.example.viewmodel.LocalLibraryState
import com.example.viewmodel.PlaylistViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlaylistScreen(
    playlistUrl: String,
    onBack: () -> Unit,
    onVideoClick: (com.example.VideoMock) -> Unit,
    onShortClick: (List<com.example.VideoMock>, Int) -> Unit = { _, _ -> },
    onChannelClick: (String, String, String) -> Unit = { _, _, _ -> },
    bottomPadding: androidx.compose.ui.unit.Dp = 0.dp,
    viewModel: PlaylistViewModel = viewModel()
) {
    val context = LocalContext.current
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val libraryState = LocalLibraryState.current
    val downloadState = LocalDownloadState.current
    val isPlaylistSaved = libraryState.savedPlaylistIds.contains(playlistUrl)
    val isPlaylistDownloaded = downloadState.downloadedPlaylistUrls.contains(playlistUrl)
    val canSharePlaylist = playlistUrl.isNotBlank() && !playlistUrl.startsWith("offline://")
    val playlistMock = remember(playlistUrl, uiState) {
        VideoMock(
            id = playlistUrl,
            title = uiState.title,
            author = uiState.uploaderName.ifBlank { "Canale" },
            views = "${uiState.videoCount} video",
            duration = "",
            thumbnailUrl = uiState.thumbnailUrl,
            avatarUrl = uiState.uploaderAvatarUrl,
            isPlaylist = true,
            videoCount = uiState.videoCount,
            channelUrl = uiState.uploaderUrl
        )
    }

    var showRenameDialog by remember { mutableStateOf(false) }
    var renameDraft by remember { mutableStateOf("") }
    var showDeleteConfirm by remember { mutableStateOf(false) }

    val onPlayAllCustom: () -> Unit = {
        val allItems = uiState.videos
        if (allItems.isNotEmpty()) {
            val nonShorts = allItems.filter { !it.isShort }
            if (nonShorts.isNotEmpty()) {
                PlaybackManager.setPlaylist(
                    newPlaylist = nonShorts,
                    initialIndex = 0,
                    playlistTitle = uiState.title,
                    isPlaylistSession = true,
                    playlistUrl = playlistUrl
                )
                onVideoClick(nonShorts.first())
            } else {
                onShortClick(allItems, 0)
            }
        }
    }

    LaunchedEffect(playlistUrl) {
        viewModel.loadPlaylist(playlistUrl)
    }

    LaunchedEffect(uiState.isDeleted) {
        if (uiState.isDeleted) {
            onBack()
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        if (uiState.isLoading) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
            }
        } else if (uiState.error != null) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(text = uiState.error!!, color = MaterialTheme.colorScheme.error)
            }
        } else {
            LazyVerticalGrid(
                columns = GridCells.Fixed(2),
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(
                    start = 16.dp,
                    end = 16.dp,
                    top = 80.dp,
                    bottom = 16.dp + bottomPadding
                ),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // Header (Playlist Info)
                item(span = { GridItemSpan(2) }) {
                    val configuration = LocalConfiguration.current
                    val isLandscape = configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
                    val gradientColor = MaterialTheme.colorScheme.background.copy(alpha = 0.9f)
                    
                    val primary = MaterialTheme.colorScheme.primary
                    val secondary = MaterialTheme.colorScheme.secondary
                    val headerShape = RoundedCornerShape(24.dp)

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 12.dp)
                            .diffusedNeonBoxGlow(
                                startColor = primary,
                                endColor = secondary,
                                cornerRadius = 24.dp,
                                glowRadius = 14.dp,
                                glowAlpha = 0.28f,
                                shadowAlpha = 0.54f,
                                shadowOffsetY = 5.dp
                            )
                            .clip(headerShape)
                            .background(MaterialTheme.colorScheme.surface)
                            .neonSurfaceSheen(primary, secondary, sheenAlpha = 0.06f, accentAlpha = 0.10f)
                            .border(
                                width = 1.dp,
                                brush = neonRimBrush(primary, secondary, topAlpha = 0.72f, bottomAlpha = 0.34f),
                                shape = headerShape
                            )
                    ) {
                        if (isLandscape) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(16.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                // Playlist Cover Image
                                Box(
                                    modifier = Modifier
                                        .weight(0.45f)
                                        .aspectRatio(16f / 9f)
                                        .clip(RoundedCornerShape(16.dp))
                                        .background(MaterialTheme.colorScheme.background)
                                ) {
                                    if (uiState.thumbnailUrl.isNotBlank()) {
                                        AsyncImage(
                                            model = uiState.thumbnailUrl,
                                            contentDescription = "Copertina playlist ${uiState.title}",
                                            modifier = Modifier.fillMaxSize(),
                                            contentScale = ContentScale.Crop
                                        )
                                    }
                                    
                                    Box(
                                        modifier = Modifier
                                            .fillMaxHeight()
                                            .fillMaxWidth(0.4f)
                                            .align(Alignment.CenterStart)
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
                                            text = "${uiState.videoCount}",
                                            color = Color.White,
                                            style = MaterialTheme.typography.titleMedium
                                        )
                                    }
                                }
                                
                                Column(
                                    modifier = Modifier
                                        .weight(0.55f)
                                        .padding(start = 24.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    // Playlist Name
                                    Text(
                                        text = uiState.title,
                                        style = MaterialTheme.typography.headlineSmall,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        textAlign = TextAlign.Center,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    
                                    Spacer(modifier = Modifier.height(14.dp))
                                    
                                    if (uiState.isCustomPlaylist) {
                                        Text(
                                            text = "${uiState.uploaderName} • ${uiState.videoCount} elementi",
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                        Spacer(modifier = Modifier.height(16.dp))
                                        CustomPlaylistHeaderActionButtons(
                                            hasVideos = uiState.videos.isNotEmpty(),
                                            onPlayAll = onPlayAllCustom,
                                            onRename = {
                                                renameDraft = uiState.title
                                                showRenameDialog = true
                                            },
                                            onDelete = { showDeleteConfirm = true }
                                        )
                                    } else {
                                        // Uploader Avatar and Name
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            if (uiState.uploaderAvatarUrl.isNotEmpty()) {
                                                AsyncImage(
                                                    model = uiState.uploaderAvatarUrl,
                                                    contentDescription = "Avatar di ${uiState.uploaderName}",
                                                    modifier = Modifier
                                                        .size(48.dp)
                                                        .clip(CircleShape),
                                                    contentScale = ContentScale.Crop
                                                )
                                            } else {
                                                Box(
                                                    modifier = Modifier
                                                        .size(48.dp)
                                                        .clip(CircleShape)
                                                        .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.2f)),
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    Text(
                                                        text = uiState.uploaderName.take(1).uppercase(),
                                                        color = MaterialTheme.colorScheme.primary,
                                                        style = MaterialTheme.typography.titleMedium
                                                    )
                                                }
                                            }
                                            Spacer(modifier = Modifier.width(12.dp))
                                            Text(
                                                text = uiState.uploaderName,
                                                style = MaterialTheme.typography.titleMedium,
                                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.8f)
                                            )
                                        }

                                        if (playlistUrl.isNotBlank()) {
                                            Spacer(modifier = Modifier.height(16.dp))
                                            PlaylistHeaderActionButtons(
                                                isPlaylistDownloaded = isPlaylistDownloaded,
                                                isPlaylistSaved = isPlaylistSaved,
                                                canShare = canSharePlaylist,
                                                onShare = { ShareUtils.shareContent(context, url = playlistUrl, title = uiState.title) },
                                                onRequestDownload = {
                                                    downloadState.onRequestDownload(
                                                        DownloadTarget.Playlist(
                                                            playlistUrl = playlistUrl,
                                                            title = uiState.title.ifBlank { "Playlist" },
                                                            author = uiState.uploaderName.ifBlank { "Canale" },
                                                            thumbnailUrl = uiState.thumbnailUrl,
                                                            avatarUrl = uiState.uploaderAvatarUrl,
                                                            videoCount = uiState.videoCount,
                                                            channelUrl = uiState.uploaderUrl
                                                        )
                                                    )
                                                },
                                                onToggleSave = { libraryState.onToggleSavedPlaylist(playlistMock) }
                                            )
                                        }
                                    }
                                }
                            }
                        } else {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(24.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                // Playlist Cover Image
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .aspectRatio(16f / 9f)
                                        .clip(RoundedCornerShape(16.dp))
                                        .background(MaterialTheme.colorScheme.background)
                                ) {
                                    if (uiState.thumbnailUrl.isNotBlank()) {
                                        AsyncImage(
                                            model = uiState.thumbnailUrl,
                                            contentDescription = "Copertina playlist ${uiState.title}",
                                            modifier = Modifier.fillMaxSize(),
                                            contentScale = ContentScale.Crop
                                        )
                                    }
                                    
                                    Box(
                                        modifier = Modifier
                                            .fillMaxHeight()
                                            .fillMaxWidth(0.4f)
                                            .align(Alignment.CenterStart)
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
                                            text = "${uiState.videoCount}",
                                            color = Color.White,
                                            style = MaterialTheme.typography.titleMedium
                                        )
                                    }
                                }
                                
                                Spacer(modifier = Modifier.height(20.dp))
                                
                                // Playlist Name
                                Text(
                                    text = uiState.title,
                                    style = MaterialTheme.typography.headlineSmall,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    textAlign = TextAlign.Center,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                                
                                Spacer(modifier = Modifier.height(14.dp))
                                
                                if (uiState.isCustomPlaylist) {
                                    Text(
                                        text = "${uiState.uploaderName} • ${uiState.videoCount} elementi",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                    Spacer(modifier = Modifier.height(16.dp))
                                    CustomPlaylistHeaderActionButtons(
                                        hasVideos = uiState.videos.isNotEmpty(),
                                        onPlayAll = onPlayAllCustom,
                                        onRename = {
                                            renameDraft = uiState.title
                                            showRenameDialog = true
                                        },
                                        onDelete = { showDeleteConfirm = true }
                                    )
                                } else {
                                    // Uploader Avatar and Name
                                    Column(
                                        horizontalAlignment = Alignment.CenterHorizontally
                                    ) {
                                        if (uiState.uploaderAvatarUrl.isNotEmpty()) {
                                            AsyncImage(
                                                model = uiState.uploaderAvatarUrl,
                                                contentDescription = "Avatar di ${uiState.uploaderName}",
                                                modifier = Modifier
                                                    .size(56.dp)
                                                    .clip(CircleShape),
                                                contentScale = ContentScale.Crop
                                            )
                                        } else {
                                            Box(
                                                modifier = Modifier
                                                    .size(56.dp)
                                                    .clip(CircleShape)
                                                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.2f)),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Text(
                                                    text = uiState.uploaderName.take(1).uppercase(),
                                                    color = MaterialTheme.colorScheme.primary,
                                                    style = MaterialTheme.typography.headlineSmall
                                                )
                                            }
                                        }
                                        Spacer(modifier = Modifier.height(8.dp))
                                        Text(
                                            text = uiState.uploaderName,
                                            style = MaterialTheme.typography.bodyLarge,
                                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.8f)
                                        )
                                    }

                                    if (playlistUrl.isNotBlank()) {
                                        Spacer(modifier = Modifier.height(16.dp))
                                        PlaylistHeaderActionButtons(
                                            isPlaylistDownloaded = isPlaylistDownloaded,
                                            isPlaylistSaved = isPlaylistSaved,
                                            canShare = canSharePlaylist,
                                            onShare = { ShareUtils.shareContent(context, url = playlistUrl, title = uiState.title) },
                                            onRequestDownload = {
                                                downloadState.onRequestDownload(
                                                    DownloadTarget.Playlist(
                                                        playlistUrl = playlistUrl,
                                                        title = uiState.title.ifBlank { "Playlist" },
                                                        author = uiState.uploaderName.ifBlank { "Canale" },
                                                        thumbnailUrl = uiState.thumbnailUrl,
                                                        avatarUrl = uiState.uploaderAvatarUrl,
                                                        videoCount = uiState.videoCount,
                                                        channelUrl = uiState.uploaderUrl
                                                    )
                                                )
                                            },
                                            onToggleSave = { libraryState.onToggleSavedPlaylist(playlistMock) }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                if (uiState.isCustomPlaylist && uiState.videos.isEmpty()) {
                    item(span = { GridItemSpan(2) }) {
                        Text(
                            text = "Questa playlist è vuota. Usa il pulsante Playlist sui video o sugli Shorts per aggiungerne di nuovi.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.72f),
                            textAlign = TextAlign.Center,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 24.dp, vertical = 28.dp)
                        )
                    }
                }
                
                // Videos List (Videos 1 per row, Shorts 2 per row)
                itemsIndexed(
                    items = uiState.videos,
                    key = { index, video -> "${video.id}|${video.isShort}|$index" },
                    contentType = { _, video -> if (video.isShort) "short" else "video" },
                    span = { _, video -> GridItemSpan(if (video.isShort) 1 else 2) }
                ) { index, video ->
                    if (video.isShort) {
                        Box(modifier = Modifier.fillMaxWidth()) {
                            com.example.ui.ShortItem(
                                video = video,
                                modifier = Modifier.fillMaxWidth(),
                                onClick = {
                                    val shortsInList = uiState.videos.filter { it.isShort }
                                    val shortIdx = shortsInList.indexOfFirst { it.id == video.id }.coerceAtLeast(0)
                                    onShortClick(if (shortsInList.isNotEmpty()) shortsInList else listOf(video), shortIdx)
                                },
                                onChannelClick = {
                                    onChannelClick(video.channelUrl, video.author, video.avatarUrl)
                                }
                            )
                            if (uiState.isCustomPlaylist) {
                                CustomPlaylistRemoveItemButton(
                                    onClick = { viewModel.removeVideoFromCustomPlaylist(video.id) },
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .padding(top = 32.dp)
                                )
                            }
                        }
                    } else {
                        Box(modifier = Modifier.fillMaxWidth()) {
                            com.example.ui.VideoItem(
                                video = video,
                                modifier = Modifier.fillMaxWidth(),
                                onClick = {
                                    val nonShorts = uiState.videos.filter { !it.isShort }
                                    val targetQueue = if (nonShorts.isNotEmpty()) nonShorts else uiState.videos
                                    val queueIdx = targetQueue.indexOfFirst { it.id == video.id }.coerceAtLeast(0)
                                    PlaybackManager.setPlaylist(
                                        newPlaylist = targetQueue,
                                        initialIndex = queueIdx,
                                        playlistTitle = uiState.title,
                                        isPlaylistSession = true,
                                        playlistUrl = playlistUrl
                                    )
                                    onVideoClick(video)
                                },
                                onChannelClick = {
                                    onChannelClick(video.channelUrl, video.author, video.avatarUrl)
                                }
                            )
                            if (uiState.isCustomPlaylist) {
                                CustomPlaylistRemoveItemButton(
                                    onClick = { viewModel.removeVideoFromCustomPlaylist(video.id) },
                                    modifier = Modifier
                                        .align(Alignment.TopStart)
                                        .padding(4.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
        
        // Floating Back Button
        IconButton(
            onClick = onBack,
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(top = 16.dp, start = 16.dp)
                .size(48.dp)
                .diffusedNeonCircleGlow(
                    glowColor = MaterialTheme.colorScheme.primary,
                    glowRadius = 10.dp,
                    glowAlpha = 0.30f,
                    shadowAlpha = 0.48f
                )
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.88f), CircleShape)
                .border(
                    width = 1.dp,
                    brush = neonRimBrush(
                        MaterialTheme.colorScheme.primary,
                        MaterialTheme.colorScheme.secondary,
                        topAlpha = 0.74f,
                        bottomAlpha = 0.32f
                    ),
                    shape = CircleShape
                )
        ) {
            Icon(
                imageVector = Icons.Default.ArrowBack,
                contentDescription = "Indietro",
                tint = MaterialTheme.colorScheme.primary
            )
        }
    }

    if (showRenameDialog) {
        AlertDialog(
            onDismissRequest = { showRenameDialog = false },
            containerColor = MaterialTheme.colorScheme.surface,
            title = {
                Text(
                    text = stringResource(R.string.playlist_rename_action),
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                OutlinedTextField(
                    value = renameDraft,
                    onValueChange = { renameDraft = it },
                    singleLine = true,
                    placeholder = { Text(stringResource(R.string.playlist_picker_name_hint)) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("custom_playlist_rename_input")
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val trimmed = renameDraft.trim()
                        if (trimmed.isNotEmpty()) {
                            viewModel.renameCustomPlaylist(trimmed)
                            showRenameDialog = false
                        }
                    },
                    enabled = renameDraft.trim().isNotEmpty()
                ) {
                    Text(stringResource(R.string.playlist_picker_done))
                }
            },
            dismissButton = {
                TextButton(onClick = { showRenameDialog = false }) {
                    Text("Annulla")
                }
            }
        )
    }

    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            containerColor = MaterialTheme.colorScheme.surface,
            title = {
                Text(
                    text = stringResource(R.string.playlist_delete_confirm_title),
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Text(text = stringResource(R.string.playlist_delete_confirm_desc, uiState.title))
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDeleteConfirm = false
                        viewModel.deleteCustomPlaylist()
                    }
                ) {
                    Text(
                        text = stringResource(R.string.playlist_delete_action),
                        color = MaterialTheme.colorScheme.error
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) {
                    Text("Annulla")
                }
            }
        )
    }
}

@Composable
private fun CustomPlaylistHeaderActionButtons(
    hasVideos: Boolean,
    onPlayAll: () -> Unit,
    onRename: () -> Unit,
    onDelete: () -> Unit
) {
    val primary = MaterialTheme.colorScheme.primary
    val secondary = MaterialTheme.colorScheme.secondary

    Row(
        modifier = Modifier.padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (hasVideos) {
            val pillShape = RoundedCornerShape(24.dp)
            Row(
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .diffusedNeonBoxGlow(
                        startColor = primary,
                        endColor = secondary,
                        cornerRadius = 24.dp,
                        glowRadius = 12.dp,
                        glowAlpha = 0.34f,
                        shadowAlpha = 0.45f
                    )
                    .clip(pillShape)
                    .background(Brush.horizontalGradient(listOf(primary, secondary)))
                    .clickable(onClick = onPlayAll)
                    .padding(horizontal = 18.dp, vertical = 10.dp)
                    .testTag("custom_playlist_play_all_button"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.PlayArrow,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.size(20.dp)
                )
                Text(
                    text = stringResource(R.string.playlist_custom_play_all),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onPrimary
                )
            }
        }

        IconButton(
            onClick = onRename,
            modifier = Modifier
                .size(48.dp)
                .diffusedNeonCircleGlow(
                    glowColor = primary,
                    glowRadius = 10.dp,
                    glowAlpha = 0.24f,
                    shadowAlpha = 0.45f
                )
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f), CircleShape)
                .border(1.dp, primary.copy(alpha = 0.6f), CircleShape)
                .testTag("custom_playlist_rename_button")
        ) {
            Icon(
                imageVector = Icons.Default.Edit,
                contentDescription = stringResource(R.string.playlist_rename_action),
                tint = primary
            )
        }

        IconButton(
            onClick = onDelete,
            modifier = Modifier
                .size(48.dp)
                .diffusedNeonCircleGlow(
                    glowColor = MaterialTheme.colorScheme.error,
                    glowRadius = 10.dp,
                    glowAlpha = 0.22f,
                    shadowAlpha = 0.45f
                )
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f), CircleShape)
                .border(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.55f), CircleShape)
                .testTag("custom_playlist_delete_button")
        ) {
            Icon(
                imageVector = Icons.Default.DeleteOutline,
                contentDescription = stringResource(R.string.playlist_delete_action),
                tint = MaterialTheme.colorScheme.error
            )
        }
    }
}

@Composable
private fun CustomPlaylistRemoveItemButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    IconButton(
        onClick = onClick,
        modifier = modifier
            .size(48.dp)
            .testTag("custom_playlist_remove_item_button")
    ) {
        Box(
            modifier = Modifier
                .size(32.dp)
                .clip(CircleShape)
                .background(Color.Black.copy(alpha = 0.72f))
                .border(0.8.dp, Color.White.copy(alpha = 0.4f), CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Default.Close,
                contentDescription = stringResource(R.string.playlist_picker_remove),
                tint = Color.White,
                modifier = Modifier.size(16.dp)
            )
        }
    }
}

@Composable
private fun PlaylistHeaderActionButtons(
    isPlaylistDownloaded: Boolean,
    isPlaylistSaved: Boolean,
    canShare: Boolean,
    onShare: () -> Unit,
    onRequestDownload: () -> Unit,
    onToggleSave: () -> Unit
) {
    val primary = MaterialTheme.colorScheme.primary
    val secondary = MaterialTheme.colorScheme.secondary

    Row(
        modifier = Modifier.padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (canShare) {
            IconButton(
                onClick = onShare,
                modifier = Modifier
                    .size(48.dp)
                    .diffusedNeonCircleGlow(
                        glowColor = primary,
                        glowRadius = 10.dp,
                        glowAlpha = 0.24f,
                        shadowAlpha = 0.45f
                    )
                    .clip(CircleShape)
                    .background(
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
                        shape = CircleShape
                    )
                    .border(
                        width = 1.dp,
                        color = primary.copy(alpha = 0.6f),
                        shape = CircleShape
                    )
                    .testTag("playlist_header_share_button")
            ) {
                Icon(
                    imageVector = Icons.Default.Share,
                    contentDescription = stringResource(R.string.share_playlist),
                    tint = MaterialTheme.colorScheme.onSurface
                )
            }
        }

        IconButton(
            onClick = onRequestDownload,
            modifier = Modifier
                .size(48.dp)
                .diffusedNeonCircleGlow(
                    glowColor = secondary,
                    glowRadius = if (isPlaylistDownloaded) 14.dp else 10.dp,
                    glowAlpha = if (isPlaylistDownloaded) 0.42f else 0.24f,
                    shadowAlpha = 0.45f
                )
                .clip(CircleShape)
                .background(
                    color = if (isPlaylistDownloaded) {
                        secondary.copy(alpha = 0.22f)
                    } else {
                        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f)
                    },
                    shape = CircleShape
                )
                .border(
                    width = 1.dp,
                    color = if (isPlaylistDownloaded) secondary else secondary.copy(alpha = 0.6f),
                    shape = CircleShape
                )
                .testTag("playlist_header_download_button")
        ) {
            Icon(
                imageVector = if (isPlaylistDownloaded) Icons.Default.DownloadDone else Icons.Default.Download,
                contentDescription = "Scarica playlist",
                tint = if (isPlaylistDownloaded) secondary else MaterialTheme.colorScheme.onSurface
            )
        }

        IconButton(
            onClick = onToggleSave,
            modifier = Modifier
                .size(48.dp)
                .diffusedNeonCircleGlow(
                    glowColor = primary,
                    glowRadius = if (isPlaylistSaved) 14.dp else 10.dp,
                    glowAlpha = if (isPlaylistSaved) 0.42f else 0.24f,
                    shadowAlpha = 0.45f
                )
                .clip(CircleShape)
                .background(
                    color = if (isPlaylistSaved) {
                        primary.copy(alpha = 0.2f)
                    } else {
                        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f)
                    },
                    shape = CircleShape
                )
                .border(
                    width = 1.dp,
                    color = if (isPlaylistSaved) primary else primary.copy(alpha = 0.6f),
                    shape = CircleShape
                )
                .testTag("playlist_header_save_button")
        ) {
            Icon(
                imageVector = if (isPlaylistSaved) Icons.Filled.Bookmark else Icons.Outlined.BookmarkBorder,
                contentDescription = stringResource(
                    if (isPlaylistSaved) R.string.playlist_saved else R.string.playlist_save
                ),
                tint = if (isPlaylistSaved) primary else MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

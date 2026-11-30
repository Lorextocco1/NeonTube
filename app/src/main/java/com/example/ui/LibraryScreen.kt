package com.example.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.PlaylistPlay
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.PlayArrow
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
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.R
import com.example.VideoMock
import com.example.viewmodel.LibraryViewModel
import com.example.ytaccount.YouTubeAccountCard

private const val CROWN_PREVIEW_LIMIT = 15

private enum class LibraryExpandedSection {
    HISTORY_VIDEOS,
    HISTORY_SHORTS,
    WATCH_LATER,
    SAVED_PLAYLISTS
}

@Composable
fun LibraryScreen(
    modifier: Modifier = Modifier,
    bottomPadding: Dp = 0.dp,
    onVideoClick: (VideoMock) -> Unit = {},
    onShortClick: (List<VideoMock>, Int) -> Unit = { _, _ -> },
    onChannelClick: (String, String, String) -> Unit = { _, _, _ -> },
    onPlaylistClick: (String) -> Unit = {},
    onDownloadsClick: () -> Unit = {},
    viewModel: LibraryViewModel = viewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    var expandedSection by remember { mutableStateOf<LibraryExpandedSection?>(null) }

    BackHandler(enabled = expandedSection != null) {
        expandedSection = null
    }

    val videoHistoryMocks = remember(uiState.videoHistoryItems) {
        uiState.videoHistoryItems.map { it.toVideoMock() }
    }
    val shortHistoryMocks = remember(uiState.shortHistoryItems) {
        uiState.shortHistoryItems.map { it.toVideoMock() }
    }
    val watchLaterMocks = remember(uiState.watchLaterItems) {
        uiState.watchLaterItems.map { it.toVideoMock() }
    }
    val savedPlaylistMocks = remember(uiState.customPlaylists, uiState.savedPlaylists) {
        val syncedYoutubeIds = uiState.customPlaylists
            .mapNotNull { it.youtubePlaylistId.takeIf(String::isNotBlank) }
            .toSet()
        val filteredSaved = uiState.savedPlaylists.filter { saved ->
            val remoteId = com.example.ytaccount.YouTubeInnerTubeClient.extractPlaylistId(saved.playlistUrl)
            remoteId == null || remoteId !in syncedYoutubeIds
        }
        uiState.customPlaylists.map { it.toVideoMock() } + filteredSaved.map { it.toVideoMock() }
    }

    val activeExpandedSection = expandedSection
    if (activeExpandedSection != null) {
        val (title, items) = when (activeExpandedSection) {
            LibraryExpandedSection.HISTORY_VIDEOS -> stringResource(R.string.library_history_videos_title) to videoHistoryMocks
            LibraryExpandedSection.HISTORY_SHORTS -> stringResource(R.string.library_history_shorts_title) to shortHistoryMocks
            LibraryExpandedSection.WATCH_LATER -> stringResource(R.string.library_watch_later_title) to watchLaterMocks
            LibraryExpandedSection.SAVED_PLAYLISTS -> stringResource(R.string.library_saved_playlists_title) to savedPlaylistMocks
        }
        LibraryExpandedColumnScreen(
            title = title,
            items = items,
            isPlaylistsSection = activeExpandedSection == LibraryExpandedSection.SAVED_PLAYLISTS,
            bottomPadding = bottomPadding,
            onBack = { expandedSection = null },
            onVideoClick = onVideoClick,
            onShortClick = onShortClick,
            onChannelClick = onChannelClick,
            onPlaylistClick = onPlaylistClick,
            modifier = modifier
        )
        return
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .testTag("library_screen"),
        contentPadding = PaddingValues(top = 6.dp, bottom = 20.dp + bottomPadding),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Prominent Elongated Downloads Entry Button
        item(key = "section_downloads_cta") {
            DownloadsBannerButton(onClick = onDownloadsClick)
        }

        // Isolated experimental Google/YouTube Sign-In card
        item(key = "section_youtube_account") {
            YouTubeAccountCard()
        }

        item(key = "divider_downloads_history") {
            NeonLaserDivider()
        }

        // Section 1: Cronologia video (max 15 regular videos in chronological order + Visualizza tutto)
        item(key = "section_history_videos_header") {
            LibrarySectionHeader(
                icon = Icons.Default.History,
                title = stringResource(R.string.library_history_videos_title),
                count = videoHistoryMocks.size,
                showViewAll = videoHistoryMocks.isNotEmpty(),
                onViewAll = { expandedSection = LibraryExpandedSection.HISTORY_VIDEOS },
                viewAllTestTag = "history_videos_view_all_header"
            )
        }

        item(key = "section_history_videos_crown") {
            if (videoHistoryMocks.isEmpty()) {
                LibraryEmptySectionCard(
                    icon = Icons.Default.History,
                    message = stringResource(R.string.library_history_videos_empty)
                )
            } else {
                LibraryHorizontalCrown(
                    items = videoHistoryMocks,
                    viewAllTestTag = "history_videos_view_all_button",
                    onExpandAll = { expandedSection = LibraryExpandedSection.HISTORY_VIDEOS },
                    onVideoClick = onVideoClick,
                    onShortClick = onShortClick,
                    onChannelClick = onChannelClick
                )
            }
        }

        item(key = "divider_history_videos_shorts") {
            NeonLaserDivider()
        }

        // Section 2: Cronologia Shorts (max 15 Shorts in chronological order + Visualizza tutto)
        item(key = "section_history_shorts_header") {
            LibrarySectionHeader(
                icon = Icons.Default.Bolt,
                title = stringResource(R.string.library_history_shorts_title),
                count = shortHistoryMocks.size,
                showViewAll = shortHistoryMocks.isNotEmpty(),
                onViewAll = { expandedSection = LibraryExpandedSection.HISTORY_SHORTS },
                viewAllTestTag = "history_shorts_view_all_header"
            )
        }

        item(key = "section_history_shorts_crown") {
            if (shortHistoryMocks.isEmpty()) {
                LibraryEmptySectionCard(
                    icon = Icons.Default.Bolt,
                    message = stringResource(R.string.library_history_shorts_empty)
                )
            } else {
                LibraryHorizontalCrown(
                    items = shortHistoryMocks,
                    viewAllTestTag = "history_shorts_view_all_button",
                    onExpandAll = { expandedSection = LibraryExpandedSection.HISTORY_SHORTS },
                    onVideoClick = onVideoClick,
                    onShortClick = onShortClick,
                    onChannelClick = onChannelClick
                )
            }
        }

        item(key = "divider_history_watch_later") {
            NeonLaserDivider()
        }

        // Section 2: Guarda più tardi (max 15 mixed items by last saved + Visualizza tutto)
        item(key = "section_watch_later_header") {
            LibrarySectionHeader(
                icon = Icons.Filled.Bookmark,
                title = stringResource(R.string.library_watch_later_title),
                count = watchLaterMocks.size,
                showViewAll = watchLaterMocks.isNotEmpty(),
                onViewAll = { expandedSection = LibraryExpandedSection.WATCH_LATER },
                viewAllTestTag = "watch_later_view_all_header"
            )
        }

        item(key = "section_watch_later_crown") {
            if (watchLaterMocks.isEmpty()) {
                LibraryEmptySectionCard(
                    icon = Icons.Filled.Bookmark,
                    message = stringResource(R.string.library_watch_later_empty)
                )
            } else {
                LibraryHorizontalCrown(
                    items = watchLaterMocks,
                    viewAllTestTag = "watch_later_view_all_button",
                    onExpandAll = { expandedSection = LibraryExpandedSection.WATCH_LATER },
                    onVideoClick = onVideoClick,
                    onShortClick = onShortClick,
                    onChannelClick = onChannelClick
                )
            }
        }

        item(key = "divider_watch_later_playlists") {
            NeonLaserDivider()
        }

        // Section 3: Playlist salvate (same 15-item crown + Visualizza tutto expand pattern)
        item(key = "section_saved_playlists_header") {
            LibrarySectionHeader(
                icon = Icons.AutoMirrored.Filled.PlaylistPlay,
                title = stringResource(R.string.library_saved_playlists_title),
                count = savedPlaylistMocks.size,
                showViewAll = savedPlaylistMocks.isNotEmpty(),
                onViewAll = { expandedSection = LibraryExpandedSection.SAVED_PLAYLISTS },
                viewAllTestTag = "saved_playlists_view_all_header"
            )
        }

        item(key = "section_saved_playlists_crown") {
            if (savedPlaylistMocks.isEmpty()) {
                LibraryEmptySectionCard(
                    icon = Icons.AutoMirrored.Filled.PlaylistPlay,
                    message = stringResource(R.string.library_saved_playlists_empty)
                )
            } else {
                LibraryHorizontalCrown(
                    items = savedPlaylistMocks,
                    viewAllTestTag = "saved_playlists_view_all_button",
                    onExpandAll = { expandedSection = LibraryExpandedSection.SAVED_PLAYLISTS },
                    onVideoClick = { playlist -> onPlaylistClick(playlist.id) },
                    onShortClick = onShortClick,
                    onChannelClick = onChannelClick
                )
            }
        }
    }
}

@Composable
private fun DownloadsBannerButton(
    onClick: () -> Unit
) {
    val primary = MaterialTheme.colorScheme.primary
    val secondary = MaterialTheme.colorScheme.secondary
    val bannerShape = RoundedCornerShape(22.dp)

    // Generous outer padding ensures the diffused neon light & soft depth shadow are never clipped by LazyColumn bounds
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 10.dp)
            .diffusedNeonBoxGlow(
                startColor = primary,
                endColor = secondary,
                cornerRadius = 22.dp,
                glowRadius = 16.dp,
                glowAlpha = 0.30f,
                shadowAlpha = 0.55f,
                shadowOffsetY = 5.dp
            )
            .clip(bannerShape)
            .background(MaterialTheme.colorScheme.surface)
            .drawBehind {
                // Soft internal radial light dispersion originating from left Download icon & right chevron
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            primary.copy(alpha = 0.22f),
                            primary.copy(alpha = 0.08f),
                            Color.Transparent
                        ),
                        center = Offset(size.width * 0.14f, size.height * 0.5f),
                        radius = size.width * 0.58f
                    ),
                    radius = size.width * 0.58f,
                    center = Offset(size.width * 0.14f, size.height * 0.5f)
                )
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            secondary.copy(alpha = 0.18f),
                            secondary.copy(alpha = 0.05f),
                            Color.Transparent
                        ),
                        center = Offset(size.width * 0.90f, size.height * 0.5f),
                        radius = size.width * 0.44f
                    ),
                    radius = size.width * 0.44f,
                    center = Offset(size.width * 0.90f, size.height * 0.5f)
                )
            }
            .border(
                width = 1.2.dp,
                brush = Brush.horizontalGradient(
                    colors = listOf(
                        primary.copy(alpha = 0.72f),
                        Color.White.copy(alpha = 0.22f),
                        secondary.copy(alpha = 0.65f)
                    )
                ),
                shape = bannerShape
            )
            .clickable(onClick = onClick)
            .heightIn(min = 72.dp)
            .padding(horizontal = 16.dp, vertical = 14.dp)
            .testTag("library_downloads_button")
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .diffusedNeonCircleGlow(
                        glowColor = primary,
                        glowRadius = 14.dp,
                        glowAlpha = 0.42f,
                        shadowAlpha = 0.5f
                    )
                    .clip(CircleShape)
                    .background(
                        Brush.linearGradient(
                            colors = listOf(primary, secondary)
                        )
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.Download,
                    contentDescription = stringResource(R.string.downloads_title),
                    tint = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.size(25.dp)
                )
            }

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.downloads_title),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = stringResource(R.string.downloads_cta_subtitle),
                    style = MaterialTheme.typography.labelMedium,
                    color = primary.copy(alpha = 0.92f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Box(
                modifier = Modifier
                    .size(40.dp)
                    .diffusedNeonCircleGlow(
                        glowColor = secondary,
                        glowRadius = 10.dp,
                        glowAlpha = 0.28f,
                        shadowAlpha = 0.35f
                    )
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.75f))
                    .border(
                        width = 1.dp,
                        brush = Brush.linearGradient(
                            colors = listOf(primary.copy(alpha = 0.6f), secondary.copy(alpha = 0.7f))
                        ),
                        shape = CircleShape
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                    contentDescription = stringResource(R.string.downloads_title),
                    tint = primary,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}

@Composable
private fun LibrarySectionHeader(
    icon: ImageVector,
    title: String,
    count: Int,
    showViewAll: Boolean,
    onViewAll: () -> Unit,
    viewAllTestTag: String? = null
) {
    val primary = MaterialTheme.colorScheme.primary
    val secondary = MaterialTheme.colorScheme.secondary

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.weight(1f)
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .diffusedNeonCircleGlow(
                        glowColor = primary,
                        glowRadius = 9.dp,
                        glowAlpha = 0.26f,
                        shadowAlpha = 0.42f
                    )
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surface)
                    .border(
                        width = 1.dp,
                        brush = neonRimBrush(primary, secondary, topAlpha = 0.72f, bottomAlpha = 0.30f),
                        shape = CircleShape
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = title,
                    tint = primary,
                    modifier = Modifier.size(18.dp)
                )
            }

            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onBackground,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            if (count > 0) {
                Text(
                    text = count.toString(),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = primary,
                    modifier = Modifier
                        .background(primary.copy(alpha = 0.14f), RoundedCornerShape(10.dp))
                        .border(0.8.dp, primary.copy(alpha = 0.4f), RoundedCornerShape(10.dp))
                        .padding(horizontal = 8.dp, vertical = 2.dp)
                )
            }
        }

        if (showViewAll) {
            val pillShape = RoundedCornerShape(20.dp)
            Row(
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .diffusedNeonBoxGlow(
                        startColor = primary,
                        endColor = secondary,
                        cornerRadius = 20.dp,
                        glowRadius = 7.dp,
                        glowAlpha = 0.16f,
                        shadowAlpha = 0.35f,
                        shadowOffsetY = 2.dp
                    )
                    .clip(pillShape)
                    .background(MaterialTheme.colorScheme.surface, pillShape)
                    .neonSurfaceSheen(primary, secondary, sheenAlpha = 0.045f, accentAlpha = 0.07f)
                    .border(
                        width = 1.dp,
                        brush = neonRimBrush(primary, secondary, topAlpha = 0.65f, bottomAlpha = 0.30f),
                        shape = pillShape
                    )
                    .clickable(onClick = onViewAll)
                    .padding(horizontal = 12.dp, vertical = 8.dp)
                    .then(
                        if (viewAllTestTag != null) Modifier.testTag(viewAllTestTag) else Modifier
                    ),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = stringResource(R.string.library_view_all),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = primary
                )
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                    contentDescription = stringResource(R.string.library_view_all),
                    tint = primary,
                    modifier = Modifier.size(15.dp)
                )
            }
        }
    }
}

@Composable
private fun LibraryHorizontalCrown(
    items: List<VideoMock>,
    viewAllTestTag: String,
    onExpandAll: () -> Unit,
    onVideoClick: (VideoMock) -> Unit,
    onShortClick: (List<VideoMock>, Int) -> Unit,
    onChannelClick: (String, String, String) -> Unit
) {
    val previewItems = remember(items) { items.take(CROWN_PREVIEW_LIMIT) }
    val shortsQueue = remember(items) { items.filter { it.isShort } }
    val primary = MaterialTheme.colorScheme.primary
    val secondary = MaterialTheme.colorScheme.secondary

    LazyRow(
        modifier = Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.Top
    ) {
        items(
            items = previewItems,
            key = { "crown|${it.id}|${it.isShort}" },
            contentType = { if (it.isShort) "short" else "video" }
        ) { item ->
            if (item.isShort) {
                ShortItem(
                    video = item,
                    modifier = Modifier.width(154.dp),
                    onClick = {
                        val idx = shortsQueue.indexOfFirst { it.id == item.id }.coerceAtLeast(0)
                        onShortClick(shortsQueue.ifEmpty { listOf(item) }, idx)
                    },
                    onChannelClick = {
                        onChannelClick(item.channelUrl, item.author, item.avatarUrl)
                    }
                )
            } else {
                VideoItem(
                    video = item,
                    forcePortraitLayout = true,
                    modifier = Modifier.width(248.dp),
                    onClick = { onVideoClick(item) },
                    onChannelClick = {
                        onChannelClick(item.channelUrl, item.author, item.avatarUrl)
                    }
                )
            }
        }

        // Dedicated expand button placed right after the up-to-15 preview items
        item(key = "crown_expand_all") {
            val cardShape = RoundedCornerShape(16.dp)
            Box(
                modifier = Modifier
                    .width(142.dp)
                    .height(232.dp)
                    .diffusedNeonBoxGlow(
                        startColor = primary,
                        endColor = secondary,
                        cornerRadius = 16.dp,
                        glowRadius = 10.dp,
                        glowAlpha = 0.24f,
                        shadowAlpha = 0.48f,
                        shadowOffsetY = 4.dp
                    )
                    .clip(cardShape)
                    .background(MaterialTheme.colorScheme.surface)
                    .neonSurfaceSheen(primary, secondary, sheenAlpha = 0.055f, accentAlpha = 0.09f)
                    .border(
                        width = 1.dp,
                        brush = neonRimBrush(primary, secondary, topAlpha = 0.72f, bottomAlpha = 0.34f),
                        shape = cardShape
                    )
                    .clickable(onClick = onExpandAll)
                    .padding(14.dp)
                    .testTag(viewAllTestTag),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(52.dp)
                            .diffusedNeonCircleGlow(
                                glowColor = primary,
                                glowRadius = 11.dp,
                                glowAlpha = 0.34f,
                                shadowAlpha = 0.42f
                            )
                            .clip(CircleShape)
                            .background(primary.copy(alpha = 0.16f))
                            .border(
                                width = 1.4.dp,
                                brush = neonRimBrush(primary, secondary, topAlpha = 0.85f, bottomAlpha = 0.40f),
                                shape = CircleShape
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                            contentDescription = stringResource(R.string.library_view_all),
                            tint = primary,
                            modifier = Modifier.size(26.dp)
                        )
                    }
                    Text(
                        text = stringResource(R.string.library_view_all),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = primary,
                        textAlign = TextAlign.Center
                    )
                    Text(
                        text = "${items.size} elementi",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f),
                        textAlign = TextAlign.Center
                    )
                }
            }
        }
    }
}

@Composable
private fun LibraryExpandedColumnScreen(
    title: String,
    items: List<VideoMock>,
    isPlaylistsSection: Boolean,
    bottomPadding: Dp,
    onBack: () -> Unit,
    onVideoClick: (VideoMock) -> Unit,
    onShortClick: (List<VideoMock>, Int) -> Unit,
    onChannelClick: (String, String, String) -> Unit,
    onPlaylistClick: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val regularVideos = remember(items, isPlaylistsSection) {
        if (isPlaylistsSection) emptyList() else items.filter { !it.isShort }
    }
    val shortVideos = remember(items, isPlaylistsSection) {
        if (isPlaylistsSection) emptyList() else items.filter { it.isShort }
    }
    val primary = MaterialTheme.colorScheme.primary
    val secondary = MaterialTheme.colorScheme.secondary

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .testTag("library_expanded_screen")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            IconButton(
                onClick = onBack,
                modifier = Modifier
                    .size(48.dp)
                    .diffusedNeonCircleGlow(
                        glowColor = primary,
                        glowRadius = 10.dp,
                        glowAlpha = 0.28f,
                        shadowAlpha = 0.45f
                    )
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surface)
                    .border(
                        width = 1.dp,
                        brush = neonRimBrush(primary, secondary, topAlpha = 0.74f, bottomAlpha = 0.32f),
                        shape = CircleShape
                    )
                    .testTag("library_expanded_back_button")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "Indietro",
                    tint = primary
                )
            }

            Text(
                text = title,
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onBackground,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
        }

        NeonLaserDivider()

        LazyVerticalGrid(
            columns = GridCells.Fixed(2),
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = 14.dp,
                bottom = 20.dp + bottomPadding
            ),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            if (isPlaylistsSection) {
                if (items.isNotEmpty()) {
                    item(key = "expanded_playlists_header", span = { GridItemSpan(2) }) {
                        ExpandedSubSectionHeader(
                            icon = Icons.AutoMirrored.Filled.PlaylistPlay,
                            title = stringResource(R.string.channel_tab_playlists),
                            count = items.size
                        )
                    }

                    itemsIndexed(
                        items = items,
                        key = { _, playlist -> "exp_pl|${playlist.id}" },
                        span = { _, _ -> GridItemSpan(2) }
                    ) { _, playlist ->
                        VideoItem(
                            video = playlist,
                            modifier = Modifier.fillMaxWidth(),
                            onClick = { onPlaylistClick(playlist.id) },
                            onChannelClick = {
                                onChannelClick(playlist.channelUrl, playlist.author, playlist.avatarUrl)
                            }
                        )
                    }
                }
            } else {
                // Section 1 inside expanded view: Regular Videos (1 per row)
                if (regularVideos.isNotEmpty()) {
                    item(key = "expanded_videos_header", span = { GridItemSpan(2) }) {
                        ExpandedSubSectionHeader(
                            icon = Icons.Default.PlayArrow,
                            title = stringResource(R.string.library_section_videos),
                            count = regularVideos.size
                        )
                    }

                    itemsIndexed(
                        items = regularVideos,
                        key = { _, video -> "exp_v|${video.id}" },
                        span = { _, _ -> GridItemSpan(2) }
                    ) { _, video ->
                        VideoItem(
                            video = video,
                            modifier = Modifier.fillMaxWidth(),
                            onClick = { onVideoClick(video) },
                            onChannelClick = {
                                onChannelClick(video.channelUrl, video.author, video.avatarUrl)
                            }
                        )
                    }
                }

                if (regularVideos.isNotEmpty() && shortVideos.isNotEmpty()) {
                    item(key = "expanded_videos_shorts_divider", span = { GridItemSpan(2) }) {
                        Box(modifier = Modifier.padding(vertical = 4.dp)) {
                            NeonLaserDivider()
                        }
                    }
                }

                // Section 2 inside expanded view: Shorts (2 per row)
                if (shortVideos.isNotEmpty()) {
                    item(key = "expanded_shorts_header", span = { GridItemSpan(2) }) {
                        ExpandedSubSectionHeader(
                            icon = Icons.Default.Bolt,
                            title = stringResource(R.string.library_section_shorts),
                            count = shortVideos.size
                        )
                    }

                    itemsIndexed(
                        items = shortVideos,
                        key = { _, shortItem -> "exp_s|${shortItem.id}" },
                        span = { _, _ -> GridItemSpan(1) }
                    ) { idx, shortItem ->
                        ShortItem(
                            video = shortItem,
                            modifier = Modifier.fillMaxWidth(),
                            onClick = { onShortClick(shortVideos, idx) },
                            onChannelClick = {
                                onChannelClick(shortItem.channelUrl, shortItem.author, shortItem.avatarUrl)
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ExpandedSubSectionHeader(
    icon: ImageVector,
    title: String,
    count: Int
) {
    val primary = MaterialTheme.colorScheme.primary
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = title,
            tint = primary,
            modifier = Modifier.size(20.dp)
        )
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onBackground
        )
        Text(
            text = count.toString(),
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Bold,
            color = primary,
            modifier = Modifier
                .background(primary.copy(alpha = 0.14f), RoundedCornerShape(10.dp))
                .padding(horizontal = 8.dp, vertical = 2.dp)
        )
    }
}

@Composable
private fun LibraryEmptySectionCard(
    icon: ImageVector,
    message: String
) {
    val primary = MaterialTheme.colorScheme.primary
    val secondary = MaterialTheme.colorScheme.secondary
    val shape = RoundedCornerShape(16.dp)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp)
            .diffusedNeonBoxGlow(
                startColor = primary,
                endColor = secondary,
                cornerRadius = 16.dp,
                glowRadius = 9.dp,
                glowAlpha = 0.16f,
                shadowAlpha = 0.40f,
                shadowOffsetY = 3.dp
            )
            .clip(shape)
            .background(MaterialTheme.colorScheme.surface)
            .neonSurfaceSheen(primary, secondary, sheenAlpha = 0.045f, accentAlpha = 0.065f)
            .border(
                width = 1.dp,
                brush = neonRimBrush(primary, secondary, topAlpha = 0.48f, bottomAlpha = 0.22f),
                shape = shape
            )
            .padding(horizontal = 16.dp, vertical = 18.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = primary.copy(alpha = 0.8f),
            modifier = Modifier.size(22.dp)
        )
        Text(
            text = message,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.72f)
        )
    }
}

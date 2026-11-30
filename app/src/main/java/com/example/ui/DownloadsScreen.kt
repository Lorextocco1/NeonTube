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
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.PlaylistAdd
import androidx.compose.material.icons.automirrored.filled.PlaylistPlay
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.DownloadDone
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.WifiOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import coil.compose.AsyncImage
import com.example.PlaybackManager
import com.example.R
import com.example.VideoMock
import com.example.data.DownloadedItemEntity
import com.example.data.DownloadedPlaylistEntity
import com.example.data.OFFLINE_CUSTOM_PLAYLIST_PREFIX
import com.example.downloads.DownloadStatus
import com.example.downloads.DownloadStorageMode
import com.example.utils.FormatUtils
import com.example.utils.ShareUtils
import com.example.viewmodel.DownloadViewModel
import kotlinx.coroutines.launch
import java.text.Normalizer
import java.util.Locale

private const val DOWNLOAD_ROW_PREVIEW_LIMIT = 15

private enum class DownloadCategoryTab(val testTag: String) {
    ALL("downloads_tab_all"),
    SHORTS("downloads_tab_shorts"),
    VIDEOS("downloads_tab_videos"),
    PLAYLISTS("downloads_tab_playlists"),
    AUDIO("downloads_tab_audio")
}

private enum class DownloadExpandedSection {
    SHORTS,
    VIDEOS,
    PLAYLISTS,
    AUDIO
}

@Composable
fun DownloadsScreen(
    modifier: Modifier = Modifier,
    bottomPadding: Dp = 0.dp,
    isOfflineOnlyMode: Boolean = false,
    onBack: () -> Unit,
    onPlayOfflineVideo: (String) -> Unit = {},
    onPlayOfflineShorts: (List<VideoMock>, Int) -> Unit = { _, _ -> },
    downloadViewModel: DownloadViewModel = viewModel()
) {
    val uiState by downloadViewModel.uiState.collectAsStateWithLifecycle()
    var selectedTab by remember { mutableStateOf(DownloadCategoryTab.ALL) }
    var showStorageSettings by remember { mutableStateOf(false) }
    var selectedOfflinePlaylist by remember { mutableStateOf<DownloadedPlaylistEntity?>(null) }
    var expandedSection by remember { mutableStateOf<DownloadExpandedSection?>(null) }

    BackHandler(enabled = !isOfflineOnlyMode || selectedOfflinePlaylist != null || expandedSection != null) {
        when {
            selectedOfflinePlaylist != null -> selectedOfflinePlaylist = null
            expandedSection != null -> expandedSection = null
            !isOfflineOnlyMode -> onBack()
        }
    }

    val activePlaylist = selectedOfflinePlaylist
    if (activePlaylist != null) {
        OfflinePlaylistDetailView(
            playlist = activePlaylist,
            downloadViewModel = downloadViewModel,
            bottomPadding = bottomPadding,
            onBack = { selectedOfflinePlaylist = null },
            onPlayOfflineVideo = onPlayOfflineVideo,
            onPlayOfflineShorts = onPlayOfflineShorts,
            modifier = modifier
        )
        return
    }

    val activeExpanded = expandedSection
    if (activeExpanded != null) {
        DownloadsExpandedAlphanumericScreen(
            section = activeExpanded,
            shorts = uiState.shorts,
            videos = uiState.videos,
            playlists = uiState.playlists,
            audioTracks = uiState.audioTracks,
            bottomPadding = bottomPadding,
            onBack = { expandedSection = null },
            onPlayOfflineVideo = onPlayOfflineVideo,
            onPlayOfflineShorts = onPlayOfflineShorts,
            onOpenPlaylist = { selectedOfflinePlaylist = it },
            onAddToPlaylist = { downloadViewModel.openOfflinePlaylistPicker(it) },
            onDeleteItem = { downloadViewModel.deleteStandaloneItem(it) },
            onDeletePlaylist = { downloadViewModel.deletePlaylist(it) },
            modifier = modifier
        )
        return
    }

    val primary = MaterialTheme.colorScheme.primary
    val secondary = MaterialTheme.colorScheme.secondary
    val totalCount = uiState.shorts.size + uiState.videos.size + uiState.playlists.size + uiState.audioTracks.size

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .testTag("downloads_screen")
    ) {
        // Top Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (!isOfflineOnlyMode) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier
                        .size(48.dp)
                        .diffusedNeonCircleGlow(
                            glowColor = primary,
                            glowRadius = 12.dp,
                            glowAlpha = 0.28f,
                            shadowAlpha = 0.5f
                        )
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.surface)
                        .border(
                            width = 1.dp,
                            brush = Brush.linearGradient(
                                colors = listOf(primary.copy(alpha = 0.7f), secondary.copy(alpha = 0.45f))
                            ),
                            shape = CircleShape
                        )
                        .testTag("downloads_back_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Indietro",
                        tint = primary
                    )
                }
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = stringResource(R.string.downloads_title),
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onBackground,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (isOfflineOnlyMode) {
                        Row(
                            modifier = Modifier
                                .diffusedNeonBoxGlow(
                                    startColor = secondary,
                                    endColor = primary,
                                    cornerRadius = 999.dp,
                                    glowRadius = 8.dp,
                                    glowAlpha = 0.24f,
                                    shadowAlpha = 0.35f,
                                    shadowOffsetY = 1.dp
                                )
                                .clip(RoundedCornerShape(999.dp))
                                .background(secondary.copy(alpha = 0.16f))
                                .border(
                                    width = 1.dp,
                                    brush = Brush.linearGradient(
                                        colors = listOf(secondary.copy(alpha = 0.8f), primary.copy(alpha = 0.6f))
                                    ),
                                    shape = RoundedCornerShape(999.dp)
                                )
                                .padding(horizontal = 8.dp, vertical = 3.dp)
                                .testTag("downloads_offline_mode_badge"),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.WifiOff,
                                contentDescription = stringResource(R.string.offline_mode_badge),
                                tint = secondary,
                                modifier = Modifier.size(12.dp)
                            )
                            Text(
                                text = stringResource(R.string.offline_mode_badge),
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = secondary,
                                maxLines = 1
                            )
                        }
                    }
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = if (isOfflineOnlyMode) Icons.Default.WifiOff else Icons.Default.FolderOpen,
                        contentDescription = null,
                        tint = secondary,
                        modifier = Modifier.size(13.dp)
                    )
                    val pathSummary = if (uiState.storageMode == DownloadStorageMode.CUSTOM_FOLDER) {
                        uiState.customFolderName
                    } else {
                        "Memoria Interna"
                    }
                    val subtitleText = if (isOfflineOnlyMode) {
                        "${stringResource(R.string.offline_mode_subtitle)} • $pathSummary"
                    } else {
                        pathSummary
                    }
                    Text(
                        text = subtitleText,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.72f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Box(
                modifier = Modifier
                    .diffusedNeonBoxGlow(
                        startColor = primary,
                        endColor = secondary,
                        cornerRadius = 14.dp,
                        glowRadius = 10.dp,
                        glowAlpha = 0.22f,
                        shadowAlpha = 0.4f,
                        shadowOffsetY = 2.dp
                    )
                    .clip(RoundedCornerShape(14.dp))
                    .background(MaterialTheme.colorScheme.surface)
                    .border(1.dp, primary.copy(alpha = 0.55f), RoundedCornerShape(14.dp))
                    .padding(horizontal = 10.dp, vertical = 7.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.DownloadDone,
                        contentDescription = null,
                        tint = primary,
                        modifier = Modifier.size(15.dp)
                    )
                    Text(
                        text = totalCount.toString(),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = primary
                    )
                }
            }

            IconButton(
                onClick = { showStorageSettings = true },
                modifier = Modifier
                    .size(48.dp)
                    .diffusedNeonCircleGlow(
                        glowColor = secondary,
                        glowRadius = 12.dp,
                        glowAlpha = 0.28f,
                        shadowAlpha = 0.48f
                    )
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surface)
                    .border(
                        width = 1.dp,
                        brush = Brush.linearGradient(
                            colors = listOf(secondary.copy(alpha = 0.72f), primary.copy(alpha = 0.45f))
                        ),
                        shape = CircleShape
                    )
                    .testTag("downloads_settings_button")
            ) {
                Icon(
                    imageVector = Icons.Default.Settings,
                    contentDescription = "Impostazioni memoria download",
                    tint = secondary
                )
            }
        }

        // Category Filter Strip
        val tabConfigs = listOf(
            Triple(DownloadCategoryTab.ALL, stringResource(R.string.downloads_tab_all), Icons.Default.DownloadDone),
            Triple(DownloadCategoryTab.SHORTS, stringResource(R.string.downloads_tab_shorts), Icons.Default.Bolt),
            Triple(DownloadCategoryTab.VIDEOS, stringResource(R.string.downloads_tab_videos), Icons.Default.PlayArrow),
            Triple(DownloadCategoryTab.PLAYLISTS, stringResource(R.string.downloads_tab_playlists), Icons.AutoMirrored.Filled.PlaylistPlay),
            Triple(DownloadCategoryTab.AUDIO, stringResource(R.string.downloads_tab_audio), Icons.Default.MusicNote)
        )

        LazyRow(
            modifier = Modifier.fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            items(tabConfigs, key = { it.first.name }) { (tab, label, icon) ->
                val isSelected = selectedTab == tab
                val accent = if (tab == DownloadCategoryTab.AUDIO || tab == DownloadCategoryTab.SHORTS) secondary else primary
                val secondaryAccent = if (accent == secondary) primary else secondary
                val pillShape = RoundedCornerShape(18.dp)

                Row(
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .diffusedNeonBoxGlow(
                            startColor = accent,
                            endColor = secondaryAccent,
                            cornerRadius = 18.dp,
                            glowRadius = if (isSelected) 12.dp else 8.dp,
                            glowAlpha = if (isSelected) 0.34f else 0.08f,
                            shadowAlpha = if (isSelected) 0.48f else 0.3f,
                            shadowOffsetY = 3.dp
                        )
                        .clip(pillShape)
                        .background(MaterialTheme.colorScheme.surface)
                        .drawBehind {
                            if (isSelected) {
                                drawCircle(
                                    brush = Brush.radialGradient(
                                        colors = listOf(
                                            accent.copy(alpha = 0.25f),
                                            accent.copy(alpha = 0.07f),
                                            Color.Transparent
                                        ),
                                        center = Offset(size.width * 0.35f, size.height * 0.5f),
                                        radius = size.width * 0.75f
                                    )
                                )
                            }
                        }
                        .border(
                            width = if (isSelected) 1.4.dp else 1.dp,
                            brush = if (isSelected) {
                                Brush.horizontalGradient(
                                    colors = listOf(accent, secondaryAccent.copy(alpha = 0.65f))
                                )
                            } else {
                                Brush.horizontalGradient(
                                    colors = listOf(primary.copy(alpha = 0.28f), secondary.copy(alpha = 0.22f))
                                )
                            },
                            shape = pillShape
                        )
                        .clickable { selectedTab = tab }
                        .padding(horizontal = 14.dp, vertical = 8.dp)
                        .testTag(tab.testTag),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = label,
                        tint = if (isSelected) accent else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.72f),
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                        color = if (isSelected) accent else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.85f)
                    )
                }
            }
        }

        NeonLaserDivider()

        val showShorts = selectedTab == DownloadCategoryTab.ALL || selectedTab == DownloadCategoryTab.SHORTS
        val showVideos = selectedTab == DownloadCategoryTab.ALL || selectedTab == DownloadCategoryTab.VIDEOS
        val showPlaylists = selectedTab == DownloadCategoryTab.ALL || selectedTab == DownloadCategoryTab.PLAYLISTS
        val showAudio = selectedTab == DownloadCategoryTab.ALL || selectedTab == DownloadCategoryTab.AUDIO

        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            contentPadding = PaddingValues(top = 12.dp, bottom = 24.dp + bottomPadding),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // 1. SHORTS (Horizontal row, max 15, newest on left + Visualizza tutto)
            if (showShorts) {
                item(key = "dl_header_shorts") {
                    DownloadCategorySectionHeader(
                        icon = Icons.Default.Bolt,
                        title = stringResource(R.string.downloads_tab_shorts),
                        formatBadge = stringResource(R.string.downloads_shorts_badge),
                        count = uiState.shorts.size,
                        accentColor = secondary,
                        showViewAll = uiState.shorts.isNotEmpty(),
                        onViewAll = { expandedSection = DownloadExpandedSection.SHORTS },
                        sectionTestTag = "downloads_section_shorts",
                        viewAllTestTag = "downloads_shorts_view_all_header"
                    )
                }

                item(key = "dl_row_shorts") {
                    if (uiState.shorts.isEmpty()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 4.dp),
                            horizontalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            ShortsIndicativeSlotCard(
                                title = stringResource(R.string.downloads_shorts_empty_title),
                                subtitle = stringResource(R.string.downloads_shorts_empty_desc),
                                primary = primary,
                                secondary = secondary,
                                modifier = Modifier.weight(1f)
                            )
                            ShortsIndicativeGhostCard(
                                accentColor = primary,
                                secondaryColor = secondary,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    } else {
                        val previewShorts = remember(uiState.shorts) {
                            uiState.shorts.take(DOWNLOAD_ROW_PREVIEW_LIMIT)
                        }
                        LazyRow(
                            modifier = Modifier.fillMaxWidth(),
                            contentPadding = PaddingValues(horizontal = 16.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.Top
                        ) {
                            items(
                                items = previewShorts,
                                key = { "dl_row_short_${it.downloadId}" }
                            ) { entity ->
                                OfflineShortDownloadCard(
                                    item = entity,
                                    primary = primary,
                                    secondary = secondary,
                                    modifier = Modifier.width(154.dp),
                                    onClick = {
                                        if (entity.status == DownloadStatus.COMPLETED) {
                                            val completedShorts = uiState.shorts.filter { it.status == DownloadStatus.COMPLETED }
                                            val mocks = completedShorts.map { it.toOfflineVideoMock() }
                                            val targetIdx = completedShorts.indexOfFirst { it.downloadId == entity.downloadId }.coerceAtLeast(0)
                                            onPlayOfflineShorts(mocks, targetIdx)
                                        }
                                    },
                                    onAddToPlaylist = if (entity.status == DownloadStatus.COMPLETED) {
                                        { downloadViewModel.openOfflinePlaylistPicker(entity) }
                                    } else {
                                        null
                                    },
                                    onDelete = { downloadViewModel.deleteStandaloneItem(entity.downloadId) }
                                )
                            }
                            item(key = "dl_expand_shorts") {
                                DownloadRowExpandCard(
                                    totalCount = uiState.shorts.size,
                                    accent = secondary,
                                    secondaryAccent = primary,
                                    cardWidth = 142.dp,
                                    cardHeight = 239.dp,
                                    testTag = "downloads_shorts_expand_button",
                                    onClick = { expandedSection = DownloadExpandedSection.SHORTS }
                                )
                            }
                        }
                    }
                }
            }

            if (showShorts && (showVideos || showPlaylists || showAudio)) {
                item(key = "dl_divider_shorts") { NeonLaserDivider() }
            }

            // 2. VIDEO NORMALI (Horizontal row, max 15, newest on left + Visualizza tutto)
            if (showVideos) {
                item(key = "dl_header_videos") {
                    DownloadCategorySectionHeader(
                        icon = Icons.Default.PlayArrow,
                        title = stringResource(R.string.downloads_tab_videos),
                        formatBadge = stringResource(R.string.downloads_videos_badge),
                        count = uiState.videos.size,
                        accentColor = primary,
                        showViewAll = uiState.videos.isNotEmpty(),
                        onViewAll = { expandedSection = DownloadExpandedSection.VIDEOS },
                        sectionTestTag = "downloads_section_videos",
                        viewAllTestTag = "downloads_videos_view_all_header"
                    )
                }

                item(key = "dl_row_videos") {
                    if (uiState.videos.isEmpty()) {
                        DownloadIndicativeWideCard(
                            icon = Icons.Default.PlayArrow,
                            title = stringResource(R.string.downloads_videos_empty_title),
                            description = stringResource(R.string.downloads_videos_empty_desc),
                            accentColor = primary,
                            secondaryColor = secondary
                        )
                    } else {
                        val previewVideos = remember(uiState.videos) {
                            uiState.videos.take(DOWNLOAD_ROW_PREVIEW_LIMIT)
                        }
                        LazyRow(
                            modifier = Modifier.fillMaxWidth(),
                            contentPadding = PaddingValues(horizontal = 16.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.Top
                        ) {
                            items(
                                items = previewVideos,
                                key = { "dl_row_vid_${it.downloadId}" }
                            ) { entity ->
                                OfflineVideoDownloadCard(
                                    item = entity,
                                    primary = primary,
                                    secondary = secondary,
                                    modifier = Modifier.width(268.dp),
                                    onClick = {
                                        if (entity.status == DownloadStatus.COMPLETED) {
                                            PlaybackManager.clear()
                                            onPlayOfflineVideo(entity.downloadId)
                                        }
                                    },
                                    onAddToPlaylist = if (entity.status == DownloadStatus.COMPLETED) {
                                        { downloadViewModel.openOfflinePlaylistPicker(entity) }
                                    } else {
                                        null
                                    },
                                    onDelete = { downloadViewModel.deleteStandaloneItem(entity.downloadId) }
                                )
                            }
                            item(key = "dl_expand_videos") {
                                DownloadRowExpandCard(
                                    totalCount = uiState.videos.size,
                                    accent = primary,
                                    secondaryAccent = secondary,
                                    cardWidth = 148.dp,
                                    cardHeight = 236.dp,
                                    testTag = "downloads_videos_expand_button",
                                    onClick = { expandedSection = DownloadExpandedSection.VIDEOS }
                                )
                            }
                        }
                    }
                }
            }

            if (showVideos && (showPlaylists || showAudio)) {
                item(key = "dl_divider_videos") { NeonLaserDivider() }
            }

            // 3. PLAYLIST (Horizontal row, max 15, newest on left + Visualizza tutto)
            if (showPlaylists) {
                item(key = "dl_header_playlists") {
                    DownloadCategorySectionHeader(
                        icon = Icons.AutoMirrored.Filled.PlaylistPlay,
                        title = stringResource(R.string.downloads_tab_playlists),
                        formatBadge = stringResource(R.string.downloads_playlists_badge),
                        count = uiState.playlists.size,
                        accentColor = primary,
                        showViewAll = uiState.playlists.isNotEmpty(),
                        onViewAll = { expandedSection = DownloadExpandedSection.PLAYLISTS },
                        sectionTestTag = "downloads_section_playlists",
                        viewAllTestTag = "downloads_playlists_view_all_header"
                    )
                }

                item(key = "dl_row_playlists") {
                    if (uiState.playlists.isEmpty()) {
                        DownloadIndicativeWideCard(
                            icon = Icons.AutoMirrored.Filled.PlaylistPlay,
                            title = stringResource(R.string.downloads_playlists_empty_title),
                            description = stringResource(R.string.downloads_playlists_empty_desc),
                            accentColor = primary,
                            secondaryColor = secondary
                        )
                    } else {
                        val previewPlaylists = remember(uiState.playlists) {
                            uiState.playlists.take(DOWNLOAD_ROW_PREVIEW_LIMIT)
                        }
                        LazyRow(
                            modifier = Modifier.fillMaxWidth(),
                            contentPadding = PaddingValues(horizontal = 16.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.Top
                        ) {
                            items(
                                items = previewPlaylists,
                                key = { "dl_row_pl_${it.playlistUrl}" }
                            ) { playlist ->
                                OfflinePlaylistCard(
                                    playlist = playlist,
                                    primary = primary,
                                    secondary = secondary,
                                    modifier = Modifier.width(268.dp),
                                    onClick = { selectedOfflinePlaylist = playlist },
                                    onDelete = { downloadViewModel.deletePlaylist(playlist.playlistUrl) }
                                )
                            }
                            item(key = "dl_expand_playlists") {
                                DownloadRowExpandCard(
                                    totalCount = uiState.playlists.size,
                                    accent = primary,
                                    secondaryAccent = secondary,
                                    cardWidth = 148.dp,
                                    cardHeight = 236.dp,
                                    testTag = "downloads_playlists_expand_button",
                                    onClick = { expandedSection = DownloadExpandedSection.PLAYLISTS }
                                )
                            }
                        }
                    }
                }
            }

            if (showPlaylists && showAudio) {
                item(key = "dl_divider_playlists") { NeonLaserDivider() }
            }

            // 4. AUDIO / CANZONI (Horizontal row, max 15, newest on left + Visualizza tutto)
            if (showAudio) {
                item(key = "dl_header_audio") {
                    DownloadCategorySectionHeader(
                        icon = Icons.Default.Headphones,
                        title = stringResource(R.string.downloads_tab_audio),
                        formatBadge = stringResource(R.string.downloads_audio_badge),
                        count = uiState.audioTracks.size,
                        accentColor = secondary,
                        showViewAll = uiState.audioTracks.isNotEmpty(),
                        onViewAll = { expandedSection = DownloadExpandedSection.AUDIO },
                        sectionTestTag = "downloads_section_audio",
                        viewAllTestTag = "downloads_audio_view_all_header"
                    )
                }

                item(key = "dl_row_audio") {
                    if (uiState.audioTracks.isEmpty()) {
                        AudioIndicativeCard(
                            title = stringResource(R.string.downloads_audio_empty_title),
                            description = stringResource(R.string.downloads_audio_empty_desc),
                            primary = primary,
                            secondary = secondary
                        )
                    } else {
                        val previewAudio = remember(uiState.audioTracks) {
                            uiState.audioTracks.take(DOWNLOAD_ROW_PREVIEW_LIMIT)
                        }
                        LazyRow(
                            modifier = Modifier.fillMaxWidth(),
                            contentPadding = PaddingValues(horizontal = 16.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.Top
                        ) {
                            items(
                                items = previewAudio,
                                key = { "dl_row_aud_${it.downloadId}" }
                            ) { entity ->
                                OfflineAudioCarouselCard(
                                    item = entity,
                                    primary = primary,
                                    secondary = secondary,
                                    onClick = {
                                        if (entity.status == DownloadStatus.COMPLETED) {
                                            val completedAudio = uiState.audioTracks.filter { it.status == DownloadStatus.COMPLETED }
                                            val queueMocks = completedAudio.map { it.toOfflineVideoMock() }
                                            val idx = completedAudio.indexOfFirst { it.downloadId == entity.downloadId }.coerceAtLeast(0)
                                            PlaybackManager.setPlaylist(
                                                newPlaylist = queueMocks,
                                                initialIndex = idx,
                                                playlistTitle = "",
                                                isPlaylistSession = false
                                            )
                                            onPlayOfflineVideo(entity.downloadId)
                                        }
                                    },
                                    onAddToPlaylist = if (entity.status == DownloadStatus.COMPLETED) {
                                        { downloadViewModel.openOfflinePlaylistPicker(entity) }
                                    } else {
                                        null
                                    },
                                    onDelete = { downloadViewModel.deleteStandaloneItem(entity.downloadId) }
                                )
                            }
                            item(key = "dl_expand_audio") {
                                DownloadRowExpandCard(
                                    totalCount = uiState.audioTracks.size,
                                    accent = secondary,
                                    secondaryAccent = primary,
                                    cardWidth = 148.dp,
                                    cardHeight = 250.dp,
                                    testTag = "downloads_audio_expand_button",
                                    onClick = { expandedSection = DownloadExpandedSection.AUDIO }
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showStorageSettings) {
        DownloadStorageSettingsDialog(
            storageMode = uiState.storageMode,
            customFolderName = uiState.customFolderName,
            onDismiss = { showStorageSettings = false },
            onSelectInternal = {
                downloadViewModel.setInternalStorage()
                showStorageSettings = false
            },
            onSelectCustomFolder = { uri ->
                downloadViewModel.setCustomFolderUri(uri)
                showStorageSettings = false
            }
        )
    }
}

@Composable
private fun DownloadsExpandedAlphanumericScreen(
    section: DownloadExpandedSection,
    shorts: List<DownloadedItemEntity>,
    videos: List<DownloadedItemEntity>,
    playlists: List<DownloadedPlaylistEntity>,
    audioTracks: List<DownloadedItemEntity>,
    bottomPadding: Dp,
    onBack: () -> Unit,
    onPlayOfflineVideo: (String) -> Unit,
    onPlayOfflineShorts: (List<VideoMock>, Int) -> Unit,
    onOpenPlaylist: (DownloadedPlaylistEntity) -> Unit,
    onAddToPlaylist: (DownloadedItemEntity) -> Unit,
    onDeleteItem: (String) -> Unit,
    onDeletePlaylist: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val primary = MaterialTheme.colorScheme.primary
    val secondary = MaterialTheme.colorScheme.secondary
    val accent = if (section == DownloadExpandedSection.SHORTS || section == DownloadExpandedSection.AUDIO) secondary else primary
    val secondaryAccent = if (accent == secondary) primary else secondary

    val sectionTitle = when (section) {
        DownloadExpandedSection.SHORTS -> stringResource(R.string.downloads_tab_shorts)
        DownloadExpandedSection.VIDEOS -> stringResource(R.string.downloads_tab_videos)
        DownloadExpandedSection.PLAYLISTS -> stringResource(R.string.downloads_tab_playlists)
        DownloadExpandedSection.AUDIO -> stringResource(R.string.downloads_tab_audio)
    }

    val itemGroups = remember(section, shorts, videos, audioTracks) {
        when (section) {
            DownloadExpandedSection.SHORTS -> groupAlphanumerically(shorts) { it.title }
            DownloadExpandedSection.VIDEOS -> groupAlphanumerically(videos) { it.title }
            DownloadExpandedSection.AUDIO -> groupAlphanumerically(audioTracks) { it.title }
            DownloadExpandedSection.PLAYLISTS -> emptyList()
        }
    }

    val playlistGroups = remember(section, playlists) {
        if (section == DownloadExpandedSection.PLAYLISTS) {
            groupAlphanumerically(playlists) { it.title }
        } else {
            emptyList()
        }
    }

    val allBucketLabels = remember(section, itemGroups, playlistGroups) {
        if (section == DownloadExpandedSection.PLAYLISTS) {
            playlistGroups.map { it.first }
        } else {
            itemGroups.map { it.first }
        }
    }

    // Track grid indices of each alphanumeric header for quick-jump scrolling
    val bucketGridIndexMap = remember(section, itemGroups, playlistGroups) {
        val map = mutableMapOf<String, Int>()
        var cursor = 0
        if (section == DownloadExpandedSection.PLAYLISTS) {
            playlistGroups.forEach { (bucket, list) ->
                map[bucket] = cursor
                cursor += 1 + list.size
            }
        } else {
            itemGroups.forEach { (bucket, list) ->
                map[bucket] = cursor
                cursor += 1 + list.size
            }
        }
        map
    }

    val gridState = rememberLazyGridState()
    val coroutineScope = rememberCoroutineScope()

    val totalCount = when (section) {
        DownloadExpandedSection.SHORTS -> shorts.size
        DownloadExpandedSection.VIDEOS -> videos.size
        DownloadExpandedSection.PLAYLISTS -> playlists.size
        DownloadExpandedSection.AUDIO -> audioTracks.size
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .testTag("downloads_expanded_screen")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            IconButton(
                onClick = onBack,
                modifier = Modifier
                    .size(48.dp)
                    .diffusedNeonCircleGlow(glowColor = accent, glowRadius = 12.dp, glowAlpha = 0.28f)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surface)
                    .border(1.dp, accent.copy(alpha = 0.6f), CircleShape)
                    .testTag("downloads_expanded_back_button")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "Indietro",
                    tint = accent
                )
            }

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = sectionTitle,
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onBackground,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "Ordine alfabetico e numerico (A–Z • 0–9) • $totalCount elementi",
                    style = MaterialTheme.typography.labelMedium,
                    color = accent.copy(alpha = 0.9f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        // Quick-Jump Alphanumeric Strip
        if (allBucketLabels.size > 1) {
            LazyRow(
                modifier = Modifier.fillMaxWidth(),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(allBucketLabels, key = { "jump_$it" }) { bucket ->
                    val pillShape = RoundedCornerShape(12.dp)
                    Box(
                        modifier = Modifier
                            .heightIn(min = 36.dp)
                            .width(38.dp)
                            .clip(pillShape)
                            .background(MaterialTheme.colorScheme.surface)
                            .border(1.dp, accent.copy(alpha = 0.55f), pillShape)
                            .clickable {
                                val targetIndex = bucketGridIndexMap[bucket] ?: 0
                                coroutineScope.launch {
                                    gridState.animateScrollToItem(targetIndex)
                                }
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = bucket,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = accent
                        )
                    }
                }
            }
        }

        NeonLaserDivider()

        LazyVerticalGrid(
            columns = GridCells.Fixed(2),
            state = gridState,
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = 14.dp,
                bottom = 24.dp + bottomPadding
            ),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            if (section == DownloadExpandedSection.PLAYLISTS) {
                playlistGroups.forEach { (bucket, groupPlaylists) ->
                    item(key = "exp_pl_hdr_$bucket", span = { GridItemSpan(2) }) {
                        AlphanumericBucketHeader(
                            bucket = bucket,
                            count = groupPlaylists.size,
                            accent = accent,
                            secondaryAccent = secondaryAccent
                        )
                    }
                    itemsIndexed(
                        items = groupPlaylists,
                        key = { _, pl -> "exp_pl_${pl.playlistUrl}" },
                        span = { _, _ -> GridItemSpan(2) }
                    ) { _, playlist ->
                        OfflinePlaylistCard(
                            playlist = playlist,
                            primary = primary,
                            secondary = secondary,
                            modifier = Modifier.fillMaxWidth(),
                            onClick = { onOpenPlaylist(playlist) },
                            onDelete = { onDeletePlaylist(playlist.playlistUrl) }
                        )
                    }
                }
            } else {
                itemGroups.forEach { (bucket, groupItems) ->
                    item(key = "exp_hdr_${section.name}_$bucket", span = { GridItemSpan(2) }) {
                        AlphanumericBucketHeader(
                            bucket = bucket,
                            count = groupItems.size,
                            accent = accent,
                            secondaryAccent = secondaryAccent
                        )
                    }
                    when (section) {
                        DownloadExpandedSection.SHORTS -> {
                            itemsIndexed(
                                items = groupItems,
                                key = { _, it -> "exp_sh_${it.downloadId}" },
                                span = { _, _ -> GridItemSpan(1) }
                            ) { _, entity ->
                                OfflineShortDownloadCard(
                                    item = entity,
                                    primary = primary,
                                    secondary = secondary,
                                    modifier = Modifier.fillMaxWidth(),
                                    onClick = {
                                        if (entity.status == DownloadStatus.COMPLETED) {
                                            val allCompleted = itemGroups
                                                .flatMap { it.second }
                                                .filter { it.status == DownloadStatus.COMPLETED }
                                            val targetIdx = allCompleted.indexOfFirst { it.downloadId == entity.downloadId }.coerceAtLeast(0)
                                            onPlayOfflineShorts(allCompleted.map { it.toOfflineVideoMock() }, targetIdx)
                                        }
                                    },
                                    onAddToPlaylist = if (entity.status == DownloadStatus.COMPLETED) {
                                        { onAddToPlaylist(entity) }
                                    } else {
                                        null
                                    },
                                    onDelete = { onDeleteItem(entity.downloadId) }
                                )
                            }
                        }
                        DownloadExpandedSection.VIDEOS -> {
                            itemsIndexed(
                                items = groupItems,
                                key = { _, it -> "exp_vid_${it.downloadId}" },
                                span = { _, _ -> GridItemSpan(2) }
                            ) { _, entity ->
                                OfflineVideoDownloadCard(
                                    item = entity,
                                    primary = primary,
                                    secondary = secondary,
                                    modifier = Modifier.fillMaxWidth(),
                                    onClick = {
                                        if (entity.status == DownloadStatus.COMPLETED) {
                                            PlaybackManager.clear()
                                            onPlayOfflineVideo(entity.downloadId)
                                        }
                                    },
                                    onAddToPlaylist = if (entity.status == DownloadStatus.COMPLETED) {
                                        { onAddToPlaylist(entity) }
                                    } else {
                                        null
                                    },
                                    onDelete = { onDeleteItem(entity.downloadId) }
                                )
                            }
                        }
                        DownloadExpandedSection.AUDIO -> {
                            itemsIndexed(
                                items = groupItems,
                                key = { _, it -> "exp_aud_${it.downloadId}" },
                                span = { _, _ -> GridItemSpan(2) }
                            ) { _, entity ->
                                OfflineAudioDownloadCard(
                                    item = entity,
                                    primary = primary,
                                    secondary = secondary,
                                    onClick = {
                                        if (entity.status == DownloadStatus.COMPLETED) {
                                            val allCompleted = itemGroups
                                                .flatMap { it.second }
                                                .filter { it.status == DownloadStatus.COMPLETED }
                                            val queueMocks = allCompleted.map { it.toOfflineVideoMock() }
                                            val idx = allCompleted.indexOfFirst { it.downloadId == entity.downloadId }.coerceAtLeast(0)
                                            PlaybackManager.setPlaylist(
                                                newPlaylist = queueMocks,
                                                initialIndex = idx,
                                                playlistTitle = "",
                                                isPlaylistSession = false
                                            )
                                            onPlayOfflineVideo(entity.downloadId)
                                        }
                                    },
                                    onAddToPlaylist = if (entity.status == DownloadStatus.COMPLETED) {
                                        { onAddToPlaylist(entity) }
                                    } else {
                                        null
                                    },
                                    onDelete = { onDeleteItem(entity.downloadId) }
                                )
                            }
                        }
                        DownloadExpandedSection.PLAYLISTS -> Unit
                    }
                }
            }
        }
    }
}

@Composable
private fun AlphanumericBucketHeader(
    bucket: String,
    count: Int,
    accent: Color,
    secondaryAccent: Color
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 6.dp, bottom = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Box(
            modifier = Modifier
                .size(36.dp)
                .diffusedNeonCircleGlow(
                    glowColor = accent,
                    glowRadius = 10.dp,
                    glowAlpha = 0.34f
                )
                .clip(RoundedCornerShape(10.dp))
                .background(MaterialTheme.colorScheme.surface)
                .border(1.2.dp, accent.copy(alpha = 0.8f), RoundedCornerShape(10.dp)),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = bucket,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.ExtraBold,
                color = accent
            )
        }

        Box(
            modifier = Modifier
                .weight(1f)
                .height(1.dp)
                .background(
                    Brush.horizontalGradient(
                        listOf(accent.copy(alpha = 0.55f), secondaryAccent.copy(alpha = 0.12f), Color.Transparent)
                    )
                )
        )

        Text(
            text = "$count",
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Bold,
            color = accent,
            modifier = Modifier
                .background(accent.copy(alpha = 0.14f), RoundedCornerShape(10.dp))
                .border(0.8.dp, accent.copy(alpha = 0.45f), RoundedCornerShape(10.dp))
                .padding(horizontal = 8.dp, vertical = 3.dp)
        )
    }
}

@Composable
private fun DownloadRowExpandCard(
    totalCount: Int,
    accent: Color,
    secondaryAccent: Color,
    cardWidth: Dp,
    cardHeight: Dp,
    testTag: String,
    onClick: () -> Unit
) {
    val cardShape = RoundedCornerShape(18.dp)
    Box(
        modifier = Modifier
            .width(cardWidth)
            .height(cardHeight)
            .diffusedNeonBoxGlow(
                startColor = accent,
                endColor = secondaryAccent,
                cornerRadius = 18.dp,
                glowRadius = 12.dp,
                glowAlpha = 0.24f,
                shadowAlpha = 0.48f
            )
            .border(
                width = 1.dp,
                brush = Brush.verticalGradient(
                    colors = listOf(accent.copy(alpha = 0.72f), secondaryAccent.copy(alpha = 0.65f))
                ),
                shape = cardShape
            )
            .clip(cardShape)
            .background(MaterialTheme.colorScheme.surface)
            .clickable(onClick = onClick)
            .padding(14.dp)
            .testTag(testTag),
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
                        glowColor = accent,
                        glowRadius = 10.dp,
                        glowAlpha = 0.3f
                    )
                    .border(1.5.dp, accent.copy(alpha = 0.78f), CircleShape)
                    .clip(CircleShape)
                    .background(accent.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                    contentDescription = stringResource(R.string.library_view_all),
                    tint = accent,
                    modifier = Modifier.size(26.dp)
                )
            }
            Text(
                text = stringResource(R.string.library_view_all),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = accent,
                textAlign = TextAlign.Center
            )
            Text(
                text = "$totalCount elementi\nA–Z • 0–9",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.72f),
                textAlign = TextAlign.Center
            )
        }
    }
}

@Composable
private fun OfflinePlaylistDetailView(
    playlist: DownloadedPlaylistEntity,
    downloadViewModel: DownloadViewModel,
    bottomPadding: Dp,
    onBack: () -> Unit,
    onPlayOfflineVideo: (String) -> Unit,
    onPlayOfflineShorts: (List<VideoMock>, Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val downloadUiState by downloadViewModel.uiState.collectAsStateWithLifecycle()
    val isOfflineCustom = playlist.playlistUrl.startsWith(OFFLINE_CUSTOM_PLAYLIST_PREFIX)
    val liveCustomSummary = remember(isOfflineCustom, downloadUiState.offlineCustomPlaylists, playlist.playlistUrl) {
        if (isOfflineCustom) {
            downloadUiState.offlineCustomPlaylists.find { it.playlistId == playlist.playlistUrl }
        } else {
            null
        }
    }
    val displayTitle = liveCustomSummary?.title ?: playlist.title
    var showRenameDialog by remember { mutableStateOf(false) }
    var renameDraft by remember { mutableStateOf("") }
    var showDeleteConfirm by remember { mutableStateOf(false) }

    val itemsFlow = remember(playlist.playlistUrl) {
        downloadViewModel.observePlaylistItems(playlist.playlistUrl)
    }
    val playlistItems by itemsFlow.collectAsStateWithLifecycle(initialValue = emptyList())
    val primary = MaterialTheme.colorScheme.primary
    val secondary = MaterialTheme.colorScheme.secondary

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .testTag("offline_playlist_detail")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            IconButton(
                onClick = onBack,
                modifier = Modifier
                    .size(48.dp)
                    .diffusedNeonCircleGlow(glowColor = primary, glowRadius = 12.dp, glowAlpha = 0.28f)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surface)
                    .border(1.dp, primary.copy(alpha = 0.6f), CircleShape)
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "Indietro",
                    tint = primary
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = displayTitle,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onBackground,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${playlist.author} • ${playlistItems.size} elementi offline",
                    style = MaterialTheme.typography.labelMedium,
                    color = primary
                )
            }
            if (isOfflineCustom) {
                IconButton(
                    onClick = {
                        renameDraft = displayTitle
                        showRenameDialog = true
                    },
                    modifier = Modifier
                        .size(48.dp)
                        .diffusedNeonCircleGlow(glowColor = primary, glowRadius = 10.dp, glowAlpha = 0.24f)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.surface)
                        .border(1.dp, primary.copy(alpha = 0.55f), CircleShape)
                        .testTag("offline_playlist_rename_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.Edit,
                        contentDescription = stringResource(R.string.playlist_rename_action),
                        tint = primary
                    )
                }
                IconButton(
                    onClick = { showDeleteConfirm = true },
                    modifier = Modifier
                        .size(48.dp)
                        .diffusedNeonCircleGlow(glowColor = MaterialTheme.colorScheme.error, glowRadius = 10.dp, glowAlpha = 0.22f)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.surface)
                        .border(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.55f), CircleShape)
                        .testTag("offline_playlist_delete_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.DeleteOutline,
                        contentDescription = stringResource(R.string.playlist_delete_action),
                        tint = MaterialTheme.colorScheme.error
                    )
                }
            } else if (playlist.playlistUrl.isNotBlank() && !playlist.playlistUrl.startsWith("offline://")) {
                IconButton(
                    onClick = { ShareUtils.shareContent(context, url = playlist.playlistUrl, title = displayTitle) },
                    modifier = Modifier
                        .size(48.dp)
                        .diffusedNeonCircleGlow(glowColor = primary, glowRadius = 10.dp, glowAlpha = 0.24f)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.surface)
                        .border(1.dp, primary.copy(alpha = 0.55f), CircleShape)
                        .testTag("offline_playlist_share_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.Share,
                        contentDescription = stringResource(R.string.share_playlist),
                        tint = primary
                    )
                }
            }
        }

        NeonLaserDivider()

        val completedItems = remember(playlistItems) {
            playlistItems.filter { it.status == DownloadStatus.COMPLETED }
        }
        val regularItems = remember(playlistItems) {
            playlistItems.filter { !it.isShort || it.isAudioOnly }
        }
        val shortItems = remember(playlistItems) {
            playlistItems.filter { it.isShort && !it.isAudioOnly }
        }

        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            contentPadding = PaddingValues(top = 12.dp, bottom = 24.dp + bottomPadding),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (completedItems.isNotEmpty()) {
                item(key = "pl_play_all") {
                    val ctaShape = RoundedCornerShape(18.dp)
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 6.dp)
                            .diffusedNeonBoxGlow(startColor = primary, endColor = secondary, cornerRadius = 18.dp)
                            .clip(ctaShape)
                            .background(Brush.horizontalGradient(listOf(primary, secondary)))
                            .clickable {
                                val first = completedItems.first()
                                if (first.isShort && !first.isAudioOnly) {
                                    val shorts = completedItems.filter { it.isShort && !it.isAudioOnly }
                                    onPlayOfflineShorts(shorts.map { it.toOfflineVideoMock() }, 0)
                                } else {
                                    val nonShorts = completedItems.filter { !it.isShort || it.isAudioOnly }
                                    PlaybackManager.setPlaylist(
                                        newPlaylist = nonShorts.map { it.toOfflineVideoMock() },
                                        initialIndex = 0,
                                        playlistTitle = displayTitle,
                                        isPlaylistSession = true
                                    )
                                    onPlayOfflineVideo(first.downloadId)
                                }
                            }
                            .padding(vertical = 12.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.PlayArrow,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onPrimary
                            )
                            Text(
                                text = "Riproduci Playlist Offline",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onPrimary
                            )
                        }
                    }
                }
            }

            if (isOfflineCustom && playlistItems.isEmpty()) {
                item(key = "pl_custom_empty") {
                    Text(
                        text = "Questa playlist offline è vuota. Aggiungi video, audio o Shorts dai tuoi Contenuti Scaricati.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.72f),
                        textAlign = TextAlign.Center,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 24.dp, vertical = 28.dp)
                    )
                }
            }

            if (regularItems.isNotEmpty()) {
                itemsIndexed(
                    items = regularItems,
                    key = { _, it -> "pl_reg_${it.downloadId}" }
                ) { _, item ->
                    val removeAction: (() -> Unit)? = if (isOfflineCustom) {
                        { downloadViewModel.removeItemFromOfflineCustomPlaylist(playlist.playlistUrl, item.downloadId) }
                    } else {
                        null
                    }
                    val addToPlaylistAction: (() -> Unit)? = if (item.status == DownloadStatus.COMPLETED) {
                        { downloadViewModel.openOfflinePlaylistPicker(item) }
                    } else {
                        null
                    }
                    val removeCd = stringResource(R.string.playlist_picker_remove)
                    Box(modifier = Modifier.padding(horizontal = 16.dp)) {
                        if (item.isAudioOnly) {
                            OfflineAudioDownloadCard(
                                item = item,
                                primary = primary,
                                secondary = secondary,
                                onClick = {
                                    if (item.status == DownloadStatus.COMPLETED) {
                                        val queue = regularItems.filter { it.status == DownloadStatus.COMPLETED }
                                        val idx = queue.indexOfFirst { it.downloadId == item.downloadId }.coerceAtLeast(0)
                                        PlaybackManager.setPlaylist(
                                            newPlaylist = queue.map { it.toOfflineVideoMock() },
                                            initialIndex = idx,
                                            playlistTitle = displayTitle,
                                            isPlaylistSession = true
                                        )
                                        onPlayOfflineVideo(item.downloadId)
                                    }
                                },
                                onAddToPlaylist = addToPlaylistAction,
                                onDelete = removeAction,
                                deleteContentDescription = removeCd
                            )
                        } else {
                            OfflineVideoDownloadCard(
                                item = item,
                                primary = primary,
                                secondary = secondary,
                                modifier = Modifier.fillMaxWidth(),
                                onClick = {
                                    if (item.status == DownloadStatus.COMPLETED) {
                                        val queue = regularItems.filter { it.status == DownloadStatus.COMPLETED }
                                        val idx = queue.indexOfFirst { it.downloadId == item.downloadId }.coerceAtLeast(0)
                                        PlaybackManager.setPlaylist(
                                            newPlaylist = queue.map { it.toOfflineVideoMock() },
                                            initialIndex = idx,
                                            playlistTitle = displayTitle,
                                            isPlaylistSession = true
                                        )
                                        onPlayOfflineVideo(item.downloadId)
                                    }
                                },
                                onAddToPlaylist = addToPlaylistAction,
                                onDelete = removeAction,
                                deleteContentDescription = removeCd
                            )
                        }
                    }
                }
            }

            if (shortItems.isNotEmpty()) {
                val shortRows = shortItems.chunked(2)
                itemsIndexed(
                    items = shortRows,
                    key = { idx, pair -> "pl_short_row_${pair.first().downloadId}_$idx" }
                ) { _, pair ->
                    val removeCd = stringResource(R.string.playlist_picker_remove)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        pair.forEach { entity ->
                            OfflineShortDownloadCard(
                                item = entity,
                                primary = primary,
                                secondary = secondary,
                                modifier = Modifier.weight(1f),
                                onClick = {
                                    if (entity.status == DownloadStatus.COMPLETED) {
                                        val completedShorts = shortItems.filter { it.status == DownloadStatus.COMPLETED }
                                        val targetIdx = completedShorts.indexOfFirst { it.downloadId == entity.downloadId }.coerceAtLeast(0)
                                        onPlayOfflineShorts(completedShorts.map { it.toOfflineVideoMock() }, targetIdx)
                                    }
                                },
                                onAddToPlaylist = if (entity.status == DownloadStatus.COMPLETED) {
                                    { downloadViewModel.openOfflinePlaylistPicker(entity) }
                                } else {
                                    null
                                },
                                onDelete = if (isOfflineCustom) {
                                    { downloadViewModel.removeItemFromOfflineCustomPlaylist(playlist.playlistUrl, entity.downloadId) }
                                } else {
                                    null
                                },
                                deleteContentDescription = removeCd
                            )
                        }
                        if (pair.size == 1) {
                            Spacer(modifier = Modifier.weight(1f))
                        }
                    }
                }
            }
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
                        .testTag("offline_playlist_rename_input")
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val trimmed = renameDraft.trim()
                        if (trimmed.isNotEmpty()) {
                            downloadViewModel.renameOfflineCustomPlaylist(playlist.playlistUrl, trimmed)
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
                Text(text = stringResource(R.string.playlist_delete_confirm_desc, displayTitle))
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDeleteConfirm = false
                        downloadViewModel.deletePlaylist(playlist.playlistUrl)
                        onBack()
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
private fun OfflineShortDownloadCard(
    item: DownloadedItemEntity,
    primary: Color,
    secondary: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
    onAddToPlaylist: (() -> Unit)? = null,
    onDelete: (() -> Unit)?,
    deleteContentDescription: String = "Elimina download"
) {
    val cardShape = RoundedCornerShape(18.dp)
    Box(
        modifier = modifier
            .aspectRatio(9f / 14f)
            .diffusedNeonBoxGlow(
                startColor = secondary,
                endColor = primary,
                cornerRadius = 18.dp,
                glowRadius = 12.dp,
                glowAlpha = 0.24f,
                shadowAlpha = 0.5f
            )
            .clip(cardShape)
            .background(MaterialTheme.colorScheme.surface)
            .border(1.dp, secondary.copy(alpha = 0.55f), cardShape)
            .clickable(onClick = onClick)
    ) {
        if (!item.thumbnailUri.isNullOrBlank()) {
            AsyncImage(
                model = item.thumbnailUri,
                contentDescription = item.title,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop
            )
        }

        Row(
            modifier = Modifier
                .align(Alignment.TopStart)
                .fillMaxWidth()
                .padding(8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Top
        ) {
            Row(
                modifier = Modifier
                    .weight(1f, fill = false)
                    .background(Color.Black.copy(alpha = 0.72f), RoundedCornerShape(8.dp))
                    .border(0.8.dp, secondary.copy(alpha = 0.7f), RoundedCornerShape(8.dp))
                    .padding(horizontal = 6.dp, vertical = 3.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Bolt,
                    contentDescription = null,
                    tint = secondary,
                    modifier = Modifier.size(12.dp)
                )
                Text(
                    text = item.videoQualityLabel.ifBlank { "SHORTS" }.substringBefore(" •"),
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Column(
                horizontalAlignment = Alignment.End,
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (onDelete != null) {
                    IconButton(
                        onClick = onDelete,
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(Color.Black.copy(alpha = 0.68f))
                    ) {
                        Icon(
                            imageVector = Icons.Default.DeleteOutline,
                            contentDescription = deleteContentDescription,
                            tint = Color.White,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
                if (onAddToPlaylist != null) {
                    IconButton(
                        onClick = onAddToPlaylist,
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(Color.Black.copy(alpha = 0.68f))
                            .border(0.8.dp, secondary.copy(alpha = 0.65f), CircleShape)
                            .testTag("offline_add_to_playlist_button")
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

        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .background(
                    Brush.verticalGradient(
                        listOf(Color.Transparent, Color.Black.copy(alpha = 0.75f), Color.Black.copy(alpha = 0.94f))
                    )
                )
                .padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = item.title,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = Color.White,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = item.author,
                style = MaterialTheme.typography.labelSmall,
                color = Color.White.copy(alpha = 0.78f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (item.status == DownloadStatus.DOWNLOADING || item.status == DownloadStatus.QUEUED) {
                LinearProgressIndicator(
                    progress = { item.progress },
                    modifier = Modifier.fillMaxWidth().height(3.dp).clip(RoundedCornerShape(2.dp)),
                    color = secondary,
                    trackColor = Color.White.copy(alpha = 0.2f)
                )
            } else if (item.status == DownloadStatus.FAILED) {
                Text(
                    text = "Errore download",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.error
                )
            }
        }
    }
}

@Composable
private fun OfflineVideoDownloadCard(
    item: DownloadedItemEntity,
    primary: Color,
    secondary: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
    onAddToPlaylist: (() -> Unit)? = null,
    onDelete: (() -> Unit)?,
    deleteContentDescription: String = "Elimina video"
) {
    val shape = RoundedCornerShape(18.dp)
    Column(
        modifier = modifier
            .diffusedNeonBoxGlow(
                startColor = primary,
                endColor = secondary,
                cornerRadius = 18.dp,
                glowRadius = 12.dp,
                glowAlpha = 0.2f,
                shadowAlpha = 0.48f
            )
            .clip(shape)
            .background(MaterialTheme.colorScheme.surface)
            .border(1.dp, primary.copy(alpha = 0.48f), shape)
            .clickable(onClick = onClick)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
                .background(MaterialTheme.colorScheme.background)
        ) {
            if (!item.thumbnailUri.isNullOrBlank()) {
                AsyncImage(
                    model = item.thumbnailUri,
                    contentDescription = item.title,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop
                )
            }

            Row(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(10.dp)
                    .background(Color.Black.copy(alpha = 0.74f), RoundedCornerShape(8.dp))
                    .border(0.8.dp, primary.copy(alpha = 0.65f), RoundedCornerShape(8.dp))
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = "${item.videoQualityLabel.ifBlank { "Offline" }} • ${item.dubbingLabel.ifBlank { "Originale" }}",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = primary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (item.duration.isNotBlank()) {
                Text(
                    text = item.duration,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(8.dp)
                        .background(Color.Black.copy(alpha = 0.8f), RoundedCornerShape(6.dp))
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                )
            }
        }

        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (!item.avatarUri.isNullOrBlank()) {
                    AsyncImage(
                        model = item.avatarUri,
                        contentDescription = item.author,
                        modifier = Modifier.size(34.dp).clip(CircleShape),
                        contentScale = ContentScale.Crop
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(primary.copy(alpha = 0.2f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = item.author.take(1).uppercase(),
                            color = primary,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = item.title,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    val sizeText = if (item.bytesDownloaded > 0L) " • ${formatBytes(item.bytesDownloaded)}" else ""
                    Text(
                        text = "${item.author}$sizeText",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.72f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                if (onAddToPlaylist != null) {
                    IconButton(
                        onClick = onAddToPlaylist,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("offline_add_to_playlist_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.PlaylistAdd,
                            contentDescription = stringResource(R.string.add_to_playlist_cd),
                            tint = primary,
                            modifier = Modifier.size(21.dp)
                        )
                    }
                }

                if (onDelete != null) {
                    IconButton(onClick = onDelete, modifier = Modifier.size(48.dp)) {
                        Icon(
                            imageVector = Icons.Default.DeleteOutline,
                            contentDescription = deleteContentDescription,
                            tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f),
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }

            DownloadProgressFooter(item = item, accent = primary)
        }
    }
}

@Composable
private fun OfflinePlaylistCard(
    playlist: DownloadedPlaylistEntity,
    primary: Color,
    secondary: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
    onDelete: () -> Unit
) {
    val shape = RoundedCornerShape(18.dp)
    Column(
        modifier = modifier
            .diffusedNeonBoxGlow(
                startColor = primary,
                endColor = secondary,
                cornerRadius = 18.dp,
                glowRadius = 13.dp,
                glowAlpha = 0.22f,
                shadowAlpha = 0.5f
            )
            .clip(shape)
            .background(MaterialTheme.colorScheme.surface)
            .border(1.dp, primary.copy(alpha = 0.55f), shape)
            .clickable(onClick = onClick)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
                .background(MaterialTheme.colorScheme.background)
        ) {
            if (!playlist.thumbnailUri.isNullOrBlank()) {
                AsyncImage(
                    model = playlist.thumbnailUri,
                    contentDescription = playlist.title,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop
                )
            }
            Box(
                modifier = Modifier
                    .fillMaxHeight()
                    .fillMaxWidth(0.38f)
                    .align(Alignment.CenterStart)
                    .background(
                        Brush.horizontalGradient(
                            listOf(MaterialTheme.colorScheme.background.copy(alpha = 0.92f), Color.Transparent)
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
                    imageVector = Icons.AutoMirrored.Filled.PlaylistPlay,
                    contentDescription = "Playlist",
                    tint = Color.White,
                    modifier = Modifier.size(30.dp)
                )
                Text(
                    text = "${playlist.completedCount}/${playlist.totalCount}",
                    color = Color.White,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
            }
        }

        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = playlist.title,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${playlist.author} • ${playlist.targetVideoQuality} • ${playlist.preferredDubbing}",
                        style = MaterialTheme.typography.labelSmall,
                        color = primary.copy(alpha = 0.9f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                IconButton(onClick = onDelete, modifier = Modifier.size(40.dp)) {
                    Icon(
                        imageVector = Icons.Default.DeleteOutline,
                        contentDescription = "Elimina playlist",
                        tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f),
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            if (playlist.status == DownloadStatus.DOWNLOADING) {
                LinearProgressIndicator(
                    progress = { playlist.progress },
                    modifier = Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(2.dp)),
                    color = primary,
                    trackColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.14f)
                )
                Text(
                    text = "Scaricamento playlist: ${playlist.completedCount}/${playlist.totalCount}...",
                    style = MaterialTheme.typography.labelSmall,
                    color = primary
                )
            } else if (playlist.status == DownloadStatus.FAILED) {
                Text(
                    text = playlist.errorMessage ?: "Errore playlist",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.error,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun OfflineAudioCarouselCard(
    item: DownloadedItemEntity,
    primary: Color,
    secondary: Color,
    onClick: () -> Unit,
    onAddToPlaylist: (() -> Unit)? = null,
    onDelete: () -> Unit
) {
    val shape = RoundedCornerShape(18.dp)
    Column(
        modifier = Modifier
            .width(184.dp)
            .diffusedNeonBoxGlow(
                startColor = secondary,
                endColor = primary,
                cornerRadius = 18.dp,
                glowRadius = 12.dp,
                glowAlpha = 0.24f,
                shadowAlpha = 0.5f
            )
            .clip(shape)
            .background(MaterialTheme.colorScheme.surface)
            .border(
                width = 1.dp,
                brush = Brush.verticalGradient(listOf(secondary.copy(alpha = 0.7f), primary.copy(alpha = 0.35f))),
                shape = shape
            )
            .clickable(onClick = onClick)
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(130.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(MaterialTheme.colorScheme.background)
                .border(0.8.dp, secondary.copy(alpha = 0.5f), RoundedCornerShape(12.dp)),
            contentAlignment = Alignment.Center
        ) {
            if (!item.thumbnailUri.isNullOrBlank()) {
                AsyncImage(
                    model = item.thumbnailUri,
                    contentDescription = item.title,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop
                )
            } else {
                Icon(
                    imageVector = Icons.Default.MusicNote,
                    contentDescription = null,
                    tint = secondary,
                    modifier = Modifier.size(36.dp)
                )
            }

            if (onAddToPlaylist != null) {
                IconButton(
                    onClick = onAddToPlaylist,
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(6.dp)
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.68f))
                        .border(0.8.dp, secondary.copy(alpha = 0.65f), CircleShape)
                        .testTag("offline_add_to_playlist_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.PlaylistAdd,
                        contentDescription = stringResource(R.string.add_to_playlist_cd),
                        tint = Color.White,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            IconButton(
                onClick = onDelete,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(6.dp)
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.65f))
            ) {
                Icon(
                    imageVector = Icons.Default.DeleteOutline,
                    contentDescription = "Elimina brano",
                    tint = Color.White,
                    modifier = Modifier.size(18.dp)
                )
            }

            Row(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(6.dp)
                    .background(Color.Black.copy(alpha = 0.75f), RoundedCornerShape(8.dp))
                    .padding(horizontal = 6.dp, vertical = 3.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.GraphicEq,
                    contentDescription = null,
                    tint = secondary,
                    modifier = Modifier.size(12.dp)
                )
                Text(
                    text = item.duration.ifBlank { "AUDIO" },
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = Color.White
                )
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = item.title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            val sizePart = if (item.bytesDownloaded > 0L) " • ${formatBytes(item.bytesDownloaded)}" else ""
            Text(
                text = "${item.author}$sizePart",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.72f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = item.dubbingLabel.ifBlank { "Originale" },
                style = MaterialTheme.typography.labelSmall,
                color = secondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        DownloadProgressFooter(item = item, accent = secondary)
    }
}

@Composable
private fun OfflineAudioDownloadCard(
    item: DownloadedItemEntity,
    primary: Color,
    secondary: Color,
    onClick: () -> Unit,
    onAddToPlaylist: (() -> Unit)? = null,
    onDelete: (() -> Unit)?,
    deleteContentDescription: String = "Elimina brano"
) {
    val shape = RoundedCornerShape(18.dp)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .diffusedNeonBoxGlow(
                startColor = secondary,
                endColor = primary,
                cornerRadius = 18.dp,
                glowRadius = 14.dp,
                glowAlpha = 0.24f,
                shadowAlpha = 0.5f
            )
            .clip(shape)
            .background(MaterialTheme.colorScheme.surface)
            .border(
                width = 1.dp,
                brush = Brush.horizontalGradient(listOf(secondary.copy(alpha = 0.7f), primary.copy(alpha = 0.4f))),
                shape = shape
            )
            .clickable(onClick = onClick)
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(64.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(MaterialTheme.colorScheme.background)
                    .border(1.dp, secondary.copy(alpha = 0.6f), RoundedCornerShape(14.dp)),
                contentAlignment = Alignment.Center
            ) {
                if (!item.thumbnailUri.isNullOrBlank()) {
                    AsyncImage(
                        model = item.thumbnailUri,
                        contentDescription = item.title,
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Crop
                    )
                } else {
                    Icon(
                        imageVector = Icons.Default.MusicNote,
                        contentDescription = null,
                        tint = secondary,
                        modifier = Modifier.size(28.dp)
                    )
                }
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.GraphicEq,
                        contentDescription = null,
                        tint = secondary,
                        modifier = Modifier.size(15.dp)
                    )
                    Text(
                        text = item.title,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                val durPart = if (item.duration.isNotBlank()) " • ${item.duration}" else ""
                val sizePart = if (item.bytesDownloaded > 0L) " • ${formatBytes(item.bytesDownloaded)}" else ""
                Text(
                    text = "${item.author}$durPart$sizePart",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.74f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${item.audioQualityLabel} • ${item.dubbingLabel}",
                    style = MaterialTheme.typography.labelSmall,
                    color = secondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (onAddToPlaylist != null) {
                IconButton(
                    onClick = onAddToPlaylist,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("offline_add_to_playlist_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.PlaylistAdd,
                        contentDescription = stringResource(R.string.add_to_playlist_cd),
                        tint = secondary,
                        modifier = Modifier.size(21.dp)
                    )
                }
            }

            if (onDelete != null) {
                IconButton(onClick = onDelete, modifier = Modifier.size(48.dp)) {
                    Icon(
                        imageVector = Icons.Default.DeleteOutline,
                        contentDescription = deleteContentDescription,
                        tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
                    )
                }
            }
        }

        DownloadProgressFooter(item = item, accent = secondary)
    }
}

@Composable
private fun DownloadProgressFooter(
    item: DownloadedItemEntity,
    accent: Color
) {
    when (item.status) {
        DownloadStatus.DOWNLOADING, DownloadStatus.QUEUED -> {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                LinearProgressIndicator(
                    progress = { item.progress },
                    modifier = Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(2.dp)),
                    color = accent,
                    trackColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.14f)
                )
                val pct = (item.progress * 100).toInt().coerceIn(0, 100)
                val bytesLabel = if (item.totalBytes > 0L) {
                    "${formatBytes(item.bytesDownloaded)} / ${formatBytes(item.totalBytes)}"
                } else {
                    formatBytes(item.bytesDownloaded)
                }
                Text(
                    text = "Scaricamento ($pct%) • $bytesLabel",
                    style = MaterialTheme.typography.labelSmall,
                    color = accent,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        DownloadStatus.FAILED -> {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.ErrorOutline,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.error,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = item.errorMessage ?: "Download non riuscito",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.error,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

private fun formatBytes(bytes: Long): String {
    if (bytes <= 0L) return "0 MB"
    val mb = bytes / (1024.0 * 1024.0)
    return if (mb >= 1024.0) {
        String.format(Locale.US, "%.2f GB", mb / 1024.0)
    } else {
        String.format(Locale.US, "%.1f MB", mb)
    }
}

private fun <T> groupAlphanumerically(
    items: List<T>,
    titleSelector: (T) -> String
): List<Pair<String, List<T>>> {
    if (items.isEmpty()) return emptyList()
    val grouped = items.groupBy { item -> firstAlphanumericBucket(titleSelector(item)) }
    val orderedBuckets = grouped.keys.sortedWith(
        compareBy<String>(
            { key ->
                val ch = key.firstOrNull() ?: '#'
                when {
                    ch in 'A'..'Z' -> 0
                    ch in '0'..'9' -> 1
                    else -> 2
                }
            },
            { it }
        )
    )
    return orderedBuckets.map { bucket ->
        val sortedItems = grouped[bucket].orEmpty().sortedWith { a, b ->
            compareAlphanumericNatural(titleSelector(a), titleSelector(b))
        }
        bucket to sortedItems
    }
}

private fun firstAlphanumericBucket(title: String): String {
    val normalized = Normalizer.normalize(title.trim(), Normalizer.Form.NFD)
        .replace(Regex("\\p{InCombiningDiacriticalMarks}+"), "")
    val firstChar = normalized.firstOrNull { it.isLetterOrDigit() }?.uppercaseChar()
    return when {
        firstChar == null -> "#"
        firstChar in 'A'..'Z' -> firstChar.toString()
        firstChar in '0'..'9' -> firstChar.toString()
        else -> "#"
    }
}

private fun compareAlphanumericNatural(a: String, b: String): Int {
    val normA = Normalizer.normalize(a.trim(), Normalizer.Form.NFD)
        .replace(Regex("\\p{InCombiningDiacriticalMarks}+"), "")
        .lowercase(Locale.ROOT)
    val normB = Normalizer.normalize(b.trim(), Normalizer.Form.NFD)
        .replace(Regex("\\p{InCombiningDiacriticalMarks}+"), "")
        .lowercase(Locale.ROOT)
    var i = 0
    var j = 0
    while (i < normA.length && j < normB.length) {
        val ca = normA[i]
        val cb = normB[j]
        if (ca.isDigit() && cb.isDigit()) {
            var numA = 0L
            while (i < normA.length && normA[i].isDigit()) {
                numA = (numA * 10 + (normA[i] - '0')).coerceAtMost(Long.MAX_VALUE / 10)
                i++
            }
            var numB = 0L
            while (j < normB.length && normB[j].isDigit()) {
                numB = (numB * 10 + (normB[j] - '0')).coerceAtMost(Long.MAX_VALUE / 10)
                j++
            }
            if (numA != numB) return numA.compareTo(numB)
        } else {
            if (ca != cb) return ca.compareTo(cb)
            i++
            j++
        }
    }
    return normA.length.compareTo(normB.length)
}

@Composable
private fun DownloadCategorySectionHeader(
    icon: ImageVector,
    title: String,
    formatBadge: String,
    count: Int,
    accentColor: Color,
    showViewAll: Boolean,
    onViewAll: () -> Unit,
    sectionTestTag: String,
    viewAllTestTag: String
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp)
            .testTag(sectionTestTag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.weight(1f)
        ) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .diffusedNeonCircleGlow(
                        glowColor = accentColor,
                        glowRadius = 12.dp,
                        glowAlpha = 0.34f,
                        shadowAlpha = 0.45f
                    )
                    .border(1.dp, accentColor.copy(alpha = 0.65f), CircleShape)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surface),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = title,
                    tint = accentColor,
                    modifier = Modifier.size(19.dp)
                )
            }

            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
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
                            color = accentColor,
                            modifier = Modifier
                                .background(accentColor.copy(alpha = 0.14f), RoundedCornerShape(10.dp))
                                .border(0.8.dp, accentColor.copy(alpha = 0.45f), RoundedCornerShape(10.dp))
                                .padding(horizontal = 8.dp, vertical = 2.dp)
                        )
                    }
                }
                Text(
                    text = formatBadge,
                    style = MaterialTheme.typography.labelSmall,
                    color = accentColor.copy(alpha = 0.85f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        if (showViewAll) {
            val pillShape = RoundedCornerShape(20.dp)
            Row(
                modifier = Modifier
                    .heightIn(min = 44.dp)
                    .clip(pillShape)
                    .background(MaterialTheme.colorScheme.surface, pillShape)
                    .border(1.dp, accentColor.copy(alpha = 0.55f), pillShape)
                    .clickable(onClick = onViewAll)
                    .padding(horizontal = 12.dp, vertical = 8.dp)
                    .testTag(viewAllTestTag),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = stringResource(R.string.library_view_all),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = accentColor
                )
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                    contentDescription = stringResource(R.string.library_view_all),
                    tint = accentColor,
                    modifier = Modifier.size(15.dp)
                )
            }
        }
    }
}

@Composable
private fun ShortsIndicativeSlotCard(
    title: String,
    subtitle: String,
    primary: Color,
    secondary: Color,
    modifier: Modifier = Modifier
) {
    val cardShape = RoundedCornerShape(18.dp)
    Column(
        modifier = modifier
            .height(210.dp)
            .diffusedNeonBoxGlow(
                startColor = secondary,
                endColor = primary,
                cornerRadius = 18.dp,
                glowRadius = 14.dp,
                glowAlpha = 0.24f,
                shadowAlpha = 0.52f,
                shadowOffsetY = 5.dp
            )
            .clip(cardShape)
            .background(MaterialTheme.colorScheme.surface)
            .drawBehind {
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            secondary.copy(alpha = 0.22f),
                            secondary.copy(alpha = 0.06f),
                            Color.Transparent
                        ),
                        center = Offset(size.width * 0.82f, size.height * 0.15f),
                        radius = size.maxDimension * 0.85f
                    )
                )
            }
            .border(
                width = 1.dp,
                brush = Brush.verticalGradient(
                    colors = listOf(
                        secondary.copy(alpha = 0.65f),
                        primary.copy(alpha = 0.28f)
                    )
                ),
                shape = cardShape
            )
            .padding(14.dp),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End
        ) {
            Row(
                modifier = Modifier
                    .background(Color.Black.copy(alpha = 0.72f), RoundedCornerShape(8.dp))
                    .border(0.8.dp, secondary.copy(alpha = 0.7f), RoundedCornerShape(8.dp))
                    .padding(horizontal = 7.dp, vertical = 3.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Bolt,
                    contentDescription = null,
                    tint = secondary,
                    modifier = Modifier.size(12.dp)
                )
                Text(
                    text = stringResource(R.string.short_badge),
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = Color.White
                )
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.74f),
                maxLines = 4,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun ShortsIndicativeGhostCard(
    accentColor: Color,
    secondaryColor: Color,
    modifier: Modifier = Modifier
) {
    val cardShape = RoundedCornerShape(18.dp)
    Box(
        modifier = modifier
            .height(210.dp)
            .diffusedNeonBoxGlow(
                startColor = accentColor,
                endColor = secondaryColor,
                cornerRadius = 18.dp,
                glowRadius = 12.dp,
                glowAlpha = 0.14f,
                shadowAlpha = 0.42f,
                shadowOffsetY = 4.dp
            )
            .clip(cardShape)
            .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.72f))
            .border(1.dp, accentColor.copy(alpha = 0.30f), cardShape)
            .padding(14.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .diffusedNeonCircleGlow(
                        glowColor = accentColor,
                        glowRadius = 12.dp,
                        glowAlpha = 0.28f,
                        shadowAlpha = 0.35f
                    )
                    .border(1.dp, accentColor.copy(alpha = 0.5f), CircleShape)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surface),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.Bolt,
                    contentDescription = null,
                    tint = accentColor.copy(alpha = 0.9f),
                    modifier = Modifier.size(22.dp)
                )
            }
            Text(
                text = "2° slot Shorts",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.62f)
            )
        }
    }
}

@Composable
private fun DownloadIndicativeWideCard(
    icon: ImageVector,
    title: String,
    description: String,
    accentColor: Color,
    secondaryColor: Color
) {
    val shape = RoundedCornerShape(18.dp)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp)
            .diffusedNeonBoxGlow(
                startColor = accentColor,
                endColor = secondaryColor,
                cornerRadius = 18.dp,
                glowRadius = 14.dp,
                glowAlpha = 0.22f,
                shadowAlpha = 0.5f,
                shadowOffsetY = 5.dp
            )
            .clip(shape)
            .background(MaterialTheme.colorScheme.surface)
            .drawBehind {
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            accentColor.copy(alpha = 0.18f),
                            accentColor.copy(alpha = 0.05f),
                            Color.Transparent
                        ),
                        center = Offset(size.width * 0.14f, size.height * 0.5f),
                        radius = size.width * 0.55f
                    )
                )
            }
            .border(
                width = 1.dp,
                brush = Brush.horizontalGradient(
                    colors = listOf(
                        accentColor.copy(alpha = 0.6f),
                        secondaryColor.copy(alpha = 0.28f)
                    )
                ),
                shape = shape
            )
            .padding(16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Box(
            modifier = Modifier
                .size(54.dp)
                .diffusedNeonCircleGlow(
                    glowColor = accentColor,
                    glowRadius = 12.dp,
                    glowAlpha = 0.34f,
                    shadowAlpha = 0.45f
                )
                .border(1.dp, accentColor.copy(alpha = 0.65f), RoundedCornerShape(14.dp))
                .clip(RoundedCornerShape(14.dp))
                .background(MaterialTheme.colorScheme.background.copy(alpha = 0.65f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = accentColor,
                modifier = Modifier.size(28.dp)
            )
        }

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.72f)
            )
        }
    }
}

@Composable
private fun AudioIndicativeCard(
    title: String,
    description: String,
    primary: Color,
    secondary: Color
) {
    val shape = RoundedCornerShape(18.dp)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp)
            .diffusedNeonBoxGlow(
                startColor = secondary,
                endColor = primary,
                cornerRadius = 18.dp,
                glowRadius = 15.dp,
                glowAlpha = 0.26f,
                shadowAlpha = 0.52f,
                shadowOffsetY = 5.dp
            )
            .clip(shape)
            .background(MaterialTheme.colorScheme.surface)
            .drawBehind {
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            secondary.copy(alpha = 0.22f),
                            secondary.copy(alpha = 0.06f),
                            Color.Transparent
                        ),
                        center = Offset(size.width * 0.14f, size.height * 0.5f),
                        radius = size.width * 0.62f
                    )
                )
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            primary.copy(alpha = 0.12f),
                            Color.Transparent
                        ),
                        center = Offset(size.width * 0.90f, size.height * 0.5f),
                        radius = size.width * 0.42f
                    )
                )
            }
            .border(
                width = 1.dp,
                brush = Brush.horizontalGradient(
                    colors = listOf(
                        secondary.copy(alpha = 0.72f),
                        primary.copy(alpha = 0.42f)
                    )
                ),
                shape = shape
            )
            .padding(16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Box(
            modifier = Modifier
                .size(54.dp)
                .diffusedNeonCircleGlow(
                    glowColor = secondary,
                    glowRadius = 14.dp,
                    glowAlpha = 0.4f,
                    shadowAlpha = 0.45f
                )
                .border(1.dp, secondary.copy(alpha = 0.75f), CircleShape)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.background.copy(alpha = 0.6f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Default.MusicNote,
                contentDescription = null,
                tint = secondary,
                modifier = Modifier.size(28.dp)
            )
        }

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f, fill = false)
                )
                Icon(
                    imageVector = Icons.Default.GraphicEq,
                    contentDescription = null,
                    tint = secondary,
                    modifier = Modifier.size(16.dp)
                )
            }
            Text(
                text = description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.75f)
            )
        }
    }
}

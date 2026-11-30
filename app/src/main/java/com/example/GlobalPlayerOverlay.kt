package com.example
import androidx.compose.foundation.gestures.detectTapGestures
import org.schabi.newpipe.extractor.stream.StreamInfoItem
import org.schabi.newpipe.extractor.playlist.PlaylistInfoItem
import org.schabi.newpipe.extractor.comments.CommentsInfoItem
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.ui.zIndex
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.graphics.Brush
import androidx.compose.foundation.layout.PaddingValues

import android.net.Uri
import android.content.res.Configuration
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.FastForward
import androidx.compose.material.icons.filled.FastRewind
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.FullscreenExit
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.foundation.border
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.Subtitles
import androidx.compose.material.icons.filled.SubtitlesOff
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.sp
import com.example.subtitles.SpeedOptionSection
import com.example.subtitles.SubtitleExtractor
import com.example.subtitles.AutoTranslateOptionSection
import com.example.subtitles.SubtitlesOptionSection
import kotlinx.coroutines.launch
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.*
import androidx.compose.runtime.*
import kotlinx.coroutines.delay
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.PlayerView
import com.example.player.PlaybackNotificationBridge
import com.example.player.rememberManagedMediaController
import com.example.ui.diffusedNeonBoxGlow
import com.example.ui.diffusedNeonCircleGlow
import com.example.ui.neonRimBrush
import com.example.ui.neonSurfaceSheen
import com.example.viewmodel.PlayerViewModel
import com.example.viewmodel.PlayerState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ThumbUp
import androidx.compose.material.icons.filled.PlaylistPlay
import androidx.compose.material.icons.automirrored.filled.PlaylistAdd
import androidx.compose.material.icons.automirrored.filled.PlaylistPlay
import androidx.compose.material.icons.outlined.BookmarkBorder

import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.Spring
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import kotlin.math.roundToInt
import androidx.compose.ui.draw.alpha
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Comment
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.DownloadDone
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Sort
import com.example.downloads.DownloadTarget
import com.example.player.AudioDubOptionSection
import com.example.player.NeonMediaService
import com.example.ui.MusicPlayerExpandedContent
import com.example.ui.MusicPlayerTopBar
import com.example.ui.PlaylistQueueDropdown
import com.example.ui.diffusedNeonBoxGlow
import com.example.utils.ShareUtils
import com.example.viewmodel.LocalDownloadState


@kotlin.OptIn(androidx.media3.common.util.UnstableApi::class, androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun GlobalPlayerOverlay(
    videoUrl: String,
    bottomPadding: androidx.compose.ui.unit.Dp = 0.dp,
    onClose: () -> Unit,
    onVideoClick: (String) -> Unit = {},
    onPlaylistClick: (String) -> Unit = {},
    onShortClick: (List<VideoMock>, Int) -> Unit = { _, _ -> },
    onChannelClick: (String, String, String) -> Unit = { _, _, _ -> },
    onMinimizedChange: (Boolean) -> Unit = {},
    viewModel: PlayerViewModel = viewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val libraryState = com.example.viewmodel.LocalLibraryState.current
    val downloadState = LocalDownloadState.current
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val configuration = LocalConfiguration.current
    val isLandscape = configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
    
    LaunchedEffect(isLandscape) {
        com.example.utils.ContextUtils.findActivity(context)?.setImmersiveMode(isLandscape)
    }

    var currentUrl by remember { mutableStateOf(videoUrl) }
    val localPreviousUrls = remember { mutableStateListOf<String>() }

    LaunchedEffect(videoUrl) {
        if (videoUrl != currentUrl) {
            localPreviousUrls.clear()
        }
        currentUrl = videoUrl
    }

    // Playback state variables
    val hasNext by remember(
        currentUrl,
        uiState.streamUrl,
        uiState.relatedVideos,
        PlaybackManager.currentIndex,
        PlaybackManager.playlist
    ) {
        derivedStateOf {
            com.example.PlaybackManager.hasNext() ||
                uiState.relatedVideos.any { !it.url.isNullOrBlank() }
        }
    }
    val hasPrevious by remember(
        currentUrl,
        uiState.streamUrl,
        localPreviousUrls.size,
        PlaybackManager.currentIndex,
        PlaybackManager.playlist
    ) {
        derivedStateOf {
            com.example.PlaybackManager.hasPrevious() || localPreviousUrls.isNotEmpty()
        }
    }

    // Connect to Media3 MediaSessionService for MediaStyle system notification controls & background playback
    val exoPlayer = rememberManagedMediaController()

    var isPlaying by remember { mutableStateOf(false) }
    var lastLoadedStreamUrl by remember { mutableStateOf<String?>(null) }
    var lastLoadedSourceUrl by remember { mutableStateOf<String?>(null) }
    var lastRecordedHistoryKey by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(currentUrl) {
        lastLoadedStreamUrl = null
        lastLoadedSourceUrl = null
        viewModel.loadVideo(currentUrl, context)
    }

    LaunchedEffect(currentUrl, uiState.streamUrl, uiState.title, uiState.sourceVideoUrl, uiState.isMusicVideo) {
        val stream = uiState.streamUrl ?: return@LaunchedEffect
        val resolvedHistoryUrl = uiState.sourceVideoUrl.ifBlank { currentUrl }
        if (resolvedHistoryUrl.isNotBlank() && !resolvedHistoryUrl.startsWith("offline://") && uiState.title.isNotBlank()) {
            val key = resolvedHistoryUrl
            if (key != lastRecordedHistoryKey) {
                lastRecordedHistoryKey = key
                val resolvedAvatar = com.example.data.ChannelAvatarResolver.normalizeUrl(uiState.uploaderAvatarUrl)
                    .ifBlank {
                        com.example.data.ChannelAvatarResolver.lookupCached(uiState.uploaderUrl, uiState.uploaderName)
                    }
                libraryState.onRecordWatchHistory(
                    VideoMock(
                        id = resolvedHistoryUrl,
                        title = uiState.title,
                        author = uiState.uploaderName.ifBlank { "Canale" },
                        views = if (uiState.viewCount >= 0) "${com.example.utils.FormatUtils.formatNumber(uiState.viewCount)} visualizzazioni" else "",
                        duration = uiState.duration,
                        thumbnailUrl = uiState.thumbnailUrl,
                        avatarUrl = resolvedAvatar,
                        isMusic = uiState.isMusicVideo,
                        isShort = false,
                        channelUrl = uiState.uploaderUrl
                    )
                )
            }
        }
    }

    LaunchedEffect(Unit) {
        viewModel.initSubtitlesPreference(context)
        viewModel.initSubscriptions(context)
    }

    var currentPlaybackPosition by remember { mutableLongStateOf(0L) }
    var preservedPositionDuringSwitch by remember { mutableStateOf<Long?>(null) }
    LaunchedEffect(exoPlayer, isPlaying) {
        val player = exoPlayer ?: return@LaunchedEffect
        while (true) {
            val pos = player.currentPosition
            val preserved = preservedPositionDuringSwitch
            if (preserved != null) {
                if (pos > 0L && player.playbackState == Player.STATE_READY) {
                    preservedPositionDuringSwitch = null
                    currentPlaybackPosition = pos
                } else {
                    currentPlaybackPosition = preserved
                }
            } else {
                currentPlaybackPosition = pos
            }
            delay(100L)
        }
    }

    LaunchedEffect(isPlaying, uiState.sourceVideoUrl, currentUrl, currentPlaybackPosition / 15_000L) {
        val sec = currentPlaybackPosition / 1000L
        val resolvedUrl = uiState.sourceVideoUrl.ifBlank { currentUrl }
        if (isPlaying && sec >= 15L && resolvedUrl.isNotBlank() && !resolvedUrl.startsWith("offline://")) {
            libraryState.onReportWatchProgress(resolvedUrl, sec)
        }
    }

    LaunchedEffect(exoPlayer, uiState.streamUrl, uiState.offlineAudioUri, uiState.selectedAudioStreamUrl) {
        val player = exoPlayer ?: return@LaunchedEffect
        val url = uiState.streamUrl ?: return@LaunchedEffect
        val audioExtra = uiState.selectedAudioStreamUrl ?: uiState.offlineAudioUri
        val resolvedSource = uiState.sourceVideoUrl.ifBlank { currentUrl }
        val mediaKey = "$url|${audioExtra ?: ""}"
        if (mediaKey != lastLoadedStreamUrl) {
            val isSameVideoSwitch = resolvedSource.isNotBlank() && resolvedSource == lastLoadedSourceUrl
            val resumePositionMs = if (isSameVideoSwitch) {
                maxOf(player.currentPosition, currentPlaybackPosition).coerceAtLeast(0L)
            } else {
                0L
            }
            if (isSameVideoSwitch && resumePositionMs > 0L) {
                preservedPositionDuringSwitch = resumePositionMs
            } else {
                preservedPositionDuringSwitch = null
            }
            val shouldKeepPlaying = if (isSameVideoSwitch) (player.playWhenReady || player.isPlaying) else true

            lastLoadedStreamUrl = mediaKey
            lastLoadedSourceUrl = resolvedSource

            val artwork = uiState.thumbnailUrl.ifBlank { uiState.uploaderAvatarUrl }
            val metadataBuilder = MediaMetadata.Builder()
                .setTitle(uiState.title.ifBlank { "NeonTube" })
                .setArtist(uiState.uploaderName.ifBlank { "NeonTube" })
                .setAlbumTitle(uiState.uploaderName.ifBlank { "NeonTube" })
                .setMediaType(if (uiState.isAudioOnlyOffline) MediaMetadata.MEDIA_TYPE_MUSIC else MediaMetadata.MEDIA_TYPE_VIDEO)
            if (artwork.isNotBlank()) {
                metadataBuilder.setArtworkUri(Uri.parse(artwork))
            }
            if (!audioExtra.isNullOrBlank()) {
                metadataBuilder.setExtras(
                    android.os.Bundle().apply {
                        putString(NeonMediaService.EXTRA_AUDIO_STREAM_URI, audioExtra)
                        putString(NeonMediaService.EXTRA_OFFLINE_AUDIO_URI, audioExtra)
                    }
                )
            }
            val mediaItem = MediaItem.Builder()
                .setMediaId(resolvedSource)
                .setUri(Uri.parse(url))
                .setMediaMetadata(metadataBuilder.build())
                .build()
            player.repeatMode = Player.REPEAT_MODE_OFF
            if (isSameVideoSwitch && resumePositionMs > 0L) {
                player.setMediaItem(mediaItem, resumePositionMs)
            } else {
                player.setMediaItem(mediaItem)
            }
            player.prepare()
            player.playWhenReady = shouldKeepPlaying
        }
    }

    LaunchedEffect(exoPlayer, uiState.playbackSpeed) {
        exoPlayer?.playbackParameters = androidx.media3.common.PlaybackParameters(uiState.playbackSpeed)
    }

    val advanceToNextTrack = {
        val nextInPlaylist = com.example.PlaybackManager.getNext()
        if (nextInPlaylist != null) {
            currentUrl = nextInPlaylist.id
        } else {
            val relatedUrl = uiState.relatedVideos
                .firstOrNull { !it.isShortFormContent && !(it.url ?: "").contains("/shorts/") && !it.url.isNullOrBlank() }
                ?.url
                ?: uiState.relatedVideos.firstOrNull { !it.url.isNullOrBlank() }?.url
            if (!relatedUrl.isNullOrBlank()) {
                if (currentUrl.isNotBlank()) {
                    localPreviousUrls.add(currentUrl)
                }
                currentUrl = relatedUrl
            }
        }
    }
    val goToPreviousTrack = {
        val prevInPlaylist = com.example.PlaybackManager.getPrevious()
        if (prevInPlaylist != null) {
            currentUrl = prevInPlaylist.id
        } else if (localPreviousUrls.isNotEmpty()) {
            currentUrl = localPreviousUrls.removeAt(localPreviousUrls.lastIndex)
        }
    }
    val currentAdvanceNext by rememberUpdatedState(advanceToNextTrack)
    val currentGoPrev by rememberUpdatedState(goToPreviousTrack)

    // Wire Next/Previous buttons from the Android Media Notification panel
    DisposableEffect(currentUrl, uiState.relatedVideos, localPreviousUrls.size) {
        PlaybackNotificationBridge.hasNextProvider = {
            com.example.PlaybackManager.hasNext() || uiState.relatedVideos.any { !it.url.isNullOrBlank() }
        }
        PlaybackNotificationBridge.hasPreviousProvider = {
            com.example.PlaybackManager.hasPrevious() || localPreviousUrls.isNotEmpty()
        }
        onDispose { }
    }

    LaunchedEffect(Unit) {
        PlaybackNotificationBridge.nextEvents.collect {
            currentAdvanceNext()
        }
    }

    LaunchedEffect(Unit) {
        PlaybackNotificationBridge.previousEvents.collect {
            currentGoPrev()
        }
    }

    DisposableEffect(exoPlayer) {
        val player = exoPlayer
        val listener = object : Player.Listener {
            override fun onIsPlayingChanged(playing: Boolean) {
                isPlaying = playing
            }
        }
        if (player != null) {
            isPlaying = player.isPlaying
            player.addListener(listener)
        }

        onDispose {
            player?.removeListener(listener)
        }
    }

    DisposableEffect(lifecycleOwner) {
        onDispose {
            val activity = com.example.utils.ContextUtils.findActivity(context)
            activity?.requestedOrientation = android.content.pm.ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            activity?.setImmersiveMode(false)
            onMinimizedChange(false)
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val density = LocalDensity.current
        val screenHeight = maxHeight
        val screenWidth = maxWidth

        val miniPlayerHeight = 80.dp
        val miniPlayerWidth = 118.dp
        val miniVideoHeight = 66.dp
        val miniOuterHorizontalMargin = 16.dp
        val miniVideoInset = 7.dp

        val maxOffsetY = with(density) { (screenHeight - miniPlayerHeight - bottomPadding).coerceAtLeast(0.dp).toPx() }
        val offsetYAnimatable = remember { Animatable(0f) }
        val offsetXAnimatable = remember { Animatable(0f) }
        var fraction by remember { mutableStateOf(0f) }

        LaunchedEffect(offsetYAnimatable.value, maxOffsetY) {
            fraction = if (maxOffsetY > 0f) (offsetYAnimatable.value / maxOffsetY).coerceIn(0f, 1f) else 0f
        }

        val isMinimizedState by remember(maxOffsetY, isLandscape) {
            derivedStateOf { fraction > 0.85f && !isLandscape }
        }
        LaunchedEffect(isMinimizedState) {
            onMinimizedChange(isMinimizedState)
        }

        val coroutineScope = rememberCoroutineScope()

        androidx.activity.compose.BackHandler(enabled = true) {
            if (fraction < 0.5f) {
                coroutineScope.launch {
                    offsetYAnimatable.animateTo(maxOffsetY, spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessLow))
                }
            } else {
                onClose()
            }
        }

        val pointerInputModifier = Modifier.pointerInput(maxOffsetY, screenWidth) {
            detectDragGestures(
                onDragEnd = {
                    if (fraction > 0.9f && kotlin.math.abs(offsetXAnimatable.value) > screenWidth.toPx() / 3f) {
                        val targetX = if (offsetXAnimatable.value > 0) screenWidth.toPx() else -screenWidth.toPx()
                        coroutineScope.launch {
                            offsetXAnimatable.animateTo(targetX, spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessLow))
                            onClose()
                        }
                    } else {
                        coroutineScope.launch { offsetXAnimatable.animateTo(0f, spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessLow)) }
                        val targetY = if (offsetYAnimatable.value > maxOffsetY / 2) maxOffsetY else 0f
                        coroutineScope.launch { offsetYAnimatable.animateTo(targetY, spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessLow)) }
                    }
                },
                onDragCancel = {
                    coroutineScope.launch { offsetXAnimatable.animateTo(0f, spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessLow)) }
                    val targetY = if (offsetYAnimatable.value > maxOffsetY / 2) maxOffsetY else 0f
                    coroutineScope.launch { offsetYAnimatable.animateTo(targetY, spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessLow)) }
                }
            ) { change, dragAmount ->
                change.consume()

                val isMinimized = fraction > 0.9f
                // If dragging mostly horizontally and minimized
                if (isMinimized && kotlin.math.abs(dragAmount.x) > kotlin.math.abs(dragAmount.y)) {
                    coroutineScope.launch {
                        offsetXAnimatable.snapTo(offsetXAnimatable.value + dragAmount.x)
                    }
                } else {
                    coroutineScope.launch {
                        offsetYAnimatable.snapTo((offsetYAnimatable.value + dragAmount.y).coerceIn(0f, maxOffsetY))
                    }
                }
            }
        }

        val isMusicPortraitMode = uiState.isMusicVideo && !isLandscape
        val musicScrollState = rememberScrollState()
        LaunchedEffect(currentUrl) {
            musicScrollState.scrollTo(0)
        }

        val statusBarTopDp = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
        val musicTopBarHeightDp = 56.dp
        val musicTopBarTotalDp = statusBarTopDp + musicTopBarHeightDp
        val musicMediaTopGapDp = 12.dp

        val musicExpandedMediaSizeDp = if (uiState.isAudioOnlyOffline) {
            minOf(screenWidth - 64.dp, (screenHeight * 0.34f).coerceIn(210.dp, 300.dp))
        } else {
            minOf(screenWidth - 32.dp, 520.dp)
        }
        val musicExpandedMediaHeightDp = if (uiState.isAudioOnlyOffline) {
            musicExpandedMediaSizeDp
        } else {
            musicExpandedMediaSizeDp * 9f / 16f
        }

        val videoWidthExpanded = with(density) { screenWidth.toPx() }
        val expandedMediaWidthPx = if (isMusicPortraitMode) {
            with(density) { musicExpandedMediaSizeDp.toPx() }
        } else {
            videoWidthExpanded
        }
        val expandedMediaHeightPx = if (isMusicPortraitMode) {
            with(density) { musicExpandedMediaHeightDp.toPx() }
        } else if (isLandscape) {
            with(density) { screenHeight.toPx() }
        } else {
            videoWidthExpanded * 9f / 16f
        }
        val expandedMediaLeftPx = if (isMusicPortraitMode) {
            (videoWidthExpanded - expandedMediaWidthPx) / 2f
        } else {
            0f
        }
        val expandedMediaTopPx = if (isMusicPortraitMode) {
            with(density) { (musicTopBarTotalDp + musicMediaTopGapDp).toPx() } -
                (musicScrollState.value.toFloat() * (1f - fraction))
        } else {
            0f
        }

        val videoWidthMinimized = with(density) { miniPlayerWidth.toPx() }
        val videoHeightMinimized = with(density) { miniVideoHeight.toPx() }
        val miniRightEdgeOffsetPx = with(density) { (miniOuterHorizontalMargin + miniVideoInset).toPx() }
        val miniTopInsetPx = with(density) { miniVideoInset.toPx() }
        val miniVideoLeftPx = videoWidthExpanded - miniRightEdgeOffsetPx - videoWidthMinimized

        val currentVideoWidth = expandedMediaWidthPx + (videoWidthMinimized - expandedMediaWidthPx) * fraction
        val currentVideoHeight = expandedMediaHeightPx + (videoHeightMinimized - expandedMediaHeightPx) * fraction
        val currentVideoX = expandedMediaLeftPx + (miniVideoLeftPx - expandedMediaLeftPx) * fraction
        val currentVideoY = offsetYAnimatable.value + expandedMediaTopPx + (miniTopInsetPx - expandedMediaTopPx) * fraction
        val videoCornerRadius = if (isMusicPortraitMode) {
            (22.dp * (1f - fraction)) + (18.dp * fraction)
        } else {
            18.dp * fraction
        }

        val mainContentAlpha = (1f - fraction * 2f).coerceAtLeast(0f)
        val miniPlayerAlpha = (fraction - 0.8f).coerceAtLeast(0f) / 0.2f

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background.copy(alpha = mainContentAlpha))
        ) {

    var showControls by remember { mutableStateOf(false) }
    var showPlayerMenu by remember { mutableStateOf(false) }
    var currentPosition by remember { mutableStateOf(0L) }
    var duration by remember { mutableStateOf(0L) }

    LaunchedEffect(exoPlayer, showControls, isPlaying, uiState.isMusicVideo, currentUrl) {
        val player = exoPlayer ?: return@LaunchedEffect
        while (showControls || uiState.isMusicVideo) {
            val preserved = preservedPositionDuringSwitch
            currentPosition = if (preserved != null && player.currentPosition == 0L) {
                preserved
            } else {
                player.currentPosition
            }
            duration = player.duration.coerceAtLeast(0L)
            delay(250L)
        }
    }

    val effectivePosition = currentPlaybackPosition + uiState.subtitleOffsetMs
    val activeSubtitleText = remember(effectivePosition, uiState.subtitleCues, uiState.isSubtitlesEnabled) {
        if (uiState.isSubtitlesEnabled && uiState.subtitleCues.isNotEmpty()) {
            SubtitleExtractor.findActiveCueText(uiState.subtitleCues, effectivePosition)
        } else null
    }

            Box(modifier = Modifier.fillMaxSize()) {
                if (uiState.isLoading) {
                    CircularProgressIndicator(
                        modifier = Modifier.align(Alignment.Center).zIndex(10f),
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                if (uiState.error != null) {
                    Text(
                        text = uiState.error!!,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.align(Alignment.Center).zIndex(10f)
                    )
                }

                    // Main Content (Details, Comments, Related — or dedicated Music Player UI for Music videos)
                    if (!isLandscape && mainContentAlpha > 0.01f) {
                        val resolvedVideoUrl = uiState.sourceVideoUrl.ifBlank { currentUrl }
                        val offlineDownloadId = uiState.offlineDownloadId
                            ?: currentUrl.takeIf { it.startsWith("offline://") }?.removePrefix("offline://")
                        val canInteractOnlineUrl = !uiState.isOfflineMode &&
                            resolvedVideoUrl.isNotBlank() &&
                            !resolvedVideoUrl.startsWith("offline://")
                        val canAddToPlaylist = (offlineDownloadId != null) || canInteractOnlineUrl
                        val isDownloaded = canInteractOnlineUrl && downloadState.downloadedVideoUrls.contains(resolvedVideoUrl)
                        val onToggleWatchLaterAction: () -> Unit = {
                            if (canInteractOnlineUrl) {
                                libraryState.onToggleWatchLater(
                                    VideoMock(
                                        id = resolvedVideoUrl,
                                        title = uiState.title.ifBlank { "Video" },
                                        author = uiState.uploaderName.ifBlank { "Canale" },
                                        views = if (uiState.viewCount >= 0) "${com.example.utils.FormatUtils.formatNumber(uiState.viewCount)} visualizzazioni" else "",
                                        duration = uiState.duration,
                                        thumbnailUrl = uiState.thumbnailUrl,
                                        avatarUrl = uiState.uploaderAvatarUrl,
                                        isMusic = uiState.isMusicVideo,
                                        isShort = false,
                                        channelUrl = uiState.uploaderUrl
                                    )
                                )
                            }
                        }
                        val onRequestDownloadAction: () -> Unit = {
                            if (canInteractOnlineUrl) {
                                downloadState.onRequestDownload(
                                    DownloadTarget.SingleVideo(
                                        videoUrl = resolvedVideoUrl,
                                        title = uiState.title.ifBlank { "Video" },
                                        author = uiState.uploaderName.ifBlank { "Canale" },
                                        thumbnailUrl = uiState.thumbnailUrl,
                                        avatarUrl = uiState.uploaderAvatarUrl,
                                        isShort = false,
                                        duration = uiState.duration,
                                        views = if (uiState.viewCount >= 0) "${com.example.utils.FormatUtils.formatNumber(uiState.viewCount)} visualizzazioni" else "",
                                        channelUrl = uiState.uploaderUrl
                                    )
                                )
                            }
                        }
                        val onShareAction: () -> Unit = {
                            if (canInteractOnlineUrl) {
                                ShareUtils.shareContent(
                                    context = context,
                                    url = resolvedVideoUrl,
                                    title = uiState.title
                                )
                            }
                        }
                        val onAddToPlaylistAction: () -> Unit = {
                            if (offlineDownloadId != null) {
                                downloadState.onOpenOfflinePlaylistPicker(offlineDownloadId)
                            } else if (canInteractOnlineUrl) {
                                libraryState.onOpenAddToPlaylist(
                                    VideoMock(
                                        id = resolvedVideoUrl,
                                        title = uiState.title.ifBlank { "Video" },
                                        author = uiState.uploaderName.ifBlank { "Canale" },
                                        views = if (uiState.viewCount >= 0) "${com.example.utils.FormatUtils.formatNumber(uiState.viewCount)} visualizzazioni" else "",
                                        duration = uiState.duration,
                                        thumbnailUrl = uiState.thumbnailUrl,
                                        avatarUrl = uiState.uploaderAvatarUrl,
                                        isMusic = uiState.isMusicVideo,
                                        isShort = false,
                                        channelUrl = uiState.uploaderUrl
                                    )
                                )
                            }
                        }
                        val onOpenChannelAction: (String, String, String) -> Unit = { url, name, avatar ->
                            coroutineScope.launch {
                                offsetYAnimatable.animateTo(
                                    maxOffsetY,
                                    spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessLow)
                                )
                            }
                            onChannelClick(url, name, avatar)
                        }

                        val onSelectPlaylistItemAction: (Int, VideoMock) -> Unit = { idx, item ->
                            if (item.isShort && !item.id.startsWith("offline://")) {
                                val shorts = PlaybackManager.playlist.filter { it.isShort }
                                val shortIdx = shorts.indexOfFirst { it.id == item.id }.coerceAtLeast(0)
                                onShortClick(if (shorts.isNotEmpty()) shorts else listOf(item), shortIdx)
                            } else {
                                PlaybackManager.selectIndex(idx)
                                currentUrl = item.id
                            }
                        }
                        val onRelatedVideoClickAction: (String) -> Unit = { url ->
                            PlaybackManager.clear()
                            onVideoClick(url)
                        }

                        if (uiState.isMusicVideo) {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .offset { IntOffset(0, offsetYAnimatable.value.roundToInt()) }
                                    .alpha(mainContentAlpha)
                                    .zIndex(0f)
                            ) {
                                MusicPlayerExpandedContent(
                                    uiState = uiState,
                                    scrollState = musicScrollState,
                                    topBarTotalHeight = musicTopBarTotalDp,
                                    mediaTopGap = musicMediaTopGapDp,
                                    mediaHeight = musicExpandedMediaHeightDp,
                                    isPlaying = isPlaying,
                                    currentPosition = currentPosition,
                                    duration = duration,
                                    hasNext = hasNext,
                                    hasPrevious = hasPrevious,
                                    isInWatchLater = canInteractOnlineUrl && libraryState.watchLaterIds.contains(resolvedVideoUrl),
                                    isDownloaded = isDownloaded,
                                    canDownload = canInteractOnlineUrl,
                                    canShare = canInteractOnlineUrl,
                                    canAddToPlaylist = canAddToPlaylist,
                                    onPlayPause = {
                                        val player = exoPlayer ?: return@MusicPlayerExpandedContent
                                        if (player.isPlaying) player.pause() else player.play()
                                    },
                                    onNext = advanceToNextTrack,
                                    onPrevious = goToPreviousTrack,
                                    onSeekTo = { positionMs ->
                                        exoPlayer?.seekTo(positionMs)
                                        currentPosition = positionMs
                                        currentPlaybackPosition = positionMs
                                    },
                                    onVideoClick = onRelatedVideoClickAction,
                                    onPlaylistClick = onPlaylistClick,
                                    onShortClick = onShortClick,
                                    onChannelClick = onOpenChannelAction,
                                    onToggleSubscribe = { viewModel.toggleSubscription() },
                                    onToggleWatchLater = onToggleWatchLaterAction,
                                    onRequestDownload = onRequestDownloadAction,
                                    onShare = onShareAction,
                                    onAddToPlaylist = onAddToPlaylistAction,
                                    onSelectPlaylistItem = onSelectPlaylistItemAction
                                )
                            }

                            MusicPlayerTopBar(
                                isAudioOnlyOffline = uiState.isAudioOnlyOffline,
                                isOfflineMode = uiState.isOfflineMode,
                                isSubtitlesEnabled = uiState.isSubtitlesEnabled,
                                onMinimize = {
                                    coroutineScope.launch {
                                        offsetYAnimatable.animateTo(
                                            maxOffsetY,
                                            spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessLow)
                                        )
                                    }
                                },
                                onToggleSubtitles = { viewModel.toggleSubtitles(context) },
                                onToggleFullscreen = {
                                    val activity = com.example.utils.ContextUtils.findActivity(context)
                                    if (activity != null) {
                                        activity.requestedOrientation = android.content.pm.ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
                                    }
                                },
                                onOpenOptions = { showPlayerMenu = true },
                                modifier = Modifier
                                    .align(Alignment.TopCenter)
                                    .offset { IntOffset(0, offsetYAnimatable.value.roundToInt()) }
                                    .alpha(mainContentAlpha)
                                    .then(pointerInputModifier)
                                    .zIndex(3f)
                            )
                        } else {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .offset { IntOffset(0, (currentVideoHeight + offsetYAnimatable.value).roundToInt()) }
                                    .alpha(mainContentAlpha)
                            ) {
                                VideoDetailsSection(
                                    uiState = uiState,
                                    isInWatchLater = canInteractOnlineUrl && libraryState.watchLaterIds.contains(resolvedVideoUrl),
                                    isDownloaded = isDownloaded,
                                    canDownload = canInteractOnlineUrl,
                                    canShare = canInteractOnlineUrl,
                                    canAddToPlaylist = canAddToPlaylist,
                                    onSeekTo = { positionMs ->
                                        exoPlayer?.seekTo(positionMs)
                                        currentPosition = positionMs
                                    },
                                    onVideoClick = onRelatedVideoClickAction,
                                    onPlaylistClick = onPlaylistClick,
                                    onShortClick = onShortClick,
                                    onChannelClick = onOpenChannelAction,
                                    onToggleSubscribe = { viewModel.toggleSubscription() },
                                    onToggleWatchLater = onToggleWatchLaterAction,
                                    onRequestDownload = onRequestDownloadAction,
                                    onShare = onShareAction,
                                    onAddToPlaylist = onAddToPlaylistAction,
                                    onSelectPlaylistItem = onSelectPlaylistItemAction
                                )
                            }
                        }
                    }

                    // Mini Player UI (Floating Rounded Neon Card)
                    val miniCardShape = androidx.compose.foundation.shape.RoundedCornerShape(24.dp)
                    if (fraction > 0.5f) {
                        val cardVisibilityAlpha = ((fraction - 0.5f) * 2f).coerceIn(0f, 1f)
                        val miniPrimary = MaterialTheme.colorScheme.primary
                        val miniSecondary = MaterialTheme.colorScheme.secondary
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = miniOuterHorizontalMargin)
                                .height(miniPlayerHeight)
                                .offset { IntOffset(offsetXAnimatable.value.roundToInt(), offsetYAnimatable.value.roundToInt()) }
                                .alpha(cardVisibilityAlpha)
                                .zIndex(2f)
                                .diffusedNeonBoxGlow(
                                    startColor = miniPrimary,
                                    endColor = miniSecondary,
                                    cornerRadius = 24.dp,
                                    glowRadius = 16.dp,
                                    glowAlpha = 0.28f,
                                    shadowAlpha = 0.58f,
                                    shadowOffsetY = 5.dp
                                )
                                .clip(miniCardShape)
                                .background(MaterialTheme.colorScheme.surface, miniCardShape)
                                .neonSurfaceSheen(miniPrimary, miniSecondary, sheenAlpha = 0.06f, accentAlpha = 0.10f)
                                .border(
                                    width = 1.dp,
                                    brush = neonRimBrush(miniPrimary, miniSecondary, topAlpha = 0.72f, bottomAlpha = 0.34f),
                                    shape = miniCardShape
                                )
                        )
                    }

                    if (fraction > 0.8f) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = miniOuterHorizontalMargin)
                                .height(miniPlayerHeight)
                                .offset { IntOffset(offsetXAnimatable.value.roundToInt(), offsetYAnimatable.value.roundToInt()) }
                                .zIndex(2f)
                                .clip(miniCardShape)
                                .clickable {
                                    coroutineScope.launch {
                                        offsetYAnimatable.animateTo(0f, spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessLow))
                                    }
                                }
                                .padding(start = 12.dp, end = miniPlayerWidth + miniVideoInset + 6.dp)
                                .alpha(miniPlayerAlpha),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            // Channel Icon
                            if (uiState.uploaderAvatarUrl.isNotEmpty()) {
                                coil.compose.AsyncImage(
                                    model = uiState.uploaderAvatarUrl,
                                    contentDescription = "Avatar",
                                    modifier = Modifier
                                        .size(34.dp)
                                        .border(
                                            width = 1.dp,
                                            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.45f),
                                            shape = CircleShape
                                        )
                                        .clip(CircleShape),
                                    contentScale = androidx.compose.ui.layout.ContentScale.Crop
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                            }
                            
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = uiState.title,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Medium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${uiState.uploaderName} • ${com.example.utils.FormatUtils.formatNumber(uiState.subscriberCount)} iscritti",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            IconButton(onClick = { 
                                val player = exoPlayer ?: return@IconButton
                                if (player.isPlaying) player.pause() else player.play()
                            }) {
                                Icon(
                                    imageVector = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                                    contentDescription = "Play/Pause",
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }

                        }
                    }

                    // Video Player / Cover Artwork Container
                    val videoShape = androidx.compose.foundation.shape.RoundedCornerShape(videoCornerRadius)
                    val videoBorderAlpha = when {
                        fraction > 0.5f -> ((fraction - 0.5f) * 2f).coerceIn(0f, 1f) * 0.45f
                        isMusicPortraitMode -> 0.55f * (1f - fraction * 2f).coerceAtLeast(0f)
                        else -> 0f
                    }
                    Box(
                        modifier = Modifier
                            .offset { IntOffset(currentVideoX.roundToInt() + offsetXAnimatable.value.roundToInt(), currentVideoY.roundToInt()) }
                            .size(
                                with(density) { currentVideoWidth.toDp() },
                                with(density) { currentVideoHeight.toDp() }
                            )
                            .zIndex(if (isMusicPortraitMode && fraction < 0.2f) 1f else 4f)
                            .then(
                                if (isMusicPortraitMode && fraction < 0.35f) {
                                    Modifier.diffusedNeonBoxGlow(
                                        startColor = MaterialTheme.colorScheme.primary,
                                        endColor = MaterialTheme.colorScheme.secondary,
                                        cornerRadius = videoCornerRadius,
                                        glowRadius = 18.dp,
                                        glowAlpha = 0.32f * (1f - fraction * 2f).coerceAtLeast(0f),
                                        shadowAlpha = 0.55f * (1f - fraction * 2f).coerceAtLeast(0f),
                                        shadowOffsetY = 6.dp
                                    )
                                } else {
                                    Modifier
                                }
                            )
                            .clip(videoShape)
                            .then(
                                if (videoBorderAlpha > 0f) {
                                    Modifier.border(
                                        width = 1.dp,
                                        color = MaterialTheme.colorScheme.primary.copy(alpha = videoBorderAlpha),
                                        shape = videoShape
                                    )
                                } else {
                                    Modifier
                                }
                            )
                            .background(Color.Black)
                            .then(pointerInputModifier)
                            .pointerInput(isMusicPortraitMode, uiState.isAudioOnlyOffline) {
                                detectTapGestures(
                                    onDoubleTap = { offset ->
                                        val player = exoPlayer ?: return@detectTapGestures
                                        if (fraction < 0.5f) {
                                            if (offset.x < size.width / 2) {
                                                player.seekTo((player.currentPosition - 5000L).coerceAtLeast(0L))
                                            } else {
                                                val maxPos = player.duration.coerceAtLeast(0L)
                                                player.seekTo((player.currentPosition + 5000L).coerceAtMost(maxPos))
                                            }
                                        }
                                    },
                                    onTap = {
                                        if (fraction > 0.5f) {
                                            coroutineScope.launch {
                                                offsetYAnimatable.animateTo(0f, spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessLow))
                                            }
                                        } else if (!(isMusicPortraitMode && uiState.isAudioOnlyOffline)) {
                                            showControls = !showControls
                                        }
                                    }
                                )
                            }
                    ) {
                        AndroidView(
                            factory = { ctx ->
                                (android.view.LayoutInflater.from(ctx).inflate(com.example.R.layout.view_neon_player, null) as PlayerView).apply {
                                    player = exoPlayer
                                    useController = false
                                    layoutParams = FrameLayout.LayoutParams(
                                        ViewGroup.LayoutParams.MATCH_PARENT,
                                        ViewGroup.LayoutParams.MATCH_PARENT
                                    )
                                }
                            },
                            update = { playerView ->
                                if (playerView.player !== exoPlayer) {
                                    playerView.player = exoPlayer
                                }
                            },
                            modifier = Modifier.fillMaxSize()
                        )

                        if (uiState.isAudioOnlyOffline) {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(
                                        Brush.linearGradient(
                                            colors = listOf(
                                                Color(0xFF150B2E),
                                                Color(0xFF0A0614)
                                            )
                                        )
                                    )
                            ) {
                                if (uiState.thumbnailUrl.isNotBlank()) {
                                    coil.compose.AsyncImage(
                                        model = uiState.thumbnailUrl,
                                        contentDescription = uiState.title,
                                        contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                } else {
                                    Icon(
                                        imageVector = Icons.Default.MusicNote,
                                        contentDescription = uiState.title,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier
                                            .align(Alignment.Center)
                                            .size(if (fraction < 0.35f) 72.dp else 28.dp)
                                    )
                                }
                                if (!(isMusicPortraitMode && fraction < 0.4f)) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .background(
                                                Brush.verticalGradient(
                                                    colors = listOf(
                                                        Color.Black.copy(alpha = 0.25f),
                                                        Color(0xD90A0614)
                                                    )
                                                )
                                            )
                                    )
                                    if (fraction < 0.35f) {
                                        Row(
                                            modifier = Modifier
                                                .align(Alignment.TopStart)
                                                .padding(12.dp)
                                                .background(
                                                    Color.Black.copy(alpha = 0.65f),
                                                    androidx.compose.foundation.shape.RoundedCornerShape(16.dp)
                                                )
                                                .border(
                                                    width = 1.dp,
                                                    color = MaterialTheme.colorScheme.secondary.copy(alpha = 0.7f),
                                                    shape = androidx.compose.foundation.shape.RoundedCornerShape(16.dp)
                                                )
                                                .padding(horizontal = 10.dp, vertical = 5.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.MusicNote,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.secondary,
                                                modifier = Modifier.size(14.dp)
                                            )
                                            Text(
                                                text = "SOLO AUDIO OFFLINE",
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.Bold,
                                                color = MaterialTheme.colorScheme.secondary
                                            )
                                        }
                                    }
                                } else {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .background(
                                                Brush.verticalGradient(
                                                    colors = listOf(
                                                        Color.Transparent,
                                                        Color.Black.copy(alpha = 0.22f)
                                                    )
                                                )
                                            )
                                    )
                                }
                            }
                        }

                        // Subtitle overlay on bottom of the screen with themed backlit glow
                        AnimatedVisibility(
                            visible = uiState.isSubtitlesEnabled && !activeSubtitleText.isNullOrBlank() && fraction < 0.2f,
                            enter = fadeIn(animationSpec = androidx.compose.animation.core.tween(150)),
                            exit = fadeOut(animationSpec = androidx.compose.animation.core.tween(150)),
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .padding(
                                    bottom = if (showControls && !(isMusicPortraitMode && uiState.isAudioOnlyOffline)) 64.dp else 16.dp,
                                    start = 20.dp,
                                    end = 20.dp
                                )
                                .zIndex(2f)
                        ) {
                            val subPrimary = MaterialTheme.colorScheme.primary
                            val subSecondary = MaterialTheme.colorScheme.secondary
                            Box(
                                modifier = Modifier
                                    .diffusedNeonBoxGlow(
                                        startColor = subPrimary,
                                        endColor = subSecondary,
                                        cornerRadius = 12.dp,
                                        glowRadius = 10.dp,
                                        glowAlpha = 0.30f,
                                        shadowAlpha = 0.55f,
                                        shadowOffsetY = 3.dp
                                    )
                                    .background(
                                        brush = Brush.verticalGradient(
                                            colors = listOf(
                                                Color(0xF0120D24),
                                                Color(0xFA090514)
                                            )
                                        ),
                                        shape = androidx.compose.foundation.shape.RoundedCornerShape(12.dp)
                                    )
                                    .border(
                                        width = 1.2.dp,
                                        brush = neonRimBrush(subPrimary, subSecondary, topAlpha = 0.85f, bottomAlpha = 0.45f),
                                        shape = androidx.compose.foundation.shape.RoundedCornerShape(12.dp)
                                    )
                                    .padding(horizontal = 16.dp, vertical = 8.dp)
                            ) {
                                Text(
                                    text = activeSubtitleText ?: "",
                                    color = Color.White,
                                    style = MaterialTheme.typography.bodyLarge.copy(
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = 15.sp,
                                        lineHeight = 21.sp,
                                        shadow = androidx.compose.ui.graphics.Shadow(
                                            color = Color.Black.copy(alpha = 0.85f),
                                            offset = androidx.compose.ui.geometry.Offset(1f, 1f),
                                            blurRadius = 4f
                                        )
                                    ),
                                    textAlign = TextAlign.Center
                                )
                            }
                        }

                        // Custom Neon Controls Overlay
                        if (showControls && fraction < 0.1f) {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(Color.Black.copy(alpha = 0.5f * mainContentAlpha))
                                    .alpha(mainContentAlpha)
                            ) {

                                // Top Right Options Menu
                                Row(
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .padding(8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    IconButton(onClick = { viewModel.toggleSubtitles(context) }) {
                                        Icon(
                                            imageVector = if (uiState.isSubtitlesEnabled) Icons.Default.Subtitles else Icons.Default.SubtitlesOff,
                                            contentDescription = if (uiState.isSubtitlesEnabled) "Disattiva Sottotitoli" else "Attiva Sottotitoli",
                                            tint = if (uiState.isSubtitlesEnabled) MaterialTheme.colorScheme.primary else Color.White
                                        )
                                    }
                                    IconButton(onClick = { showPlayerMenu = true }) {
                                        Icon(
                                            imageVector = androidx.compose.material.icons.Icons.Default.MoreVert,
                                            contentDescription = "Opzioni",
                                            tint = Color.White
                                        )
                                    }
                                }
                                Row(
                                    modifier = Modifier.align(Alignment.Center),
                                    horizontalArrangement = Arrangement.spacedBy(32.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    // Previous Video
                                    if (com.example.PlaybackManager.playlist.isNotEmpty() || localPreviousUrls.isNotEmpty()) {
                                        IconButton(
                                            onClick = goToPreviousTrack,
                                            modifier = Modifier
                                                .size(56.dp)
                                                .diffusedNeonCircleGlow(
                                                    glowColor = if (hasPrevious) MaterialTheme.colorScheme.secondary else Color.Transparent,
                                                    glowRadius = 9.dp,
                                                    glowAlpha = if (hasPrevious) 0.28f else 0f,
                                                    shadowAlpha = 0.45f
                                                )
                                                .clip(CircleShape)
                                                .background(Color.Black.copy(alpha = 0.62f))
                                                .border(
                                                    width = 1.dp,
                                                    color = if (hasPrevious) MaterialTheme.colorScheme.primary.copy(alpha = 0.45f) else Color.White.copy(alpha = 0.14f),
                                                    shape = CircleShape
                                                ),
                                            enabled = hasPrevious
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.SkipPrevious,
                                                contentDescription = "Video Precedente",
                                                tint = if (hasPrevious) MaterialTheme.colorScheme.primary else Color.Gray,
                                                modifier = Modifier.size(32.dp)
                                            )
                                        }
                                    }

                                    // Play/Pause
                                    IconButton(
                                        onClick = {
                                            val player = exoPlayer ?: return@IconButton
                                            if (player.isPlaying) {
                                                player.pause()
                                            } else {
                                                player.play()
                                            }
                                        },
                                        modifier = Modifier
                                            .size(80.dp)
                                            .diffusedNeonCircleGlow(
                                                glowColor = MaterialTheme.colorScheme.primary,
                                                glowRadius = 16.dp,
                                                glowAlpha = 0.42f,
                                                shadowAlpha = 0.55f
                                            )
                                            .clip(CircleShape)
                                            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.24f))
                                            .border(
                                                width = 1.2.dp,
                                                brush = neonRimBrush(
                                                    MaterialTheme.colorScheme.primary,
                                                    MaterialTheme.colorScheme.secondary,
                                                    topAlpha = 0.85f,
                                                    bottomAlpha = 0.40f
                                                ),
                                                shape = CircleShape
                                            )
                                    ) {
                                        Icon(
                                            imageVector = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                                            contentDescription = if (isPlaying) "Pausa" else "Riproduci",
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(48.dp)
                                        )
                                    }

                                    // Next Video
                                    if (com.example.PlaybackManager.playlist.isNotEmpty() || uiState.relatedVideos.any { !it.url.isNullOrBlank() }) {
                                        IconButton(
                                            onClick = advanceToNextTrack,
                                            modifier = Modifier
                                                .size(56.dp)
                                                .diffusedNeonCircleGlow(
                                                    glowColor = if (hasNext) MaterialTheme.colorScheme.secondary else Color.Transparent,
                                                    glowRadius = 9.dp,
                                                    glowAlpha = if (hasNext) 0.28f else 0f,
                                                    shadowAlpha = 0.45f
                                                )
                                                .clip(CircleShape)
                                                .background(Color.Black.copy(alpha = 0.62f))
                                                .border(
                                                    width = 1.dp,
                                                    color = if (hasNext) MaterialTheme.colorScheme.primary.copy(alpha = 0.45f) else Color.White.copy(alpha = 0.14f),
                                                    shape = CircleShape
                                                ),
                                            enabled = hasNext
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.SkipNext,
                                                contentDescription = "Video Successivo",
                                                tint = if (hasNext) MaterialTheme.colorScheme.primary else Color.Gray,
                                                modifier = Modifier.size(32.dp)
                                            )
                                        }
                                    }
                                }
                                
                                // Bottom Control Bar
                                Row(
                                    modifier = Modifier
                                        .align(Alignment.BottomCenter)
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = com.example.utils.FormatUtils.formatTime(currentPosition),
                                        color = Color.White,
                                        style = MaterialTheme.typography.labelMedium
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Slider(
                                        value = if (duration > 0) (currentPosition.toFloat() / duration.toFloat()).coerceIn(0f, 1f) else 0f,
                                        onValueChange = { fraction ->
                                            val newPosition = (fraction * duration).toLong()
                                            currentPosition = newPosition
                                            currentPlaybackPosition = newPosition
                                            exoPlayer?.seekTo(newPosition)
                                        },
                                        colors = SliderDefaults.colors(
                                            thumbColor = MaterialTheme.colorScheme.primary,
                                            activeTrackColor = MaterialTheme.colorScheme.primary,
                                            inactiveTrackColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                                        ),
                                        modifier = Modifier.weight(1f)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = com.example.utils.FormatUtils.formatTime(duration),
                                        color = Color.White,
                                        style = MaterialTheme.typography.labelMedium
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    IconButton(
                                        onClick = { 
                                            val activity = com.example.utils.ContextUtils.findActivity(context)
                                            if (activity != null) {
                                                val currentOrientation = activity.resources.configuration.orientation
                                                if (currentOrientation == android.content.res.Configuration.ORIENTATION_LANDSCAPE) {
                                                    activity.requestedOrientation = android.content.pm.ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
                                                } else {
                                                    activity.requestedOrientation = android.content.pm.ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
                                                }
                                            }
                                        },
                                        modifier = Modifier.size(32.dp)
                                    ) {
                                        Icon(
                                            imageVector = if (isLandscape) Icons.Default.FullscreenExit else Icons.Default.Fullscreen,
                                            contentDescription = if (isLandscape) "Esci da Schermo Intero" else "Schermo Intero",
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(24.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }

                }
        
        // Custom Themed Bottom Menu
        if (showPlayerMenu) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.5f))
                    .zIndex(10f)
                    .clickable(
                        interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() },
                        indication = null
                    ) { showPlayerMenu = false }
            )
        }
        
        AnimatedVisibility(
            visible = showPlayerMenu,
            enter = slideInVertically(initialOffsetY = { it }, animationSpec = androidx.compose.animation.core.spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessLow)) + fadeIn(),
            exit = slideOutVertically(targetOffsetY = { it }) + fadeOut(),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 32.dp, start = 16.dp, end = 16.dp)
                .zIndex(11f)
        ) {
            val menuPrimary = MaterialTheme.colorScheme.primary
            val menuSecondary = MaterialTheme.colorScheme.secondary
            val menuShape = androidx.compose.foundation.shape.RoundedCornerShape(24.dp)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .diffusedNeonBoxGlow(
                        startColor = menuPrimary,
                        endColor = menuSecondary,
                        cornerRadius = 24.dp,
                        glowRadius = 18.dp,
                        glowAlpha = 0.30f,
                        shadowAlpha = 0.60f,
                        shadowOffsetY = 6.dp
                    )
                    .clip(menuShape)
                    .background(MaterialTheme.colorScheme.surface)
                    .neonSurfaceSheen(menuPrimary, menuSecondary, sheenAlpha = 0.06f, accentAlpha = 0.10f)
                    .border(
                        width = 1.dp,
                        brush = neonRimBrush(menuPrimary, menuSecondary, topAlpha = 0.74f, bottomAlpha = 0.34f),
                        shape = menuShape
                    )
                    .padding(20.dp)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 520.dp)
                        .verticalScroll(rememberScrollState()),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Box(
                        modifier = Modifier
                            .width(40.dp)
                            .height(4.dp)
                            .background(
                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f),
                                shape = androidx.compose.foundation.shape.CircleShape
                            )
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Opzioni",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            fontWeight = FontWeight.Bold
                        )
                        IconButton(
                            onClick = { showPlayerMenu = false },
                            modifier = Modifier.size(32.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "Chiudi",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(16.dp))

                    // Audio e Autodoppiaggio
                    AudioDubOptionSection(
                        uiState = uiState,
                        onToggleAutoDub = { viewModel.toggleAutoDub(context) },
                        onSelectAudioTrack = { track -> viewModel.selectAudioTrack(track) },
                        onSetPreferredDubLanguage = { tag, name -> viewModel.setPreferredDubLanguage(context, tag, name) }
                    )

                    Spacer(modifier = Modifier.height(12.dp))

                    // Sottotitoli
                    SubtitlesOptionSection(
                        uiState = uiState,
                        onToggleSubtitles = { viewModel.toggleSubtitles(context) },
                        onSelectTrack = { track -> viewModel.selectSubtitleTrack(track, context) },
                        onSetDefaultLanguage = { track -> viewModel.setDefaultLanguage(context, track) },
                        onAdjustOffset = { delta -> viewModel.adjustSubtitleOffset(delta, context) },
                        onSetOffset = { offset -> viewModel.setSubtitleOffset(offset, context) }
                    )
                    
                    Spacer(modifier = Modifier.height(12.dp))
                    
                    // Traduzione automatica
                    AutoTranslateOptionSection(
                        uiState = uiState,
                        onToggleAutoTranslate = { viewModel.toggleAutoTranslate(context) },
                        onSetLanguage = { tag, name -> viewModel.setAutoTranslateLanguage(context, tag, name) }
                    )
                    
                    Spacer(modifier = Modifier.height(12.dp))
                    
                    // Velocità di riproduzione
                    SpeedOptionSection(
                        uiState = uiState,
                        onSetPlaybackSpeed = { speed -> viewModel.setPlaybackSpeed(speed) }
                    )
                }
            }
        }
        }
    }
}

@Composable
@androidx.compose.material3.ExperimentalMaterial3Api
fun VideoDetailsSection(
    uiState: PlayerState,
    isInWatchLater: Boolean,
    isDownloaded: Boolean = false,
    canDownload: Boolean = true,
    canShare: Boolean = true,
    canAddToPlaylist: Boolean = true,
    onSeekTo: (Long) -> Unit,
    onVideoClick: (String) -> Unit,
    onPlaylistClick: (String) -> Unit,
    onShortClick: (List<VideoMock>, Int) -> Unit,
    onChannelClick: (String, String, String) -> Unit = { _, _, _ -> },
    onToggleSubscribe: () -> Unit,
    onToggleWatchLater: () -> Unit,
    onRequestDownload: () -> Unit = {},
    onShare: () -> Unit = {},
    onAddToPlaylist: () -> Unit = {},
    onSelectPlaylistItem: (Int, VideoMock) -> Unit = { _, _ -> }
) {
    var isDescriptionExpanded by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(androidx.compose.foundation.rememberScrollState())
            .padding(16.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Top
        ) {
            Text(
                text = uiState.title,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = androidx.compose.ui.text.font.FontWeight.Bold,
                modifier = Modifier.weight(1f)
            )
            IconButton(onClick = { isDescriptionExpanded = !isDescriptionExpanded }) {
                Icon(
                    imageVector = if (isDescriptionExpanded) androidx.compose.material.icons.Icons.Default.ExpandLess else androidx.compose.material.icons.Icons.Default.ExpandMore,
                    contentDescription = "Espandi descrizione"
                )
            }
        }
        
        Spacer(modifier = Modifier.height(8.dp))
        
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "${com.example.utils.FormatUtils.formatNumber(uiState.viewCount)} visualizzazioni",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = uiState.uploadDate,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "${com.example.utils.FormatUtils.formatNumber(uiState.likeCount)} mi piace",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (uiState.uploadTime.isNotEmpty()) {
                    Text(
                        text = uiState.uploadTime,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .clip(androidx.compose.foundation.shape.RoundedCornerShape(12.dp))
                    .then(
                        if (uiState.uploaderUrl.isNotEmpty()) {
                            Modifier.clickable {
                                onChannelClick(
                                    uiState.uploaderUrl,
                                    uiState.uploaderName,
                                    uiState.uploaderAvatarUrl
                                )
                            }
                        } else {
                            Modifier
                        }
                    )
                    .padding(end = 8.dp)
                    .testTag("player_channel_info"),
                verticalAlignment = Alignment.CenterVertically
            ) {
                val avatarPrimary = MaterialTheme.colorScheme.primary
                val avatarSecondary = MaterialTheme.colorScheme.secondary
                coil.compose.AsyncImage(
                    model = uiState.uploaderAvatarUrl,
                    contentDescription = uiState.uploaderName,
                    contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                    modifier = Modifier
                        .size(40.dp)
                        .diffusedNeonCircleGlow(
                            glowColor = avatarPrimary,
                            glowRadius = 9.dp,
                            glowAlpha = 0.32f,
                            shadowAlpha = 0.45f
                        )
                        .border(
                            width = 1.2.dp,
                            brush = neonRimBrush(avatarPrimary, avatarSecondary, topAlpha = 0.78f, bottomAlpha = 0.36f),
                            shape = CircleShape
                        )
                        .clip(CircleShape)
                        .testTag("player_channel_avatar")
                )
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = uiState.uploaderName,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = androidx.compose.ui.text.font.FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${com.example.utils.FormatUtils.formatNumber(uiState.subscriberCount)} iscritti",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            if (uiState.uploaderUrl.isNotEmpty()) {
                Spacer(modifier = Modifier.width(8.dp))
                val buttonShape = androidx.compose.foundation.shape.RoundedCornerShape(24.dp)
                val isSubscribed = uiState.isSubscribed
                val primary = MaterialTheme.colorScheme.primary
                val secondary = MaterialTheme.colorScheme.secondary
                Box(
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .diffusedNeonBoxGlow(
                            startColor = primary,
                            endColor = secondary,
                            cornerRadius = 24.dp,
                            glowRadius = if (isSubscribed) 8.dp else 12.dp,
                            glowAlpha = if (isSubscribed) 0.18f else 0.36f,
                            shadowAlpha = 0.44f,
                            shadowOffsetY = 3.dp
                        )
                        .clip(buttonShape)
                        .background(
                            color = if (isSubscribed) {
                                MaterialTheme.colorScheme.surface
                            } else {
                                primary
                            },
                            shape = buttonShape
                        )
                        .border(
                            width = 1.dp,
                            brush = neonRimBrush(primary, secondary, topAlpha = 0.80f, bottomAlpha = 0.38f),
                            shape = buttonShape
                        )
                        .clickable { onToggleSubscribe() }
                        .padding(horizontal = 16.dp, vertical = 10.dp)
                        .testTag("subscribe_button"),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = if (isSubscribed) {
                            androidx.compose.ui.res.stringResource(com.example.R.string.subscribed)
                        } else {
                            androidx.compose.ui.res.stringResource(com.example.R.string.subscribe)
                        },
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = if (isSubscribed) {
                            primary
                        } else {
                            MaterialTheme.colorScheme.onPrimary
                        }
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        val pillPrimary = MaterialTheme.colorScheme.primary
        val pillSecondary = MaterialTheme.colorScheme.secondary
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(androidx.compose.foundation.rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (canShare) {
                val pillShape = androidx.compose.foundation.shape.RoundedCornerShape(24.dp)
                Row(
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .diffusedNeonBoxGlow(
                            startColor = pillPrimary,
                            endColor = pillSecondary,
                            cornerRadius = 24.dp,
                            glowRadius = 8.dp,
                            glowAlpha = 0.18f,
                            shadowAlpha = 0.38f,
                            shadowOffsetY = 2.dp
                        )
                        .clip(pillShape)
                        .background(MaterialTheme.colorScheme.surface, pillShape)
                        .neonSurfaceSheen(pillPrimary, pillSecondary, sheenAlpha = 0.05f, accentAlpha = 0.07f)
                        .border(
                            width = 1.dp,
                            brush = neonRimBrush(pillPrimary, pillSecondary, topAlpha = 0.65f, bottomAlpha = 0.30f),
                            shape = pillShape
                        )
                        .clickable { onShare() }
                        .padding(horizontal = 14.dp, vertical = 10.dp)
                        .testTag("player_share_button"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Share,
                        contentDescription = androidx.compose.ui.res.stringResource(com.example.R.string.share_action),
                        tint = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = androidx.compose.ui.res.stringResource(com.example.R.string.share_action),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }

            val saveShape = androidx.compose.foundation.shape.RoundedCornerShape(24.dp)
            Row(
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .diffusedNeonBoxGlow(
                        startColor = pillPrimary,
                        endColor = pillSecondary,
                        cornerRadius = 24.dp,
                        glowRadius = if (isInWatchLater) 12.dp else 8.dp,
                        glowAlpha = if (isInWatchLater) 0.34f else 0.18f,
                        shadowAlpha = 0.38f,
                        shadowOffsetY = 2.dp
                    )
                    .clip(saveShape)
                    .background(
                        color = if (isInWatchLater) {
                            pillPrimary.copy(alpha = 0.18f)
                        } else {
                            MaterialTheme.colorScheme.surface
                        },
                        shape = saveShape
                    )
                    .neonSurfaceSheen(pillPrimary, pillSecondary, sheenAlpha = 0.05f, accentAlpha = 0.07f)
                    .border(
                        width = 1.dp,
                        brush = neonRimBrush(
                            pillPrimary,
                            pillSecondary,
                            topAlpha = if (isInWatchLater) 0.88f else 0.65f,
                            bottomAlpha = if (isInWatchLater) 0.48f else 0.30f
                        ),
                        shape = saveShape
                    )
                    .clickable { onToggleWatchLater() }
                    .padding(horizontal = 14.dp, vertical = 10.dp)
                    .testTag("player_watch_later_button"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = if (isInWatchLater) Icons.Filled.Bookmark else Icons.Outlined.BookmarkBorder,
                    contentDescription = androidx.compose.ui.res.stringResource(
                        if (isInWatchLater) com.example.R.string.watch_later_saved else com.example.R.string.watch_later_save
                    ),
                    tint = if (isInWatchLater) {
                        pillPrimary
                    } else {
                        MaterialTheme.colorScheme.onSurface
                    },
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = androidx.compose.ui.res.stringResource(
                        if (isInWatchLater) com.example.R.string.watch_later_saved_short_label else com.example.R.string.watch_later_short_label
                    ),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = if (isInWatchLater) {
                        pillPrimary
                    } else {
                        MaterialTheme.colorScheme.onSurface
                    }
                )
            }

            if (canDownload) {
                val dlShape = androidx.compose.foundation.shape.RoundedCornerShape(24.dp)
                Row(
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .diffusedNeonBoxGlow(
                            startColor = pillSecondary,
                            endColor = pillPrimary,
                            cornerRadius = 24.dp,
                            glowRadius = if (isDownloaded) 12.dp else 8.dp,
                            glowAlpha = if (isDownloaded) 0.34f else 0.18f,
                            shadowAlpha = 0.38f,
                            shadowOffsetY = 2.dp
                        )
                        .clip(dlShape)
                        .background(
                            color = if (isDownloaded) {
                                pillSecondary.copy(alpha = 0.18f)
                            } else {
                                MaterialTheme.colorScheme.surface
                            },
                            shape = dlShape
                        )
                        .neonSurfaceSheen(pillSecondary, pillPrimary, sheenAlpha = 0.05f, accentAlpha = 0.07f)
                        .border(
                            width = 1.dp,
                            brush = neonRimBrush(
                                pillSecondary,
                                pillPrimary,
                                topAlpha = if (isDownloaded) 0.88f else 0.65f,
                                bottomAlpha = if (isDownloaded) 0.48f else 0.30f
                            ),
                            shape = dlShape
                        )
                        .clickable { onRequestDownload() }
                        .padding(horizontal = 14.dp, vertical = 10.dp)
                        .testTag("player_download_button"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = if (isDownloaded) Icons.Filled.DownloadDone else Icons.Filled.Download,
                        contentDescription = if (isDownloaded) "Scaricato offline" else "Scarica video o audio",
                        tint = if (isDownloaded) {
                            pillSecondary
                        } else {
                            MaterialTheme.colorScheme.onSurface
                        },
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = androidx.compose.ui.res.stringResource(
                            if (isDownloaded) com.example.R.string.downloaded_short_label else com.example.R.string.download_short_label
                        ),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = if (isDownloaded) {
                            pillSecondary
                        } else {
                            MaterialTheme.colorScheme.onSurface
                        }
                    )
                }
            }

            if (canAddToPlaylist) {
                val plShape = androidx.compose.foundation.shape.RoundedCornerShape(24.dp)
                Row(
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .diffusedNeonBoxGlow(
                            startColor = pillPrimary,
                            endColor = pillSecondary,
                            cornerRadius = 24.dp,
                            glowRadius = 8.dp,
                            glowAlpha = 0.20f,
                            shadowAlpha = 0.38f,
                            shadowOffsetY = 2.dp
                        )
                        .clip(plShape)
                        .background(MaterialTheme.colorScheme.surface, plShape)
                        .neonSurfaceSheen(pillPrimary, pillSecondary, sheenAlpha = 0.05f, accentAlpha = 0.07f)
                        .border(
                            width = 1.dp,
                            brush = neonRimBrush(pillPrimary, pillSecondary, topAlpha = 0.65f, bottomAlpha = 0.30f),
                            shape = plShape
                        )
                        .clickable { onAddToPlaylist() }
                        .padding(horizontal = 14.dp, vertical = 10.dp)
                        .testTag("player_add_to_playlist_button"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.PlaylistAdd,
                        contentDescription = androidx.compose.ui.res.stringResource(com.example.R.string.add_to_playlist_cd),
                        tint = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = androidx.compose.ui.res.stringResource(com.example.R.string.add_to_playlist_action),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }

        if (isDescriptionExpanded && uiState.description.isNotBlank()) {
            Spacer(modifier = Modifier.height(16.dp))
            val descShape = androidx.compose.foundation.shape.RoundedCornerShape(14.dp)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .diffusedNeonBoxGlow(
                        startColor = pillPrimary,
                        endColor = pillSecondary,
                        cornerRadius = 14.dp,
                        glowRadius = 12.dp,
                        glowAlpha = 0.24f,
                        shadowAlpha = 0.48f,
                        shadowOffsetY = 4.dp
                    )
                    .clip(descShape)
                    .background(MaterialTheme.colorScheme.surface)
                    .neonSurfaceSheen(pillPrimary, pillSecondary, sheenAlpha = 0.05f, accentAlpha = 0.07f)
                    .border(
                        width = 1.dp,
                        brush = neonRimBrush(pillPrimary, pillSecondary, topAlpha = 0.62f, bottomAlpha = 0.28f),
                        shape = descShape
                    )
            ) {
                val textColor = MaterialTheme.colorScheme.onSurface.toArgb()
                val linkColor = MaterialTheme.colorScheme.primary.toArgb()
                
                AndroidView(
                    factory = { context ->
                        android.widget.TextView(context).apply {
                            movementMethod = android.text.method.LinkMovementMethod.getInstance()
                            textSize = 14f
                        }
                    },
                    update = { textView ->
                        textView.setTextColor(textColor)
                        textView.setLinkTextColor(linkColor)
                        // Make sure links and HTML formatting from YouTube are parsed properly
                        val formattedText = uiState.description.replace("\n", "<br>")
                        val htmlText = androidx.core.text.HtmlCompat.fromHtml(
                            formattedText, 
                            androidx.core.text.HtmlCompat.FROM_HTML_MODE_COMPACT
                        )
                        textView.text = com.example.utils.TextUtils.handleDescriptionTimestamps(htmlText, onSeekTo)
                    },
                    modifier = Modifier.padding(16.dp)
                )
            }
        }
        
        if (PlaybackManager.isPlaylistSession && PlaybackManager.playlist.isNotEmpty()) {
            Spacer(modifier = Modifier.height(18.dp))
            PlaylistQueueDropdown(
                playlistTitle = PlaybackManager.playlistTitle,
                playlist = PlaybackManager.playlist,
                currentIndex = PlaybackManager.currentIndex,
                onSelectItem = onSelectPlaylistItem
            )
        }

        Spacer(modifier = Modifier.height(24.dp))

        // Comments Section
        if (uiState.isLoadingComments) {
            Box(modifier = Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
            }
        } else if (uiState.commentsDisabled) {
            Text(
                text = "I commenti sono disabilitati per questo video.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(vertical = 16.dp)
            )
        } else if (uiState.comments.isNotEmpty()) {
            CommentsSection(
                comments = uiState.comments
            )
        }
        
        Spacer(modifier = Modifier.height(24.dp))
        
        // Related Items Section
        if (uiState.relatedVideos.isNotEmpty() || uiState.relatedPlaylists.isNotEmpty()) {
            RelatedItemsSection(
                videos = uiState.relatedVideos,
                playlists = uiState.relatedPlaylists,
                onVideoClick = onVideoClick,
                onPlaylistClick = onPlaylistClick,
                onShortClick = onShortClick,
                onChannelClick = onChannelClick
            )
        }
        
        // Add extra space at the bottom to prevent shadow clipping (la barriera invisibile)
        Spacer(modifier = Modifier.height(32.dp))

        // Custom Themed Bottom Menu
    }
}




enum class CommentSortOrder {
    TOP, NEWEST
}

@Composable
fun CommentItemCard(comment: CommentsInfoItem) {
    val primary = MaterialTheme.colorScheme.primary
    val secondary = MaterialTheme.colorScheme.secondary
    val cardShape = androidx.compose.foundation.shape.RoundedCornerShape(16.dp)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .diffusedNeonBoxGlow(
                startColor = primary,
                endColor = secondary,
                cornerRadius = 16.dp,
                glowRadius = 9.dp,
                glowAlpha = 0.16f,
                shadowAlpha = 0.42f,
                shadowOffsetY = 3.dp
            )
            .clip(cardShape)
            .background(MaterialTheme.colorScheme.surface, cardShape)
            .neonSurfaceSheen(primary, secondary, sheenAlpha = 0.04f, accentAlpha = 0.06f)
            .border(
                width = 1.dp,
                brush = neonRimBrush(primary, secondary, topAlpha = 0.50f, bottomAlpha = 0.22f),
                shape = cardShape
            )
            .padding(14.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (comment.isPinned) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = androidx.compose.material.icons.Icons.Default.PushPin,
                        contentDescription = "Fissato",
                        tint = MaterialTheme.colorScheme.secondary,
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        text = "Commento fissato",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.secondary,
                        fontWeight = androidx.compose.ui.text.font.FontWeight.Bold
                    )
                }
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.Top
            ) {
                val avatarUrl = comment.uploaderAvatars?.firstOrNull()?.url
                    ?: comment.thumbnails?.firstOrNull()?.url
                    ?: ""
                val rawName = comment.uploaderName ?: "Utente"
                val cleanedName = if (rawName.startsWith("@")) rawName.removePrefix("@") else rawName
                val initialChar = cleanedName.firstOrNull { it.isLetterOrDigit() }?.uppercaseChar()

                if (avatarUrl.isNotEmpty()) {
                    coil.compose.SubcomposeAsyncImage(
                        model = avatarUrl,
                        contentDescription = "Avatar di $rawName",
                        modifier = Modifier
                            .size(38.dp)
                            .clip(androidx.compose.foundation.shape.CircleShape),
                        contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                        loading = {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(MaterialTheme.colorScheme.surfaceVariant),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = androidx.compose.material.icons.Icons.Default.AccountCircle,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                                    modifier = Modifier.size(24.dp)
                                )
                            }
                        },
                        error = {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.15f)),
                                contentAlignment = Alignment.Center
                            ) {
                                if (initialChar != null) {
                                    Text(
                                        text = initialChar.toString(),
                                        color = MaterialTheme.colorScheme.primary,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = androidx.compose.ui.text.font.FontWeight.Bold
                                    )
                                } else {
                                    Icon(
                                        imageVector = androidx.compose.material.icons.Icons.Default.Person,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                        }
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(androidx.compose.foundation.shape.CircleShape)
                            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.15f)),
                        contentAlignment = Alignment.Center
                    ) {
                        if (initialChar != null) {
                            Text(
                                text = initialChar.toString(),
                                color = MaterialTheme.colorScheme.primary,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = androidx.compose.ui.text.font.FontWeight.Bold
                            )
                        } else {
                            Icon(
                                imageVector = androidx.compose.material.icons.Icons.Default.Person,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Row(
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.weight(1f, fill = false)
                        ) {
                            Text(
                                text = comment.uploaderName ?: "Utente",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = androidx.compose.ui.text.font.FontWeight.Bold,
                                maxLines = 1,
                                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                            )
                            if (comment.isChannelOwner) {
                                Box(
                                    modifier = Modifier
                                        .background(
                                            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.2f),
                                            shape = androidx.compose.foundation.shape.RoundedCornerShape(4.dp)
                                        )
                                        .padding(horizontal = 6.dp, vertical = 2.dp)
                                ) {
                                    Text(
                                        text = "Autore",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary,
                                        fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold
                                    )
                                }
                            }
                        }
                        Text(
                            text = comment.textualUploadDate ?: "",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    Text(
                        text = comment.commentText?.content ?: comment.commentText?.toString() ?: "",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(top = 4.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = androidx.compose.material.icons.Icons.Default.ThumbUp,
                                contentDescription = "Mi piace",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(14.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = if (comment.likeCount > 0) com.example.utils.FormatUtils.formatNumber(comment.likeCount.toLong()) else (comment.textualLikeCount ?: "0"),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        if (comment.isHeartedByUploader) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = androidx.compose.material.icons.Icons.Default.Favorite,
                                    contentDescription = "Cuorato dall'autore",
                                    tint = Color(0xFFFF4081),
                                    modifier = Modifier.size(14.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = "dal creatore",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color(0xFFFF4081)
                                )
                            }
                        }

                        if (comment.replyCount > 0) {
                            Text(
                                text = "${comment.replyCount} ${if (comment.replyCount == 1) "risposta" else "risposte"}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = androidx.compose.ui.text.font.FontWeight.Medium
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun CommentsSection(comments: List<CommentsInfoItem>) {
    var isExpanded by remember { mutableStateOf(false) }
    var sortOrder by remember { mutableStateOf(CommentSortOrder.TOP) }

    val sortedComments = remember(comments, sortOrder) {
        when (sortOrder) {
            CommentSortOrder.TOP -> {
                comments.sortedWith(
                    compareByDescending<CommentsInfoItem> { it.isPinned }
                        .thenByDescending { it.likeCount }
                )
            }
            CommentSortOrder.NEWEST -> {
                // Keep pinned on top if desired, otherwise reverse original feed order or by upload date
                comments.sortedWith(
                    compareByDescending<CommentsInfoItem> { it.isPinned }
                ).reversed().let { rev ->
                    // Keep pinned first even in newest
                    val pinned = comments.filter { it.isPinned }
                    val notPinned = comments.filterNot { it.isPinned }.reversed()
                    pinned + notPinned
                }
            }
        }
    }

    val previewComment = remember(comments) {
        comments.firstOrNull { it.isPinned } ?: comments.firstOrNull()
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        val cPrimary = MaterialTheme.colorScheme.primary
        val cSecondary = MaterialTheme.colorScheme.secondary
        val headerShape = androidx.compose.foundation.shape.RoundedCornerShape(16.dp)
        // Collapsed header / preview card with neon backlight
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .diffusedNeonBoxGlow(
                    startColor = cPrimary,
                    endColor = cSecondary,
                    cornerRadius = 16.dp,
                    glowRadius = if (isExpanded) 13.dp else 9.dp,
                    glowAlpha = if (isExpanded) 0.28f else 0.20f,
                    shadowAlpha = 0.46f,
                    shadowOffsetY = 3.dp
                )
                .clip(headerShape)
                .background(
                    color = MaterialTheme.colorScheme.surface,
                    shape = headerShape
                )
                .neonSurfaceSheen(cPrimary, cSecondary, sheenAlpha = 0.05f, accentAlpha = 0.08f)
                .border(
                    width = 1.dp,
                    brush = neonRimBrush(
                        cPrimary,
                        cSecondary,
                        topAlpha = if (isExpanded) 0.78f else 0.52f,
                        bottomAlpha = 0.26f
                    ),
                    shape = headerShape
                )
                .clickable { isExpanded = !isExpanded }
                .padding(14.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                // Top title row with count and expand/collapse arrow
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = androidx.compose.material.icons.Icons.Default.Comment,
                            contentDescription = "Commenti",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            text = "Commenti",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            fontWeight = androidx.compose.ui.text.font.FontWeight.Bold
                        )
                        Box(
                            modifier = Modifier
                                .background(
                                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.18f),
                                    shape = androidx.compose.foundation.shape.RoundedCornerShape(12.dp)
                                )
                                .padding(horizontal = 8.dp, vertical = 2.dp)
                        ) {
                            Text(
                                text = com.example.utils.FormatUtils.formatNumber(comments.size.toLong()),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = androidx.compose.ui.text.font.FontWeight.Bold
                            )
                        }
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = if (isExpanded) "Comprimi" else "Espandi",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Icon(
                            imageVector = if (isExpanded) androidx.compose.material.icons.Icons.Default.ExpandLess else androidx.compose.material.icons.Icons.Default.ExpandMore,
                            contentDescription = if (isExpanded) "Comprimi" else "Espandi",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }

                // When collapsed: show only the single preview message
                if (!isExpanded && previewComment != null) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                                shape = androidx.compose.foundation.shape.RoundedCornerShape(12.dp)
                            )
                            .padding(10.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val avatarUrl = previewComment.uploaderAvatars?.firstOrNull()?.url
                            ?: previewComment.thumbnails?.firstOrNull()?.url
                            ?: ""
                        val previewRawName = previewComment.uploaderName ?: "Utente"
                        val previewCleanedName = if (previewRawName.startsWith("@")) previewRawName.removePrefix("@") else previewRawName
                        val previewInitialChar = previewCleanedName.firstOrNull { it.isLetterOrDigit() }?.uppercaseChar()

                        if (avatarUrl.isNotEmpty()) {
                            coil.compose.SubcomposeAsyncImage(
                                model = avatarUrl,
                                contentDescription = "Avatar di $previewRawName",
                                modifier = Modifier
                                    .size(28.dp)
                                    .clip(androidx.compose.foundation.shape.CircleShape),
                                contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                                loading = {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .background(MaterialTheme.colorScheme.surfaceVariant),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = androidx.compose.material.icons.Icons.Default.AccountCircle,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                },
                                error = {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.15f)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        if (previewInitialChar != null) {
                                            Text(
                                                text = previewInitialChar.toString(),
                                                color = MaterialTheme.colorScheme.primary,
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = androidx.compose.ui.text.font.FontWeight.Bold
                                            )
                                        } else {
                                            Icon(
                                                imageVector = androidx.compose.material.icons.Icons.Default.Person,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.size(16.dp)
                                            )
                                        }
                                    }
                                }
                            )
                        } else {
                            Box(
                                modifier = Modifier
                                    .size(28.dp)
                                    .clip(androidx.compose.foundation.shape.CircleShape)
                                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.15f)),
                                contentAlignment = Alignment.Center
                            ) {
                                if (previewInitialChar != null) {
                                    Text(
                                        text = previewInitialChar.toString(),
                                        color = MaterialTheme.colorScheme.primary,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = androidx.compose.ui.text.font.FontWeight.Bold
                                    )
                                } else {
                                    Icon(
                                        imageVector = androidx.compose.material.icons.Icons.Default.Person,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                        }

                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = previewComment.uploaderName ?: "Utente",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary,
                                    fontWeight = androidx.compose.ui.text.font.FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                                )
                                if (previewComment.isPinned) {
                                    Icon(
                                        imageVector = androidx.compose.material.icons.Icons.Default.PushPin,
                                        contentDescription = "Fissato",
                                        tint = MaterialTheme.colorScheme.secondary,
                                        modifier = Modifier.size(11.dp)
                                    )
                                }
                            }
                            Text(
                                text = previewComment.commentText?.content ?: previewComment.commentText?.toString() ?: "",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.85f),
                                maxLines = 1,
                                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }

        // When expanded: dedicated backlit container with sorting tabs (Più popolari / Più recenti) and full comments list
        if (isExpanded) {
            val expandedShape = androidx.compose.foundation.shape.RoundedCornerShape(18.dp)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .diffusedNeonBoxGlow(
                        startColor = cPrimary,
                        endColor = cSecondary,
                        cornerRadius = 18.dp,
                        glowRadius = 12.dp,
                        glowAlpha = 0.25f,
                        shadowAlpha = 0.48f,
                        shadowOffsetY = 4.dp
                    )
                    .clip(expandedShape)
                    .background(
                        color = MaterialTheme.colorScheme.surface,
                        shape = expandedShape
                    )
                    .neonSurfaceSheen(cPrimary, cSecondary, sheenAlpha = 0.045f, accentAlpha = 0.07f)
                    .border(
                        width = 1.dp,
                        brush = neonRimBrush(cPrimary, cSecondary, topAlpha = 0.66f, bottomAlpha = 0.28f),
                        shape = expandedShape
                    )
                    .padding(14.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    // Sorting Selector Tabs: Più popolari & Più recenti
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        // Top Comments Tab
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(androidx.compose.foundation.shape.RoundedCornerShape(10.dp))
                                .background(
                                    if (sortOrder == CommentSortOrder.TOP)
                                        MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)
                                    else
                                        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
                                )
                                .border(
                                    width = 1.dp,
                                    color = if (sortOrder == CommentSortOrder.TOP)
                                        MaterialTheme.colorScheme.primary
                                    else
                                        Color.Transparent,
                                    shape = androidx.compose.foundation.shape.RoundedCornerShape(10.dp)
                                )
                                .clickable { sortOrder = CommentSortOrder.TOP }
                                .padding(vertical = 8.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = androidx.compose.material.icons.Icons.Default.ThumbUp,
                                    contentDescription = null,
                                    tint = if (sortOrder == CommentSortOrder.TOP)
                                        MaterialTheme.colorScheme.primary
                                    else
                                        MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(15.dp)
                                )
                                Text(
                                    text = "Più popolari",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (sortOrder == CommentSortOrder.TOP)
                                        MaterialTheme.colorScheme.primary
                                    else
                                        MaterialTheme.colorScheme.onSurfaceVariant,
                                    fontWeight = if (sortOrder == CommentSortOrder.TOP)
                                        androidx.compose.ui.text.font.FontWeight.Bold
                                    else
                                        androidx.compose.ui.text.font.FontWeight.Medium
                                )
                            }
                        }

                        // Newest Comments Tab
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(androidx.compose.foundation.shape.RoundedCornerShape(10.dp))
                                .background(
                                    if (sortOrder == CommentSortOrder.NEWEST)
                                        MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)
                                    else
                                        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
                                )
                                .border(
                                    width = 1.dp,
                                    color = if (sortOrder == CommentSortOrder.NEWEST)
                                        MaterialTheme.colorScheme.primary
                                    else
                                        Color.Transparent,
                                    shape = androidx.compose.foundation.shape.RoundedCornerShape(10.dp)
                                )
                                .clickable { sortOrder = CommentSortOrder.NEWEST }
                                .padding(vertical = 8.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = androidx.compose.material.icons.Icons.Default.Sort,
                                    contentDescription = null,
                                    tint = if (sortOrder == CommentSortOrder.NEWEST)
                                        MaterialTheme.colorScheme.primary
                                    else
                                        MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = "Più recenti",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (sortOrder == CommentSortOrder.NEWEST)
                                        MaterialTheme.colorScheme.primary
                                    else
                                        MaterialTheme.colorScheme.onSurfaceVariant,
                                    fontWeight = if (sortOrder == CommentSortOrder.NEWEST)
                                        androidx.compose.ui.text.font.FontWeight.Bold
                                    else
                                        androidx.compose.ui.text.font.FontWeight.Medium
                                )
                            }
                        }
                    }

                    // Comments items list
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        sortedComments.forEach { comment ->
                            CommentItemCard(comment = comment)
                        }
                    }
                }
            }
        }
    }
}


@Composable
fun RelatedItemsSection(
    videos: List<StreamInfoItem>,
    playlists: List<PlaylistInfoItem>,
    onVideoClick: (String) -> Unit,
    onPlaylistClick: (String) -> Unit,
    onShortClick: (List<VideoMock>, Int) -> Unit = { _, _ -> },
    onChannelClick: (String, String, String) -> Unit = { _, _, _ -> }
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        if (videos.isNotEmpty() || playlists.isNotEmpty()) {
            Text(
                text = "Video consigliati",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                fontWeight = androidx.compose.ui.text.font.FontWeight.Bold,
                modifier = Modifier.padding(horizontal = 4.dp)
            )
        }

        playlists.forEach { playlist ->
            val plChannelUrl = playlist.uploaderUrl ?: ""
            val plAuthor = playlist.uploaderName ?: "Sconosciuto"
            val playlistMock = com.example.VideoMock(
                id = playlist.url ?: "",
                title = playlist.name ?: "Senza titolo",
                author = plAuthor,
                views = "${playlist.streamCount} video",
                duration = "",
                thumbnailUrl = com.example.data.ChannelAvatarResolver.normalizeUrl(
                    playlist.thumbnails.firstOrNull()?.url
                ),
                avatarUrl = com.example.data.ChannelAvatarResolver.lookupCached(plChannelUrl, plAuthor),
                isPlaylist = true,
                videoCount = playlist.streamCount,
                channelUrl = plChannelUrl
            )
            com.example.ui.VideoItem(
                video = playlistMock,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp),
                onClick = { onPlaylistClick(playlist.url ?: "") },
                onChannelClick = {
                    if (playlistMock.channelUrl.isNotEmpty()) {
                        onChannelClick(playlistMock.channelUrl, playlistMock.author, playlistMock.avatarUrl)
                    }
                }
            )
        }

        val relatedVideoMocks = remember(videos) {
            videos.map { video ->
                val isShort = video.isShortFormContent || (video.url?.contains("/shorts/") == true)
                val vChannelUrl = video.uploaderUrl ?: ""
                val vAuthor = video.uploaderName ?: "Sconosciuto"
                val vAvatar = com.example.data.ChannelAvatarResolver.normalizeUrl(
                    video.uploaderAvatars?.maxByOrNull { it.width }?.url
                        ?: video.uploaderAvatars?.firstOrNull()?.url
                ).ifBlank {
                    com.example.data.ChannelAvatarResolver.lookupCached(vChannelUrl, vAuthor)
                }
                com.example.VideoMock(
                    id = video.url ?: "",
                    title = video.name ?: "Senza titolo",
                    author = vAuthor,
                    views = buildString {
                        if (video.viewCount >= 0) {
                            append("${com.example.utils.FormatUtils.formatNumber(video.viewCount)} visualizzazioni")
                        }
                        if (!isShort && !video.textualUploadDate.isNullOrEmpty()) {
                            if (isNotEmpty()) append(" • ")
                            append(video.textualUploadDate)
                        }
                    },
                    duration = if (!isShort && video.duration > 0) com.example.utils.FormatUtils.formatTime(video.duration * 1000L) else "",
                    thumbnailUrl = com.example.data.ChannelAvatarResolver.normalizeUrl(
                        video.thumbnails.firstOrNull()?.url
                    ),
                    avatarUrl = vAvatar,
                    isPlaylist = false,
                    isShort = isShort,
                    channelUrl = vChannelUrl
                )
            }
        }

        val relatedShortsMocks = remember(relatedVideoMocks) {
            relatedVideoMocks.filter { it.isShort }
        }

        // Render consecutive Shorts 2 per row using ShortItem, and regular Videos 1 per row using VideoItem
        var i = 0
        while (i < relatedVideoMocks.size) {
            val item = relatedVideoMocks[i]
            if (item.isShort) {
                val nextItem = relatedVideoMocks.getOrNull(i + 1)?.takeIf { it.isShort }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    com.example.ui.ShortItem(
                        video = item,
                        modifier = Modifier.weight(1f),
                        onClick = {
                            val idx = relatedShortsMocks.indexOfFirst { it.id == item.id }.coerceAtLeast(0)
                            onShortClick(if (relatedShortsMocks.isNotEmpty()) relatedShortsMocks else listOf(item), idx)
                        },
                        onChannelClick = {
                            onChannelClick(item.channelUrl, item.author, item.avatarUrl)
                        }
                    )
                    if (nextItem != null) {
                        com.example.ui.ShortItem(
                            video = nextItem,
                            modifier = Modifier.weight(1f),
                            onClick = {
                                val idx = relatedShortsMocks.indexOfFirst { it.id == nextItem.id }.coerceAtLeast(0)
                                onShortClick(if (relatedShortsMocks.isNotEmpty()) relatedShortsMocks else listOf(nextItem), idx)
                            },
                            onChannelClick = {
                                onChannelClick(nextItem.channelUrl, nextItem.author, nextItem.avatarUrl)
                            }
                        )
                    } else {
                        Spacer(modifier = Modifier.weight(1f))
                    }
                }
                i += if (nextItem != null) 2 else 1
            } else {
                com.example.ui.VideoItem(
                    video = item,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp),
                    onClick = { onVideoClick(item.id) },
                    onChannelClick = {
                        onChannelClick(item.channelUrl, item.author, item.avatarUrl)
                    }
                )
                i += 1
            }
        }
    }
}

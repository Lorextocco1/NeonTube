package com.example.ui

import android.content.pm.ActivityInfo
import android.net.Uri
import android.os.Bundle
import android.view.LayoutInflater
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.activity.compose.BackHandler
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.VerticalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.PlaylistAdd
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.DownloadDone
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.ThumbUp
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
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
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import coil.compose.AsyncImage
import com.example.R
import com.example.VideoMock
import com.example.downloads.DownloadTarget
import com.example.player.NeonMediaService
import com.example.player.PlaybackNotificationBridge
import com.example.player.rememberManagedMediaController
import com.example.setImmersiveMode
import com.example.utils.ContextUtils
import com.example.utils.FormatUtils
import com.example.utils.ShareUtils
import com.example.viewmodel.LocalDownloadState
import com.example.viewmodel.LocalLibraryState
import com.example.viewmodel.ShortDetailState
import com.example.viewmodel.ShortsViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@OptIn(UnstableApi::class)
@Composable
fun ShortsPlayerOverlay(
    initialShorts: List<VideoMock>,
    initialIndex: Int,
    discoverRelatedShorts: Boolean,
    onClose: () -> Unit,
    onChannelClick: (String, String, String) -> Unit = { _, _, _ -> },
    viewModel: ShortsViewModel = viewModel()
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val libraryState = LocalLibraryState.current
    val downloadState = LocalDownloadState.current

    LaunchedEffect(initialShorts, initialIndex, discoverRelatedShorts) {
        viewModel.setQueue(initialShorts, initialIndex, discoverRelatedShorts)
    }

    val queue = if (uiState.queue.isNotEmpty() && uiState.queue.firstOrNull()?.id == initialShorts.firstOrNull()?.id) {
        uiState.queue
    } else {
        initialShorts
    }
    val safeInitialPage = initialIndex.coerceIn(0, (queue.size - 1).coerceAtLeast(0))
    val pagerState = rememberPagerState(
        initialPage = safeInitialPage,
        pageCount = { queue.size }
    )

    LaunchedEffect(pagerState.currentPage, queue.size) {
        viewModel.onPageChanged(pagerState.currentPage)
    }

    // Lock to portrait and immersive full-screen immediately while Shorts player is open
    DisposableEffect(Unit) {
        val activity = ContextUtils.findActivity(context)
        val previousOrientation = activity?.requestedOrientation ?: ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
        activity?.setImmersiveMode(true)
        onDispose {
            activity?.requestedOrientation = previousOrientation
            activity?.setImmersiveMode(false)
        }
    }

    BackHandler(enabled = true) {
        onClose()
    }

    val exoPlayer = rememberManagedMediaController()
    val coroutineScope = rememberCoroutineScope()

    var isPlaying by remember { mutableStateOf(false) }
    var currentProgress by remember { mutableStateOf(0f) }
    var showPlayPauseOverlay by remember { mutableStateOf(true) }
    var overlayInteractionTick by remember { mutableIntStateOf(0) }
    var lastLoadedShortStream by remember { mutableStateOf<String?>(null) }

    // Always show center Play/Pause when opening or scrolling to a new Short
    LaunchedEffect(pagerState.currentPage) {
        showPlayPauseOverlay = true
        overlayInteractionTick++
    }

    // Auto-hide center Play/Pause after 5 seconds
    LaunchedEffect(showPlayPauseOverlay, pagerState.currentPage, overlayInteractionTick) {
        if (showPlayPauseOverlay) {
            delay(5000L)
            showPlayPauseOverlay = false
        }
    }

    // Wire Next/Previous notification actions to VerticalPager Shorts scrolling
    DisposableEffect(pagerState.currentPage, queue.size) {
        PlaybackNotificationBridge.hasNextProvider = { pagerState.currentPage < queue.lastIndex }
        PlaybackNotificationBridge.hasPreviousProvider = { pagerState.currentPage > 0 }
        onDispose { }
    }

    LaunchedEffect(queue.size) {
        PlaybackNotificationBridge.nextEvents.collect {
            if (pagerState.currentPage < queue.lastIndex) {
                coroutineScope.launch {
                    pagerState.animateScrollToPage(pagerState.currentPage + 1)
                }
            }
        }
    }

    LaunchedEffect(queue.size) {
        PlaybackNotificationBridge.previousEvents.collect {
            if (pagerState.currentPage > 0) {
                coroutineScope.launch {
                    pagerState.animateScrollToPage(pagerState.currentPage - 1)
                }
            }
        }
    }

    DisposableEffect(lifecycleOwner, exoPlayer) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_PAUSE -> exoPlayer?.pause()
                else -> {}
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)

        val listener = object : Player.Listener {
            override fun onIsPlayingChanged(playing: Boolean) {
                isPlaying = playing
            }
        }
        exoPlayer?.let { player ->
            player.repeatMode = Player.REPEAT_MODE_ONE
            isPlaying = player.isPlaying
            player.addListener(listener)
        }

        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            exoPlayer?.removeListener(listener)
        }
    }

    val activeVideo = queue.getOrNull(pagerState.settledPage)
    val activeDetail = activeVideo?.let { uiState.details[it.id] }
    val activeStreamUrl = activeDetail?.streamUrl
    var lastRecordedShortKey by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(pagerState.settledPage, activeVideo?.id, activeStreamUrl, activeDetail?.title, activeDetail?.sourceVideoUrl) {
        val currentShort = activeVideo ?: return@LaunchedEffect
        val stream = activeStreamUrl ?: return@LaunchedEffect
        val resolvedHistoryId = activeDetail?.sourceVideoUrl?.takeIf { it.isNotBlank() } ?: currentShort.id
        val key = "${pagerState.settledPage}|$resolvedHistoryId|$stream"
        if (key != lastRecordedShortKey && resolvedHistoryId.isNotBlank() && !resolvedHistoryId.startsWith("offline://")) {
            lastRecordedShortKey = key
            val resolvedViews = activeDetail?.viewCount?.takeIf { it >= 0L }?.let {
                "${FormatUtils.formatNumber(it)} vis."
            } ?: currentShort.views
            libraryState.onRecordWatchHistory(
                currentShort.copy(
                    id = resolvedHistoryId,
                    title = activeDetail?.title?.takeIf { it.isNotBlank() } ?: currentShort.title,
                    author = activeDetail?.uploaderName?.takeIf { it.isNotBlank() } ?: currentShort.author,
                    views = resolvedViews,
                    avatarUrl = activeDetail?.uploaderAvatarUrl?.takeIf { it.isNotBlank() } ?: currentShort.avatarUrl,
                    channelUrl = activeDetail?.uploaderUrl?.takeIf { it.isNotBlank() } ?: currentShort.channelUrl,
                    isShort = true
                )
            )
        }
    }

    LaunchedEffect(exoPlayer, pagerState.settledPage, activeStreamUrl, activeDetail?.offlineAudioUri) {
        val player = exoPlayer ?: return@LaunchedEffect
        val audioExtra = activeDetail?.offlineAudioUri
        val key = "${pagerState.settledPage}|$activeStreamUrl|${audioExtra ?: ""}"
        if (activeStreamUrl.isNullOrEmpty()) {
            lastLoadedShortStream = null
            player.stop()
            player.clearMediaItems()
            currentProgress = 0f
        } else if (key != lastLoadedShortStream) {
            lastLoadedShortStream = key
            currentProgress = 0f
            val title = activeDetail?.title?.takeIf { it.isNotBlank() } ?: activeVideo?.title ?: "Short"
            val artist = activeDetail?.uploaderName?.takeIf { it.isNotBlank() } ?: activeVideo?.author ?: "NeonTube"
            val artwork = activeVideo?.thumbnailUrl?.takeIf { it.isNotBlank() }
                ?: activeDetail?.uploaderAvatarUrl
                ?: ""
            val metadataBuilder = MediaMetadata.Builder()
                .setTitle(title)
                .setArtist(artist)
                .setAlbumTitle("NeonTube Shorts")
                .setMediaType(MediaMetadata.MEDIA_TYPE_VIDEO)
            if (artwork.isNotBlank()) {
                metadataBuilder.setArtworkUri(Uri.parse(artwork))
            }
            if (!audioExtra.isNullOrBlank()) {
                metadataBuilder.setExtras(
                    Bundle().apply {
                        putString(NeonMediaService.EXTRA_OFFLINE_AUDIO_URI, audioExtra)
                    }
                )
            }
            val mediaItem = MediaItem.Builder()
                .setMediaId(activeDetail?.sourceVideoUrl?.takeIf { it.isNotBlank() } ?: activeVideo?.id ?: activeStreamUrl)
                .setUri(Uri.parse(activeStreamUrl))
                .setMediaMetadata(metadataBuilder.build())
                .build()
            player.repeatMode = Player.REPEAT_MODE_ONE
            player.setMediaItem(mediaItem)
            player.prepare()
            player.playWhenReady = true
            isPlaying = true
        }
    }

    LaunchedEffect(exoPlayer, isPlaying, activeStreamUrl) {
        val player = exoPlayer ?: return@LaunchedEffect
        while (isPlaying && !activeStreamUrl.isNullOrEmpty()) {
            val dur = player.duration
            val pos = player.currentPosition
            currentProgress = if (dur > 0) (pos.toFloat() / dur.toFloat()).coerceIn(0f, 1f) else 0f
            delay(100L)
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .testTag("shorts_player_screen")
    ) {
        VerticalPager(
            state = pagerState,
            modifier = Modifier.fillMaxSize()
        ) { page ->
            val video = queue[page]
            val detail = uiState.details[video.id]
            val isSettledActivePage = (page == pagerState.settledPage)
            val isSubscribed = detail?.uploaderUrl?.let { uiState.subscribedUrls.contains(it) } == true
            val resolvedUrl = detail?.sourceVideoUrl?.takeIf { it.isNotBlank() } ?: video.id
            val offlineDownloadId = detail?.offlineDownloadId
                ?: video.id.takeIf { it.startsWith("offline://") }?.removePrefix("offline://")
            val canInteractOnlineUrl = resolvedUrl.isNotBlank() && !resolvedUrl.startsWith("offline://")
            val canAddToPlaylist = (offlineDownloadId != null) || canInteractOnlineUrl
            val isInWatchLater = canInteractOnlineUrl && libraryState.watchLaterIds.contains(resolvedUrl)
            val isDownloaded = canInteractOnlineUrl && downloadState.downloadedVideoUrls.contains(resolvedUrl)

            ShortsReelPage(
                video = video,
                detail = detail,
                isSubscribed = isSubscribed,
                isInWatchLater = isInWatchLater,
                isDownloaded = isDownloaded,
                canDownload = canInteractOnlineUrl,
                canShare = canInteractOnlineUrl,
                canAddToPlaylist = canAddToPlaylist,
                isActivePage = isSettledActivePage,
                exoPlayer = exoPlayer,
                isPlaying = isPlaying,
                currentProgress = if (isSettledActivePage) currentProgress else 0f,
                showPlayPauseOverlay = showPlayPauseOverlay && isSettledActivePage,
                onScreenTap = {
                    showPlayPauseOverlay = !showPlayPauseOverlay
                    if (showPlayPauseOverlay) {
                        overlayInteractionTick++
                    }
                },
                onTogglePlayPause = {
                    val player = exoPlayer ?: return@ShortsReelPage
                    if (player.isPlaying) {
                        player.pause()
                    } else {
                        player.play()
                    }
                    showPlayPauseOverlay = true
                    overlayInteractionTick++
                },
                onToggleSubscribe = {
                    viewModel.toggleSubscription(video.id)
                },
                onToggleWatchLater = {
                    if (canInteractOnlineUrl) {
                        val resolvedViews = detail?.viewCount?.takeIf { it >= 0L }?.let {
                            "${FormatUtils.formatNumber(it)} vis."
                        } ?: video.views
                        libraryState.onToggleWatchLater(
                            video.copy(
                                id = resolvedUrl,
                                title = detail?.title?.takeIf { it.isNotBlank() } ?: video.title,
                                author = detail?.uploaderName?.takeIf { it.isNotBlank() } ?: video.author,
                                views = resolvedViews,
                                avatarUrl = detail?.uploaderAvatarUrl?.takeIf { it.isNotBlank() } ?: video.avatarUrl,
                                channelUrl = detail?.uploaderUrl?.takeIf { it.isNotBlank() } ?: video.channelUrl,
                                isShort = true
                            )
                        )
                    }
                },
                onRequestDownload = {
                    if (canInteractOnlineUrl) {
                        val resolvedViews = detail?.viewCount?.takeIf { it >= 0L }?.let {
                            "${FormatUtils.formatNumber(it)} vis."
                        } ?: video.views
                        downloadState.onRequestDownload(
                            DownloadTarget.SingleVideo(
                                videoUrl = resolvedUrl,
                                title = detail?.title?.takeIf { it.isNotBlank() } ?: video.title,
                                author = detail?.uploaderName?.takeIf { it.isNotBlank() } ?: video.author,
                                thumbnailUrl = video.thumbnailUrl,
                                avatarUrl = detail?.uploaderAvatarUrl?.takeIf { it.isNotBlank() } ?: video.avatarUrl,
                                isShort = true,
                                duration = video.duration,
                                views = resolvedViews,
                                channelUrl = detail?.uploaderUrl?.takeIf { it.isNotBlank() } ?: video.channelUrl
                            )
                        )
                    }
                },
                onShare = {
                    if (canInteractOnlineUrl) {
                        ShareUtils.shareContent(
                            context = context,
                            url = resolvedUrl,
                            title = detail?.title?.takeIf { it.isNotBlank() } ?: video.title
                        )
                    }
                },
                onAddToPlaylist = {
                    if (offlineDownloadId != null) {
                        downloadState.onOpenOfflinePlaylistPicker(offlineDownloadId)
                    } else if (canInteractOnlineUrl) {
                        val resolvedViews = detail?.viewCount?.takeIf { it >= 0L }?.let {
                            "${FormatUtils.formatNumber(it)} vis."
                        } ?: video.views
                        libraryState.onOpenAddToPlaylist(
                            video.copy(
                                id = resolvedUrl,
                                title = detail?.title?.takeIf { it.isNotBlank() } ?: video.title,
                                author = detail?.uploaderName?.takeIf { it.isNotBlank() } ?: video.author,
                                views = resolvedViews,
                                avatarUrl = detail?.uploaderAvatarUrl?.takeIf { it.isNotBlank() } ?: video.avatarUrl,
                                channelUrl = detail?.uploaderUrl?.takeIf { it.isNotBlank() } ?: video.channelUrl,
                                isShort = true
                            )
                        )
                    }
                },
                onChannelClick = onChannelClick
            )
        }

        // Top-left Back Button
        IconButton(
            onClick = onClose,
            modifier = Modifier
                .align(Alignment.TopStart)
                .statusBarsPadding()
                .padding(16.dp)
                .size(48.dp)
                .diffusedNeonCircleGlow(
                    glowColor = MaterialTheme.colorScheme.primary,
                    glowRadius = 11.dp,
                    glowAlpha = 0.32f,
                    shadowAlpha = 0.50f
                )
                .clip(CircleShape)
                .background(Color.Black.copy(alpha = 0.62f), CircleShape)
                .border(
                    width = 1.dp,
                    brush = neonRimBrush(
                        MaterialTheme.colorScheme.primary,
                        MaterialTheme.colorScheme.secondary,
                        topAlpha = 0.78f,
                        bottomAlpha = 0.34f
                    ),
                    shape = CircleShape
                )
                .testTag("shorts_back_button")
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                contentDescription = "Indietro",
                tint = MaterialTheme.colorScheme.primary
            )
        }
    }
}

@OptIn(UnstableApi::class)
@Composable
private fun ShortsReelPage(
    video: VideoMock,
    detail: ShortDetailState?,
    isSubscribed: Boolean,
    isInWatchLater: Boolean,
    isDownloaded: Boolean,
    canDownload: Boolean,
    canShare: Boolean,
    canAddToPlaylist: Boolean,
    isActivePage: Boolean,
    exoPlayer: Player?,
    isPlaying: Boolean,
    currentProgress: Float,
    showPlayPauseOverlay: Boolean,
    onScreenTap: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onToggleSubscribe: () -> Unit,
    onToggleWatchLater: () -> Unit,
    onRequestDownload: () -> Unit,
    onShare: () -> Unit,
    onAddToPlaylist: () -> Unit,
    onChannelClick: (String, String, String) -> Unit = { _, _, _ -> }
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .pointerInput(Unit) {
                detectTapGestures(
                    onTap = { onScreenTap() }
                )
            }
    ) {
        // Background thumbnail so swiping is instantaneous
        if (video.thumbnailUrl.isNotEmpty()) {
            AsyncImage(
                model = video.thumbnailUrl,
                contentDescription = video.title,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop
            )
        }

        // Video player rendered on settled active page
        if (isActivePage && !detail?.streamUrl.isNullOrEmpty()) {
            AndroidView(
                factory = { ctx ->
                    (LayoutInflater.from(ctx).inflate(R.layout.view_neon_player, null) as PlayerView).apply {
                        player = exoPlayer
                        useController = false
                        resizeMode = AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                        setShutterBackgroundColor(android.graphics.Color.TRANSPARENT)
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
        }

        // Loading / Error indicator
        if (isActivePage && detail?.isLoading == true && detail.streamUrl == null) {
            CircularProgressIndicator(
                modifier = Modifier.align(Alignment.Center),
                color = MaterialTheme.colorScheme.primary
            )
        } else if (isActivePage && detail?.error != null && detail.streamUrl == null) {
            Text(
                text = detail.error,
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodyMedium,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(horizontal = 32.dp)
            )
        }

        // Bottom gradient scrim for contrast
        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .height(275.dp)
                .background(
                    Brush.verticalGradient(
                        0.0f to Color.Transparent,
                        0.32f to Color.Black.copy(alpha = 0.22f),
                        0.68f to Color.Black.copy(alpha = 0.62f),
                        1.0f to Color.Black.copy(alpha = 0.92f)
                    )
                )
        )

        // Centered Play / Pause Button (auto-hides after 5s or on screen tap)
        AnimatedVisibility(
            visible = showPlayPauseOverlay,
            enter = fadeIn() + scaleIn(initialScale = 0.85f),
            exit = fadeOut() + scaleOut(targetScale = 0.85f),
            modifier = Modifier.align(Alignment.Center)
        ) {
            val primary = MaterialTheme.colorScheme.primary
            val secondary = MaterialTheme.colorScheme.secondary
            IconButton(
                onClick = onTogglePlayPause,
                modifier = Modifier
                    .size(84.dp)
                    .diffusedNeonCircleGlow(
                        glowColor = primary,
                        glowRadius = 18.dp,
                        glowAlpha = 0.44f,
                        shadowAlpha = 0.56f
                    )
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.64f), CircleShape)
                    .border(
                        width = 1.5.dp,
                        brush = neonRimBrush(primary, secondary, topAlpha = 0.88f, bottomAlpha = 0.42f),
                        shape = CircleShape
                    )
                    .testTag("shorts_play_pause_button")
            ) {
                Icon(
                    imageVector = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                    contentDescription = if (isPlaying) "Pausa" else "Riproduci",
                    tint = primary,
                    modifier = Modifier.size(46.dp)
                )
            }
        }

        // Bottom Overlay: Title on left, Core Channel Info & Subscribe on Bottom-Right
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .navigationBarsPadding()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.Bottom
            ) {
                // Bottom-left: Short title
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = 16.dp)
                ) {
                    Text(
                        text = detail?.title?.takeIf { it.isNotBlank() } ?: video.title,
                        style = MaterialTheme.typography.titleMedium.copy(
                            shadow = Shadow(
                                color = Color.Black.copy(alpha = 0.9f),
                                offset = Offset(1f, 1f),
                                blurRadius = 6f
                            )
                        ),
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                // Bottom-right: Core Data (Likes/Views, Share, Watch Later, Download, Channel Avatar, Name, Subscribers, Subscribe Button)
                Column(
                    horizontalAlignment = Alignment.End,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    val likeCount = detail?.likeCount ?: -1L
                    val viewCount = detail?.viewCount ?: -1L

                    if (likeCount >= 0L) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier
                                .background(Color.Black.copy(alpha = 0.45f), RoundedCornerShape(14.dp))
                                .border(
                                    width = 1.dp,
                                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.35f),
                                    shape = RoundedCornerShape(14.dp)
                                )
                                .padding(horizontal = 10.dp, vertical = 6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.ThumbUp,
                                contentDescription = "Mi piace",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = FormatUtils.formatNumber(likeCount),
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = Color.White
                            )
                        }
                    }

                    if (viewCount >= 0L) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            modifier = Modifier
                                .background(Color.Black.copy(alpha = 0.45f), RoundedCornerShape(12.dp))
                                .padding(horizontal = 8.dp, vertical = 4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Visibility,
                                contentDescription = "Visualizzazioni",
                                tint = Color.White.copy(alpha = 0.85f),
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = FormatUtils.formatNumber(viewCount),
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White
                            )
                        }
                    }

                    val primary = MaterialTheme.colorScheme.primary
                    val secondary = MaterialTheme.colorScheme.secondary

                    if (canShare) {
                        IconButton(
                            onClick = onShare,
                            modifier = Modifier
                                .size(48.dp)
                                .diffusedNeonCircleGlow(
                                    glowColor = primary,
                                    glowRadius = 10.dp,
                                    glowAlpha = 0.28f,
                                    shadowAlpha = 0.45f
                                )
                                .clip(CircleShape)
                                .background(
                                    color = Color.Black.copy(alpha = 0.56f),
                                    shape = CircleShape
                                )
                                .border(
                                    width = 1.dp,
                                    brush = neonRimBrush(primary, secondary, topAlpha = 0.72f, bottomAlpha = 0.30f),
                                    shape = CircleShape
                                )
                                .testTag("shorts_share_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Share,
                                contentDescription = stringResource(R.string.share_action),
                                tint = Color.White,
                                modifier = Modifier.size(21.dp)
                            )
                        }
                    }

                    // Right-side icon-only Watch Later button
                    IconButton(
                        onClick = onToggleWatchLater,
                        modifier = Modifier
                            .size(48.dp)
                            .diffusedNeonCircleGlow(
                                glowColor = primary,
                                glowRadius = if (isInWatchLater) 14.dp else 10.dp,
                                glowAlpha = if (isInWatchLater) 0.42f else 0.26f,
                                shadowAlpha = 0.45f
                            )
                            .clip(CircleShape)
                            .background(
                                color = if (isInWatchLater) {
                                    primary.copy(alpha = 0.25f)
                                } else {
                                    Color.Black.copy(alpha = 0.56f)
                                },
                                shape = CircleShape
                            )
                            .border(
                                width = 1.dp,
                                brush = neonRimBrush(
                                    primary,
                                    secondary,
                                    topAlpha = if (isInWatchLater) 0.92f else 0.65f,
                                    bottomAlpha = if (isInWatchLater) 0.52f else 0.28f
                                ),
                                shape = CircleShape
                            )
                            .testTag("shorts_watch_later_button")
                    ) {
                        Icon(
                            imageVector = if (isInWatchLater) Icons.Filled.Bookmark else Icons.Outlined.BookmarkBorder,
                            contentDescription = stringResource(
                                if (isInWatchLater) R.string.watch_later_saved else R.string.watch_later_save
                            ),
                            tint = if (isInWatchLater) primary else Color.White,
                            modifier = Modifier.size(22.dp)
                        )
                    }

                    if (canDownload) {
                        IconButton(
                            onClick = onRequestDownload,
                            modifier = Modifier
                                .size(48.dp)
                                .diffusedNeonCircleGlow(
                                    glowColor = secondary,
                                    glowRadius = if (isDownloaded) 14.dp else 10.dp,
                                    glowAlpha = if (isDownloaded) 0.42f else 0.26f,
                                    shadowAlpha = 0.45f
                                )
                                .clip(CircleShape)
                                .background(
                                    color = if (isDownloaded) {
                                        secondary.copy(alpha = 0.25f)
                                    } else {
                                        Color.Black.copy(alpha = 0.56f)
                                    },
                                    shape = CircleShape
                                )
                                .border(
                                    width = 1.dp,
                                    brush = neonRimBrush(
                                        secondary,
                                        primary,
                                        topAlpha = if (isDownloaded) 0.92f else 0.65f,
                                        bottomAlpha = if (isDownloaded) 0.52f else 0.28f
                                    ),
                                    shape = CircleShape
                                )
                                .testTag("shorts_download_button")
                        ) {
                            Icon(
                                imageVector = if (isDownloaded) Icons.Filled.DownloadDone else Icons.Filled.Download,
                                contentDescription = if (isDownloaded) "Scaricato offline" else "Scarica Short o audio",
                                tint = if (isDownloaded) secondary else Color.White,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }

                    if (canAddToPlaylist) {
                        IconButton(
                            onClick = onAddToPlaylist,
                            modifier = Modifier
                                .size(48.dp)
                                .diffusedNeonCircleGlow(
                                    glowColor = primary,
                                    glowRadius = 10.dp,
                                    glowAlpha = 0.28f,
                                    shadowAlpha = 0.45f
                                )
                                .clip(CircleShape)
                                .background(
                                    color = Color.Black.copy(alpha = 0.56f),
                                    shape = CircleShape
                                )
                                .border(
                                    width = 1.dp,
                                    brush = neonRimBrush(primary, secondary, topAlpha = 0.72f, bottomAlpha = 0.30f),
                                    shape = CircleShape
                                )
                                .testTag("shorts_add_to_playlist_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.PlaylistAdd,
                                contentDescription = stringResource(R.string.add_to_playlist_cd),
                                tint = Color.White,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }

                    // Channel Avatar + Name + Subscribers on Bottom-Right
                    val avatarUrl = detail?.uploaderAvatarUrl?.takeIf { it.isNotEmpty() } ?: video.avatarUrl
                    val channelName = detail?.uploaderName?.takeIf { it.isNotBlank() } ?: video.author
                    val channelUrl = detail?.uploaderUrl?.takeIf { it.isNotEmpty() } ?: video.channelUrl
                    val subscriberCount = detail?.subscriberCount ?: 0L

                    Column(horizontalAlignment = Alignment.End) {
                        Box(
                            modifier = Modifier
                                .size(50.dp)
                                .diffusedNeonCircleGlow(
                                    glowColor = primary,
                                    glowRadius = 12.dp,
                                    glowAlpha = 0.36f,
                                    shadowAlpha = 0.50f
                                )
                                .border(
                                    width = 1.5.dp,
                                    brush = neonRimBrush(primary, secondary, topAlpha = 0.88f, bottomAlpha = 0.45f),
                                    shape = CircleShape
                                )
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.surface)
                                .then(
                                    if (channelUrl.isNotEmpty()) {
                                        Modifier.clickable {
                                            onChannelClick(channelUrl, channelName, avatarUrl)
                                        }
                                    } else {
                                        Modifier
                                    }
                                )
                                .testTag("shorts_channel_avatar"),
                            contentAlignment = Alignment.Center
                        ) {
                            if (avatarUrl.isNotEmpty()) {
                                AsyncImage(
                                    model = avatarUrl,
                                    contentDescription = channelName,
                                    modifier = Modifier.fillMaxSize(),
                                    contentScale = ContentScale.Crop
                                )
                            } else {
                                Text(
                                    text = channelName.take(1).uppercase(),
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(6.dp))

                        Text(
                            text = channelName,
                            style = MaterialTheme.typography.titleSmall.copy(
                                shadow = Shadow(
                                    color = Color.Black.copy(alpha = 0.9f),
                                    offset = Offset(1f, 1f),
                                    blurRadius = 6f
                                )
                            ),
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            textAlign = TextAlign.End,
                            modifier = if (channelUrl.isNotEmpty()) {
                                Modifier.clickable {
                                    onChannelClick(channelUrl, channelName, avatarUrl)
                                }
                            } else {
                                Modifier
                            }
                        )

                        if (subscriberCount > 0L) {
                            Text(
                                text = "${FormatUtils.formatNumber(subscriberCount)} iscritti",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White.copy(alpha = 0.8f),
                                textAlign = TextAlign.End
                            )
                        }
                    }

                    // Subscribe Button on Bottom-Right
                    if (!detail?.uploaderUrl.isNullOrEmpty()) {
                        val buttonShape = RoundedCornerShape(24.dp)
                        Box(
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .diffusedNeonBoxGlow(
                                    startColor = primary,
                                    endColor = secondary,
                                    cornerRadius = 24.dp,
                                    glowRadius = if (isSubscribed) 8.dp else 13.dp,
                                    glowAlpha = if (isSubscribed) 0.18f else 0.38f,
                                    shadowAlpha = 0.45f,
                                    shadowOffsetY = 3.dp
                                )
                                .clip(buttonShape)
                                .background(
                                    color = if (isSubscribed) {
                                        MaterialTheme.colorScheme.surface.copy(alpha = 0.92f)
                                    } else {
                                        primary
                                    },
                                    shape = buttonShape
                                )
                                .border(
                                    width = 1.dp,
                                    brush = neonRimBrush(primary, secondary, topAlpha = 0.85f, bottomAlpha = 0.40f),
                                    shape = buttonShape
                                )
                                .clickable { onToggleSubscribe() }
                                .padding(horizontal = 18.dp, vertical = 10.dp)
                                .testTag("shorts_subscribe_button"),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = if (isSubscribed) {
                                    stringResource(R.string.subscribed)
                                } else {
                                    stringResource(R.string.subscribe)
                                },
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = if (isSubscribed) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.onPrimary
                                }
                            )
                        }
                    }
                }
            }

            // Thin Neon Progress Bar at Bottom Edge
            LinearProgressIndicator(
                progress = { currentProgress },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(2.5.dp),
                color = MaterialTheme.colorScheme.primary,
                trackColor = Color.White.copy(alpha = 0.15f)
            )
        }
    }
}

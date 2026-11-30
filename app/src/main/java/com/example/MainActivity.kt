package com.example

import android.Manifest
import android.content.Intent
import android.content.res.Configuration
import android.os.Build
import androidx.compose.ui.platform.LocalConfiguration
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.ThumbUp
import androidx.compose.material.icons.filled.ThumbDown
import androidx.compose.material.icons.filled.PlaylistPlay
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.foundation.border
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.Brush
import androidx.compose.material3.*
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import coil.compose.AsyncImage
import com.example.ui.FloatingSearchBar
import com.example.ui.theme.MyApplicationTheme
import com.example.viewmodel.VideoViewModel

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.zIndex
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.data.AppDatabase
import com.example.data.SubscriptionRepository
import com.example.notifications.NeonNotificationManager
import com.example.notifications.NotificationScheduler
import com.example.ui.AppRoutes
import com.example.ui.ChannelScreen
import com.example.ui.DownloadConfigDialog
import com.example.ui.DownloadStorageSettingsDialog
import com.example.ui.DownloadsScreen
import com.example.ui.FloatingBottomBar
import com.example.ui.FloatingBottomBarReservedHeight
import com.example.ui.LibraryScreen
import com.example.ui.ShortsPlayerOverlay
import com.example.ui.SubscriptionsScreen
import com.example.viewmodel.DownloadCompositionState
import com.example.viewmodel.DownloadViewModel
import com.example.viewmodel.LibraryCompositionState
import com.example.viewmodel.LibraryViewModel
import com.example.viewmodel.LocalDownloadState
import com.example.viewmodel.LocalLibraryState
import java.net.URLEncoder
import java.nio.charset.StandardCharsets

private data class ShortsLaunchRequest(
    val shorts: List<VideoMock>,
    val initialIndex: Int,
    val discoverRelatedShorts: Boolean
)

private data class NotificationLaunchPayload(
    val videoUrl: String,
    val isShort: Boolean,
    val title: String,
    val channelName: String,
    val channelUrl: String,
    val thumbnailUrl: String,
    val avatarUrl: String
)

class MainActivity : ComponentActivity() {
  private var pendingNotificationLaunch by mutableStateOf<NotificationLaunchPayload?>(null)

  private fun parseNotificationIntent(intent: Intent?) {
    val videoUrl = intent?.getStringExtra(NeonNotificationManager.EXTRA_VIDEO_URL)
    if (!videoUrl.isNullOrBlank()) {
      pendingNotificationLaunch = NotificationLaunchPayload(
        videoUrl = videoUrl,
        isShort = intent.getBooleanExtra(NeonNotificationManager.EXTRA_IS_SHORT, false),
        title = intent.getStringExtra(NeonNotificationManager.EXTRA_VIDEO_TITLE) ?: "",
        channelName = intent.getStringExtra(NeonNotificationManager.EXTRA_CHANNEL_NAME) ?: "",
        channelUrl = intent.getStringExtra(NeonNotificationManager.EXTRA_CHANNEL_URL) ?: "",
        thumbnailUrl = intent.getStringExtra(NeonNotificationManager.EXTRA_THUMBNAIL_URL) ?: "",
        avatarUrl = intent.getStringExtra(NeonNotificationManager.EXTRA_AVATAR_URL) ?: ""
      )
      intent.removeExtra(NeonNotificationManager.EXTRA_VIDEO_URL)
    }
  }

  override fun onNewIntent(intent: Intent) {
    super.onNewIntent(intent)
    setIntent(intent)
    parseNotificationIntent(intent)
  }

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    NeonNotificationManager.ensureChannel(this)
    parseNotificationIntent(intent)
    enableEdgeToEdge()
    setContent {
      MyApplicationTheme(darkTheme = true) { // Forcing dark theme for neon effect
        val navController = rememberNavController()
        val navBackStackEntry by navController.currentBackStackEntryAsState()
        val currentRoute = navBackStackEntry?.destination?.route
        val libraryViewModel: LibraryViewModel = viewModel()
        val libraryUiState by libraryViewModel.uiState.collectAsStateWithLifecycle()
        val libraryPickerTarget by libraryViewModel.pickerTarget.collectAsStateWithLifecycle()
        val libraryPickerMemberships by libraryViewModel.pickerMembershipIds.collectAsStateWithLifecycle()
        val libraryCompositionState = remember(
          libraryUiState.watchLaterIds,
          libraryUiState.savedPlaylistIds
        ) {
          LibraryCompositionState(
            watchLaterIds = libraryUiState.watchLaterIds,
            savedPlaylistIds = libraryUiState.savedPlaylistIds,
            onToggleWatchLater = { libraryViewModel.toggleWatchLater(it) },
            onToggleSavedPlaylist = { libraryViewModel.toggleSavedPlaylist(it) },
            onRecordWatchHistory = { libraryViewModel.recordWatchHistory(it) },
            onReportWatchProgress = { url, sec -> libraryViewModel.reportWatchProgress(url, sec) },
            onOpenAddToPlaylist = { video -> libraryViewModel.openAddToPlaylistPicker(video) }
          )
        }
        val downloadViewModel: DownloadViewModel = viewModel()
        val downloadUiState by downloadViewModel.uiState.collectAsStateWithLifecycle()
        val downloadDialogState by downloadViewModel.dialogState.collectAsStateWithLifecycle()
        val offlinePickerTarget by downloadViewModel.offlinePickerTarget.collectAsStateWithLifecycle()
        val offlinePickerMemberships by downloadViewModel.offlinePickerMembershipIds.collectAsStateWithLifecycle()
        var showQuickStorageDialog by remember { mutableStateOf(false) }
        val downloadCompositionState = remember(
          downloadUiState.downloadedVideoUrls,
          downloadUiState.downloadedPlaylistUrls
        ) {
          DownloadCompositionState(
            downloadedVideoUrls = downloadUiState.downloadedVideoUrls,
            downloadedPlaylistUrls = downloadUiState.downloadedPlaylistUrls,
            onRequestDownload = { target -> downloadViewModel.openDownloadDialog(target) },
            onOpenOfflinePlaylistPicker = { downloadId ->
              downloadViewModel.openOfflinePlaylistPickerByDownloadId(downloadId)
            }
          )
        }
        var globalVideoUrl by remember { mutableStateOf<String?>(null) }
        var isPlayerMinimized by remember { mutableStateOf(false) }
        var activeShortsRequest by remember { mutableStateOf<ShortsLaunchRequest?>(null) }

        val networkMonitor = remember(applicationContext) {
          com.example.network.NetworkMonitor(applicationContext)
        }
        DisposableEffect(networkMonitor) {
          onDispose {
            networkMonitor.release()
          }
        }
        val isOnline by networkMonitor.isOnline.collectAsStateWithLifecycle()

        LaunchedEffect(isOnline) {
          if (!isOnline) {
            libraryViewModel.dismissAddToPlaylistPicker()
            downloadViewModel.dismissDownloadDialog()
            val activeVideo = globalVideoUrl
            if (activeVideo != null && !activeVideo.startsWith("offline://")) {
              PlaybackManager.clear()
              globalVideoUrl = null
              isPlayerMinimized = false
            }
            val activeShorts = activeShortsRequest
            if (activeShorts != null && activeShorts.shorts.none { it.id.startsWith("offline://") }) {
              PlaybackManager.clear()
              activeShortsRequest = null
            }
          }
        }

        val startupPermissionLauncher = rememberLauncherForActivityResult(
          contract = ActivityResultContracts.RequestPermission()
        ) { _ -> }

        LaunchedEffect(Unit) {
          if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            !NeonNotificationManager.hasNotificationPermission(applicationContext)
          ) {
            startupPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
          }
        }

        var hasEnabledChannelNotifications by remember { mutableStateOf(false) }

        LaunchedEffect(Unit) {
          val repo = SubscriptionRepository(
            AppDatabase.getInstance(applicationContext).subscriptionDao()
          )
          var triggeredStartupCheck = false
          repo.hasAnyNotificationsEnabled.collect { hasEnabled ->
            hasEnabledChannelNotifications = hasEnabled
            NotificationScheduler.syncPeriodicChecks(applicationContext, hasEnabled)
            if (hasEnabled && !triggeredStartupCheck) {
              triggeredStartupCheck = true
              NotificationScheduler.triggerImmediateCheck(applicationContext)
            }
          }
        }

        val appLifecycleOwner = LocalLifecycleOwner.current
        DisposableEffect(appLifecycleOwner, hasEnabledChannelNotifications) {
          val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME && hasEnabledChannelNotifications) {
              NotificationScheduler.triggerThrottledCheck(applicationContext)
            }
          }
          appLifecycleOwner.lifecycle.addObserver(observer)
          onDispose {
            appLifecycleOwner.lifecycle.removeObserver(observer)
          }
        }

        LaunchedEffect(pendingNotificationLaunch, isOnline) {
          val payload = pendingNotificationLaunch ?: return@LaunchedEffect
          if (!isOnline) {
            pendingNotificationLaunch = null
            return@LaunchedEffect
          }
          if (payload.isShort && payload.videoUrl.contains("/shorts/")) {
            globalVideoUrl = null
            isPlayerMinimized = false
            PlaybackManager.clear()
            activeShortsRequest = ShortsLaunchRequest(
              shorts = listOf(
                VideoMock(
                  id = payload.videoUrl,
                  title = payload.title,
                  author = payload.channelName,
                  views = "",
                  duration = "",
                  thumbnailUrl = payload.thumbnailUrl,
                  avatarUrl = payload.avatarUrl,
                  isShort = true,
                  channelUrl = payload.channelUrl
                )
              ),
              initialIndex = 0,
              discoverRelatedShorts = true
            )
          } else if (payload.videoUrl.contains("watch?v=") || payload.videoUrl.contains("youtu.be/")) {
            activeShortsRequest = null
            PlaybackManager.clear()
            globalVideoUrl = payload.videoUrl
          } else if (payload.channelUrl.isNotBlank()) {
            navController.navigate(
              AppRoutes.channelRoute(payload.channelUrl, payload.channelName, payload.avatarUrl)
            )
          }
          pendingNotificationLaunch = null
        }

        val showBottomBar = isOnline && activeShortsRequest == null && (globalVideoUrl == null || isPlayerMinimized)
        val listBottomPadding = (if (showBottomBar) FloatingBottomBarReservedHeight else 0.dp) +
          if (activeShortsRequest == null && globalVideoUrl != null && isPlayerMinimized) 88.dp else 0.dp
        val navigateToChannel: (String, String, String) -> Unit = { url, name, avatar ->
          if (isOnline && url.isNotBlank()) {
            navController.navigate(AppRoutes.channelRoute(url, name, avatar))
          }
        }

        CompositionLocalProvider(
          LocalLibraryState provides libraryCompositionState,
          LocalDownloadState provides downloadCompositionState
        ) {
        Scaffold(modifier = Modifier.fillMaxSize()) { innerPadding ->
          Box(modifier = Modifier.fillMaxSize()) {
            if (!isOnline) {
              DownloadsScreen(
                modifier = Modifier.padding(innerPadding),
                bottomPadding = listBottomPadding,
                isOfflineOnlyMode = true,
                onBack = {},
                onPlayOfflineVideo = { downloadId ->
                  activeShortsRequest = null
                  globalVideoUrl = "offline://$downloadId"
                },
                onPlayOfflineShorts = { shortsQueue, idx ->
                  globalVideoUrl = null
                  isPlayerMinimized = false
                  PlaybackManager.clear()
                  activeShortsRequest = ShortsLaunchRequest(
                    shorts = shortsQueue,
                    initialIndex = idx,
                    discoverRelatedShorts = false
                  )
                },
                downloadViewModel = downloadViewModel
              )
            } else {
            NavHost(
              navController = navController,
              startDestination = AppRoutes.HOME,
              modifier = Modifier.padding(innerPadding)
            ) {
              composable(AppRoutes.HOME) {
                HomeScreen(
                  bottomPadding = listBottomPadding,
                  onVideoClick = { video ->
                    if (video.isChannel) {
                      navigateToChannel(video.channelUrl, video.title, video.avatarUrl)
                    } else if (video.isPlaylist) {
                      val encodedUrl = URLEncoder.encode(video.id, StandardCharsets.UTF_8.toString())
                      navController.navigate("playlist/$encodedUrl")
                    } else if (video.isShort) {
                      globalVideoUrl = null
                      isPlayerMinimized = false
                      PlaybackManager.clear()
                      activeShortsRequest = ShortsLaunchRequest(
                        shorts = listOf(video),
                        initialIndex = 0,
                        discoverRelatedShorts = true
                      )
                    } else {
                      activeShortsRequest = null
                      PlaybackManager.clear()
                      globalVideoUrl = video.id
                    }
                  },
                  onShortClick = { shortsQueue, idx ->
                    globalVideoUrl = null
                    isPlayerMinimized = false
                    PlaybackManager.clear()
                    activeShortsRequest = ShortsLaunchRequest(
                      shorts = shortsQueue,
                      initialIndex = idx,
                      discoverRelatedShorts = true
                    )
                  },
                  onChannelClick = navigateToChannel
                )
              }
              composable(AppRoutes.SUBSCRIPTIONS) {
                SubscriptionsScreen(
                  bottomPadding = listBottomPadding,
                  onVideoClick = { video ->
                    activeShortsRequest = null
                    PlaybackManager.clear()
                    globalVideoUrl = video.id
                  },
                  onShortClick = { shortsQueue, idx ->
                    globalVideoUrl = null
                    isPlayerMinimized = false
                    PlaybackManager.clear()
                    activeShortsRequest = ShortsLaunchRequest(
                      shorts = shortsQueue,
                      initialIndex = idx,
                      discoverRelatedShorts = false
                    )
                  },
                  onChannelClick = navigateToChannel
                )
              }
              composable(AppRoutes.LIBRARY) {
                LibraryScreen(
                  bottomPadding = listBottomPadding,
                  onVideoClick = { video ->
                    activeShortsRequest = null
                    PlaybackManager.clear()
                    globalVideoUrl = video.id
                  },
                  onShortClick = { shortsQueue, idx ->
                    globalVideoUrl = null
                    isPlayerMinimized = false
                    PlaybackManager.clear()
                    activeShortsRequest = ShortsLaunchRequest(
                      shorts = shortsQueue,
                      initialIndex = idx,
                      discoverRelatedShorts = false
                    )
                  },
                  onChannelClick = navigateToChannel,
                  onPlaylistClick = { url ->
                    if (url.isNotBlank()) {
                      val encodedUrl = URLEncoder.encode(url, StandardCharsets.UTF_8.toString())
                      navController.navigate("playlist/$encodedUrl")
                    }
                  },
                  onDownloadsClick = {
                    navController.navigate(AppRoutes.DOWNLOADS)
                  },
                  viewModel = libraryViewModel
                )
              }
              composable(AppRoutes.DOWNLOADS) {
                DownloadsScreen(
                  bottomPadding = listBottomPadding,
                  onBack = { navController.popBackStack() },
                  onPlayOfflineVideo = { downloadId ->
                    activeShortsRequest = null
                    globalVideoUrl = "offline://$downloadId"
                  },
                  onPlayOfflineShorts = { shortsQueue, idx ->
                    globalVideoUrl = null
                    isPlayerMinimized = false
                    PlaybackManager.clear()
                    activeShortsRequest = ShortsLaunchRequest(
                      shorts = shortsQueue,
                      initialIndex = idx,
                      discoverRelatedShorts = false
                    )
                  },
                  downloadViewModel = downloadViewModel
                )
              }
              composable(AppRoutes.PLAYLIST) { backStackEntry ->
                val encodedUrl = backStackEntry.arguments?.getString("playlistUrl") ?: ""
                val playlistUrl = java.net.URLDecoder.decode(encodedUrl, StandardCharsets.UTF_8.toString())
                PlaylistScreen(
                  playlistUrl = playlistUrl,
                  onBack = { navController.popBackStack() },
                  onVideoClick = { video ->
                    if (video.isShort) {
                      globalVideoUrl = null
                      isPlayerMinimized = false
                      activeShortsRequest = ShortsLaunchRequest(
                        shorts = listOf(video),
                        initialIndex = 0,
                        discoverRelatedShorts = true
                      )
                    } else {
                      activeShortsRequest = null
                      globalVideoUrl = video.id
                    }
                  },
                  onShortClick = { shortsQueue, idx ->
                    globalVideoUrl = null
                    isPlayerMinimized = false
                    PlaybackManager.clear()
                    activeShortsRequest = ShortsLaunchRequest(
                      shorts = shortsQueue,
                      initialIndex = idx,
                      discoverRelatedShorts = true
                    )
                  },
                  onChannelClick = navigateToChannel,
                  bottomPadding = listBottomPadding
                )
              }
              composable(AppRoutes.CHANNEL) { backStackEntry ->
                val channelUrl = backStackEntry.arguments?.getString("url") ?: ""
                val channelName = backStackEntry.arguments?.getString("name") ?: ""
                val avatarUrl = backStackEntry.arguments?.getString("avatar") ?: ""
                ChannelScreen(
                  channelUrl = channelUrl,
                  channelName = channelName,
                  avatarUrl = avatarUrl,
                  bottomPadding = listBottomPadding,
                  onBack = { navController.popBackStack() },
                  onVideoClick = { video ->
                    activeShortsRequest = null
                    PlaybackManager.clear()
                    globalVideoUrl = video.id
                  },
                  onShortClick = { shortsQueue, idx ->
                    globalVideoUrl = null
                    isPlayerMinimized = false
                    PlaybackManager.clear()
                    activeShortsRequest = ShortsLaunchRequest(
                      shorts = shortsQueue,
                      initialIndex = idx,
                      discoverRelatedShorts = false
                    )
                  },
                  onPlaylistClick = { url ->
                    if (url.isNotBlank()) {
                      val encodedUrl = URLEncoder.encode(url, StandardCharsets.UTF_8.toString())
                      navController.navigate("playlist/$encodedUrl")
                    }
                  }
                )
              }
            }
            }

            if (globalVideoUrl != null) {
              com.example.GlobalPlayerOverlay(
                videoUrl = globalVideoUrl!!,
                bottomPadding = innerPadding.calculateBottomPadding() +
                  (if (isOnline) FloatingBottomBarReservedHeight else 0.dp),
                onClose = {
                  globalVideoUrl = null
                  isPlayerMinimized = false
                },
                onVideoClick = { url ->
                  if (isOnline || url.startsWith("offline://")) {
                    activeShortsRequest = null
                    globalVideoUrl = url
                  }
                },
                onPlaylistClick = { url ->
                  if (isOnline) {
                    globalVideoUrl = null
                    isPlayerMinimized = false
                    val encodedUrlClick = URLEncoder.encode(url, StandardCharsets.UTF_8.toString())
                    navController.navigate("playlist/$encodedUrlClick")
                  }
                },
                onShortClick = { shortsQueue, idx ->
                  globalVideoUrl = null
                  isPlayerMinimized = false
                  PlaybackManager.clear()
                  activeShortsRequest = ShortsLaunchRequest(
                    shorts = shortsQueue,
                    initialIndex = idx,
                    discoverRelatedShorts = true
                  )
                },
                onChannelClick = navigateToChannel,
                onMinimizedChange = { minimized ->
                  isPlayerMinimized = minimized
                }
              )
            }

            activeShortsRequest?.let { request ->
              key(request) {
                ShortsPlayerOverlay(
                  initialShorts = request.shorts,
                  initialIndex = request.initialIndex,
                  discoverRelatedShorts = request.discoverRelatedShorts,
                  onClose = { activeShortsRequest = null },
                  onChannelClick = { url, name, avatar ->
                    activeShortsRequest = null
                    navigateToChannel(url, name, avatar)
                  }
                )
              }
            }

            AnimatedVisibility(
              visible = showBottomBar,
              enter = slideInVertically(initialOffsetY = { it }) + fadeIn(),
              exit = slideOutVertically(targetOffsetY = { it }) + fadeOut(),
              modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = innerPadding.calculateBottomPadding())
                .zIndex(2f)
            ) {
              FloatingBottomBar(
                currentRoute = currentRoute,
                onNavigate = { targetRoute ->
                  if (currentRoute != targetRoute) {
                    navController.navigate(targetRoute) {
                      popUpTo(navController.graph.findStartDestination().id) {
                        saveState = true
                      }
                      launchSingleTop = true
                      restoreState = true
                    }
                  }
                }
              )
            }

            downloadDialogState?.let { sheetState ->
              DownloadConfigDialog(
                sheetState = sheetState,
                storageMode = downloadUiState.storageMode,
                customFolderName = downloadUiState.customFolderName,
                onDismiss = { downloadViewModel.dismissDownloadDialog() },
                onOpenStorageSettings = { showQuickStorageDialog = true },
                onStartSingleDownload = { target, includeVideo, selVideo, selAudio, selDubbing ->
                  downloadViewModel.startSingleDownload(target, includeVideo, selVideo, selAudio, selDubbing)
                },
                onStartPlaylistDownload = { target, includeVideo, maxH, vLabel, aTier, aLabel, dub ->
                  downloadViewModel.startPlaylistDownload(target, includeVideo, maxH, vLabel, aTier, aLabel, dub)
                }
              )
            }

            if (showQuickStorageDialog) {
              DownloadStorageSettingsDialog(
                storageMode = downloadUiState.storageMode,
                customFolderName = downloadUiState.customFolderName,
                onDismiss = { showQuickStorageDialog = false },
                onSelectInternal = {
                  downloadViewModel.setInternalStorage()
                  showQuickStorageDialog = false
                },
                onSelectCustomFolder = { uri ->
                  downloadViewModel.setCustomFolderUri(uri)
                  showQuickStorageDialog = false
                }
              )
            }

            libraryPickerTarget?.let { targetVideo ->
              val options = remember(libraryUiState.customPlaylists, libraryPickerMemberships) {
                libraryUiState.customPlaylists.map { summary ->
                  com.example.ui.PlaylistPickerOption(
                    playlistId = summary.playlistId,
                    title = summary.title,
                    thumbnailUrl = summary.thumbnailUrl,
                    itemCount = summary.itemCount,
                    isSelected = libraryPickerMemberships.contains(summary.playlistId)
                  )
                }
              }
              com.example.ui.PlaylistPickerSheet(
                target = com.example.ui.PlaylistPickerTarget(
                  title = targetVideo.title,
                  author = targetVideo.author,
                  thumbnailUrl = targetVideo.thumbnailUrl,
                  isShort = targetVideo.isShort,
                  isOffline = false
                ),
                playlists = options,
                onDismiss = { libraryViewModel.dismissAddToPlaylistPicker() },
                onCreateAndAdd = { name -> libraryViewModel.createCustomPlaylistAndAdd(name) },
                onTogglePlaylist = { playlistId -> libraryViewModel.toggleTargetInCustomPlaylist(playlistId) }
              )
            }

            offlinePickerTarget?.let { targetEntity ->
              val options = remember(downloadUiState.offlineCustomPlaylists, offlinePickerMemberships) {
                downloadUiState.offlineCustomPlaylists.map { summary ->
                  com.example.ui.PlaylistPickerOption(
                    playlistId = summary.playlistId,
                    title = summary.title,
                    thumbnailUrl = summary.thumbnailUri ?: "",
                    itemCount = summary.itemCount,
                    isSelected = offlinePickerMemberships.contains(summary.playlistId)
                  )
                }
              }
              com.example.ui.PlaylistPickerSheet(
                target = com.example.ui.PlaylistPickerTarget(
                  title = targetEntity.title,
                  author = targetEntity.author,
                  thumbnailUrl = targetEntity.thumbnailUri ?: "",
                  isShort = targetEntity.isShort && !targetEntity.isAudioOnly,
                  isOffline = true
                ),
                playlists = options,
                onDismiss = { downloadViewModel.dismissOfflinePlaylistPicker() },
                onCreateAndAdd = { name -> downloadViewModel.createOfflineCustomPlaylistAndAdd(name) },
                onTogglePlaylist = { playlistId -> downloadViewModel.toggleTargetInOfflineCustomPlaylist(playlistId) }
              )
            }
          }
        }
        }
      }
    }
  }
}

@Immutable
data class VideoMock(
    val id: String,
    val title: String,
    val author: String,
    val views: String,
    val duration: String,
    val thumbnailUrl: String,
    val avatarUrl: String = "",
    val likes: String = "",
    val dislikes: String = "",
    val isPlaylist: Boolean = false,
    val videoCount: Long = 0,
    val isMusic: Boolean = false,
    val isShort: Boolean = false,
    val channelUrl: String = "",
    val isChannel: Boolean = false,
    val subscriberCount: Long = -1L,
    val channelDescription: String = ""
)

val popularItalianVideos = listOf(
    VideoMock("1", "SFERA EBBASTA - VISIERA A BECCO (Prod. Charlie Charles)", "Sfera Ebbasta", "54M visualizzazioni", "3:45", "https://picsum.photos/seed/sfera/800/450"),
    VideoMock("2", "Il Collegio 7 - La prima puntata", "RaiPlay", "2.1M visualizzazioni", "1:15:30", "https://picsum.photos/seed/collegio/800/450"),
    VideoMock("3", "LA NOSTRA NUOVA CASA! \uD83C\uDFE1", "Me contro Te", "10M visualizzazioni", "12:05", "https://picsum.photos/seed/mecontrote/800/450"),
    VideoMock("4", "Non ho mai visto nulla di simile... (ASSURDO)", "FavijTV", "4.5M visualizzazioni", "15:20", "https://picsum.photos/seed/favij/800/450"),
    VideoMock("5", "Come fare la PIZZA NAPOLETANA a casa", "Vincenzo's Plate", "1.2M visualizzazioni", "10:11", "https://picsum.photos/seed/pizza/800/450")
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    modifier: Modifier = Modifier, 
    bottomPadding: Dp = 0.dp,
    viewModel: VideoViewModel = viewModel(),
    onVideoClick: (VideoMock) -> Unit = {},
    onShortClick: (List<VideoMock>, Int) -> Unit = { _, _ -> },
    onChannelClick: (String, String, String) -> Unit = { _, _, _ -> }
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    LaunchedEffect(Unit) {
        viewModel.initSubscriptions(context)
    }

    val videos by viewModel.videos.collectAsStateWithLifecycle()
    val isLoading by viewModel.isLoading.collectAsStateWithLifecycle()
    val hasActiveSearch by viewModel.hasActiveSearch.collectAsStateWithLifecycle()
    val subscribedChannelUrls by viewModel.subscribedChannelUrls.collectAsStateWithLifecycle()

    BackHandler(enabled = hasActiveSearch) {
        viewModel.loadHomeFeed()
    }
    
    val pullRefreshState = rememberPullToRefreshState()
    val gridState = rememberLazyGridState()
    
    val shouldLoadMore by remember {
        derivedStateOf {
            val lastVisibleItem = gridState.layoutInfo.visibleItemsInfo.lastOrNull() ?: return@derivedStateOf false
            lastVisibleItem.index >= gridState.layoutInfo.totalItemsCount - 3
        }
    }
    
    LaunchedEffect(shouldLoadMore) {
        if (shouldLoadMore && videos.isNotEmpty()) {
            viewModel.loadMore()
        }
    }
    
    val isPaginating by viewModel.isPaginating.collectAsStateWithLifecycle()
    
    PullToRefreshBox(
        isRefreshing = isLoading && !isPaginating,
        onRefresh = { viewModel.refresh() },
        state = pullRefreshState,
        modifier = modifier.fillMaxSize()
    ) {
        LazyVerticalGrid(
            columns = GridCells.Fixed(2),
            state = gridState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = 96.dp,
                bottom = 16.dp + bottomPadding
            ),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            items(
                items = videos,
                key = { video -> "${video.id}|${video.isChannel}|${video.isPlaylist}|${video.isShort}" },
                contentType = { video ->
                    when {
                        video.isChannel -> "channel"
                        video.isShort -> "short"
                        else -> "video"
                    }
                },
                span = { video -> GridItemSpan(if (video.isShort) 1 else 2) }
            ) { video ->
                if (video.isChannel) {
                    com.example.ui.ChannelSearchItem(
                        channel = video,
                        isSubscribed = subscribedChannelUrls.contains(video.channelUrl),
                        modifier = Modifier.fillMaxWidth(),
                        onClick = {
                            onChannelClick(video.channelUrl, video.title, video.avatarUrl)
                        },
                        onToggleSubscribe = {
                            viewModel.toggleChannelSubscription(video)
                        }
                    )
                } else if (video.isShort) {
                    com.example.ui.ShortItem(
                        video = video,
                        modifier = Modifier.fillMaxWidth(),
                        onClick = {
                            val shortsInList = videos.filter { it.isShort }
                            val idx = shortsInList.indexOfFirst { it.id == video.id }.coerceAtLeast(0)
                            onShortClick(if (shortsInList.isNotEmpty()) shortsInList else listOf(video), idx)
                        },
                        onChannelClick = {
                            onChannelClick(video.channelUrl, video.author, video.avatarUrl)
                        }
                    )
                } else {
                    com.example.ui.VideoItem(
                        video = video,
                        modifier = Modifier.fillMaxWidth(),
                        onClick = { onVideoClick(video) },
                        onChannelClick = {
                            onChannelClick(video.channelUrl, video.author, video.avatarUrl)
                        }
                    )
                }
            }
            if (isPaginating) {
                item(span = { GridItemSpan(2) }) {
                    Box(
                        modifier = Modifier.fillMaxWidth().padding(16.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                    }
                }
            }
        }
        
        FloatingSearchBar(
            modifier = Modifier.align(Alignment.TopCenter),
            hasActiveSearch = hasActiveSearch,
            onClearSearch = { viewModel.loadHomeFeed() },
            onSearch = { query -> 
                viewModel.searchVideos(query) 
            }
        )
    }
}


@Composable
fun VideoItemOld(
    video: VideoMock,
    modifier: Modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
    onClick: () -> Unit = {}
) {
    val configuration = LocalConfiguration.current
    val isLandscape = configuration.orientation == Configuration.ORIENTATION_LANDSCAPE

    Box(
        modifier = modifier
            .shadow(
                elevation = 8.dp, 
                shape = RoundedCornerShape(16.dp), 
                ambientColor = MaterialTheme.colorScheme.primary, 
                spotColor = MaterialTheme.colorScheme.secondary
            )
            .border(
                width = 1.dp,
                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.5f),
                shape = RoundedCornerShape(16.dp)
            )
            .clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.surface)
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
                            .clip(RoundedCornerShape(topStart = 16.dp, bottomStart = 16.dp)),
                        contentScale = ContentScale.Crop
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
                                    .clip(RoundedCornerShape(topStart = 16.dp, bottomStart = 16.dp))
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
                                .background(Color.Black.copy(alpha = 0.8f), RoundedCornerShape(4.dp))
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
                        .padding(16.dp)
                ) {
                    Text(
                        text = video.title,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (video.avatarUrl.isNotEmpty()) {
                            AsyncImage(
                                model = video.avatarUrl,
                                contentDescription = "Avatar di ${video.author}",
                                modifier = Modifier
                                    .size(32.dp)
                                    .clip(CircleShape),
                                contentScale = ContentScale.Crop
                            )
                        } else {
                            Box(
                                modifier = Modifier
                                    .size(32.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.2f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = video.author.take(1).uppercase(),
                                    color = MaterialTheme.colorScheme.primary,
                                    style = MaterialTheme.typography.titleSmall
                                )
                            }
                        }
                        
                        Spacer(modifier = Modifier.width(10.dp))
                        
                        Column {
                            Text(
                                text = video.author,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.8f)
                            )
                            Text(
                                text = video.views,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                            )
                        }
                    }
                    
                    if (video.likes.isNotEmpty() || video.dislikes.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(12.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (video.likes.isNotEmpty()) {
                                Icon(
                                    imageVector = Icons.Default.ThumbUp,
                                    contentDescription = "Mi piace",
                                    tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f),
                                    modifier = Modifier.size(16.dp)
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
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = video.dislikes,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
                                )
                            }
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
                            .clip(RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp)),
                        contentScale = ContentScale.Crop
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
                                    .clip(RoundedCornerShape(topStart = 16.dp))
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
                                .background(Color.Black.copy(alpha = 0.8f), RoundedCornerShape(4.dp))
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
                        .padding(bottom = 12.dp)
                ) {
                    if (video.avatarUrl.isNotEmpty()) {
                        AsyncImage(
                            model = video.avatarUrl,
                            contentDescription = "Avatar di ${video.author}",
                            modifier = Modifier
                                .size(40.dp)
                                .clip(CircleShape),
                            contentScale = ContentScale.Crop
                        )
                    } else {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(CircleShape)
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
                        
                        if (video.likes.isNotEmpty() || video.dislikes.isNotEmpty()) {
                            Spacer(modifier = Modifier.height(8.dp))
                            Row(verticalAlignment = Alignment.CenterVertically) {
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
                        }
                    }
                }
            }
        }
    }
}

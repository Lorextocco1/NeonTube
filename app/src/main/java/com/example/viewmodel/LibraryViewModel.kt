package com.example.viewmodel

import android.app.Application
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.PlaybackManager
import com.example.VideoMock
import com.example.data.AppDatabase
import com.example.data.ChannelAvatarResolver
import com.example.data.CustomPlaylistSummary
import com.example.data.LibraryRepository
import com.example.data.SavedPlaylistItem
import com.example.data.WatchHistoryItem
import com.example.data.WatchLaterItem
import com.example.ytaccount.YouTubeAccountSyncManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import java.util.Collections

private const val AVATAR_BACKFILL_LIMIT_PER_SECTION = 30

data class LibraryUiState(
    val historyItems: List<WatchHistoryItem> = emptyList(),
    val videoHistoryItems: List<WatchHistoryItem> = emptyList(),
    val shortHistoryItems: List<WatchHistoryItem> = emptyList(),
    val watchLaterItems: List<WatchLaterItem> = emptyList(),
    val savedPlaylists: List<SavedPlaylistItem> = emptyList(),
    val customPlaylists: List<CustomPlaylistSummary> = emptyList(),
    val watchLaterIds: Set<String> = emptySet(),
    val savedPlaylistIds: Set<String> = emptySet()
)

@Immutable
data class LibraryCompositionState(
    val watchLaterIds: Set<String> = emptySet(),
    val savedPlaylistIds: Set<String> = emptySet(),
    val onToggleWatchLater: (VideoMock) -> Unit = {},
    val onToggleSavedPlaylist: (VideoMock) -> Unit = {},
    val onRecordWatchHistory: (VideoMock) -> Unit = {},
    val onReportWatchProgress: (String, Long) -> Unit = { _, _ -> },
    val onOpenAddToPlaylist: (VideoMock) -> Unit = {}
)

val LocalLibraryState = staticCompositionLocalOf { LibraryCompositionState() }

@OptIn(ExperimentalCoroutinesApi::class)
class LibraryViewModel(application: Application) : AndroidViewModel(application) {
    private val db = AppDatabase.getInstance(application)
    private val libraryDao = db.libraryDao()
    private val subscriptionDao = db.subscriptionDao()
    private val repository = LibraryRepository(libraryDao)
    private val ytSyncManager = YouTubeAccountSyncManager.getInstance(application)

    private val attemptedBackfillKeys: MutableSet<String> = Collections.synchronizedSet(mutableSetOf())

    private val _pickerTarget = MutableStateFlow<VideoMock?>(null)
    val pickerTarget: StateFlow<VideoMock?> = _pickerTarget.asStateFlow()

    val pickerMembershipIds: StateFlow<Set<String>> = _pickerTarget
        .flatMapLatest { target ->
            if (target == null || target.id.isBlank()) {
                flowOf(emptySet())
            } else {
                repository.observeCustomPlaylistIdsForVideo(target.id)
            }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptySet()
        )

    val uiState: StateFlow<LibraryUiState> = combine(
        repository.watchHistory,
        repository.watchLater,
        repository.savedPlaylists,
        repository.customPlaylists,
        combine(repository.watchLaterIds, repository.savedPlaylistIds) { wl, sp -> wl to sp }
    ) { history, watchLater, playlists, customPlaylists, idsPair ->
        val (videoHistory, shortHistory) = splitWatchHistoryByType(history)
        LibraryUiState(
            historyItems = history,
            videoHistoryItems = videoHistory,
            shortHistoryItems = shortHistory,
            watchLaterItems = watchLater,
            savedPlaylists = playlists,
            customPlaylists = customPlaylists,
            watchLaterIds = idsPair.first,
            savedPlaylistIds = idsPair.second
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = LibraryUiState()
    )

    init {
        viewModelScope.launch(Dispatchers.IO) {
            subscriptionDao.getAllChannels().collect { channels ->
                ChannelAvatarResolver.seedFromChannels(channels)
            }
        }
        viewModelScope.launch {
            uiState.collectLatest { state ->
                backfillMissingAvatars(state)
            }
        }
    }

    private suspend fun backfillMissingAvatars(state: LibraryUiState) {
        val missingVideoHistory = state.videoHistoryItems
            .asSequence()
            .filter { it.avatarUrl.isBlank() && it.videoUrl.startsWith("http") }
            .take(AVATAR_BACKFILL_LIMIT_PER_SECTION)
        val missingShortHistory = state.shortHistoryItems
            .asSequence()
            .filter { it.avatarUrl.isBlank() && it.videoUrl.startsWith("http") }
            .take(AVATAR_BACKFILL_LIMIT_PER_SECTION)
        val missingHistory = (missingVideoHistory + missingShortHistory)
            .distinctBy { it.videoUrl }
            .toList()
        val missingWatchLater = state.watchLaterItems
            .asSequence()
            .filter { it.avatarUrl.isBlank() && it.videoUrl.startsWith("http") }
            .take(AVATAR_BACKFILL_LIMIT_PER_SECTION)
            .toList()
        val missingPlaylists = state.savedPlaylists
            .asSequence()
            .filter { it.avatarUrl.isBlank() && it.playlistUrl.startsWith("http") }
            .take(AVATAR_BACKFILL_LIMIT_PER_SECTION)
            .toList()

        if (missingHistory.isEmpty() && missingWatchLater.isEmpty() && missingPlaylists.isEmpty()) return

        kotlinx.coroutines.withContext(Dispatchers.IO) {
            val semaphore = Semaphore(4)
            coroutineScope {
                val jobs = mutableListOf<kotlinx.coroutines.Deferred<Unit>>()

                missingHistory.forEach { item ->
                    val key = "h:${item.videoUrl}"
                    val instant = ChannelAvatarResolver.lookupCached(item.channelUrl, item.author)
                    if (instant.isNotBlank()) {
                        libraryDao.updateWatchHistoryChannelMeta(item.videoUrl, instant, item.channelUrl)
                    } else if (attemptedBackfillKeys.add(key)) {
                        jobs += async {
                            val (resolvedAvatar, resolvedChannel) = semaphore.withPermit {
                                ChannelAvatarResolver.resolveItemAvatar(
                                    itemUrl = item.videoUrl,
                                    channelUrl = item.channelUrl,
                                    author = item.author,
                                    isPlaylist = false
                                )
                            }
                            if (resolvedAvatar.isNotBlank()) {
                                libraryDao.updateWatchHistoryChannelMeta(
                                    videoUrl = item.videoUrl,
                                    avatarUrl = resolvedAvatar,
                                    channelUrl = resolvedChannel
                                )
                            }
                        }
                    }
                }

                missingWatchLater.forEach { item ->
                    val key = "wl:${item.videoUrl}"
                    val instant = ChannelAvatarResolver.lookupCached(item.channelUrl, item.author)
                    if (instant.isNotBlank()) {
                        libraryDao.updateWatchLaterChannelMeta(item.videoUrl, instant, item.channelUrl)
                    } else if (attemptedBackfillKeys.add(key)) {
                        jobs += async {
                            val (resolvedAvatar, resolvedChannel) = semaphore.withPermit {
                                ChannelAvatarResolver.resolveItemAvatar(
                                    itemUrl = item.videoUrl,
                                    channelUrl = item.channelUrl,
                                    author = item.author,
                                    isPlaylist = false
                                )
                            }
                            if (resolvedAvatar.isNotBlank()) {
                                libraryDao.updateWatchLaterChannelMeta(
                                    videoUrl = item.videoUrl,
                                    avatarUrl = resolvedAvatar,
                                    channelUrl = resolvedChannel
                                )
                            }
                        }
                    }
                }

                missingPlaylists.forEach { playlist ->
                    val key = "pl:${playlist.playlistUrl}"
                    val instant = ChannelAvatarResolver.lookupCached(playlist.channelUrl, playlist.author)
                    if (instant.isNotBlank()) {
                        libraryDao.updateSavedPlaylistChannelMeta(playlist.playlistUrl, instant, playlist.channelUrl)
                    } else if (attemptedBackfillKeys.add(key)) {
                        jobs += async {
                            val (resolvedAvatar, resolvedChannel) = semaphore.withPermit {
                                ChannelAvatarResolver.resolveItemAvatar(
                                    itemUrl = playlist.playlistUrl,
                                    channelUrl = playlist.channelUrl,
                                    author = playlist.author,
                                    isPlaylist = true
                                )
                            }
                            if (resolvedAvatar.isNotBlank()) {
                                libraryDao.updateSavedPlaylistChannelMeta(
                                    playlistUrl = playlist.playlistUrl,
                                    avatarUrl = resolvedAvatar,
                                    channelUrl = resolvedChannel
                                )
                            }
                        }
                    }
                }

                jobs.awaitAll()
            }
        }
    }

    fun recordWatchHistory(video: VideoMock) {
        viewModelScope.launch {
            repository.recordWatchHistory(video)
        }
        val activePlaylistUrl = if (PlaybackManager.isPlaylistSession) {
            PlaybackManager.playlistUrl.takeIf { it.isNotBlank() }
        } else {
            null
        }
        ytSyncManager.reportPlaybackAsync(
            videoUrl = video.id,
            playlistUrl = activePlaylistUrl
        )
    }

    fun reportWatchProgress(videoUrl: String, positionSec: Long) {
        ytSyncManager.reportWatchProgressAsync(videoUrl, positionSec)
    }

    fun toggleWatchLater(video: VideoMock) {
        viewModelScope.launch {
            val nowAdded = repository.toggleWatchLater(video)
            ytSyncManager.syncWatchLaterAsync(video.id, added = nowAdded)
        }
    }

    fun toggleSavedPlaylist(playlist: VideoMock) {
        viewModelScope.launch {
            val nowSaved = repository.toggleSavedPlaylist(playlist)
            ytSyncManager.syncSavedPlaylistAsync(playlist.id, saved = nowSaved)
        }
    }

    fun openAddToPlaylistPicker(video: VideoMock) {
        if (video.id.isBlank() || video.isPlaylist || video.isChannel || video.id.startsWith("offline://")) {
            return
        }
        _pickerTarget.value = video
    }

    fun dismissAddToPlaylistPicker() {
        _pickerTarget.value = null
    }

    fun createCustomPlaylistAndAdd(title: String) {
        val target = _pickerTarget.value ?: return
        viewModelScope.launch {
            val playlistId = repository.createCustomPlaylistWithVideo(title, target)
            if (!playlistId.isNullOrBlank()) {
                ytSyncManager.syncCreateCustomPlaylistAsync(playlistId)
            }
        }
    }

    fun toggleTargetInCustomPlaylist(playlistId: String) {
        val target = _pickerTarget.value ?: return
        viewModelScope.launch {
            val nowAdded = repository.toggleVideoInCustomPlaylist(playlistId, target)
            ytSyncManager.syncCustomPlaylistItemAsync(playlistId, target.id, added = nowAdded)
        }
    }

    companion object {
        internal fun splitWatchHistoryByType(
            items: List<WatchHistoryItem>
        ): Pair<List<WatchHistoryItem>, List<WatchHistoryItem>> {
            val videos = ArrayList<WatchHistoryItem>(items.size)
            val shorts = ArrayList<WatchHistoryItem>()
            for (item in items) {
                if (item.isShort) {
                    shorts.add(item)
                } else {
                    videos.add(item)
                }
            }
            return videos to shorts
        }
    }
}

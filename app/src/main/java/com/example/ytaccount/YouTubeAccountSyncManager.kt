package com.example.ytaccount

import android.content.Context
import android.webkit.CookieManager
import com.example.VideoMock
import com.example.data.AppDatabase
import com.example.data.SavedPlaylistItem
import com.example.data.WatchHistoryItem
import com.example.data.WatchLaterItem
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

data class YouTubeAccountUiState(
    val isSignedIn: Boolean = false,
    val accountName: String = "",
    val accountHandle: String = "",
    val accountAvatarUrl: String = "",
    val isSyncing: Boolean = false,
    val subscriptionsCount: Int = 0,
    val watchLaterCount: Int = 0,
    val historyCount: Int = 0,
    val playlistsCount: Int = 0,
    val lastSyncedAt: Long = 0L,
    val twoWaySyncEnabled: Boolean = true,
    val errorMessage: String? = null
)

/**
 * Self-contained coordinator for the experimental Google/YouTube WebView sync
 * (including optional two-way write-back for watch history, playlists, Watch Later, and subscriptions).
 */
class YouTubeAccountSyncManager private constructor(context: Context) {
    private val appContext = context.applicationContext
    private val authStore = YouTubeAuthStore(appContext)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val _isSyncing = MutableStateFlow(false)
    private val _errorMessage = MutableStateFlow<String?>(null)

    @Volatile
    private var cachedSessionConfig: YouTubeInnerTubeClient.SessionConfig? = null

    @Volatile
    private var activeTrackingSession: ActivePlaybackTrackingSession? = null

    @Volatile
    private var lastReportedProgressSec: Long = 0L

    private val customPlaylistSyncMutex = Mutex()

    val uiState: StateFlow<YouTubeAccountUiState> = combine(
        authStore.session,
        _isSyncing,
        _errorMessage
    ) { session, syncing, error ->
        if (session == null) {
            YouTubeAccountUiState(
                isSignedIn = false,
                isSyncing = syncing,
                errorMessage = error
            )
        } else {
            YouTubeAccountUiState(
                isSignedIn = true,
                accountName = session.accountName,
                accountHandle = session.accountHandle,
                accountAvatarUrl = session.accountAvatarUrl,
                isSyncing = syncing,
                subscriptionsCount = session.subscriptionsCount,
                watchLaterCount = session.watchLaterCount,
                historyCount = session.historyCount,
                playlistsCount = session.playlistsCount,
                lastSyncedAt = session.lastSyncedAt,
                twoWaySyncEnabled = session.twoWaySyncEnabled,
                errorMessage = error
            )
        }
    }.stateIn(
        scope = scope,
        started = SharingStarted.Eagerly,
        initialValue = YouTubeAccountUiState()
    )

    fun onCookiesCaptured(cookieHeader: String, sapisid: String) {
        if (cookieHeader.isBlank() || sapisid.isBlank()) return
        _errorMessage.value = null
        cachedSessionConfig = null
        activeTrackingSession = null
        authStore.saveCredentials(cookieHeader = cookieHeader, sapisid = sapisid)
        syncNow()
    }

    fun setTwoWaySyncEnabled(enabled: Boolean) {
        authStore.setTwoWaySyncEnabled(enabled)
        if (!enabled) {
            activeTrackingSession = null
            lastReportedProgressSec = 0L
        }
    }

    fun syncNow() {
        val session = authStore.session.value ?: return
        if (_isSyncing.value) return

        scope.launch {
            _isSyncing.value = true
            _errorMessage.value = null
            try {
                val stats = withContext(Dispatchers.IO) {
                    syncInternal(session)
                }
                authStore.updateSyncMetadata(
                    accountName = stats.profile.name,
                    accountHandle = stats.profile.handle,
                    accountAvatarUrl = stats.profile.avatarUrl,
                    subscriptionsCount = stats.subscriptionsCount,
                    watchLaterCount = stats.watchLaterCount,
                    historyCount = stats.historyCount,
                    playlistsCount = stats.playlistsCount
                )
            } catch (expired: YouTubeAuthExpiredException) {
                _errorMessage.value = expired.message ?: "Sessione scaduta: accedi di nuovo."
            } catch (e: Exception) {
                _errorMessage.value = e.message?.takeIf { it.isNotBlank() }
                    ?: "Sincronizzazione non riuscita. Riprova."
            } finally {
                _isSyncing.value = false
            }
        }
    }

    /**
     * Records watched video / Short / music track / playlist episode into the linked YouTube
     * account watch history (FEhistory) via YouTube's official videostatsPlayback/watchtime pings.
     */
    fun reportPlaybackAsync(videoUrl: String, playlistUrl: String? = null) {
        val session = authStore.session.value ?: return
        if (!session.twoWaySyncEnabled) return
        if (videoUrl.isBlank() || videoUrl.startsWith("offline://")) return

        scope.launch(Dispatchers.IO) {
            try {
                val config = getOrFetchConfig(session)
                val tracking = YouTubeInnerTubeClient.reportVideoPlayback(
                    videoUrl = videoUrl,
                    playlistUrl = playlistUrl,
                    cookieHeader = session.cookieHeader,
                    sapisid = session.sapisid,
                    config = config
                )
                if (tracking != null) {
                    activeTrackingSession = tracking
                    lastReportedProgressSec = 5L
                }
            } catch (expired: YouTubeAuthExpiredException) {
                _errorMessage.value = expired.message ?: "Sessione scaduta: accedi di nuovo."
            } catch (_: Exception) {
                // Non-blocking: never interrupt local playback on transient network errors
            }
        }
    }

    /**
     * Periodically updates YouTube watchtime progress so playback position syncs across devices.
     */
    fun reportWatchProgressAsync(videoUrl: String, currentPositionSec: Long) {
        val session = authStore.session.value ?: return
        if (!session.twoWaySyncEnabled) return
        if (currentPositionSec < 15L) return
        val tracking = activeTrackingSession ?: return
        val targetVideoId = YouTubeInnerTubeClient.extractVideoId(videoUrl) ?: return
        if (tracking.videoId != targetVideoId) return
        val prevSec = lastReportedProgressSec
        if (currentPositionSec - prevSec < 15L) return
        lastReportedProgressSec = currentPositionSec

        scope.launch(Dispatchers.IO) {
            try {
                YouTubeInnerTubeClient.reportWatchtimeProgress(
                    session = tracking,
                    startSec = prevSec,
                    endSec = currentPositionSec,
                    cookieHeader = session.cookieHeader
                )
            } catch (expired: YouTubeAuthExpiredException) {
                _errorMessage.value = expired.message ?: "Sessione scaduta: accedi di nuovo."
            } catch (_: Exception) {
            }
        }
    }

    fun syncWatchLaterAsync(videoUrl: String, added: Boolean) {
        val session = authStore.session.value ?: return
        if (!session.twoWaySyncEnabled) return
        if (videoUrl.isBlank() || videoUrl.startsWith("offline://")) return

        scope.launch(Dispatchers.IO) {
            try {
                val config = getOrFetchConfig(session)
                YouTubeInnerTubeClient.syncWatchLater(
                    videoUrl = videoUrl,
                    add = added,
                    cookieHeader = session.cookieHeader,
                    sapisid = session.sapisid,
                    config = config
                )
            } catch (expired: YouTubeAuthExpiredException) {
                _errorMessage.value = expired.message ?: "Sessione scaduta: accedi di nuovo."
            } catch (_: Exception) {
            }
        }
    }

    fun syncSavedPlaylistAsync(playlistUrl: String, saved: Boolean) {
        val session = authStore.session.value ?: return
        if (!session.twoWaySyncEnabled) return
        if (playlistUrl.isBlank() || playlistUrl.startsWith("offline://")) return

        scope.launch(Dispatchers.IO) {
            try {
                val config = getOrFetchConfig(session)
                YouTubeInnerTubeClient.syncSavedPlaylist(
                    playlistUrl = playlistUrl,
                    save = saved,
                    cookieHeader = session.cookieHeader,
                    sapisid = session.sapisid,
                    config = config
                )
            } catch (expired: YouTubeAuthExpiredException) {
                _errorMessage.value = expired.message ?: "Sessione scaduta: accedi di nuovo."
            } catch (_: Exception) {
            }
        }
    }

    fun syncSubscriptionAsync(channelUrl: String, subscribed: Boolean) {
        val session = authStore.session.value ?: return
        if (!session.twoWaySyncEnabled) return
        if (channelUrl.isBlank()) return

        scope.launch(Dispatchers.IO) {
            try {
                val config = getOrFetchConfig(session)
                YouTubeInnerTubeClient.syncSubscription(
                    channelUrl = channelUrl,
                    subscribe = subscribed,
                    cookieHeader = session.cookieHeader,
                    sapisid = session.sapisid,
                    config = config
                )
            } catch (expired: YouTubeAuthExpiredException) {
                _errorMessage.value = expired.message ?: "Sessione scaduta: accedi di nuovo."
            } catch (_: Exception) {
            }
        }
    }

    /**
     * Fetches the authenticated user's real YouTube Home feed ("FEwhat_to_watch") driven by
     * YouTube's server-side recommendation algorithm, returning null if signed out or unavailable.
     */
    suspend fun fetchPersonalizedHomePage(continuation: String? = null): InnerTubeHomeFeedPage? {
        val session = authStore.session.value ?: return null
        return withContext(Dispatchers.IO) {
            try {
                val config = getOrFetchConfig(session)
                val page = YouTubeInnerTubeClient.fetchHomeFeedPage(
                    continuation = continuation,
                    cookieHeader = session.cookieHeader,
                    sapisid = session.sapisid,
                    config = config
                )
                page.videos.forEach { video ->
                    if (video.avatarUrl.isNotBlank()) {
                        com.example.data.ChannelAvatarResolver.cacheKnown(
                            video.channelUrl,
                            video.author,
                            video.avatarUrl
                        )
                    }
                }
                page
            } catch (expired: YouTubeAuthExpiredException) {
                _errorMessage.value = expired.message ?: "Sessione scaduta: accedi di nuovo."
                null
            } catch (_: Exception) {
                null
            }
        }
    }

    /**
     * Pushes a newly created local custom playlist (and its initial items) to the linked YouTube account.
     */
    fun syncCreateCustomPlaylistAsync(localPlaylistId: String) {
        val session = authStore.session.value ?: return
        if (!session.twoWaySyncEnabled) return
        if (!localPlaylistId.startsWith(com.example.data.LOCAL_CUSTOM_PLAYLIST_PREFIX)) return

        scope.launch(Dispatchers.IO) {
            try {
                customPlaylistSyncMutex.withLock {
                    val config = getOrFetchConfig(session)
                    ensureRemoteCustomPlaylistCreated(localPlaylistId, session, config)
                }
            } catch (expired: YouTubeAuthExpiredException) {
                _errorMessage.value = expired.message ?: "Sessione scaduta: accedi di nuovo."
            } catch (_: Exception) {
            }
        }
    }

    /**
     * Adds or removes a video/Short in a synced custom playlist on the linked YouTube account.
     * If the playlist has not yet been created remotely, creates it with all current items first.
     */
    fun syncCustomPlaylistItemAsync(localPlaylistId: String, videoUrl: String, added: Boolean) {
        val session = authStore.session.value ?: return
        if (!session.twoWaySyncEnabled) return
        if (!localPlaylistId.startsWith(com.example.data.LOCAL_CUSTOM_PLAYLIST_PREFIX)) return
        if (videoUrl.isBlank() || videoUrl.startsWith("offline://")) return

        scope.launch(Dispatchers.IO) {
            try {
                customPlaylistSyncMutex.withLock {
                    val config = getOrFetchConfig(session)
                    val libraryDao = AppDatabase.getInstance(appContext).libraryDao()
                    val entity = libraryDao.getCustomPlaylistEntity(localPlaylistId) ?: return@withLock
                    if (entity.youtubePlaylistId.isBlank()) {
                        ensureRemoteCustomPlaylistCreated(localPlaylistId, session, config)
                    } else {
                        YouTubeInnerTubeClient.editPlaylistVideo(
                            youtubePlaylistId = entity.youtubePlaylistId,
                            videoUrl = videoUrl,
                            add = added,
                            cookieHeader = session.cookieHeader,
                            sapisid = session.sapisid,
                            config = config
                        )
                    }
                }
            } catch (expired: YouTubeAuthExpiredException) {
                _errorMessage.value = expired.message ?: "Sessione scaduta: accedi di nuovo."
            } catch (_: Exception) {
            }
        }
    }

    /**
     * Renames a synced custom playlist on the linked YouTube account.
     */
    fun syncRenameCustomPlaylistAsync(localPlaylistId: String, newTitle: String) {
        val session = authStore.session.value ?: return
        if (!session.twoWaySyncEnabled) return
        if (!localPlaylistId.startsWith(com.example.data.LOCAL_CUSTOM_PLAYLIST_PREFIX)) return
        val cleanTitle = newTitle.trim()
        if (cleanTitle.isBlank()) return

        scope.launch(Dispatchers.IO) {
            try {
                customPlaylistSyncMutex.withLock {
                    val config = getOrFetchConfig(session)
                    val libraryDao = AppDatabase.getInstance(appContext).libraryDao()
                    val entity = libraryDao.getCustomPlaylistEntity(localPlaylistId) ?: return@withLock
                    if (entity.youtubePlaylistId.isBlank()) {
                        ensureRemoteCustomPlaylistCreated(localPlaylistId, session, config)
                    } else {
                        YouTubeInnerTubeClient.renamePlaylist(
                            youtubePlaylistId = entity.youtubePlaylistId,
                            newTitle = cleanTitle,
                            cookieHeader = session.cookieHeader,
                            sapisid = session.sapisid,
                            config = config
                        )
                    }
                }
            } catch (expired: YouTubeAuthExpiredException) {
                _errorMessage.value = expired.message ?: "Sessione scaduta: accedi di nuovo."
            } catch (_: Exception) {
            }
        }
    }

    /**
     * Deletes a custom playlist from the linked YouTube account by its remote playlist ID.
     */
    fun syncDeleteCustomPlaylistByRemoteIdAsync(youtubePlaylistId: String) {
        val session = authStore.session.value ?: return
        if (!session.twoWaySyncEnabled) return
        if (youtubePlaylistId.isBlank()) return

        scope.launch(Dispatchers.IO) {
            try {
                customPlaylistSyncMutex.withLock {
                    val config = getOrFetchConfig(session)
                    YouTubeInnerTubeClient.deletePlaylist(
                        youtubePlaylistId = youtubePlaylistId,
                        cookieHeader = session.cookieHeader,
                        sapisid = session.sapisid,
                        config = config
                    )
                }
            } catch (expired: YouTubeAuthExpiredException) {
                _errorMessage.value = expired.message ?: "Sessione scaduta: accedi di nuovo."
            } catch (_: Exception) {
            }
        }
    }

    private suspend fun ensureRemoteCustomPlaylistCreated(
        localPlaylistId: String,
        session: YouTubeAccountSession,
        config: YouTubeInnerTubeClient.SessionConfig
    ): String? {
        val libraryDao = AppDatabase.getInstance(appContext).libraryDao()
        val entity = libraryDao.getCustomPlaylistEntity(localPlaylistId) ?: return null
        if (entity.youtubePlaylistId.isNotBlank()) return entity.youtubePlaylistId

        val items = libraryDao.getCustomPlaylistItemsOnce(localPlaylistId)
        val remoteId = YouTubeInnerTubeClient.createPlaylist(
            title = entity.title,
            videoUrls = items.map { it.videoUrl },
            cookieHeader = session.cookieHeader,
            sapisid = session.sapisid,
            config = config
        )
        if (!remoteId.isNullOrBlank()) {
            libraryDao.setCustomPlaylistYoutubeId(localPlaylistId, remoteId)
        }
        return remoteId
    }

    fun signOut() {
        scope.launch {
            _errorMessage.value = null
            _isSyncing.value = false
            cachedSessionConfig = null
            activeTrackingSession = null
            lastReportedProgressSec = 0L
            authStore.clear()
            try {
                val cookieManager = CookieManager.getInstance()
                cookieManager.removeAllCookies(null)
                cookieManager.flush()
            } catch (_: Exception) {
            }
        }
    }

    private fun getOrFetchConfig(session: YouTubeAccountSession): YouTubeInnerTubeClient.SessionConfig {
        cachedSessionConfig?.let { return it }
        return YouTubeInnerTubeClient.fetchSessionConfig(session.cookieHeader).also {
            cachedSessionConfig = it
        }
    }

    private data class SyncResultStats(
        val profile: YouTubeAccountProfile,
        val subscriptionsCount: Int,
        val watchLaterCount: Int,
        val historyCount: Int,
        val playlistsCount: Int
    )

    private suspend fun syncInternal(session: YouTubeAccountSession): SyncResultStats = coroutineScope {
        val syncStartTime = System.currentTimeMillis()
        val config = YouTubeInnerTubeClient.fetchSessionConfig(session.cookieHeader).also {
            cachedSessionConfig = it
        }

        if (session.twoWaySyncEnabled) {
            customPlaylistSyncMutex.withLock {
                val libraryDao = AppDatabase.getInstance(appContext).libraryDao()
                val unsynced = libraryDao.getUnsyncedCustomPlaylists()
                for (playlist in unsynced) {
                    if (!playlist.playlistId.startsWith(com.example.data.LOCAL_CUSTOM_PLAYLIST_PREFIX)) continue
                    try {
                        ensureRemoteCustomPlaylistCreated(playlist.playlistId, session, config)
                    } catch (expired: YouTubeAuthExpiredException) {
                        throw expired
                    } catch (_: Exception) {
                    }
                }
            }
        }

        val profileDeferred = async {
            YouTubeInnerTubeClient.fetchAccountProfile(
                cookieHeader = session.cookieHeader,
                sapisid = session.sapisid,
                config = config
            )
        }
        val subsDeferred = async {
            YouTubeInnerTubeClient.fetchSubscribedChannels(
                cookieHeader = session.cookieHeader,
                sapisid = session.sapisid,
                config = config
            )
        }
        val watchLaterDeferred = async {
            YouTubeInnerTubeClient.fetchWatchLater(
                cookieHeader = session.cookieHeader,
                sapisid = session.sapisid,
                config = config
            )
        }
        val historyDeferred = async {
            YouTubeInnerTubeClient.fetchWatchHistory(
                cookieHeader = session.cookieHeader,
                sapisid = session.sapisid,
                config = config
            )
        }
        val playlistsDeferred = async {
            YouTubeInnerTubeClient.fetchSavedPlaylists(
                cookieHeader = session.cookieHeader,
                sapisid = session.sapisid,
                config = config
            )
        }

        val profile = profileDeferred.await()
        val subs = subsDeferred.await()
        val watchLater = watchLaterDeferred.await()
        val history = historyDeferred.await()
        val playlists = playlistsDeferred.await()

        val db = AppDatabase.getInstance(appContext)
        val subDao = db.subscriptionDao()
        val libraryDao = db.libraryDao()

        com.example.data.ChannelAvatarResolver.seedFromChannels(subs)

        val baseTime = System.currentTimeMillis()

        subs.forEachIndexed { idx, channel ->
            if (channel.channelUrl.isNotBlank() && subDao.getChannel(channel.channelUrl) == null) {
                subDao.insertChannel(
                    channel.copy(subscribedAt = baseTime - idx.toLong())
                )
            }
        }

        watchLater.forEachIndexed { idx, video ->
            if (video.id.isNotBlank()) {
                val resolvedAvatar = com.example.data.ChannelAvatarResolver.normalizeUrl(video.avatarUrl)
                    .ifBlank { com.example.data.ChannelAvatarResolver.lookupCached(video.channelUrl, video.author) }
                val existingAvatar = libraryDao.getWatchLaterAvatar(video.id)
                if (existingAvatar == null) {
                    libraryDao.insertWatchLater(
                        WatchLaterItem(
                            videoUrl = video.id,
                            title = video.title.ifBlank { "Video" },
                            author = video.author.ifBlank { "Canale" },
                            views = video.views,
                            duration = video.duration,
                            thumbnailUrl = video.thumbnailUrl,
                            avatarUrl = resolvedAvatar,
                            channelUrl = video.channelUrl,
                            isShort = video.isShort,
                            isMusic = video.isMusic,
                            savedAt = baseTime - idx.toLong()
                        )
                    )
                } else if (existingAvatar.isBlank() && resolvedAvatar.isNotBlank()) {
                    libraryDao.updateWatchLaterChannelMeta(video.id, resolvedAvatar, video.channelUrl)
                }
            }
        }

        val remoteVideos = history.filter { !it.isShort }
        val remoteShorts = history.filter { it.isShort }
        val remoteOrderBase = syncStartTime - 1L

        suspend fun upsertRemoteHistoryBatch(items: List<VideoMock>) {
            items.forEachIndexed { idx, video ->
                if (video.id.isNotBlank()) {
                    val existingAvatar = libraryDao.getWatchHistoryAvatar(video.id).orEmpty()
                    val existingWatchedAt = libraryDao.getWatchHistoryTimestamp(video.id)
                    val resolvedAvatar = com.example.data.ChannelAvatarResolver.normalizeUrl(video.avatarUrl)
                        .ifBlank { com.example.data.ChannelAvatarResolver.lookupCached(video.channelUrl, video.author) }
                        .ifBlank { existingAvatar }
                    val remoteOrderTs = remoteOrderBase - idx.toLong()
                    val watchedAt = if (existingWatchedAt != null && existingWatchedAt >= syncStartTime) {
                        existingWatchedAt
                    } else {
                        remoteOrderTs
                    }
                    libraryDao.insertWatchHistory(
                        WatchHistoryItem(
                            videoUrl = video.id,
                            title = video.title.ifBlank { "Video" },
                            author = video.author.ifBlank { "Canale" },
                            views = video.views,
                            duration = video.duration,
                            thumbnailUrl = video.thumbnailUrl,
                            avatarUrl = resolvedAvatar,
                            channelUrl = video.channelUrl,
                            isShort = video.isShort,
                            isMusic = video.isMusic,
                            watchedAt = watchedAt
                        )
                    )
                }
            }
        }

        upsertRemoteHistoryBatch(remoteVideos)
        upsertRemoteHistoryBatch(remoteShorts)

        playlists.forEachIndexed { idx, playlist ->
            if (playlist.id.isNotBlank()) {
                val resolvedAvatar = com.example.data.ChannelAvatarResolver.normalizeUrl(playlist.avatarUrl)
                    .ifBlank { com.example.data.ChannelAvatarResolver.lookupCached(playlist.channelUrl, playlist.author) }
                val existingAvatar = libraryDao.getSavedPlaylistAvatar(playlist.id)
                if (existingAvatar == null) {
                    libraryDao.insertSavedPlaylist(
                        SavedPlaylistItem(
                            playlistUrl = playlist.id,
                            title = playlist.title.ifBlank { "Playlist" },
                            author = playlist.author.ifBlank { "Playlist" },
                            thumbnailUrl = playlist.thumbnailUrl,
                            avatarUrl = resolvedAvatar,
                            channelUrl = playlist.channelUrl,
                            videoCount = playlist.videoCount,
                            savedAt = baseTime - idx.toLong()
                        )
                    )
                } else if (existingAvatar.isBlank() && resolvedAvatar.isNotBlank()) {
                    libraryDao.updateSavedPlaylistChannelMeta(playlist.id, resolvedAvatar, playlist.channelUrl)
                }
            }
        }

        SyncResultStats(
            profile = profile,
            subscriptionsCount = subs.size,
            watchLaterCount = watchLater.size,
            historyCount = history.size,
            playlistsCount = playlists.size
        )
    }

    companion object {
        @Volatile
        private var INSTANCE: YouTubeAccountSyncManager? = null

        fun getInstance(context: Context): YouTubeAccountSyncManager {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: YouTubeAccountSyncManager(context).also { INSTANCE = it }
            }
        }
    }
}

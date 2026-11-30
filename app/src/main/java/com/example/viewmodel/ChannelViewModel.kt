package com.example.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.VideoMock
import com.example.data.AppDatabase
import com.example.data.SubscribedChannel
import com.example.data.SubscriptionRepository
import com.example.newpipe.CommunityPost
import com.example.newpipe.OkHttpDownloader
import com.example.newpipe.YoutubeCommunityExtractor
import com.example.notifications.NotificationScheduler
import com.example.R
import com.example.utils.FormatUtils
import com.example.ytaccount.YouTubeAccountSyncManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.schabi.newpipe.extractor.NewPipe
import org.schabi.newpipe.extractor.Page
import org.schabi.newpipe.extractor.ServiceList
import org.schabi.newpipe.extractor.channel.ChannelInfo
import org.schabi.newpipe.extractor.channel.tabs.ChannelTabInfo
import org.schabi.newpipe.extractor.channel.tabs.ChannelTabs
import org.schabi.newpipe.extractor.linkhandler.ListLinkHandler
import org.schabi.newpipe.extractor.playlist.PlaylistInfoItem
import org.schabi.newpipe.extractor.stream.StreamInfoItem

private const val MAX_CHANNEL_TAB_ITEMS = 600

data class ChannelFeedEntry(
    val video: VideoMock,
    val publishedTimestamp: Long
)

data class ChannelUiState(
    val channelUrl: String = "",
    val channelName: String = "",
    val avatarUrl: String = "",
    val bannerUrl: String = "",
    val subscriberCount: Long = -1L,
    val isVerified: Boolean = false,
    val description: String = "",
    val isSubscribed: Boolean = false,
    val notificationsEnabled: Boolean = false,
    val allEntries: List<ChannelFeedEntry> = emptyList(),
    val videos: List<VideoMock> = emptyList(),
    val isPaginatingVideos: Boolean = false,
    val hasMoreVideos: Boolean = false,
    val shorts: List<VideoMock> = emptyList(),
    val isPaginatingShorts: Boolean = false,
    val hasMoreShorts: Boolean = false,
    val playlists: List<VideoMock> = emptyList(),
    val isPaginatingPlaylists: Boolean = false,
    val hasMorePlaylists: Boolean = false,
    val posts: List<CommunityPost> = emptyList(),
    val isPaginatingPosts: Boolean = false,
    val hasMorePosts: Boolean = false,
    val isLoading: Boolean = true,
    val error: String? = null
) {
    val isPaginatingAll: Boolean
        get() = isPaginatingVideos || isPaginatingShorts

    val hasMoreAll: Boolean
        get() = hasMoreVideos || hasMoreShorts
}

data class ChannelToastEvent(
    val message: String,
    val openSettingsIfBlocked: Boolean = false
)

class ChannelViewModel(application: Application) : AndroidViewModel(application) {
    private val repository = SubscriptionRepository(
        AppDatabase.getInstance(application).subscriptionDao()
    )

    private val _uiState = MutableStateFlow(ChannelUiState())
    val uiState: StateFlow<ChannelUiState> = _uiState.asStateFlow()

    private val _toastEvents = MutableSharedFlow<ChannelToastEvent>(extraBufferCapacity = 4)
    val toastEvents: SharedFlow<ChannelToastEvent> = _toastEvents.asSharedFlow()

    private var currentLoadedUrl: String? = null
    private var observeJob: Job? = null
    private var channelLoadJob: Job? = null
    private var paginateVideosJob: Job? = null
    private var paginateShortsJob: Job? = null

    private var videosLinkHandler: ListLinkHandler? = null
    private var videosNextPage: Page? = null
    private var shortsLinkHandler: ListLinkHandler? = null
    private var shortsNextPage: Page? = null
    private var playlistsLinkHandler: ListLinkHandler? = null
    private var playlistsNextPage: Page? = null
    private var postsContinuationToken: String? = null
    private var postsApiKey: String? = null
    private var postsClientVersion: String? = null

    init {
        if (NewPipe.getDownloader() == null) {
            NewPipe.init(OkHttpDownloader())
        }
    }

    fun loadChannel(
        channelUrl: String,
        fallbackName: String,
        fallbackAvatar: String
    ) {
        if (channelUrl.isBlank()) {
            _uiState.value = _uiState.value.copy(
                channelName = fallbackName,
                avatarUrl = fallbackAvatar,
                isLoading = false,
                error = "URL del canale non disponibile"
            )
            return
        }

        if (currentLoadedUrl == channelUrl && !_uiState.value.isLoading) {
            return
        }
        currentLoadedUrl = channelUrl
        resetPaginationState()

        _uiState.value = ChannelUiState(
            channelUrl = channelUrl,
            channelName = fallbackName,
            avatarUrl = fallbackAvatar,
            isLoading = true
        )

        observeJob?.cancel()
        observeJob = viewModelScope.launch {
            repository.observeChannel(channelUrl).collect { sub ->
                _uiState.update {
                    it.copy(
                        isSubscribed = sub != null,
                        notificationsEnabled = sub?.notificationsEnabled == true
                    )
                }
            }
        }

        fetchChannelDetails(channelUrl, fallbackName, fallbackAvatar)
    }

    fun refresh() {
        val state = _uiState.value
        if (state.channelUrl.isBlank()) return
        resetPaginationState()
        fetchChannelDetails(state.channelUrl, state.channelName, state.avatarUrl)
    }

    private fun resetPaginationState() {
        channelLoadJob?.cancel()
        paginateVideosJob?.cancel()
        paginateShortsJob?.cancel()
        videosLinkHandler = null
        videosNextPage = null
        shortsLinkHandler = null
        shortsNextPage = null
        playlistsLinkHandler = null
        playlistsNextPage = null
        postsContinuationToken = null
        postsApiKey = null
        postsClientVersion = null
    }

    private fun fetchChannelDetails(
        channelUrl: String,
        fallbackName: String,
        fallbackAvatar: String
    ) {
        channelLoadJob?.cancel()
        channelLoadJob = viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isLoading = true,
                    isPaginatingVideos = false,
                    isPaginatingShorts = false,
                    isPaginatingPlaylists = false,
                    isPaginatingPosts = false,
                    error = null
                )
            }
            try {
                val loadedData = withContext(Dispatchers.IO) {
                    val info = ChannelInfo.getInfo(ServiceList.YouTube, channelUrl)
                    val resolvedName = info.name?.takeIf { it.isNotBlank() } ?: fallbackName
                    val resolvedAvatar = info.avatars.maxByOrNull { it.width }?.url
                        ?: info.avatars.firstOrNull()?.url
                        ?: fallbackAvatar
                    val resolvedBanner = info.banners.maxByOrNull { it.width }?.url
                        ?: info.banners.firstOrNull()?.url
                        ?: ""
                    val resolvedDescription = info.description?.trim() ?: ""

                    val videosTab = info.tabs.firstOrNull { tab ->
                        tab.contentFilters.any { it.equals(ChannelTabs.VIDEOS, ignoreCase = true) }
                    }
                    val shortsTab = info.tabs.firstOrNull { tab ->
                        tab.contentFilters.any { it.equals(ChannelTabs.SHORTS, ignoreCase = true) }
                    }
                    val playlistsTab = info.tabs.firstOrNull { tab ->
                        tab.contentFilters.any { it.equals(ChannelTabs.PLAYLISTS, ignoreCase = true) }
                    }

                    val videosDeferred = async {
                        if (videosTab == null) {
                            Pair(emptyList<ChannelFeedEntry>(), null)
                        } else try {
                            val tabInfo = ChannelTabInfo.getInfo(ServiceList.YouTube, videosTab)
                            val items = tabInfo.relatedItems
                                .filterIsInstance<StreamInfoItem>()
                                .map { item ->
                                    val isShort = item.isShortFormContent || (item.url?.contains("/shorts/") == true)
                                    item.toChannelEntry(channelUrl, resolvedName, resolvedAvatar, isShort)
                                }
                            Pair(normalizeTabEntries(items), tabInfo.nextPage)
                        } catch (_: Exception) {
                            Pair(emptyList<ChannelFeedEntry>(), null)
                        }
                    }

                    val shortsDeferred = async {
                        if (shortsTab == null) {
                            Pair(emptyList<ChannelFeedEntry>(), null)
                        } else try {
                            val tabInfo = ChannelTabInfo.getInfo(ServiceList.YouTube, shortsTab)
                            val items = tabInfo.relatedItems
                                .filterIsInstance<StreamInfoItem>()
                                .map { item ->
                                    item.toChannelEntry(channelUrl, resolvedName, resolvedAvatar, isShort = true)
                                }
                            Pair(normalizeTabEntries(items), tabInfo.nextPage)
                        } catch (_: Exception) {
                            Pair(emptyList<ChannelFeedEntry>(), null)
                        }
                    }

                    val playlistsDeferred = async {
                        if (playlistsTab == null) {
                            Pair(emptyList<VideoMock>(), null)
                        } else try {
                            val tabInfo = ChannelTabInfo.getInfo(ServiceList.YouTube, playlistsTab)
                            val items = tabInfo.relatedItems
                                .filterIsInstance<PlaylistInfoItem>()
                                .map { item -> item.toPlaylistMock(channelUrl, resolvedName, resolvedAvatar) }
                            Pair(items, tabInfo.nextPage)
                        } catch (_: Exception) {
                            Pair(emptyList<VideoMock>(), null)
                        }
                    }

                    val postsDeferred = async {
                        try {
                            YoutubeCommunityExtractor.fetchPosts(
                                channelUrl = channelUrl,
                                fallbackAuthorName = resolvedName,
                                fallbackAvatarUrl = resolvedAvatar
                            )
                        } catch (_: Exception) {
                            com.example.newpipe.CommunityPostsPage(emptyList())
                        }
                    }

                    val (rawVideos, nextVideosPage) = videosDeferred.await()
                    val (rawShorts, nextShortsPage) = shortsDeferred.await()
                    val (playlistsList, nextPlaylistsPage) = playlistsDeferred.await()
                    val postsPage = postsDeferred.await()

                    val videosList = rawVideos
                        .filterNot { it.video.isShort }
                        .map { it.video }
                        .distinctBy { it.id }
                        .take(MAX_CHANNEL_TAB_ITEMS)
                    val shortsList = (rawShorts + rawVideos.filter { it.video.isShort })
                        .map { it.video }
                        .distinctBy { it.id }
                        .take(MAX_CHANNEL_TAB_ITEMS)
                    val combinedAll = mergeChannelEntries(
                        existing = emptyList(),
                        incoming = rawVideos + rawShorts,
                        maxItems = MAX_CHANNEL_TAB_ITEMS * 2
                    )

                    LoadedChannelResult(
                        uiState = ChannelUiState(
                            channelUrl = channelUrl,
                            channelName = resolvedName,
                            avatarUrl = resolvedAvatar,
                            bannerUrl = resolvedBanner,
                            subscriberCount = info.subscriberCount,
                            isVerified = info.isVerified,
                            description = resolvedDescription,
                            isSubscribed = _uiState.value.isSubscribed,
                            notificationsEnabled = _uiState.value.notificationsEnabled,
                            allEntries = combinedAll,
                            videos = videosList,
                            isPaginatingVideos = false,
                            hasMoreVideos = nextVideosPage != null && videosList.size < MAX_CHANNEL_TAB_ITEMS,
                            shorts = shortsList,
                            isPaginatingShorts = false,
                            hasMoreShorts = nextShortsPage != null && shortsList.size < MAX_CHANNEL_TAB_ITEMS,
                            playlists = playlistsList.distinctBy { it.id },
                            hasMorePlaylists = nextPlaylistsPage != null,
                            posts = postsPage.posts,
                            hasMorePosts = !postsPage.continuationToken.isNullOrBlank() && !postsPage.apiKey.isNullOrBlank(),
                            isLoading = false,
                            error = null
                        ),
                        videosTab = videosTab,
                        videosNextPage = nextVideosPage,
                        shortsTab = shortsTab,
                        shortsNextPage = nextShortsPage,
                        playlistsTab = playlistsTab,
                        playlistsNextPage = nextPlaylistsPage,
                        postsContinuationToken = postsPage.continuationToken,
                        postsApiKey = postsPage.apiKey,
                        postsClientVersion = postsPage.clientVersion
                    )
                }

                if (currentLoadedUrl != channelUrl) return@launch

                videosLinkHandler = loadedData.videosTab
                videosNextPage = loadedData.videosNextPage
                shortsLinkHandler = loadedData.shortsTab
                shortsNextPage = loadedData.shortsNextPage
                playlistsLinkHandler = loadedData.playlistsTab
                playlistsNextPage = loadedData.playlistsNextPage
                postsContinuationToken = loadedData.postsContinuationToken
                postsApiKey = loadedData.postsApiKey
                postsClientVersion = loadedData.postsClientVersion

                val loaded = loadedData.uiState
                _uiState.update { current ->
                    loaded.copy(
                        isSubscribed = current.isSubscribed,
                        notificationsEnabled = current.notificationsEnabled
                    )
                }

                val existing = repository.getChannel(channelUrl)
                if (existing != null && existing.notificationsEnabled &&
                    (existing.lastNotifiedVideoUrl == null || existing.lastNotifiedShortUrl == null)
                ) {
                    repository.updateLastNotified(
                        channelUrl = channelUrl,
                        videoUrl = existing.lastNotifiedVideoUrl ?: loaded.videos.firstOrNull()?.id,
                        shortUrl = existing.lastNotifiedShortUrl ?: loaded.shorts.firstOrNull()?.id
                    )
                }
            } catch (e: Exception) {
                if (currentLoadedUrl != channelUrl) return@launch
                e.printStackTrace()
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        error = e.message ?: "Errore nel caricamento del canale"
                    )
                }
            }
        }
    }

    fun loadMoreAll() {
        val state = _uiState.value
        if (state.isLoading) return
        if (videosLinkHandler != null && videosNextPage != null && !state.isPaginatingVideos && state.videos.size < MAX_CHANNEL_TAB_ITEMS) {
            loadMoreVideos()
        }
        if (shortsLinkHandler != null && shortsNextPage != null && !state.isPaginatingShorts && state.shorts.size < MAX_CHANNEL_TAB_ITEMS) {
            loadMoreShorts()
        }
    }

    fun loadMoreVideos() {
        val tabHandler = videosLinkHandler ?: return
        val nextPage = videosNextPage ?: return
        val state = _uiState.value
        if (state.isLoading || state.isPaginatingVideos || state.videos.size >= MAX_CHANNEL_TAB_ITEMS) return
        val targetChannelUrl = state.channelUrl

        paginateVideosJob = viewModelScope.launch {
            _uiState.update { it.copy(isPaginatingVideos = true) }
            try {
                val tailAnchor = state.allEntries.lastOrNull()?.publishedTimestamp?.takeIf { it > 0L }
                    ?: System.currentTimeMillis()
                val (rawEntries, next) = withContext(Dispatchers.IO) {
                    val page = ChannelTabInfo.getMoreItems(ServiceList.YouTube, tabHandler, nextPage)
                    val items = page.items
                        .filterIsInstance<StreamInfoItem>()
                        .map { item ->
                            val isShort = item.isShortFormContent || (item.url?.contains("/shorts/") == true)
                            item.toChannelEntry(targetChannelUrl, state.channelName, state.avatarUrl, isShort)
                        }
                    Pair(normalizeTabEntries(items, anchorTimestamp = tailAnchor - 60_000L), page.nextPage)
                }

                if (currentLoadedUrl != targetChannelUrl) return@launch

                videosNextPage = next
                _uiState.update { current ->
                    val updatedVideos = (current.videos + rawEntries.filterNot { it.video.isShort }.map { it.video })
                        .distinctBy { it.id }
                        .take(MAX_CHANNEL_TAB_ITEMS)
                    val updatedShorts = (current.shorts + rawEntries.filter { it.video.isShort }.map { it.video })
                        .distinctBy { it.id }
                        .take(MAX_CHANNEL_TAB_ITEMS)
                    val updatedAll = mergeChannelEntries(
                        existing = current.allEntries,
                        incoming = rawEntries,
                        maxItems = MAX_CHANNEL_TAB_ITEMS * 2
                    )
                    current.copy(
                        allEntries = updatedAll,
                        videos = updatedVideos,
                        shorts = updatedShorts,
                        isPaginatingVideos = false,
                        hasMoreVideos = next != null && updatedVideos.size < MAX_CHANNEL_TAB_ITEMS
                    )
                }
            } catch (_: Exception) {
                if (currentLoadedUrl != targetChannelUrl) return@launch
                _uiState.update {
                    it.copy(
                        isPaginatingVideos = false,
                        hasMoreVideos = false
                    )
                }
            }
        }
    }

    fun loadMoreShorts() {
        val tabHandler = shortsLinkHandler ?: return
        val nextPage = shortsNextPage ?: return
        val state = _uiState.value
        if (state.isLoading || state.isPaginatingShorts || state.shorts.size >= MAX_CHANNEL_TAB_ITEMS) return
        val targetChannelUrl = state.channelUrl

        paginateShortsJob = viewModelScope.launch {
            _uiState.update { it.copy(isPaginatingShorts = true) }
            try {
                val tailAnchor = state.allEntries.lastOrNull()?.publishedTimestamp?.takeIf { it > 0L }
                    ?: System.currentTimeMillis()
                val (rawEntries, next) = withContext(Dispatchers.IO) {
                    val page = ChannelTabInfo.getMoreItems(ServiceList.YouTube, tabHandler, nextPage)
                    val items = page.items
                        .filterIsInstance<StreamInfoItem>()
                        .map { item ->
                            item.toChannelEntry(targetChannelUrl, state.channelName, state.avatarUrl, isShort = true)
                        }
                    Pair(normalizeTabEntries(items, anchorTimestamp = tailAnchor - 60_000L), page.nextPage)
                }

                if (currentLoadedUrl != targetChannelUrl) return@launch

                shortsNextPage = next
                _uiState.update { current ->
                    val updatedShorts = (current.shorts + rawEntries.map { it.video })
                        .distinctBy { it.id }
                        .take(MAX_CHANNEL_TAB_ITEMS)
                    val updatedAll = mergeChannelEntries(
                        existing = current.allEntries,
                        incoming = rawEntries,
                        maxItems = MAX_CHANNEL_TAB_ITEMS * 2
                    )
                    current.copy(
                        allEntries = updatedAll,
                        shorts = updatedShorts,
                        isPaginatingShorts = false,
                        hasMoreShorts = next != null && updatedShorts.size < MAX_CHANNEL_TAB_ITEMS
                    )
                }
            } catch (_: Exception) {
                if (currentLoadedUrl != targetChannelUrl) return@launch
                _uiState.update {
                    it.copy(
                        isPaginatingShorts = false,
                        hasMoreShorts = false
                    )
                }
            }
        }
    }

    fun loadMorePlaylists() {
        val tabHandler = playlistsLinkHandler ?: return
        val nextPage = playlistsNextPage ?: return
        val state = _uiState.value
        if (state.isLoading || state.isPaginatingPlaylists) return
        val targetChannelUrl = state.channelUrl

        viewModelScope.launch {
            _uiState.update { it.copy(isPaginatingPlaylists = true) }
            try {
                val (morePlaylists, next) = withContext(Dispatchers.IO) {
                    val page = ChannelTabInfo.getMoreItems(ServiceList.YouTube, tabHandler, nextPage)
                    val items = page.items
                        .filterIsInstance<PlaylistInfoItem>()
                        .map { it.toPlaylistMock(state.channelUrl, state.channelName, state.avatarUrl) }
                    Pair(items, page.nextPage)
                }
                if (currentLoadedUrl != targetChannelUrl) return@launch
                playlistsNextPage = next
                _uiState.update { current ->
                    current.copy(
                        playlists = (current.playlists + morePlaylists).distinctBy { it.id },
                        isPaginatingPlaylists = false,
                        hasMorePlaylists = next != null
                    )
                }
            } catch (_: Exception) {
                if (currentLoadedUrl != targetChannelUrl) return@launch
                _uiState.update {
                    it.copy(
                        isPaginatingPlaylists = false,
                        hasMorePlaylists = false
                    )
                }
            }
        }
    }

    fun loadMorePosts() {
        val token = postsContinuationToken ?: return
        val apiKey = postsApiKey ?: return
        val clientVer = postsClientVersion ?: "2.20240918.00.00"
        val state = _uiState.value
        if (state.isLoading || state.isPaginatingPosts) return
        val targetChannelUrl = state.channelUrl

        viewModelScope.launch {
            _uiState.update { it.copy(isPaginatingPosts = true) }
            try {
                val page = withContext(Dispatchers.IO) {
                    YoutubeCommunityExtractor.loadMorePosts(
                        channelUrl = state.channelUrl,
                        continuationToken = token,
                        apiKey = apiKey,
                        clientVersion = clientVer,
                        fallbackAuthorName = state.channelName,
                        fallbackAvatarUrl = state.avatarUrl
                    )
                }
                if (currentLoadedUrl != targetChannelUrl) return@launch
                postsContinuationToken = page.continuationToken
                _uiState.update { current ->
                    current.copy(
                        posts = (current.posts + page.posts).distinctBy { it.id },
                        isPaginatingPosts = false,
                        hasMorePosts = !page.continuationToken.isNullOrBlank()
                    )
                }
            } catch (_: Exception) {
                if (currentLoadedUrl != targetChannelUrl) return@launch
                _uiState.update {
                    it.copy(
                        isPaginatingPosts = false,
                        hasMorePosts = false
                    )
                }
            }
        }
    }

    private data class LoadedChannelResult(
        val uiState: ChannelUiState,
        val videosTab: ListLinkHandler?,
        val videosNextPage: Page?,
        val shortsTab: ListLinkHandler?,
        val shortsNextPage: Page?,
        val playlistsTab: ListLinkHandler?,
        val playlistsNextPage: Page?,
        val postsContinuationToken: String?,
        val postsApiKey: String?,
        val postsClientVersion: String?
    )

    companion object {
        internal fun normalizeTabEntries(
            entries: List<ChannelFeedEntry>,
            anchorTimestamp: Long = System.currentTimeMillis()
        ): List<ChannelFeedEntry> {
            if (entries.isEmpty()) return emptyList()
            var fallbackCursor = entries.firstOrNull { it.publishedTimestamp > 0L }?.publishedTimestamp
                ?: anchorTimestamp
            return entries.map { entry ->
                if (entry.publishedTimestamp > 0L) {
                    fallbackCursor = minOf(fallbackCursor, entry.publishedTimestamp)
                    entry
                } else {
                    fallbackCursor = (fallbackCursor - 60_000L).coerceAtLeast(1L)
                    entry.copy(publishedTimestamp = fallbackCursor)
                }
            }
        }

        internal fun mergeChannelEntries(
            existing: List<ChannelFeedEntry>,
            incoming: List<ChannelFeedEntry>,
            maxItems: Int = MAX_CHANNEL_TAB_ITEMS * 2
        ): List<ChannelFeedEntry> {
            if (incoming.isEmpty()) return existing.take(maxItems)
            val existingIds = existing.asSequence().map { it.video.id }.toHashSet()
            val freshSorted = incoming
                .asSequence()
                .filter { it.video.id.isNotBlank() && !existingIds.contains(it.video.id) }
                .distinctBy { it.video.id }
                .sortedByDescending { it.publishedTimestamp }
                .toList()
            return if (existing.isEmpty()) {
                freshSorted.take(maxItems)
            } else {
                (existing + freshSorted).take(maxItems)
            }
        }
    }

    fun toggleSubscription() {
        val state = _uiState.value
        if (state.channelUrl.isBlank()) return
        viewModelScope.launch {
            val wasSubscribed = repository.getChannel(state.channelUrl) != null
            if (wasSubscribed) {
                repository.unsubscribe(state.channelUrl)
                val hasAny = repository.getNotificationEnabledChannels().isNotEmpty()
                NotificationScheduler.syncPeriodicChecks(getApplication(), hasAny)
                YouTubeAccountSyncManager.getInstance(getApplication())
                    .syncSubscriptionAsync(state.channelUrl, subscribed = false)
            } else {
                repository.subscribe(
                    SubscribedChannel(
                        channelUrl = state.channelUrl,
                        channelName = state.channelName.ifBlank { "Canale" },
                        avatarUrl = state.avatarUrl,
                        subscriberCount = state.subscriberCount.coerceAtLeast(0L),
                        notificationsEnabled = false,
                        lastNotifiedVideoUrl = state.videos.firstOrNull()?.id,
                        lastNotifiedShortUrl = state.shorts.firstOrNull()?.id
                    )
                )
                YouTubeAccountSyncManager.getInstance(getApplication())
                    .syncSubscriptionAsync(state.channelUrl, subscribed = true)
            }
        }
    }

    fun toggleNotifications(): Boolean {
        val state = _uiState.value
        if (state.channelUrl.isBlank()) return false
        val willEnable = !state.notificationsEnabled
        viewModelScope.launch {
            val existing = repository.getChannel(state.channelUrl)
            val latestVideoUrl = state.videos.firstOrNull()?.id
            val latestShortUrl = state.shorts.firstOrNull()?.id

            if (existing == null) {
                repository.subscribe(
                    SubscribedChannel(
                        channelUrl = state.channelUrl,
                        channelName = state.channelName.ifBlank { "Canale" },
                        avatarUrl = state.avatarUrl,
                        subscriberCount = state.subscriberCount.coerceAtLeast(0L),
                        notificationsEnabled = true,
                        lastNotifiedVideoUrl = latestVideoUrl,
                        lastNotifiedShortUrl = latestShortUrl
                    )
                )
                YouTubeAccountSyncManager.getInstance(getApplication())
                    .syncSubscriptionAsync(state.channelUrl, subscribed = true)
            } else {
                repository.setNotificationsEnabled(state.channelUrl, willEnable)
                if (willEnable && (existing.lastNotifiedVideoUrl == null || existing.lastNotifiedShortUrl == null)) {
                    repository.updateLastNotified(
                        channelUrl = state.channelUrl,
                        videoUrl = existing.lastNotifiedVideoUrl ?: latestVideoUrl,
                        shortUrl = existing.lastNotifiedShortUrl ?: latestShortUrl
                    )
                }
            }

            val hasAny = repository.getNotificationEnabledChannels().isNotEmpty()
            NotificationScheduler.syncPeriodicChecks(getApplication(), hasAny)

            val app = getApplication<Application>()
            val channelTitle = state.channelName.ifBlank { "Canale" }
            if (willEnable) {
                NotificationScheduler.triggerImmediateCheck(app)
                _toastEvents.tryEmit(
                    ChannelToastEvent(
                        message = app.getString(R.string.notification_bell_enabled, channelTitle)
                    )
                )
            } else {
                _toastEvents.tryEmit(
                    ChannelToastEvent(
                        message = app.getString(R.string.notification_bell_disabled, channelTitle)
                    )
                )
            }
        }
        return willEnable
    }

    private fun PlaylistInfoItem.toPlaylistMock(
        channelUrl: String,
        channelName: String,
        channelAvatar: String
    ): VideoMock {
        val countLabel = if (streamCount >= 0) "$streamCount video" else "Playlist"
        return VideoMock(
            id = url ?: "",
            title = name ?: "Playlist",
            author = uploaderName?.takeIf { it.isNotBlank() } ?: channelName,
            views = countLabel,
            duration = "",
            thumbnailUrl = thumbnails.maxByOrNull { it.width }?.url ?: thumbnails.firstOrNull()?.url ?: "",
            avatarUrl = channelAvatar,
            isPlaylist = true,
            videoCount = streamCount,
            channelUrl = uploaderUrl?.takeIf { it.isNotBlank() } ?: channelUrl
        )
    }

    private fun StreamInfoItem.toChannelEntry(
        channelUrl: String,
        channelName: String,
        channelAvatar: String,
        isShort: Boolean
    ): ChannelFeedEntry {
        val viewsPart = if (viewCount >= 0) "${FormatUtils.formatNumber(viewCount)} vis." else ""
        val datePart = textualUploadDate ?: ""
        val viewsText = listOf(viewsPart, datePart).filter { it.isNotEmpty() }.joinToString(" • ")

        val timestamp = uploadDate?.offsetDateTime()?.toInstant()?.toEpochMilli()
            ?: parseRelativeDateToMillis(textualUploadDate)

        return ChannelFeedEntry(
            video = VideoMock(
                id = url ?: "",
                title = name ?: "Senza titolo",
                author = uploaderName?.takeIf { it.isNotBlank() } ?: channelName,
                views = viewsText,
                duration = if (!isShort && duration > 0) formatDuration(duration) else "",
                thumbnailUrl = thumbnails.firstOrNull()?.url ?: "",
                avatarUrl = uploaderAvatars.firstOrNull()?.url?.takeIf { it.isNotEmpty() } ?: channelAvatar,
                isPlaylist = false,
                isMusic = false,
                isShort = isShort,
                channelUrl = channelUrl
            ),
            publishedTimestamp = timestamp
        )
    }

    private fun formatDuration(durationSeconds: Long): String {
        if (durationSeconds <= 0) return ""
        val m = durationSeconds / 60
        val s = durationSeconds % 60
        val h = m / 60
        val mRem = m % 60
        return if (h > 0) {
            String.format("%d:%02d:%02d", h, mRem, s)
        } else {
            String.format("%d:%02d", m, s)
        }
    }

    private fun parseRelativeDateToMillis(text: String?): Long {
        val now = System.currentTimeMillis()
        if (text.isNullOrBlank()) return 0L
        val lower = text.lowercase()
        val num = Regex("(\\d+)").find(lower)?.groupValues?.get(1)?.toLongOrNull() ?: return 0L
        val offsetMs = when {
            lower.contains("second") || lower.contains("secondo") || lower.contains("secondi") -> num * 1_000L
            lower.contains("minut") -> num * 60_000L
            lower.contains("hour") || lower.contains("ora") || lower.contains("ore") -> num * 3_600_000L
            lower.contains("day") || lower.contains("giorn") -> num * 86_400_000L
            lower.contains("week") || lower.contains("settiman") -> num * 7L * 86_400_000L
            lower.contains("month") || lower.contains("mes") -> num * 30L * 86_400_000L
            lower.contains("year") || lower.contains("ann") -> num * 365L * 86_400_000L
            else -> 0L
        }
        return (now - offsetMs).coerceAtLeast(0L)
    }
}

package com.example.viewmodel

import android.app.Application
import android.content.Context
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.VideoMock
import com.example.data.AppDatabase
import com.example.data.ChannelAvatarResolver
import com.example.data.SubscribedChannel
import com.example.data.SubscriptionRepository
import com.example.newpipe.OkHttpDownloader
import com.example.ytaccount.YouTubeAccountSyncManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import org.schabi.newpipe.extractor.InfoItem
import org.schabi.newpipe.extractor.NewPipe
import org.schabi.newpipe.extractor.Page
import org.schabi.newpipe.extractor.ServiceList
import org.schabi.newpipe.extractor.channel.ChannelInfo
import org.schabi.newpipe.extractor.channel.ChannelInfoItem
import org.schabi.newpipe.extractor.channel.tabs.ChannelTabInfo
import org.schabi.newpipe.extractor.channel.tabs.ChannelTabs
import org.schabi.newpipe.extractor.playlist.PlaylistInfoItem
import org.schabi.newpipe.extractor.search.SearchInfo
import org.schabi.newpipe.extractor.stream.StreamInfo
import org.schabi.newpipe.extractor.stream.StreamInfoItem

private enum class HomeFeedMode {
    YOUTUBE_HOME_ALGORITHM,
    WATCH_SEEDED_RELATED,
    SEARCH_QUERY
}

class VideoViewModel(application: Application) : AndroidViewModel(application) {
    private val appContext = application.applicationContext
    private val db = AppDatabase.getInstance(appContext)
    private val libraryDao = db.libraryDao()
    private val subscriptionDao = db.subscriptionDao()
    private val subscriptionRepository = SubscriptionRepository(subscriptionDao)
    private val ytSyncManager = YouTubeAccountSyncManager.getInstance(appContext)

    private val _videos = MutableStateFlow<List<VideoMock>>(emptyList())
    val videos: StateFlow<List<VideoMock>> = _videos.asStateFlow()

    private val _isLoading = MutableStateFlow(false)
    val isLoading: StateFlow<Boolean> = _isLoading.asStateFlow()

    private val _isPaginating = MutableStateFlow(false)
    val isPaginating: StateFlow<Boolean> = _isPaginating.asStateFlow()

    private val _hasActiveSearch = MutableStateFlow(false)
    val hasActiveSearch: StateFlow<Boolean> = _hasActiveSearch.asStateFlow()

    private val _subscribedChannelUrls = MutableStateFlow<Set<String>>(emptySet())
    val subscribedChannelUrls: StateFlow<Set<String>> = _subscribedChannelUrls.asStateFlow()

    private var feedMode: HomeFeedMode = HomeFeedMode.YOUTUBE_HOME_ALGORITHM
    private var homeContinuation: String? = null
    private var currentNextPage: Page? = null
    private var currentPageCount = 0
    private var currentQuery = ""
    private var watchSeedUrls: List<String> = emptyList()
    private var watchedSeedOffset = 0
    private val expandedRelatedSeeds = LinkedHashSet<String>()

    private var feedJob: Job? = null
    private var avatarEnrichmentJob: Job? = null

    init {
        if (NewPipe.getDownloader() == null) {
            NewPipe.init(OkHttpDownloader())
        }

        viewModelScope.launch {
            subscriptionRepository.allChannels.collect { channels ->
                ChannelAvatarResolver.seedFromChannels(channels)
                _subscribedChannelUrls.value = channels.map { it.channelUrl }.toSet()
            }
        }

        viewModelScope.launch {
            ytSyncManager.uiState
                .map { it.isSignedIn to it.lastSyncedAt }
                .distinctUntilChanged()
                .collect {
                    if (!_hasActiveSearch.value) {
                        loadHomeFeed()
                    }
                }
        }
    }

    @Suppress("UNUSED_PARAMETER")
    fun initSubscriptions(context: Context) {
        // Subscription & auth observers are initialized eagerly in init.
    }

    fun toggleChannelSubscription(channel: VideoMock) {
        val url = channel.channelUrl
        if (url.isBlank()) return
        viewModelScope.launch {
            val nowSubscribed = subscriptionRepository.toggleSubscription(
                SubscribedChannel(
                    channelUrl = url,
                    channelName = channel.title.ifBlank { channel.author }.ifBlank { "Canale" },
                    avatarUrl = channel.avatarUrl,
                    subscriberCount = channel.subscriberCount.coerceAtLeast(0L)
                )
            )
            ytSyncManager.syncSubscriptionAsync(url, subscribed = nowSubscribed)
        }
    }

    fun refresh() {
        if (_hasActiveSearch.value && currentQuery.isNotBlank()) {
            searchVideos(currentQuery)
        } else {
            loadHomeFeed()
        }
    }

    fun loadHomeFeed() {
        feedJob?.cancel()
        avatarEnrichmentJob?.cancel()
        _hasActiveSearch.value = false
        currentQuery = ""
        currentPageCount = 1
        homeContinuation = null
        currentNextPage = null
        watchSeedUrls = emptyList()
        watchedSeedOffset = 0
        expandedRelatedSeeds.clear()

        feedJob = viewModelScope.launch {
            _isLoading.value = true
            try {
                // 1. Primary: Official YouTube Home algorithm (FEwhat_to_watch) when signed in
                if (ytSyncManager.uiState.value.isSignedIn) {
                    val homePage = ytSyncManager.fetchPersonalizedHomePage(continuation = null)
                    if (homePage != null && homePage.videos.isNotEmpty()) {
                        feedMode = HomeFeedMode.YOUTUBE_HOME_ALGORITHM
                        homeContinuation = homePage.nextContinuation
                        val deduped = homePage.videos.distinctBy { "${it.id}|${it.isChannel}|${it.isPlaylist}" }
                        _videos.value = deduped
                        enrichMissingAvatarsAsync(deduped)
                        return@launch
                    }
                }

                // 2. Fallback when signed out or feed unavailable: YouTube related-video algorithm
                // seeded directly from what the user is actually watching / saving / subscribed to.
                val seededResult = loadWatchSeededRecommendations()
                if (seededResult.isNotEmpty()) {
                    feedMode = HomeFeedMode.WATCH_SEEDED_RELATED
                    _videos.value = seededResult
                    enrichMissingAvatarsAsync(seededResult)
                    return@launch
                }

                // 3. First-time bootstrap only when user has no linked account, history, or subscriptions yet
                val bootstrapVideos = fetchSearchFeedPage(BOOTSTRAP_DISCOVERY_QUERY)
                feedMode = HomeFeedMode.SEARCH_QUERY
                currentQuery = BOOTSTRAP_DISCOVERY_QUERY
                _videos.value = bootstrapVideos
                enrichMissingAvatarsAsync(bootstrapVideos)
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                e.printStackTrace()
            } finally {
                _isLoading.value = false
            }
        }
    }

    fun searchVideos(query: String? = null) {
        if (query == null) {
            refresh()
            return
        }
        val trimmed = query.trim()
        if (trimmed.isEmpty()) {
            loadHomeFeed()
            return
        }

        feedJob?.cancel()
        avatarEnrichmentJob?.cancel()
        _hasActiveSearch.value = true
        feedMode = HomeFeedMode.SEARCH_QUERY
        currentQuery = trimmed
        currentPageCount = 1
        homeContinuation = null
        currentNextPage = null

        feedJob = viewModelScope.launch {
            _isLoading.value = true
            try {
                val deduped = fetchSearchFeedPage(trimmed)
                _videos.value = deduped
                enrichMissingAvatarsAsync(deduped)
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                e.printStackTrace()
            } finally {
                _isLoading.value = false
            }
        }
    }

    fun loadMore() {
        if (_isLoading.value || _isPaginating.value) return
        when (feedMode) {
            HomeFeedMode.YOUTUBE_HOME_ALGORITHM -> {
                val token = homeContinuation ?: return
                if (currentPageCount >= 8) return
                viewModelScope.launch {
                    _isPaginating.value = true
                    try {
                        val page = ytSyncManager.fetchPersonalizedHomePage(continuation = token)
                        if (page != null) {
                            homeContinuation = page.nextContinuation
                            if (page.videos.isNotEmpty()) {
                                val merged = (_videos.value + page.videos)
                                    .distinctBy { "${it.id}|${it.isChannel}|${it.isPlaylist}" }
                                _videos.value = merged
                                enrichMissingAvatarsAsync(merged)
                                currentPageCount++
                            }
                        } else {
                            homeContinuation = null
                        }
                    } catch (e: Exception) {
                        if (e is kotlinx.coroutines.CancellationException) throw e
                        e.printStackTrace()
                    } finally {
                        _isPaginating.value = false
                    }
                }
            }
            HomeFeedMode.WATCH_SEEDED_RELATED -> {
                if (currentPageCount >= 6) return
                viewModelScope.launch {
                    _isPaginating.value = true
                    try {
                        val nextBatch = loadMoreWatchSeededRecommendations()
                        if (nextBatch.isNotEmpty()) {
                            val merged = (_videos.value + nextBatch)
                                .distinctBy { "${it.id}|${it.isChannel}|${it.isPlaylist}" }
                            _videos.value = merged
                            enrichMissingAvatarsAsync(merged)
                            currentPageCount++
                        }
                    } catch (e: Exception) {
                        if (e is kotlinx.coroutines.CancellationException) throw e
                        e.printStackTrace()
                    } finally {
                        _isPaginating.value = false
                    }
                }
            }
            HomeFeedMode.SEARCH_QUERY -> {
                if (currentPageCount >= 7 || currentNextPage == null) return
                viewModelScope.launch {
                    _isPaginating.value = true
                    try {
                        val moreVideos = withContext(Dispatchers.IO) {
                            val qh = ServiceList.YouTube.searchQHFactory.fromQuery(currentQuery)
                            val nextInfo = SearchInfo.getMoreItems(
                                ServiceList.YouTube,
                                qh,
                                currentNextPage
                            )
                            currentNextPage = nextInfo.nextPage
                            val items = nextInfo.items.filter {
                                it is StreamInfoItem || it is PlaylistInfoItem || it is ChannelInfoItem
                            }
                            processItems(items)
                        }
                        val merged = (_videos.value + moreVideos)
                            .distinctBy { "${it.id}|${it.isChannel}|${it.isPlaylist}" }
                        _videos.value = merged
                        enrichMissingAvatarsAsync(merged)
                        currentPageCount++
                    } catch (e: Exception) {
                        if (e is kotlinx.coroutines.CancellationException) throw e
                        e.printStackTrace()
                    } finally {
                        _isPaginating.value = false
                    }
                }
            }
        }
    }

    private suspend fun fetchSearchFeedPage(query: String): List<VideoMock> = withContext(Dispatchers.IO) {
        val qh = ServiceList.YouTube.searchQHFactory.fromQuery(query)
        val searchInfo = SearchInfo.getInfo(ServiceList.YouTube, qh)
        currentNextPage = searchInfo.nextPage
        val items = searchInfo.relatedItems.filter {
            it is StreamInfoItem || it is PlaylistInfoItem || it is ChannelInfoItem
        }
        processItems(items).distinctBy { "${it.id}|${it.isChannel}|${it.isPlaylist}" }
    }

    private suspend fun loadWatchSeededRecommendations(): List<VideoMock> = withContext(Dispatchers.IO) {
        val history = libraryDao.getRecentWatchHistoryOnce(limit = 8)
        val watchLater = libraryDao.getRecentWatchLaterOnce(limit = 6)
        val allSeedUrls = (history.map { it.videoUrl } + watchLater.map { it.videoUrl })
            .filter { it.startsWith("http") }
            .distinct()

        watchSeedUrls = allSeedUrls
        if (allSeedUrls.isNotEmpty()) {
            val initialSeeds = allSeedUrls.take(3)
            watchedSeedOffset = initialSeeds.size
            expandedRelatedSeeds.addAll(initialSeeds)
            val buckets = fetchRelatedBucketsForSeeds(initialSeeds)
            val excluded = history.map { it.videoUrl }.toSet()
            val interleaved = interleaveRecommendations(buckets, excludedIds = excluded)
            if (interleaved.isNotEmpty()) {
                return@withContext interleaved
            }
        }

        val recentChannels = subscriptionDao.getRecentChannelsOnce(limit = 4)
        if (recentChannels.isNotEmpty()) {
            val channelBuckets = fetchRecentUploadsForChannels(recentChannels.take(3))
            val interleaved = interleaveRecommendations(channelBuckets)
            if (interleaved.isNotEmpty()) {
                return@withContext interleaved
            }
        }

        emptyList()
    }

    private suspend fun loadMoreWatchSeededRecommendations(): List<VideoMock> = withContext(Dispatchers.IO) {
        val remainingSeeds = watchSeedUrls.drop(watchedSeedOffset).take(3)
        val seedsToUse = if (remainingSeeds.isNotEmpty()) {
            watchedSeedOffset += remainingSeeds.size
            expandedRelatedSeeds.addAll(remainingSeeds)
            remainingSeeds
        } else {
            val dynamicSeeds = _videos.value
                .asSequence()
                .filter { !it.isPlaylist && !it.isChannel && it.id.startsWith("http") && it.id !in expandedRelatedSeeds }
                .take(2)
                .map { it.id }
                .toList()
            expandedRelatedSeeds.addAll(dynamicSeeds)
            dynamicSeeds
        }
        if (seedsToUse.isEmpty()) return@withContext emptyList()
        val existingIds = _videos.value.map { it.id }.toSet()
        val buckets = fetchRelatedBucketsForSeeds(seedsToUse)
        interleaveRecommendations(buckets, excludedIds = existingIds)
    }

    private suspend fun fetchRelatedBucketsForSeeds(seedUrls: List<String>): List<List<VideoMock>> = coroutineScope {
        val semaphore = Semaphore(3)
        seedUrls.map { seedUrl ->
            async {
                try {
                    val related = semaphore.withPermit {
                        StreamInfo.getInfo(ServiceList.YouTube, seedUrl)
                            .relatedItems
                            .filterIsInstance<StreamInfoItem>()
                    }
                    processItems(related)
                } catch (_: Exception) {
                    emptyList()
                }
            }
        }.awaitAll().filter { it.isNotEmpty() }
    }

    private suspend fun fetchRecentUploadsForChannels(channels: List<SubscribedChannel>): List<List<VideoMock>> =
        coroutineScope {
            val semaphore = Semaphore(3)
            channels.map { ch ->
                async {
                    try {
                        val items = semaphore.withPermit {
                            val info = ChannelInfo.getInfo(ServiceList.YouTube, ch.channelUrl)
                            val videosTab = info.tabs.firstOrNull { tab ->
                                tab.contentFilters.contains(ChannelTabs.VIDEOS)
                            } ?: info.tabs.firstOrNull()
                            if (videosTab != null) {
                                ChannelTabInfo.getInfo(ServiceList.YouTube, videosTab)
                                    .relatedItems
                                    .filterIsInstance<StreamInfoItem>()
                                    .take(10)
                            } else {
                                emptyList()
                            }
                        }
                        processItems(items)
                    } catch (_: Exception) {
                        emptyList()
                    }
                }
            }.awaitAll().filter { it.isNotEmpty() }
        }

    private suspend fun processItems(items: List<InfoItem>): List<VideoMock> {
        return coroutineScope {
            val deferredVideos = items.map { item ->
                async {
                    var avatarUrl = ""
                    var duration = ""
                    var views = ""
                    var author = ""
                    var isPlaylist = false
                    var isChannel = false
                    var videoCount = 0L
                    var subscriberCount = -1L
                    var channelDescription = ""
                    var isMusic = false
                    var isShort = false
                    var channelUrl = ""

                    var thumbUrl = item.thumbnails.maxByOrNull { it.width }?.url
                        ?: item.thumbnails.firstOrNull()?.url
                        ?: ""
                    if (thumbUrl.startsWith("//")) thumbUrl = "https:$thumbUrl"

                    if (item is ChannelInfoItem) {
                        isChannel = true
                        author = item.name ?: "Canale"
                        channelUrl = item.url ?: ""
                        subscriberCount = item.subscriberCount
                        channelDescription = item.description ?: ""
                        avatarUrl = thumbUrl
                        if (avatarUrl.isBlank() && channelUrl.isNotBlank()) {
                            try {
                                val cInfo = ChannelInfo.getInfo(ServiceList.YouTube, channelUrl)
                                val fetchedAvatar = cInfo.avatars.firstOrNull()?.url ?: ""
                                avatarUrl = if (fetchedAvatar.startsWith("//")) "https:$fetchedAvatar" else fetchedAvatar
                                if (subscriberCount < 0) subscriberCount = cInfo.subscriberCount
                            } catch (_: Exception) {
                            }
                        }
                        thumbUrl = avatarUrl
                        videoCount = item.streamCount
                        views = buildString {
                            if (subscriberCount >= 0) {
                                append("${formatCount(subscriberCount)} iscritti")
                            }
                            if (item.streamCount >= 0) {
                                if (isNotEmpty()) append(" • ")
                                append("${item.streamCount} video")
                            }
                            if (isEmpty()) {
                                append("Canale YouTube")
                            }
                        }
                    } else if (item is StreamInfoItem) {
                        isShort = item.isShortFormContent || (item.url?.contains("/shorts/") == true)
                        channelUrl = item.uploaderUrl ?: ""
                        val rawAvatar = item.uploaderAvatars.maxByOrNull { it.width }?.url
                            ?: item.uploaderAvatars.firstOrNull()?.url
                            ?: ""
                        author = item.uploaderName ?: "Sconosciuto"
                        avatarUrl = ChannelAvatarResolver.normalizeUrl(rawAvatar)
                            .ifBlank { ChannelAvatarResolver.lookupCached(channelUrl, author) }
                        if (avatarUrl.isNotBlank()) {
                            ChannelAvatarResolver.cacheKnown(channelUrl, author, avatarUrl)
                        }
                        isMusic = false
                        val viewsPart = if (item.viewCount >= 0) "${formatCount(item.viewCount)} vis." else ""
                        val datePart = item.textualUploadDate ?: ""
                        views = listOf(viewsPart, datePart).filter { it.isNotEmpty() }.joinToString(" • ")
                        duration = if (!isShort) formatDuration(item.duration) else ""
                    } else if (item is PlaylistInfoItem) {
                        isPlaylist = true
                        videoCount = item.streamCount
                        author = item.uploaderName ?: "Sconosciuto"
                        channelUrl = item.uploaderUrl ?: ""
                        avatarUrl = ChannelAvatarResolver.lookupCached(channelUrl, author)
                        views = if (videoCount > 0) "$videoCount video" else "Playlist"
                    }

                    VideoMock(
                        id = item.url ?: "",
                        title = item.name ?: "",
                        author = author,
                        views = views,
                        duration = duration,
                        thumbnailUrl = thumbUrl,
                        avatarUrl = avatarUrl,
                        likes = "",
                        dislikes = "",
                        isPlaylist = isPlaylist,
                        isChannel = isChannel,
                        videoCount = videoCount,
                        subscriberCount = subscriberCount,
                        channelDescription = channelDescription,
                        isMusic = isMusic,
                        isShort = isShort,
                        channelUrl = channelUrl
                    )
                }
            }
            deferredVideos.awaitAll()
        }
    }

    private fun enrichMissingAvatarsAsync(items: List<VideoMock>) {
        val candidates = items
            .asSequence()
            .filter { !it.isChannel && it.avatarUrl.isBlank() && it.channelUrl.isNotBlank() }
            .distinctBy { it.channelUrl }
            .take(24)
            .toList()
        if (candidates.isEmpty()) return

        avatarEnrichmentJob?.cancel()
        avatarEnrichmentJob = viewModelScope.launch(Dispatchers.IO) {
            val semaphore = Semaphore(4)
            val resolvedMap = java.util.concurrent.ConcurrentHashMap<String, String>()
            coroutineScope {
                candidates.map { candidate ->
                    async {
                        val avatar = semaphore.withPermit {
                            ChannelAvatarResolver.resolveChannelAvatar(candidate.channelUrl, candidate.author)
                        }
                        if (avatar.isNotBlank()) {
                            resolvedMap[candidate.channelUrl] = avatar
                        }
                    }
                }.awaitAll()
            }
            if (resolvedMap.isNotEmpty()) {
                val updated = _videos.value.map { video ->
                    if (video.avatarUrl.isBlank() && video.channelUrl.isNotBlank()) {
                        val resolved = resolvedMap[video.channelUrl]
                            ?: ChannelAvatarResolver.lookupCached(video.channelUrl, video.author)
                        if (resolved.isNotBlank()) video.copy(avatarUrl = resolved) else video
                    } else {
                        video
                    }
                }
                _videos.value = updated
            }
        }
    }

    private fun formatCount(count: Long): String {
        if (count < 0) return "-"
        return when {
            count >= 1_000_000 -> String.format("%.1fM", count / 1_000_000.0)
            count >= 1_000 -> String.format("%.1fK", count / 1_000.0)
            else -> count.toString()
        }
    }

    private fun formatDuration(durationSeconds: Long): String {
        if (durationSeconds <= 0) return ""
        val m = durationSeconds / 60
        val s = durationSeconds % 60
        val h = m / 60
        val remM = m % 60
        return if (h > 0) {
            String.format("%d:%02d:%02d", h, remM, s)
        } else {
            String.format("%d:%02d", m, s)
        }
    }

    companion object {
        private const val BOOTSTRAP_DISCOVERY_QUERY = "tendenze italia"

        internal fun interleaveRecommendations(
            buckets: List<List<VideoMock>>,
            excludedIds: Set<String> = emptySet()
        ): List<VideoMock> {
            if (buckets.isEmpty()) return emptyList()
            val seenIds = HashSet<String>(excludedIds)
            val result = mutableListOf<VideoMock>()
            val maxSize = buckets.maxOfOrNull { it.size } ?: 0
            for (idx in 0 until maxSize) {
                for (bucket in buckets) {
                    val item = bucket.getOrNull(idx) ?: continue
                    if (item.id.isNotBlank() && seenIds.add(item.id)) {
                        result.add(item)
                    }
                }
            }
            return result
        }
    }
}

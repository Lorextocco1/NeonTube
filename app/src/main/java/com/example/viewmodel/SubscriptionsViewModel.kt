package com.example.viewmodel

import android.app.Application
import androidx.compose.runtime.Immutable
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.VideoMock
import com.example.data.AppDatabase
import com.example.data.SubscribedChannel
import com.example.data.SubscriptionRepository
import com.example.newpipe.OkHttpDownloader
import com.example.notifications.NeonNotificationManager
import com.example.utils.FormatUtils
import java.util.concurrent.atomic.AtomicLong
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import org.schabi.newpipe.extractor.NewPipe
import org.schabi.newpipe.extractor.Page
import org.schabi.newpipe.extractor.ServiceList
import org.schabi.newpipe.extractor.channel.ChannelInfo
import org.schabi.newpipe.extractor.channel.tabs.ChannelTabInfo
import org.schabi.newpipe.extractor.channel.tabs.ChannelTabs
import org.schabi.newpipe.extractor.linkhandler.ListLinkHandler
import org.schabi.newpipe.extractor.stream.StreamInfoItem

private const val TOP_WATCHED_CHANNELS_LIMIT = 20
private const val MAX_CONCURRENT_CHANNEL_FETCHES = 4
private const val PAGINATION_NEW_CHANNELS_BATCH = 6
private const val PAGINATION_OLDER_PAGES_BATCH = 4
private const val MAX_ITEMS_PER_CHANNEL_UNIFIED = 180
private const val MAX_ITEMS_SINGLE_CHANNEL = 600
private const val MAX_TOTAL_CACHED_ITEMS = 900
private const val TRIMMED_CHANNEL_FLOOR = 15

@Immutable
data class SubscriptionFeedItem(
    val video: VideoMock,
    val channelUrl: String,
    val isShort: Boolean,
    val publishedTimestamp: Long
)

@Immutable
data class SubscriptionsUiState(
    val subscribedChannels: List<SubscribedChannel> = emptyList(),
    val topChannels: List<SubscribedChannel> = emptyList(),
    val alphabeticalChannels: List<SubscribedChannel> = emptyList(),
    val totalChannelCount: Int = 0,
    val selectedChannelUrl: String? = null,
    val allFeedItems: List<SubscriptionFeedItem> = emptyList(),
    val displayedItems: List<SubscriptionFeedItem> = emptyList(),
    val isLoading: Boolean = false,
    val isPaginating: Boolean = false,
    val hasMoreItems: Boolean = false,
    val error: String? = null
)

private data class ChannelWatchAggregate(
    val watchCount: Int,
    val latestWatchedAt: Long
)

private data class ChannelCursorState(
    val channelUrl: String,
    val channelName: String,
    val avatarUrl: String,
    val videosLinkHandler: ListLinkHandler? = null,
    val videosNextPage: Page? = null,
    val shortsLinkHandler: ListLinkHandler? = null,
    val shortsNextPage: Page? = null
) {
    val hasMorePages: Boolean
        get() = (videosLinkHandler != null && videosNextPage != null) ||
            (shortsLinkHandler != null && shortsNextPage != null)
}

private data class ChannelFetchOutcome(
    val items: List<SubscriptionFeedItem>,
    val cursor: ChannelCursorState
)

internal data class UnifiedPaginationPlan(
    val newChannelUrls: List<String>,
    val olderPageChannelUrls: List<String>
)

internal data class ChannelCandidateStatus(
    val channelUrl: String,
    val isLoaded: Boolean,
    val isInFlight: Boolean,
    val hasMorePages: Boolean,
    val itemCount: Int,
    val oldestTimestamp: Long
)

class SubscriptionsViewModel(application: Application) : AndroidViewModel(application) {
    private val database = AppDatabase.getInstance(application)
    private val repository = SubscriptionRepository(database.subscriptionDao())
    private val libraryDao = database.libraryDao()

    private val _uiState = MutableStateFlow(SubscriptionsUiState())
    val uiState: StateFlow<SubscriptionsUiState> = _uiState.asStateFlow()

    private val loadedChannelUrls = mutableSetOf<String>()
    private val inFlightChannelUrls = mutableSetOf<String>()
    private val channelCursors = mutableMapOf<String, ChannelCursorState>()
    private val channelItemsMap = mutableMapOf<String, List<SubscriptionFeedItem>>()
    private val feedStateMutex = Mutex()
    private val feedGeneration = AtomicLong(0L)
    private var fetchJob: Job? = null
    private var paginateJob: Job? = null

    init {
        if (NewPipe.getDownloader() == null) {
            NewPipe.init(OkHttpDownloader())
        }
        observeSubscriptions()
    }

    private fun observeSubscriptions() {
        viewModelScope.launch {
            val watchAggregatesFlow = libraryDao.getWatchHistory()
                .map { history ->
                    val byUrl = HashMap<String, ChannelWatchAggregate>(history.size)
                    val byAuthor = HashMap<String, ChannelWatchAggregate>(history.size)

                    history.forEach { item ->
                        val urlKey = normalizeChannelUrl(item.channelUrl)
                        if (urlKey.isNotEmpty()) {
                            val prev = byUrl[urlKey]
                            byUrl[urlKey] = ChannelWatchAggregate(
                                watchCount = (prev?.watchCount ?: 0) + 1,
                                latestWatchedAt = maxOf(prev?.latestWatchedAt ?: 0L, item.watchedAt)
                            )
                        }
                        val authorKey = item.author.trim().lowercase()
                        if (authorKey.isNotEmpty()) {
                            val prev = byAuthor[authorKey]
                            byAuthor[authorKey] = ChannelWatchAggregate(
                                watchCount = (prev?.watchCount ?: 0) + 1,
                                latestWatchedAt = maxOf(prev?.latestWatchedAt ?: 0L, item.watchedAt)
                            )
                        }
                    }
                    byUrl to byAuthor
                }
                .distinctUntilChanged()

            combine(repository.allChannels, watchAggregatesFlow) { channels, (byUrl, byAuthor) ->
                val ranked = channels.sortedWith(
                    compareByDescending<SubscribedChannel> { channel ->
                        val urlStats = byUrl[normalizeChannelUrl(channel.channelUrl)]
                        val authorStats = byAuthor[channel.channelName.trim().lowercase()]
                        urlStats?.watchCount ?: authorStats?.watchCount ?: 0
                    }
                        .thenByDescending { channel ->
                            val urlStats = byUrl[normalizeChannelUrl(channel.channelUrl)]
                            val authorStats = byAuthor[channel.channelName.trim().lowercase()]
                            urlStats?.latestWatchedAt ?: authorStats?.latestWatchedAt ?: 0L
                        }
                        .thenByDescending { it.notificationsEnabled }
                        .thenByDescending { it.subscribedAt }
                        .thenBy { it.channelName.trim().lowercase() }
                )
                val alphabetical = channels.sortedBy { it.channelName.trim().lowercase() }
                Triple(ranked, alphabetical, channels.size)
            }.collect { (rankedChannels, alphabeticalChannels, totalCount) ->
                val activeUrls = rankedChannels.map { it.channelUrl }.toSet()
                val topTwenty = rankedChannels.take(TOP_WATCHED_CHANNELS_LIMIT)

                val newChannelsToLoad = feedStateMutex.withLock {
                    val currentSelected = _uiState.value.selectedChannelUrl
                    val nextSelected = if (currentSelected != null && activeUrls.contains(currentSelected)) {
                        currentSelected
                    } else {
                        null
                    }

                    loadedChannelUrls.retainAll(activeUrls)
                    inFlightChannelUrls.retainAll(activeUrls)
                    channelCursors.keys.retainAll(activeUrls)
                    channelItemsMap.keys.retainAll(activeUrls)

                    _uiState.update { current ->
                        current.copy(
                            subscribedChannels = rankedChannels,
                            topChannels = topTwenty,
                            alphabeticalChannels = alphabeticalChannels,
                            totalChannelCount = totalCount,
                            selectedChannelUrl = nextSelected
                        )
                    }
                    rebuildFeedStateLocked()

                    val targetChannels = buildList {
                        addAll(topTwenty)
                        if (nextSelected != null && none { it.channelUrl == nextSelected }) {
                            rankedChannels.firstOrNull { it.channelUrl == nextSelected }?.let { add(it) }
                        }
                    }
                    targetChannels.filter {
                        !loadedChannelUrls.contains(it.channelUrl) && !inFlightChannelUrls.contains(it.channelUrl)
                    }
                }

                if (newChannelsToLoad.isNotEmpty()) {
                    fetchChannelsFeed(newChannelsToLoad, replaceAll = false)
                }
            }
        }
    }

    fun selectChannel(channelUrl: String) {
        viewModelScope.launch {
            var channelToFetch: SubscribedChannel? = null
            feedStateMutex.withLock {
                val current = _uiState.value.selectedChannelUrl
                val next = if (current == channelUrl) null else channelUrl
                _uiState.update { it.copy(selectedChannelUrl = next, isPaginating = false) }
                rebuildFeedStateLocked()

                if (next != null && !loadedChannelUrls.contains(next) && !inFlightChannelUrls.contains(next)) {
                    channelToFetch = _uiState.value.subscribedChannels.firstOrNull { it.channelUrl == next }
                }
            }
            channelToFetch?.let { fetchChannelsFeed(listOf(it), replaceAll = false) }
        }
    }

    fun clearSelection() {
        viewModelScope.launch {
            feedStateMutex.withLock {
                if (_uiState.value.selectedChannelUrl != null) {
                    _uiState.update { it.copy(selectedChannelUrl = null, isPaginating = false) }
                    rebuildFeedStateLocked()
                }
            }
        }
    }

    fun refreshFeed() {
        val state = _uiState.value
        if (state.subscribedChannels.isEmpty()) return

        val selected = state.selectedChannelUrl?.let { sel ->
            state.subscribedChannels.firstOrNull { it.channelUrl == sel }
        }
        val targets = if (selected != null) {
            listOf(selected)
        } else {
            state.topChannels.ifEmpty { state.subscribedChannels.take(TOP_WATCHED_CHANNELS_LIMIT) }
        }

        feedGeneration.incrementAndGet()
        fetchJob?.cancel()
        paginateJob?.cancel()

        viewModelScope.launch {
            feedStateMutex.withLock {
                if (selected == null) {
                    loadedChannelUrls.clear()
                    inFlightChannelUrls.clear()
                    channelCursors.clear()
                    channelItemsMap.clear()
                } else {
                    loadedChannelUrls.remove(selected.channelUrl)
                    inFlightChannelUrls.remove(selected.channelUrl)
                    channelCursors.remove(selected.channelUrl)
                    channelItemsMap.remove(selected.channelUrl)
                }
                rebuildFeedStateLocked()
            }
            fetchChannelsFeed(targets, replaceAll = selected == null)
        }
    }

    fun loadMore() {
        val currentState = _uiState.value
        if (currentState.isLoading || currentState.isPaginating || !currentState.hasMoreItems) return

        val requestGen = feedGeneration.get()
        val selectedUrl = currentState.selectedChannelUrl

        paginateJob = viewModelScope.launch {
            if (selectedUrl != null) {
                paginateSingleChannel(selectedUrl, requestGen)
            } else {
                paginateUnifiedFeed(requestGen)
            }
        }
    }

    private suspend fun paginateSingleChannel(channelUrl: String, requestGen: Long) {
        var needFirstPageChannel: SubscribedChannel? = null
        var cursorToPaginate: ChannelCursorState? = null
        var existingCount = 0
        var tailAnchor = System.currentTimeMillis()

        feedStateMutex.withLock {
            if (requestGen != feedGeneration.get()) return
            if (inFlightChannelUrls.contains(channelUrl)) return

            val channel = _uiState.value.subscribedChannels.firstOrNull { it.channelUrl == channelUrl }
                ?: return
            val existingItems = channelItemsMap[channelUrl].orEmpty()
            existingCount = existingItems.size
            if (existingCount >= MAX_ITEMS_SINGLE_CHANNEL) {
                rebuildFeedStateLocked()
                return
            }

            if (!loadedChannelUrls.contains(channelUrl)) {
                needFirstPageChannel = channel
                inFlightChannelUrls.add(channelUrl)
            } else {
                val cursor = channelCursors[channelUrl]
                if (cursor == null || !cursor.hasMorePages) {
                    rebuildFeedStateLocked()
                    return
                }
                cursorToPaginate = cursor
                tailAnchor = existingItems.minOfOrNull { it.publishedTimestamp }?.takeIf { it > 0L }
                    ?: System.currentTimeMillis()
                inFlightChannelUrls.add(channelUrl)
            }
            _uiState.update { it.copy(isPaginating = true) }
        }

        try {
            val outcome = withContext(Dispatchers.IO) {
                needFirstPageChannel?.let { fetchSingleChannelFirstPage(it) }
                    ?: cursorToPaginate?.let { fetchSingleChannelNextPage(it, tailAnchor) }
            }

            feedStateMutex.withLock {
                inFlightChannelUrls.remove(channelUrl)
                if (requestGen != feedGeneration.get()) {
                    _uiState.update { it.copy(isPaginating = false) }
                    return
                }
                if (outcome != null) {
                    loadedChannelUrls.add(channelUrl)
                    channelCursors[channelUrl] = outcome.cursor
                    val mergedChannelItems = (channelItemsMap[channelUrl].orEmpty() + outcome.items)
                        .distinctBy { it.video.id }
                        .take(MAX_ITEMS_SINGLE_CHANNEL)
                    channelItemsMap[channelUrl] = mergedChannelItems

                    val evicted = enforceMemoryBudgetLocked(priorityChannelUrl = channelUrl)
                    evicted.forEach { evictedUrl ->
                        loadedChannelUrls.remove(evictedUrl)
                        channelCursors.remove(evictedUrl)
                        channelItemsMap.remove(evictedUrl)
                    }
                }
                _uiState.update { it.copy(isPaginating = false) }
                rebuildFeedStateLocked()
            }
        } catch (e: Exception) {
            e.printStackTrace()
            feedStateMutex.withLock {
                inFlightChannelUrls.remove(channelUrl)
                _uiState.update { it.copy(isPaginating = false) }
                rebuildFeedStateLocked()
            }
        }
    }

    private suspend fun paginateUnifiedFeed(requestGen: Long) {
        val channelsToFetchFirstPage: List<SubscribedChannel>
        val cursorsToFetchNextPage: List<Pair<ChannelCursorState, Long>>

        feedStateMutex.withLock {
            if (requestGen != feedGeneration.get()) return
            val state = _uiState.value
            val ranked = state.subscribedChannels
            val candidates = ranked.map { channel ->
                val items = channelItemsMap[channel.channelUrl].orEmpty()
                ChannelCandidateStatus(
                    channelUrl = channel.channelUrl,
                    isLoaded = loadedChannelUrls.contains(channel.channelUrl),
                    isInFlight = inFlightChannelUrls.contains(channel.channelUrl),
                    hasMorePages = channelCursors[channel.channelUrl]?.hasMorePages == true,
                    itemCount = items.size,
                    oldestTimestamp = items.minOfOrNull { it.publishedTimestamp } ?: 0L
                )
            }

            val plan = planUnifiedPaginationStep(
                candidates = candidates,
                newChannelsBatchSize = PAGINATION_NEW_CHANNELS_BATCH,
                olderPagesBatchSize = PAGINATION_OLDER_PAGES_BATCH,
                maxPerChannelUnified = MAX_ITEMS_PER_CHANNEL_UNIFIED,
                totalCachedItems = channelItemsMap.values.sumOf { it.size },
                maxTotalCachedItems = MAX_TOTAL_CACHED_ITEMS
            )

            if (plan.newChannelUrls.isEmpty() && plan.olderPageChannelUrls.isEmpty()) {
                rebuildFeedStateLocked()
                return
            }

            val byUrl = ranked.associateBy { it.channelUrl }
            channelsToFetchFirstPage = plan.newChannelUrls.mapNotNull { byUrl[it] }
            cursorsToFetchNextPage = plan.olderPageChannelUrls.mapNotNull { url ->
                val cursor = channelCursors[url] ?: return@mapNotNull null
                val anchor = channelItemsMap[url].orEmpty()
                    .minOfOrNull { it.publishedTimestamp }
                    ?.takeIf { it > 0L }
                    ?: System.currentTimeMillis()
                cursor to anchor
            }

            channelsToFetchFirstPage.forEach { inFlightChannelUrls.add(it.channelUrl) }
            cursorsToFetchNextPage.forEach { (cursor, _) -> inFlightChannelUrls.add(cursor.channelUrl) }
            _uiState.update { it.copy(isPaginating = true) }
        }

        val allTargetedUrls = (channelsToFetchFirstPage.map { it.channelUrl } +
            cursorsToFetchNextPage.map { it.first.channelUrl }).toSet()

        try {
            val outcomes = withContext(Dispatchers.IO) {
                val semaphore = Semaphore(MAX_CONCURRENT_CHANNEL_FETCHES)
                coroutineScope {
                    val firstPageJobs = channelsToFetchFirstPage.map { channel ->
                        async {
                            channel.channelUrl to semaphore.withPermit {
                                fetchSingleChannelFirstPage(channel)
                            }
                        }
                    }
                    val nextPageJobs = cursorsToFetchNextPage.map { (cursor, anchor) ->
                        async {
                            cursor.channelUrl to semaphore.withPermit {
                                fetchSingleChannelNextPage(cursor, anchor)
                            }
                        }
                    }
                    (firstPageJobs + nextPageJobs).awaitAll()
                }
            }

            feedStateMutex.withLock {
                inFlightChannelUrls.removeAll(allTargetedUrls)
                if (requestGen != feedGeneration.get()) {
                    _uiState.update { it.copy(isPaginating = false) }
                    return
                }

                val activeUrls = _uiState.value.subscribedChannels.map { it.channelUrl }.toSet()
                outcomes.forEach { (url, outcome) ->
                    if (!activeUrls.contains(url) || outcome == null) return@forEach
                    loadedChannelUrls.add(url)
                    channelCursors[url] = outcome.cursor
                    val merged = (channelItemsMap[url].orEmpty() + outcome.items)
                        .distinctBy { it.video.id }
                        .take(MAX_ITEMS_PER_CHANNEL_UNIFIED)
                    channelItemsMap[url] = merged
                }

                trimUnifiedMemoryIfNeededLocked(newlyAddedUrls = outcomes.map { it.first }.toSet())
                _uiState.update { it.copy(isPaginating = false) }
                rebuildFeedStateLocked()
            }
        } catch (e: Exception) {
            e.printStackTrace()
            feedStateMutex.withLock {
                inFlightChannelUrls.removeAll(allTargetedUrls)
                _uiState.update { it.copy(isPaginating = false) }
                rebuildFeedStateLocked()
            }
        }
    }

    private fun fetchChannelsFeed(channels: List<SubscribedChannel>, replaceAll: Boolean) {
        if (channels.isEmpty()) return
        val requestGen = feedGeneration.get()
        val channelUrls = channels.map { it.channelUrl }.toSet()

        fetchJob = viewModelScope.launch {
            feedStateMutex.withLock {
                if (requestGen != feedGeneration.get()) return@launch
                inFlightChannelUrls.addAll(channelUrls)
                if (replaceAll) {
                    channelItemsMap.clear()
                    channelCursors.clear()
                    loadedChannelUrls.clear()
                }
                _uiState.update { it.copy(isLoading = true, error = null) }
                if (replaceAll) {
                    rebuildFeedStateLocked()
                }
            }

            try {
                withContext(Dispatchers.IO) {
                    val semaphore = Semaphore(MAX_CONCURRENT_CHANNEL_FETCHES)
                    coroutineScope {
                        channels.map { channel ->
                            async {
                                val outcome = semaphore.withPermit {
                                    fetchSingleChannelFirstPage(channel)
                                }
                                feedStateMutex.withLock {
                                    inFlightChannelUrls.remove(channel.channelUrl)
                                    if (requestGen != feedGeneration.get()) return@withLock
                                    val activeUrls = _uiState.value.subscribedChannels
                                        .map { it.channelUrl }
                                        .toSet()
                                    if (!activeUrls.contains(channel.channelUrl)) return@withLock

                                    loadedChannelUrls.add(channel.channelUrl)
                                    if (outcome != null) {
                                        channelCursors[channel.channelUrl] = outcome.cursor
                                        val existing = channelItemsMap[channel.channelUrl].orEmpty()
                                        channelItemsMap[channel.channelUrl] = (outcome.items + existing)
                                            .distinctBy { it.video.id }
                                            .take(MAX_ITEMS_PER_CHANNEL_UNIFIED)
                                    }
                                    rebuildFeedStateLocked()
                                }
                            }
                        }.awaitAll()
                    }
                }

                feedStateMutex.withLock {
                    if (requestGen == feedGeneration.get()) {
                        _uiState.update { it.copy(isLoading = false) }
                        rebuildFeedStateLocked()
                    }
                }
            } catch (e: Exception) {
                e.printStackTrace()
                feedStateMutex.withLock {
                    inFlightChannelUrls.removeAll(channelUrls)
                    if (requestGen == feedGeneration.get()) {
                        _uiState.update { it.copy(isLoading = false, error = e.message) }
                        rebuildFeedStateLocked()
                    }
                }
            }
        }
    }

    private fun enforceMemoryBudgetLocked(priorityChannelUrl: String): Set<String> {
        val rankOrder = _uiState.value.subscribedChannels.map { it.channelUrl }
        val total = channelItemsMap.values.sumOf { it.size }
        if (total <= MAX_TOTAL_CACHED_ITEMS) return emptySet()

        val evicted = mutableSetOf<String>()
        var remaining = total
        for (url in rankOrder.asReversed()) {
            if (remaining <= MAX_TOTAL_CACHED_ITEMS) break
            if (url == priorityChannelUrl) continue
            val size = channelItemsMap[url]?.size ?: 0
            if (size > 0) {
                remaining -= size
                evicted.add(url)
            }
        }
        return evicted
    }

    private fun trimUnifiedMemoryIfNeededLocked(newlyAddedUrls: Set<String>) {
        var total = channelItemsMap.values.sumOf { it.size }
        if (total <= MAX_TOTAL_CACHED_ITEMS) return

        // Trim older tails from already-heavy channels (protecting newly fetched channels so new bottom items stay visible)
        val rankedUrls = _uiState.value.subscribedChannels.map { it.channelUrl }.asReversed()
        for (url in rankedUrls) {
            if (total <= MAX_TOTAL_CACHED_ITEMS) break
            if (newlyAddedUrls.contains(url)) continue
            val items = channelItemsMap[url] ?: continue
            if (items.size > TRIMMED_CHANNEL_FLOOR) {
                val trimmed = items.sortedByDescending { it.publishedTimestamp }.take(TRIMMED_CHANNEL_FLOOR)
                total -= (items.size - trimmed.size)
                channelItemsMap[url] = trimmed
            }
        }
    }

    private fun rebuildFeedStateLocked() {
        val state = _uiState.value
        val activeUrls = state.subscribedChannels.map { it.channelUrl }.toSet()
        val selectedUrl = state.selectedChannelUrl?.takeIf { activeUrls.contains(it) }

        val mergedAll = channelItemsMap
            .asSequence()
            .filter { activeUrls.contains(it.key) }
            .flatMap { it.value.asSequence() }
            .distinctBy { "${it.channelUrl}|${it.video.id}" }
            .sortedByDescending { it.publishedTimestamp }
            .toList()

        val displayed = if (selectedUrl == null) {
            mergedAll
        } else {
            channelItemsMap[selectedUrl]
                .orEmpty()
                .distinctBy { it.video.id }
                .sortedByDescending { it.publishedTimestamp }
        }

        val hasMore = if (selectedUrl != null) {
            val count = displayed.size
            val notLoadedYet = !loadedChannelUrls.contains(selectedUrl)
            val cursorHasMore = channelCursors[selectedUrl]?.hasMorePages == true
            count < MAX_ITEMS_SINGLE_CHANNEL && (notLoadedYet || cursorHasMore)
        } else {
            val anyUnloaded = state.subscribedChannels.any { !loadedChannelUrls.contains(it.channelUrl) }
            val anyCursorHasMore = state.subscribedChannels.any { channel ->
                val count = channelItemsMap[channel.channelUrl]?.size ?: 0
                count < MAX_ITEMS_PER_CHANNEL_UNIFIED && channelCursors[channel.channelUrl]?.hasMorePages == true
            }
            val totalCached = channelItemsMap.values.sumOf { it.size }
            anyUnloaded || (anyCursorHasMore && totalCached < MAX_TOTAL_CACHED_ITEMS)
        }

        _uiState.update { current ->
            current.copy(
                selectedChannelUrl = selectedUrl,
                allFeedItems = mergedAll,
                displayedItems = displayed,
                hasMoreItems = hasMore
            )
        }
    }

    private fun fetchSingleChannelFirstPage(channel: SubscribedChannel): ChannelFetchOutcome? {
        return try {
            val channelInfo = ChannelInfo.getInfo(ServiceList.YouTube, channel.channelUrl)
            val resolvedAvatar = channelInfo.avatars.firstOrNull()?.url?.takeIf { it.isNotEmpty() }
                ?: channel.avatarUrl
            val resolvedName = channelInfo.name?.takeIf { it.isNotBlank() } ?: channel.channelName

            val videosTab = channelInfo.tabs.firstOrNull { tab ->
                tab.contentFilters.any { it.equals(ChannelTabs.VIDEOS, ignoreCase = true) }
            }
            val shortsTab = channelInfo.tabs.firstOrNull { tab ->
                tab.contentFilters.any { it.equals(ChannelTabs.SHORTS, ignoreCase = true) }
            }

            val videoItems = mutableListOf<SubscriptionFeedItem>()
            var videosNextPage: Page? = null
            if (videosTab != null) {
                try {
                    val tabInfo = ChannelTabInfo.getInfo(ServiceList.YouTube, videosTab)
                    videosNextPage = tabInfo.nextPage
                    tabInfo.relatedItems
                        .filterIsInstance<StreamInfoItem>()
                        .forEach { item ->
                            val isShort = item.isShortFormContent || (item.url?.contains("/shorts/") == true)
                            videoItems.add(item.toFeedItem(channel.channelUrl, resolvedName, resolvedAvatar, isShort))
                        }
                } catch (_: Exception) {}
            }

            val shortItems = mutableListOf<SubscriptionFeedItem>()
            var shortsNextPage: Page? = null
            if (shortsTab != null) {
                try {
                    val tabInfo = ChannelTabInfo.getInfo(ServiceList.YouTube, shortsTab)
                    shortsNextPage = tabInfo.nextPage
                    tabInfo.relatedItems
                        .filterIsInstance<StreamInfoItem>()
                        .forEach { item ->
                            shortItems.add(item.toFeedItem(channel.channelUrl, resolvedName, resolvedAvatar, isShort = true))
                        }
                } catch (_: Exception) {}
            }

            val videoAnchor = videoItems.firstOrNull { it.publishedTimestamp > 0L }?.publishedTimestamp
                ?: System.currentTimeMillis()
            val normalizedVideos = normalizeFeedItemTimestamps(videoItems, anchorTimestamp = videoAnchor)
            val normalizedShorts = normalizeFeedItemTimestamps(shortItems, anchorTimestamp = videoAnchor - 60_000L)

            val deduped = (normalizedVideos + normalizedShorts)
                .distinctBy { it.video.id }
                .sortedByDescending { it.publishedTimestamp }

            if (channel.notificationsEnabled && NeonNotificationManager.hasNotificationPermission(getApplication())) {
                val newestVideo = normalizedVideos.firstOrNull { !it.isShort }?.video
                val newestShort = normalizedShorts.firstOrNull()?.video
                var nextVideoUrl = channel.lastNotifiedVideoUrl
                var nextShortUrl = channel.lastNotifiedShortUrl

                if (newestVideo != null && newestVideo.id.isNotBlank()) {
                    if (channel.lastNotifiedVideoUrl != null && newestVideo.id != channel.lastNotifiedVideoUrl) {
                        viewModelScope.launch {
                            NeonNotificationManager.showNewContentNotification(
                                context = getApplication(),
                                channelName = resolvedName,
                                channelUrl = channel.channelUrl,
                                avatarUrl = resolvedAvatar,
                                contentTitle = newestVideo.title,
                                contentUrl = newestVideo.id,
                                thumbnailUrl = newestVideo.thumbnailUrl,
                                isShort = false,
                                isTest = false
                            )
                        }
                    }
                    nextVideoUrl = newestVideo.id
                }

                if (newestShort != null && newestShort.id.isNotBlank()) {
                    if (channel.lastNotifiedShortUrl != null && newestShort.id != channel.lastNotifiedShortUrl) {
                        viewModelScope.launch {
                            NeonNotificationManager.showNewContentNotification(
                                context = getApplication(),
                                channelName = resolvedName,
                                channelUrl = channel.channelUrl,
                                avatarUrl = resolvedAvatar,
                                contentTitle = newestShort.title,
                                contentUrl = newestShort.id,
                                thumbnailUrl = newestShort.thumbnailUrl,
                                isShort = true,
                                isTest = false
                            )
                        }
                    }
                    nextShortUrl = newestShort.id
                }

                if (nextVideoUrl != channel.lastNotifiedVideoUrl || nextShortUrl != channel.lastNotifiedShortUrl) {
                    viewModelScope.launch {
                        repository.updateLastNotified(
                            channelUrl = channel.channelUrl,
                            videoUrl = nextVideoUrl,
                            shortUrl = nextShortUrl
                        )
                    }
                }
            }

            ChannelFetchOutcome(
                items = deduped,
                cursor = ChannelCursorState(
                    channelUrl = channel.channelUrl,
                    channelName = resolvedName,
                    avatarUrl = resolvedAvatar,
                    videosLinkHandler = videosTab,
                    videosNextPage = videosNextPage,
                    shortsLinkHandler = shortsTab,
                    shortsNextPage = shortsNextPage
                )
            )
        } catch (e: Exception) {
            e.printStackTrace()
            null
        }
    }

    private fun fetchSingleChannelNextPage(
        cursor: ChannelCursorState,
        tailAnchorTimestamp: Long
    ): ChannelFetchOutcome? {
        val result = mutableListOf<SubscriptionFeedItem>()
        var nextVideosPage = cursor.videosNextPage
        var nextShortsPage = cursor.shortsNextPage

        if (cursor.videosLinkHandler != null && nextVideosPage != null) {
            try {
                val page = ChannelTabInfo.getMoreItems(ServiceList.YouTube, cursor.videosLinkHandler, nextVideosPage)
                nextVideosPage = page.nextPage
                val items = page.items
                    .filterIsInstance<StreamInfoItem>()
                    .map { item ->
                        val isShort = item.isShortFormContent || (item.url?.contains("/shorts/") == true)
                        item.toFeedItem(cursor.channelUrl, cursor.channelName, cursor.avatarUrl, isShort)
                    }
                result.addAll(normalizeFeedItemTimestamps(items, anchorTimestamp = tailAnchorTimestamp - 60_000L))
            } catch (_: Exception) {
                nextVideosPage = null
            }
        }

        if (cursor.shortsLinkHandler != null && nextShortsPage != null) {
            try {
                val page = ChannelTabInfo.getMoreItems(ServiceList.YouTube, cursor.shortsLinkHandler, nextShortsPage)
                nextShortsPage = page.nextPage
                val items = page.items
                    .filterIsInstance<StreamInfoItem>()
                    .map { item ->
                        item.toFeedItem(cursor.channelUrl, cursor.channelName, cursor.avatarUrl, isShort = true)
                    }
                result.addAll(normalizeFeedItemTimestamps(items, anchorTimestamp = tailAnchorTimestamp - 60_000L))
            } catch (_: Exception) {
                nextShortsPage = null
            }
        }

        return ChannelFetchOutcome(
            items = result.distinctBy { it.video.id }.sortedByDescending { it.publishedTimestamp },
            cursor = cursor.copy(
                videosNextPage = nextVideosPage,
                shortsNextPage = nextShortsPage
            )
        )
    }

    private fun normalizeChannelUrl(url: String): String {
        return url.trim().trimEnd('/').lowercase()
    }

    private fun StreamInfoItem.toFeedItem(
        channelUrl: String,
        channelName: String,
        channelAvatar: String,
        isShort: Boolean
    ): SubscriptionFeedItem {
        val viewsPart = if (viewCount >= 0) "${FormatUtils.formatNumber(viewCount)} vis." else ""
        val datePart = textualUploadDate ?: ""
        val viewsText = listOf(viewsPart, datePart).filter { it.isNotEmpty() }.joinToString(" • ")

        val timestamp = uploadDate?.offsetDateTime()?.toInstant()?.toEpochMilli()
            ?: parseRelativeDateToMillis(textualUploadDate)

        return SubscriptionFeedItem(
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
            channelUrl = channelUrl,
            isShort = isShort,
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

    companion object {
        internal fun normalizeFeedItemTimestamps(
            items: List<SubscriptionFeedItem>,
            anchorTimestamp: Long = System.currentTimeMillis()
        ): List<SubscriptionFeedItem> {
            if (items.isEmpty()) return emptyList()
            var fallbackCursor = items.firstOrNull { it.publishedTimestamp > 0L }?.publishedTimestamp
                ?: anchorTimestamp
            return items.map { item ->
                if (item.publishedTimestamp > 0L) {
                    fallbackCursor = minOf(fallbackCursor, item.publishedTimestamp)
                    item
                } else {
                    fallbackCursor = (fallbackCursor - 60_000L).coerceAtLeast(1L)
                    item.copy(publishedTimestamp = fallbackCursor)
                }
            }
        }

        internal fun planUnifiedPaginationStep(
            candidates: List<ChannelCandidateStatus>,
            newChannelsBatchSize: Int = PAGINATION_NEW_CHANNELS_BATCH,
            olderPagesBatchSize: Int = PAGINATION_OLDER_PAGES_BATCH,
            maxPerChannelUnified: Int = MAX_ITEMS_PER_CHANNEL_UNIFIED,
            totalCachedItems: Int = 0,
            maxTotalCachedItems: Int = MAX_TOTAL_CACHED_ITEMS
        ): UnifiedPaginationPlan {
            val newChannels = candidates
                .asSequence()
                .filter { !it.isLoaded && !it.isInFlight }
                .take(newChannelsBatchSize)
                .map { it.channelUrl }
                .toList()

            val canLoadOlderPages = totalCachedItems < maxTotalCachedItems
            val olderBudget = if (newChannels.isNotEmpty()) minOf(2, olderPagesBatchSize) else olderPagesBatchSize
            val olderChannels = if (!canLoadOlderPages) {
                emptyList()
            } else {
                candidates
                    .asSequence()
                    .filter {
                        it.isLoaded &&
                            !it.isInFlight &&
                            it.hasMorePages &&
                            it.itemCount < maxPerChannelUnified
                    }
                    .sortedByDescending { it.oldestTimestamp }
                    .take(olderBudget)
                    .map { it.channelUrl }
                    .toList()
            }

            return UnifiedPaginationPlan(
                newChannelUrls = newChannels,
                olderPageChannelUrls = olderChannels
            )
        }
    }
}

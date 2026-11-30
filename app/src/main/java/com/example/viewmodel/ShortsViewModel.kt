package com.example.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.VideoMock
import com.example.data.AppDatabase
import com.example.data.SubscribedChannel
import com.example.data.SubscriptionRepository
import com.example.newpipe.OkHttpDownloader
import com.example.utils.FormatUtils
import com.example.ytaccount.YouTubeAccountSyncManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.schabi.newpipe.extractor.NewPipe
import org.schabi.newpipe.extractor.ServiceList
import org.schabi.newpipe.extractor.channel.ChannelInfo
import org.schabi.newpipe.extractor.stream.StreamInfo
import org.schabi.newpipe.extractor.stream.StreamInfoItem

data class ShortDetailState(
    val videoUrl: String,
    val isLoading: Boolean = true,
    val streamUrl: String? = null,
    val offlineAudioUri: String? = null,
    val offlineDownloadId: String? = null,
    val sourceVideoUrl: String = "",
    val title: String = "",
    val uploaderName: String = "",
    val uploaderUrl: String = "",
    val uploaderAvatarUrl: String = "",
    val subscriberCount: Long = 0L,
    val likeCount: Long = -1L,
    val viewCount: Long = -1L,
    val error: String? = null
)

data class ShortsUiState(
    val queue: List<VideoMock> = emptyList(),
    val details: Map<String, ShortDetailState> = emptyMap(),
    val subscribedUrls: Set<String> = emptySet()
)

class ShortsViewModel(application: Application) : AndroidViewModel(application) {
    private val db = AppDatabase.getInstance(application)
    private val repository = SubscriptionRepository(db.subscriptionDao())
    private val downloadDao = db.downloadDao()

    private val _uiState = MutableStateFlow(ShortsUiState())
    val uiState: StateFlow<ShortsUiState> = _uiState.asStateFlow()

    private val inFlightUrls = mutableSetOf<String>()
    private var discoverRelated: Boolean = false

    init {
        if (NewPipe.getDownloader() == null) {
            NewPipe.init(OkHttpDownloader())
        }
        viewModelScope.launch {
            repository.allChannels.collect { channels ->
                _uiState.value = _uiState.value.copy(
                    subscribedUrls = channels.map { it.channelUrl }.toSet()
                )
            }
        }
    }

    fun setQueue(shorts: List<VideoMock>, initialIndex: Int, discoverRelatedShorts: Boolean) {
        discoverRelated = discoverRelatedShorts
        val initialDetails = shorts.associate { item ->
            item.id to (_uiState.value.details[item.id] ?: ShortDetailState(
                videoUrl = item.id,
                isLoading = true,
                title = item.title,
                uploaderName = item.author,
                uploaderAvatarUrl = item.avatarUrl
            ))
        }
        _uiState.value = _uiState.value.copy(
            queue = shorts,
            details = _uiState.value.details + initialDetails
        )
        preloadAround(initialIndex)
    }

    fun onPageChanged(index: Int) {
        preloadAround(index)
    }

    private fun preloadAround(index: Int) {
        val queue = _uiState.value.queue
        if (queue.isEmpty()) return
        val indices = listOf(index, index + 1, index - 1).filter { it in queue.indices }
        indices.forEach { idx ->
            val url = queue[idx].id
            val existing = _uiState.value.details[url]
            if (existing?.streamUrl == null && existing?.error == null && !inFlightUrls.contains(url)) {
                loadShortDetail(queue[idx], allowRelatedAppend = (idx == index && discoverRelated))
            }
        }
    }

    private fun loadShortDetail(video: VideoMock, allowRelatedAppend: Boolean) {
        val videoUrl = video.id
        if (videoUrl.isBlank() || inFlightUrls.contains(videoUrl)) return
        inFlightUrls.add(videoUrl)

        _uiState.value = _uiState.value.copy(
            details = _uiState.value.details + (videoUrl to (
                _uiState.value.details[videoUrl]?.copy(isLoading = true, error = null)
                    ?: ShortDetailState(
                        videoUrl = videoUrl,
                        isLoading = true,
                        title = video.title,
                        uploaderName = video.author,
                        uploaderAvatarUrl = video.avatarUrl
                    )
                ))
        )

        viewModelScope.launch {
            try {
                if (videoUrl.startsWith("offline://")) {
                    val downloadId = videoUrl.removePrefix("offline://")
                    val offlineItem = withContext(Dispatchers.IO) { downloadDao.getByDownloadId(downloadId) }
                    if (offlineItem != null) {
                        val primaryStream = if (offlineItem.isAudioOnly) offlineItem.audioUri else (offlineItem.videoUri ?: offlineItem.audioUri)
                        val extraAudio = if (!offlineItem.isAudioOnly && !offlineItem.videoUri.isNullOrBlank()) offlineItem.audioUri else null
                        val offlineDetail = ShortDetailState(
                            videoUrl = videoUrl,
                            isLoading = false,
                            streamUrl = primaryStream,
                            offlineAudioUri = extraAudio,
                            offlineDownloadId = offlineItem.downloadId,
                            sourceVideoUrl = offlineItem.videoUrl,
                            title = offlineItem.title,
                            uploaderName = offlineItem.author,
                            uploaderUrl = offlineItem.channelUrl,
                            uploaderAvatarUrl = offlineItem.avatarUri ?: video.avatarUrl,
                            subscriberCount = offlineItem.subscriberCount,
                            likeCount = offlineItem.likeCount,
                            viewCount = offlineItem.viewCount,
                            error = if (primaryStream.isNullOrBlank()) "File offline non trovato" else null
                        )
                        _uiState.value = _uiState.value.copy(
                            details = _uiState.value.details + (videoUrl to offlineDetail)
                        )
                        return@launch
                    }
                }

                val (detail, discoveredRelated) = withContext(Dispatchers.IO) {
                    val info = StreamInfo.getInfo(ServiceList.YouTube, videoUrl)
                    val videoStreams = info.videoStreams
                    val stream = videoStreams.firstOrNull { it.format?.name == "MPEG_4" || it.format?.name == "WEBM" }
                        ?: videoStreams.firstOrNull()
                        ?: info.videoOnlyStreams.firstOrNull()

                    var avatarUrl = com.example.data.ChannelAvatarResolver.normalizeUrl(
                        info.uploaderAvatars?.maxByOrNull { it.width }?.url
                            ?: info.uploaderAvatars?.firstOrNull()?.url
                            ?: video.avatarUrl
                    )
                    if (avatarUrl.isEmpty() && !info.uploaderUrl.isNullOrEmpty()) {
                        avatarUrl = com.example.data.ChannelAvatarResolver.resolveChannelAvatar(
                            channelUrl = info.uploaderUrl,
                            author = info.uploaderName ?: video.author
                        )
                    } else if (avatarUrl.isNotBlank()) {
                        com.example.data.ChannelAvatarResolver.cacheKnown(
                            info.uploaderUrl,
                            info.uploaderName ?: video.author,
                            avatarUrl
                        )
                    }

                    val relatedShorts = if (allowRelatedAppend) {
                        (info.relatedItems ?: emptyList())
                            .filterIsInstance<StreamInfoItem>()
                            .filter { it.isShortFormContent || (it.url?.contains("/shorts/") == true) }
                            .take(6)
                            .map { item ->
                                val itemChannelUrl = item.uploaderUrl ?: ""
                                val itemAuthor = item.uploaderName ?: "Canale"
                                val itemAvatar = com.example.data.ChannelAvatarResolver.normalizeUrl(
                                    item.uploaderAvatars.maxByOrNull { it.width }?.url
                                        ?: item.uploaderAvatars.firstOrNull()?.url
                                ).ifBlank {
                                    com.example.data.ChannelAvatarResolver.lookupCached(itemChannelUrl, itemAuthor)
                                }
                                VideoMock(
                                    id = item.url ?: "",
                                    title = item.name ?: "Short",
                                    author = itemAuthor,
                                    views = if (item.viewCount >= 0) "${FormatUtils.formatNumber(item.viewCount)} vis." else "",
                                    duration = "",
                                    thumbnailUrl = com.example.data.ChannelAvatarResolver.normalizeUrl(
                                        item.thumbnails.firstOrNull()?.url
                                    ),
                                    avatarUrl = itemAvatar,
                                    isShort = true,
                                    channelUrl = itemChannelUrl
                                )
                            }
                            .filter { it.id.isNotBlank() }
                    } else {
                        emptyList()
                    }

                    ShortDetailState(
                        videoUrl = videoUrl,
                        isLoading = false,
                        streamUrl = stream?.url,
                        offlineAudioUri = null,
                        sourceVideoUrl = videoUrl,
                        title = info.name ?: video.title,
                        uploaderName = info.uploaderName ?: video.author,
                        uploaderUrl = info.uploaderUrl ?: "",
                        uploaderAvatarUrl = avatarUrl,
                        subscriberCount = info.uploaderSubscriberCount,
                        likeCount = info.likeCount,
                        viewCount = info.viewCount,
                        error = if (stream == null) "Nessuno stream compatibile trovato" else null
                    ) to relatedShorts
                }

                val currentQueue = _uiState.value.queue
                val existingUrls = currentQueue.map { it.id }.toSet()
                val newShorts = discoveredRelated.filterNot { existingUrls.contains(it.id) }
                val updatedQueue = if (newShorts.isNotEmpty() && currentQueue.size < 15) {
                    currentQueue + newShorts
                } else {
                    currentQueue
                }

                val extraDetails = newShorts.associate { item ->
                    item.id to ShortDetailState(
                        videoUrl = item.id,
                        isLoading = true,
                        title = item.title,
                        uploaderName = item.author,
                        uploaderAvatarUrl = item.avatarUrl
                    )
                }

                _uiState.value = _uiState.value.copy(
                    queue = updatedQueue,
                    details = _uiState.value.details + extraDetails + (videoUrl to detail)
                )
            } catch (e: Exception) {
                val fallbackItem = withContext(Dispatchers.IO) {
                    downloadDao.getLatestCompletedByVideoUrl(videoUrl)
                }
                if (fallbackItem != null) {
                    val primaryStream = if (fallbackItem.isAudioOnly) fallbackItem.audioUri else (fallbackItem.videoUri ?: fallbackItem.audioUri)
                    val extraAudio = if (!fallbackItem.isAudioOnly && !fallbackItem.videoUri.isNullOrBlank()) fallbackItem.audioUri else null
                    if (!primaryStream.isNullOrBlank()) {
                        _uiState.value = _uiState.value.copy(
                            details = _uiState.value.details + (videoUrl to ShortDetailState(
                                videoUrl = videoUrl,
                                isLoading = false,
                                streamUrl = primaryStream,
                                offlineAudioUri = extraAudio,
                                offlineDownloadId = fallbackItem.downloadId,
                                sourceVideoUrl = fallbackItem.videoUrl,
                                title = fallbackItem.title,
                                uploaderName = fallbackItem.author,
                                uploaderUrl = fallbackItem.channelUrl,
                                uploaderAvatarUrl = fallbackItem.avatarUri ?: video.avatarUrl,
                                subscriberCount = fallbackItem.subscriberCount,
                                likeCount = fallbackItem.likeCount,
                                viewCount = fallbackItem.viewCount,
                                error = null
                            ))
                        )
                        return@launch
                    }
                }
                _uiState.value = _uiState.value.copy(
                    details = _uiState.value.details + (videoUrl to ShortDetailState(
                        videoUrl = videoUrl,
                        isLoading = false,
                        title = video.title,
                        uploaderName = video.author,
                        uploaderAvatarUrl = video.avatarUrl,
                        error = e.message ?: "Errore nel caricamento dello Short"
                    ))
                )
            } finally {
                inFlightUrls.remove(videoUrl)
            }
        }
    }

    fun toggleSubscription(videoUrl: String) {
        val detail = _uiState.value.details[videoUrl] ?: return
        val channelUrl = detail.uploaderUrl
        if (channelUrl.isBlank()) return
        viewModelScope.launch {
            val nowSubscribed = repository.toggleSubscription(
                SubscribedChannel(
                    channelUrl = channelUrl,
                    channelName = detail.uploaderName.ifBlank { "Canale" },
                    avatarUrl = detail.uploaderAvatarUrl,
                    subscriberCount = detail.subscriberCount
                )
            )
            YouTubeAccountSyncManager.getInstance(getApplication())
                .syncSubscriptionAsync(channelUrl, subscribed = nowSubscribed)
        }
    }
}

package com.example.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.VideoMock
import com.example.data.AppDatabase
import com.example.data.LOCAL_CUSTOM_PLAYLIST_PREFIX
import com.example.data.LibraryRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import org.schabi.newpipe.extractor.ServiceList
import org.schabi.newpipe.extractor.playlist.PlaylistInfo
import org.schabi.newpipe.extractor.stream.StreamInfoItem

data class PlaylistState(
    val isLoading: Boolean = false,
    val isCustomPlaylist: Boolean = false,
    val isDeleted: Boolean = false,
    val title: String = "",
    val uploaderName: String = "",
    val uploaderUrl: String = "",
    val uploaderAvatarUrl: String = "",
    val thumbnailUrl: String = "",
    val videoCount: Long = 0,
    val videos: List<VideoMock> = emptyList(),
    val error: String? = null
)

class PlaylistViewModel(application: Application) : AndroidViewModel(application) {
    private val libraryRepository = LibraryRepository(
        AppDatabase.getInstance(application).libraryDao()
    )
    private val ytSyncManager = com.example.ytaccount.YouTubeAccountSyncManager.getInstance(application)

    private val _uiState = MutableStateFlow(PlaylistState())
    val uiState: StateFlow<PlaylistState> = _uiState.asStateFlow()

    private var currentUrl: String? = null
    private var customObserveJob: Job? = null

    fun loadPlaylist(url: String) {
        if (url.startsWith(LOCAL_CUSTOM_PLAYLIST_PREFIX)) {
            if (currentUrl == url && customObserveJob?.isActive == true) return
            currentUrl = url
            customObserveJob?.cancel()
            _uiState.value = PlaylistState(isLoading = true, isCustomPlaylist = true)
            customObserveJob = viewModelScope.launch {
                combine(
                    libraryRepository.observeCustomPlaylistSummary(url),
                    libraryRepository.observeCustomPlaylistItems(url)
                ) { summary, items ->
                    summary to items
                }.collect { (summary, items) ->
                    if (summary == null) {
                        _uiState.value = PlaylistState(
                            isLoading = false,
                            isCustomPlaylist = true,
                            isDeleted = true,
                            error = null
                        )
                    } else {
                        val mocks = items.map { it.toVideoMock() }
                        _uiState.value = PlaylistState(
                            isLoading = false,
                            isCustomPlaylist = true,
                            isDeleted = false,
                            title = summary.title,
                            uploaderName = "La tua playlist",
                            uploaderUrl = "",
                            uploaderAvatarUrl = "",
                            thumbnailUrl = summary.thumbnailUrl,
                            videoCount = mocks.size.toLong(),
                            videos = mocks,
                            error = null
                        )
                    }
                }
            }
            return
        }

        customObserveJob?.cancel()
        if (currentUrl == url && _uiState.value.videos.isNotEmpty()) return
        if (_uiState.value.isLoading && currentUrl == url) return

        currentUrl = url
        _uiState.value = _uiState.value.copy(isLoading = true, isCustomPlaylist = false, isDeleted = false, error = null)

        viewModelScope.launch {
            try {
                val state = withContext(Dispatchers.IO) {
                    val info = PlaylistInfo.getInfo(ServiceList.YouTube, url)
                    val items = info.relatedItems.filterIsInstance<StreamInfoItem>()

                    var uploaderAvatar = com.example.data.ChannelAvatarResolver.normalizeUrl(
                        info.uploaderAvatars.maxByOrNull { it.width }?.url ?: info.uploaderAvatars.firstOrNull()?.url
                    )
                    if (uploaderAvatar.isEmpty() && !info.uploaderUrl.isNullOrEmpty()) {
                        uploaderAvatar = com.example.data.ChannelAvatarResolver.resolveChannelAvatar(
                            channelUrl = info.uploaderUrl,
                            author = info.uploaderName ?: ""
                        )
                    } else if (uploaderAvatar.isNotBlank()) {
                        com.example.data.ChannelAvatarResolver.cacheKnown(
                            info.uploaderUrl,
                            info.uploaderName,
                            uploaderAvatar
                        )
                    }

                    val videos = processItems(items, info.uploaderUrl ?: "", uploaderAvatar)

                    PlaylistState(
                        isLoading = false,
                        isCustomPlaylist = false,
                        title = info.name,
                        uploaderName = info.uploaderName ?: "",
                        uploaderUrl = info.uploaderUrl ?: "",
                        uploaderAvatarUrl = uploaderAvatar,
                        thumbnailUrl = com.example.data.ChannelAvatarResolver.normalizeUrl(
                            info.thumbnails.firstOrNull()?.url
                        ),
                        videoCount = info.streamCount,
                        videos = videos,
                        error = null
                    )
                }
                _uiState.value = state
                enrichPlaylistItemAvatars(state.videos)
            } catch (e: Exception) {
                e.printStackTrace()
                _uiState.value = _uiState.value.copy(
                    isLoading = false,
                    error = e.message ?: "Errore nel caricamento della playlist"
                )
            }
        }
    }

    fun renameCustomPlaylist(newTitle: String) {
        val url = currentUrl ?: return
        if (!url.startsWith(LOCAL_CUSTOM_PLAYLIST_PREFIX)) return
        val clean = newTitle.trim()
        if (clean.isBlank()) return
        viewModelScope.launch {
            libraryRepository.renameCustomPlaylist(url, clean)
            ytSyncManager.syncRenameCustomPlaylistAsync(url, clean)
        }
    }

    fun removeVideoFromCustomPlaylist(videoUrl: String) {
        val url = currentUrl ?: return
        if (!url.startsWith(LOCAL_CUSTOM_PLAYLIST_PREFIX)) return
        viewModelScope.launch {
            libraryRepository.removeVideoFromCustomPlaylist(url, videoUrl)
            ytSyncManager.syncCustomPlaylistItemAsync(url, videoUrl, added = false)
        }
    }

    fun deleteCustomPlaylist() {
        val url = currentUrl ?: return
        if (!url.startsWith(LOCAL_CUSTOM_PLAYLIST_PREFIX)) return
        viewModelScope.launch {
            val remoteId = libraryRepository.getCustomPlaylistYoutubeId(url).orEmpty()
            libraryRepository.deleteCustomPlaylist(url)
            if (remoteId.isNotBlank()) {
                ytSyncManager.syncDeleteCustomPlaylistByRemoteIdAsync(remoteId)
            }
        }
    }

    private fun enrichPlaylistItemAvatars(videos: List<VideoMock>) {
        val missingChannels = videos
            .asSequence()
            .filter { it.avatarUrl.isBlank() && it.channelUrl.isNotBlank() }
            .distinctBy { it.channelUrl }
            .take(24)
            .toList()
        if (missingChannels.isEmpty()) return

        viewModelScope.launch(Dispatchers.IO) {
            val semaphore = kotlinx.coroutines.sync.Semaphore(4)
            val resolvedMap = java.util.concurrent.ConcurrentHashMap<String, String>()
            kotlinx.coroutines.coroutineScope {
                missingChannels.map { item ->
                    async {
                        val avatar = semaphore.withPermit {
                            com.example.data.ChannelAvatarResolver.resolveChannelAvatar(
                                channelUrl = item.channelUrl,
                                author = item.author
                            )
                        }
                        if (avatar.isNotBlank()) {
                            resolvedMap[item.channelUrl] = avatar
                        }
                    }
                }.awaitAll()
            }
            if (resolvedMap.isNotEmpty()) {
                _uiState.value = _uiState.value.copy(
                    videos = _uiState.value.videos.map { video ->
                        if (video.avatarUrl.isBlank() && video.channelUrl.isNotBlank()) {
                            val resolved = resolvedMap[video.channelUrl]
                                ?: com.example.data.ChannelAvatarResolver.lookupCached(video.channelUrl, video.author)
                            if (resolved.isNotBlank()) video.copy(avatarUrl = resolved) else video
                        } else {
                            video
                        }
                    }
                )
            }
        }
    }
    
    private fun processItems(
        items: List<StreamInfoItem>,
        playlistUploaderUrl: String,
        playlistUploaderAvatar: String
    ): List<VideoMock> {
        return items.map { item ->
            val channelUrl = item.uploaderUrl ?: ""
            val author = item.uploaderName ?: "Sconosciuto"
            val rawAvatar = item.uploaderAvatars.maxByOrNull { it.width }?.url
                ?: item.uploaderAvatars.firstOrNull()?.url
                ?: ""
            var avatarUrl = com.example.data.ChannelAvatarResolver.normalizeUrl(rawAvatar)
                .ifBlank { com.example.data.ChannelAvatarResolver.lookupCached(channelUrl, author) }
            if (avatarUrl.isBlank() && channelUrl.isNotBlank() && channelUrl == playlistUploaderUrl) {
                avatarUrl = playlistUploaderAvatar
            }
            if (avatarUrl.isNotBlank()) {
                com.example.data.ChannelAvatarResolver.cacheKnown(channelUrl, author, avatarUrl)
            }
            val rawThumb = item.thumbnails.maxByOrNull { it.width }?.url
                ?: item.thumbnails.firstOrNull()?.url
                ?: ""
            val thumbUrl = com.example.data.ChannelAvatarResolver.normalizeUrl(rawThumb)
            val isShort = item.isShortFormContent || (item.url?.contains("/shorts/") == true)
            val isMusic = false
            val viewsPart = if (item.viewCount >= 0) "${formatCount(item.viewCount)} vis." else ""
            val datePart = item.textualUploadDate ?: ""
            val viewsText = listOf(viewsPart, datePart).filter { it.isNotEmpty() }.joinToString(" • ")

            VideoMock(
                id = item.url ?: "",
                title = item.name ?: "",
                author = author,
                views = viewsText,
                duration = if (!isShort) formatDuration(item.duration) else "",
                thumbnailUrl = thumbUrl,
                avatarUrl = avatarUrl,
                likes = "",
                dislikes = "",
                isPlaylist = false,
                videoCount = 0,
                isMusic = isMusic,
                isShort = isShort,
                channelUrl = channelUrl
            )
        }.distinctBy { it.id }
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
        val m_rem = m % 60
        return if (h > 0) {
            String.format("%d:%02d:%02d", h, m_rem, s)
        } else {
            String.format("%d:%02d", m, s)
        }
    }
}

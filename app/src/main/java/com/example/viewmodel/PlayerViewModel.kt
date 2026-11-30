package com.example.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.schabi.newpipe.extractor.ServiceList
import org.schabi.newpipe.extractor.stream.StreamInfo
import org.schabi.newpipe.extractor.stream.VideoStream

import com.example.data.AppDatabase
import com.example.data.SubscribedChannel
import com.example.data.SubscriptionRepository
import com.example.downloads.OfflineMetadataCodec
import com.example.player.AudioDubExtractor
import com.example.player.AudioDubPreferences
import com.example.player.AudioTrackOption
import com.example.subtitles.SubtitleCue
import com.example.subtitles.SubtitleExtractor
import com.example.subtitles.SubtitlePreferences
import com.example.subtitles.SubtitleTrack
import com.example.ytaccount.YouTubeAccountSyncManager
import kotlinx.coroutines.Job

data class PlayerState(
    val isLoading: Boolean = false,
    val streamUrl: String? = null,
    val offlineAudioUri: String? = null,
    val selectedAudioStreamUrl: String? = null,
    val audioTracks: List<AudioTrackOption> = emptyList(),
    val selectedAudioTrack: AudioTrackOption? = null,
    val isAutoDubEnabled: Boolean = true,
    val preferredDubLanguageTag: String = "it",
    val preferredDubLanguageName: String = "Italiano",
    val isOfflineMode: Boolean = false,
    val isAudioOnlyOffline: Boolean = false,
    val offlineDownloadId: String? = null,
    val isMusicVideo: Boolean = false,
    val sourceVideoUrl: String = "",
    val title: String = "",
    val thumbnailUrl: String = "",
    val uploaderName: String = "",
    val uploaderUrl: String = "",
    val uploaderAvatarUrl: String = "",
    val isSubscribed: Boolean = false,
    val subscriberCount: Long = 0,
    val viewCount: Long = 0,
    val likeCount: Long = 0,
    val duration: String = "",
    val uploadDate: String = "",
    val uploadTime: String = "",
    val description: String = "",
    val tags: List<String> = emptyList(),
    val relatedVideos: List<org.schabi.newpipe.extractor.stream.StreamInfoItem> = emptyList(),
    val relatedPlaylists: List<org.schabi.newpipe.extractor.playlist.PlaylistInfoItem> = emptyList(),
    val comments: List<org.schabi.newpipe.extractor.comments.CommentsInfoItem> = emptyList(),
    val commentsDisabled: Boolean = false,
    val isLoadingComments: Boolean = false,
    val subtitles: List<SubtitleTrack> = emptyList(),
    val selectedSubtitleTrack: SubtitleTrack? = null,
    val isSubtitlesEnabled: Boolean = false,
    val subtitleCues: List<SubtitleCue> = emptyList(),
    val subtitleOffsetMs: Long = 0L,
    val isSubtitleLoading: Boolean = false,
    val defaultLanguageTag: String = "it",
    val defaultLanguageName: String = "Italiano",
    val isAutoTranslateEnabled: Boolean = false,
    val autoTranslateLanguageTag: String = "it",
    val autoTranslateLanguageName: String = "Italiano",
    val availableAutoTranslateLanguages: List<Pair<String, String>> = listOf(
        "ar" to "Arabo",
        "zh" to "Cinese",
        "ko" to "Coreano",
        "fr" to "Francese",
        "ja" to "Giapponese",
        "hi" to "Hindi",
        "en" to "Inglese",
        "it" to "Italiano",
        "pt" to "Portoghese",
        "ru" to "Russo",
        "es" to "Spagnolo",
        "de" to "Tedesco",
        "tr" to "Turco"
    ),
    val playbackSpeed: Float = 1.0f,
    val error: String? = null
)

class PlayerViewModel : ViewModel() {
    private val _uiState = MutableStateFlow(PlayerState())
    val uiState: StateFlow<PlayerState> = _uiState.asStateFlow()

    private var appContext: android.content.Context? = null
    private var subscriptionRepository: SubscriptionRepository? = null
    private var subscribedUrls: Set<String> = emptySet()
    private var subscriptionsJob: Job? = null
    private var loadVideoJob: Job? = null
    private var fetchCuesJob: Job? = null
    private var prefetchCuesJob: Job? = null
    private var preferencesInitialized: Boolean = false

    private val subtitleCacheLock = Any()
    private val subtitleCueCache = object : LinkedHashMap<String, List<SubtitleCue>>(24, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, List<SubtitleCue>>?): Boolean {
            return size > 24
        }
    }

    private fun subtitleCacheKey(track: SubtitleTrack, translateTo: String?): String =
        "${track.url}|${translateTo.orEmpty()}"

    private fun getCachedCues(track: SubtitleTrack, translateTo: String?): List<SubtitleCue>? =
        synchronized(subtitleCacheLock) { subtitleCueCache[subtitleCacheKey(track, translateTo)] }

    private fun putCachedCues(track: SubtitleTrack, translateTo: String?, cues: List<SubtitleCue>) {
        if (cues.isEmpty()) return
        synchronized(subtitleCacheLock) {
            subtitleCueCache[subtitleCacheKey(track, translateTo)] = cues
        }
    }

    fun initSubscriptions(context: android.content.Context) {
        appContext = context.applicationContext
        if (subscriptionRepository != null) return
        val repo = SubscriptionRepository(AppDatabase.getInstance(context).subscriptionDao())
        subscriptionRepository = repo
        subscriptionsJob = viewModelScope.launch {
            repo.allChannels.collect { channels ->
                subscribedUrls = channels.map { it.channelUrl }.toSet()
                val currentUploaderUrl = _uiState.value.uploaderUrl
                _uiState.value = _uiState.value.copy(
                    isSubscribed = currentUploaderUrl.isNotEmpty() && subscribedUrls.contains(currentUploaderUrl)
                )
            }
        }
    }

    fun toggleSubscription() {
        val state = _uiState.value
        val channelUrl = state.uploaderUrl
        if (channelUrl.isBlank()) return
        val repo = subscriptionRepository ?: return
        viewModelScope.launch {
            val nowSubscribed = repo.toggleSubscription(
                SubscribedChannel(
                    channelUrl = channelUrl,
                    channelName = state.uploaderName.ifBlank { "Canale" },
                    avatarUrl = state.uploaderAvatarUrl,
                    subscriberCount = state.subscriberCount
                )
            )
            appContext?.let { ctx ->
                YouTubeAccountSyncManager.getInstance(ctx)
                    .syncSubscriptionAsync(channelUrl, subscribed = nowSubscribed)
            }
        }
    }

    fun initSubtitlesPreference(context: android.content.Context) {
        appContext = context.applicationContext
        val enabled = SubtitlePreferences.isSubtitlesEnabled(context)
        val defaultLang = SubtitlePreferences.getDefaultLanguageTag(context)
        val defaultLangName = SubtitlePreferences.getDefaultLanguageName(context)
        val offset = SubtitlePreferences.getSubtitleOffsetMs(context)
        val autoTransEnabled = SubtitlePreferences.isAutoTranslateEnabled(context)
        val autoTransLang = SubtitlePreferences.getAutoTranslateLanguageTag(context)
        val autoTransLangName = SubtitlePreferences.getAutoTranslateLanguageName(context)
        val autoDubEnabled = AudioDubPreferences.isAutoDubEnabled(context)
        val dubLangTag = AudioDubPreferences.getPreferredLanguageTag(context)
        val dubLangName = AudioDubPreferences.getPreferredLanguageName(context)
        preferencesInitialized = true

        val current = _uiState.value
        val candidate = if (enabled && current.selectedSubtitleTrack == null && current.subtitles.isNotEmpty()) {
            SubtitleExtractor.findBestCandidateTrack(current.subtitles, defaultLang)
        } else {
            current.selectedSubtitleTrack
        }

        _uiState.value = current.copy(
            isSubtitlesEnabled = enabled,
            defaultLanguageTag = defaultLang,
            defaultLanguageName = defaultLangName,
            subtitleOffsetMs = offset,
            isAutoTranslateEnabled = autoTransEnabled,
            autoTranslateLanguageTag = autoTransLang,
            autoTranslateLanguageName = autoTransLangName,
            selectedSubtitleTrack = candidate,
            isAutoDubEnabled = autoDubEnabled,
            preferredDubLanguageTag = dubLangTag,
            preferredDubLanguageName = dubLangName
        )

        if (enabled && candidate != null && _uiState.value.subtitleCues.isEmpty() && !_uiState.value.isSubtitleLoading) {
            fetchCuesForTrack(candidate)
        }
    }

    fun loadVideo(videoUrl: String, context: android.content.Context? = appContext) {
        if (context != null) {
            appContext = context.applicationContext
            if (!preferencesInitialized) {
                initSubtitlesPreference(context)
            }
        }
        loadVideoJob?.cancel()
        fetchCuesJob?.cancel()
        prefetchCuesJob?.cancel()
        _uiState.value = _uiState.value.copy(
            isLoading = true,
            offlineDownloadId = null,
            isMusicVideo = false,
            audioTracks = emptyList(),
            selectedAudioTrack = null,
            selectedAudioStreamUrl = null,
            subtitles = emptyList(),
            selectedSubtitleTrack = null,
            subtitleCues = emptyList(),
            isSubtitleLoading = false,
            error = null
        )
        loadVideoJob = viewModelScope.launch {
            val ctx = context?.applicationContext ?: appContext
            if (videoUrl.startsWith("offline://") && ctx != null) {
                val downloadId = videoUrl.removePrefix("offline://")
                val offlineLoaded = tryLoadOfflineItem(ctx, downloadId = downloadId, fallbackVideoUrl = null)
                if (offlineLoaded) return@launch
            }

            try {
                var candidateTrackToLoad: SubtitleTrack? = null
                val state = withContext(Dispatchers.IO) {
                    val info = StreamInfo.getInfo(ServiceList.YouTube, videoUrl)

                    val extractedAudioTracks = AudioDubExtractor.extractAudioTracks(info)
                    val initialAudio = AudioDubExtractor.chooseInitialAudioTrack(
                        tracks = extractedAudioTracks,
                        autoDubEnabled = _uiState.value.isAutoDubEnabled,
                        preferredLanguageTag = _uiState.value.preferredDubLanguageTag
                    )
                    val videoOnlyStream = if (initialAudio != null) {
                        AudioDubExtractor.selectBestVideoStream(info, preferVideoOnly = true)
                    } else {
                        null
                    }
                    val (resolvedVideoUrl, resolvedAudioTrack, resolvedAudioStreamUrl) = if (videoOnlyStream != null && initialAudio != null) {
                        Triple(
                            videoOnlyStream.content?.takeIf { it.isNotBlank() } ?: videoOnlyStream.url,
                            initialAudio,
                            initialAudio.streamUrl
                        )
                    } else {
                        val fallbackMuxed = AudioDubExtractor.selectBestVideoStream(info, preferVideoOnly = false)
                            ?: AudioDubExtractor.selectBestVideoStream(info, preferVideoOnly = true)
                        Triple(
                            fallbackMuxed?.content?.takeIf { it.isNotBlank() } ?: fallbackMuxed?.url,
                            null,
                            null
                        )
                    }

                    var avatarUrl = com.example.data.ChannelAvatarResolver.normalizeUrl(
                        info.uploaderAvatars?.maxByOrNull { it.width }?.url
                            ?: info.uploaderAvatars?.firstOrNull()?.url
                    )
                    if (avatarUrl.isEmpty() && !info.uploaderUrl.isNullOrEmpty()) {
                        avatarUrl = com.example.data.ChannelAvatarResolver.resolveChannelAvatar(
                            channelUrl = info.uploaderUrl,
                            author = info.uploaderName ?: ""
                        )
                    } else if (avatarUrl.isNotBlank()) {
                        com.example.data.ChannelAvatarResolver.cacheKnown(
                            info.uploaderUrl,
                            info.uploaderName,
                            avatarUrl
                        )
                    }

                    val dateFormatter = java.time.format.DateTimeFormatter.ofPattern("dd MMM yyyy")
                    val timeFormatter = java.time.format.DateTimeFormatter.ofPattern("HH:mm")
                    val odt = info.uploadDate?.offsetDateTime()

                    val relatedItems = info.relatedItems ?: emptyList()
                    val relatedVideos = relatedItems.filterIsInstance<org.schabi.newpipe.extractor.stream.StreamInfoItem>()
                    val relatedPlaylists = relatedItems.filterIsInstance<org.schabi.newpipe.extractor.playlist.PlaylistInfoItem>()

                    val subtitleTracks = SubtitleExtractor.extractTracksFromStreamInfo(info)
                    val currentEnabled = _uiState.value.isSubtitlesEnabled
                    val currentDefaultLang = _uiState.value.defaultLanguageTag

                    val candidate = SubtitleExtractor.findBestCandidateTrack(subtitleTracks, currentDefaultLang)
                    candidateTrackToLoad = candidate

                    val channelUrl = info.uploaderUrl ?: ""
                    val bestThumbnailUrl = info.thumbnails
                        ?.maxByOrNull { it.width }?.url
                        ?: info.thumbnails?.firstOrNull()?.url
                        ?: ""
                    _uiState.value.copy(
                        isLoading = false,
                        streamUrl = resolvedVideoUrl,
                        offlineAudioUri = null,
                        selectedAudioStreamUrl = resolvedAudioStreamUrl,
                        audioTracks = if (videoOnlyStream != null) extractedAudioTracks else emptyList(),
                        selectedAudioTrack = resolvedAudioTrack,
                        isOfflineMode = false,
                        isAudioOnlyOffline = false,
                        isMusicVideo = false,
                        sourceVideoUrl = videoUrl,
                        title = info.name,
                        thumbnailUrl = bestThumbnailUrl,
                        uploaderName = info.uploaderName ?: "",
                        uploaderUrl = channelUrl,
                        uploaderAvatarUrl = avatarUrl,
                        isSubscribed = channelUrl.isNotEmpty() && subscribedUrls.contains(channelUrl),
                        subscriberCount = info.uploaderSubscriberCount,
                        viewCount = info.viewCount,
                        likeCount = info.likeCount,
                        duration = if (info.duration > 0) com.example.utils.FormatUtils.formatTime(info.duration * 1000L) else "",
                        uploadDate = odt?.format(dateFormatter) ?: info.textualUploadDate ?: "",
                        uploadTime = odt?.format(timeFormatter) ?: "",
                        description = info.description?.content ?: "",
                        tags = info.tags ?: emptyList(),
                        relatedVideos = relatedVideos,
                        relatedPlaylists = relatedPlaylists,
                        subtitles = subtitleTracks,
                        selectedSubtitleTrack = if (currentEnabled) candidate else null,
                        subtitleCues = emptyList(),
                        error = if (resolvedVideoUrl == null) "Nessuno stream compatibile trovato" else null
                    )
                }
                _uiState.value = state

                val cand = candidateTrackToLoad
                if (cand != null) {
                    if (_uiState.value.isSubtitlesEnabled) {
                        fetchCuesForTrack(cand)
                    } else {
                        prefetchCandidateSubtitles(cand)
                    }
                }

                // Load comments after video info
                loadComments(videoUrl)
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                if (ctx != null && tryLoadOfflineItem(ctx, downloadId = null, fallbackVideoUrl = videoUrl)) {
                    return@launch
                }
                _uiState.value = _uiState.value.copy(
                    isLoading = false,
                    streamUrl = null,
                    selectedAudioStreamUrl = null,
                    audioTracks = emptyList(),
                    selectedAudioTrack = null,
                    isMusicVideo = false,
                    sourceVideoUrl = videoUrl,
                    error = e.message ?: "Errore nel caricamento del video"
                )
            }
        }
    }

    private suspend fun tryLoadOfflineItem(
        context: android.content.Context,
        downloadId: String?,
        fallbackVideoUrl: String?
    ): Boolean {
        val item = withContext(Dispatchers.IO) {
            val dao = AppDatabase.getInstance(context).downloadDao()
            if (!downloadId.isNullOrBlank()) {
                dao.getByDownloadId(downloadId)
            } else if (!fallbackVideoUrl.isNullOrBlank()) {
                dao.getLatestCompletedByVideoUrl(fallbackVideoUrl)
            } else {
                null
            }
        } ?: return false

        val primaryUri = if (item.isAudioOnly) item.audioUri else (item.videoUri ?: item.audioUri)
        if (primaryUri.isNullOrBlank()) return false

        val audioExtraUri = if (!item.isAudioOnly && !item.videoUri.isNullOrBlank()) item.audioUri else null
        val offlineComments = withContext(Dispatchers.Default) {
            OfflineMetadataCodec.decodeComments(item.commentsJson)
        }
        val offlineSubtitles = withContext(Dispatchers.Default) {
            OfflineMetadataCodec.decodeSubtitles(item.subtitlesJson)
        }
        val offlineTags = withContext(Dispatchers.Default) {
            OfflineMetadataCodec.decodeTags(item.tagsJson)
        }
        val currentEnabled = _uiState.value.isSubtitlesEnabled
        val candidate = SubtitleExtractor.findBestCandidateTrack(offlineSubtitles, _uiState.value.defaultLanguageTag)

        val offlineIsMusic = item.isAudioOnly

        _uiState.value = _uiState.value.copy(
            isLoading = false,
            streamUrl = primaryUri,
            offlineAudioUri = audioExtraUri,
            selectedAudioStreamUrl = null,
            audioTracks = emptyList(),
            selectedAudioTrack = null,
            isOfflineMode = true,
            isAudioOnlyOffline = item.isAudioOnly,
            offlineDownloadId = item.downloadId,
            isMusicVideo = offlineIsMusic,
            sourceVideoUrl = item.videoUrl,
            title = item.title,
            thumbnailUrl = item.thumbnailUri ?: "",
            uploaderName = item.author,
            uploaderUrl = item.channelUrl,
            uploaderAvatarUrl = item.avatarUri ?: "",
            isSubscribed = item.channelUrl.isNotEmpty() && subscribedUrls.contains(item.channelUrl),
            subscriberCount = item.subscriberCount,
            viewCount = item.viewCount,
            likeCount = item.likeCount,
            duration = item.duration,
            uploadDate = item.uploadDate,
            uploadTime = item.uploadTime,
            description = item.description,
            tags = offlineTags,
            relatedVideos = emptyList(),
            relatedPlaylists = emptyList(),
            comments = offlineComments,
            commentsDisabled = false,
            isLoadingComments = false,
            subtitles = offlineSubtitles,
            selectedSubtitleTrack = if (currentEnabled) candidate else null,
            subtitleCues = emptyList(),
            error = null
        )

        if (candidate != null) {
            if (currentEnabled) {
                fetchCuesForTrack(candidate)
            } else {
                prefetchCandidateSubtitles(candidate)
            }
        }
        return true
    }

    fun selectAudioTrack(track: AudioTrackOption) {
        val current = _uiState.value
        if (current.isOfflineMode || current.selectedAudioStreamUrl == null) return
        if (current.selectedAudioStreamUrl == track.streamUrl && current.selectedAudioTrack == track) return
        _uiState.value = current.copy(
            selectedAudioTrack = track,
            selectedAudioStreamUrl = track.streamUrl
        )
    }

    fun toggleAutoDub(context: android.content.Context) {
        val newEnabled = !_uiState.value.isAutoDubEnabled
        AudioDubPreferences.setAutoDubEnabled(context, newEnabled)
        val current = _uiState.value
        val nextTrack = if (!current.isOfflineMode && current.selectedAudioStreamUrl != null && current.audioTracks.isNotEmpty()) {
            AudioDubExtractor.chooseInitialAudioTrack(
                tracks = current.audioTracks,
                autoDubEnabled = newEnabled,
                preferredLanguageTag = current.preferredDubLanguageTag
            )
        } else {
            current.selectedAudioTrack
        }
        _uiState.value = current.copy(
            isAutoDubEnabled = newEnabled,
            selectedAudioTrack = nextTrack,
            selectedAudioStreamUrl = if (!current.isOfflineMode && current.selectedAudioStreamUrl != null && nextTrack != null) {
                nextTrack.streamUrl
            } else {
                current.selectedAudioStreamUrl
            }
        )
    }

    fun setPreferredDubLanguage(context: android.content.Context, langTag: String, langName: String) {
        AudioDubPreferences.setPreferredLanguage(context, langTag, langName)
        val current = _uiState.value
        val nextTrack = if (current.isAutoDubEnabled && !current.isOfflineMode && current.selectedAudioStreamUrl != null && current.audioTracks.isNotEmpty()) {
            AudioDubExtractor.chooseInitialAudioTrack(
                tracks = current.audioTracks,
                autoDubEnabled = true,
                preferredLanguageTag = langTag
            )
        } else {
            current.selectedAudioTrack
        }
        _uiState.value = current.copy(
            preferredDubLanguageTag = langTag,
            preferredDubLanguageName = langName,
            selectedAudioTrack = nextTrack,
            selectedAudioStreamUrl = if (!current.isOfflineMode && current.selectedAudioStreamUrl != null && nextTrack != null) {
                nextTrack.streamUrl
            } else {
                current.selectedAudioStreamUrl
            }
        )
    }

    fun toggleSubtitles(context: android.content.Context? = null) {
        val newEnabled = !_uiState.value.isSubtitlesEnabled
        var selectedTrack = _uiState.value.selectedSubtitleTrack
        if (newEnabled && selectedTrack == null) {
            selectedTrack = SubtitleExtractor.findBestCandidateTrack(
                _uiState.value.subtitles,
                _uiState.value.defaultLanguageTag
            )
        }

        _uiState.value = _uiState.value.copy(
            isSubtitlesEnabled = newEnabled,
            selectedSubtitleTrack = selectedTrack
        )

        if (context != null) {
            SubtitlePreferences.setSubtitlesEnabled(context, newEnabled)
        }

        if (newEnabled && selectedTrack != null && _uiState.value.subtitleCues.isEmpty()) {
            fetchCuesForTrack(selectedTrack)
        }
    }

    fun selectSubtitleTrack(track: SubtitleTrack?, context: android.content.Context? = null) {
        if (track == null) {
            fetchCuesJob?.cancel()
            _uiState.value = _uiState.value.copy(
                isSubtitlesEnabled = false,
                selectedSubtitleTrack = null,
                subtitleCues = emptyList(),
                isSubtitleLoading = false
            )
            if (context != null) {
                SubtitlePreferences.setSubtitlesEnabled(context, false)
            }
        } else {
            _uiState.value = _uiState.value.copy(
                isSubtitlesEnabled = true,
                selectedSubtitleTrack = track
            )
            if (context != null) {
                SubtitlePreferences.setSubtitlesEnabled(context, true)
            }
            fetchCuesForTrack(track)
        }
    }

    fun setDefaultLanguage(context: android.content.Context, track: SubtitleTrack) {
        SubtitlePreferences.setDefaultLanguage(context, track.languageTag, track.displayName)
        _uiState.value = _uiState.value.copy(
            defaultLanguageTag = track.languageTag,
            defaultLanguageName = track.displayName
        )
    }

    fun setSubtitleOffset(offsetMs: Long, context: android.content.Context? = null) {
        _uiState.value = _uiState.value.copy(subtitleOffsetMs = offsetMs)
        if (context != null) {
            SubtitlePreferences.setSubtitleOffsetMs(context, offsetMs)
        }
    }

    fun adjustSubtitleOffset(deltaMs: Long, context: android.content.Context? = null) {
        val newOffset = (_uiState.value.subtitleOffsetMs + deltaMs).coerceIn(-5000L, 5000L)
        setSubtitleOffset(newOffset, context)
    }

    fun toggleAutoTranslate(context: android.content.Context) {
        val newState = !_uiState.value.isAutoTranslateEnabled
        SubtitlePreferences.setAutoTranslateEnabled(context, newState)
        _uiState.value = _uiState.value.copy(isAutoTranslateEnabled = newState)

        val currentTrack = _uiState.value.selectedSubtitleTrack
        if (currentTrack != null) {
            fetchCuesForTrack(currentTrack)
        }
    }

    fun setAutoTranslateLanguage(context: android.content.Context, langTag: String, langName: String) {
        SubtitlePreferences.setAutoTranslateLanguage(context, langTag, langName)
        _uiState.value = _uiState.value.copy(
            autoTranslateLanguageTag = langTag,
            autoTranslateLanguageName = langName
        )

        if (_uiState.value.isAutoTranslateEnabled) {
            val currentTrack = _uiState.value.selectedSubtitleTrack
            if (currentTrack != null) {
                fetchCuesForTrack(currentTrack)
            }
        }
    }

    fun setPlaybackSpeed(speed: Float) {
        _uiState.value = _uiState.value.copy(playbackSpeed = speed)
    }

    private fun prefetchCandidateSubtitles(track: SubtitleTrack) {
        if (track.url.isBlank()) return
        val translateTo = if (_uiState.value.isAutoTranslateEnabled) _uiState.value.autoTranslateLanguageTag else null
        if (getCachedCues(track, translateTo) != null) return
        prefetchCuesJob?.cancel()
        prefetchCuesJob = viewModelScope.launch {
            try {
                val cues = SubtitleExtractor.fetchCues(track, translateTo)
                putCachedCues(track, translateTo, cues)
            } catch (_: Exception) {
            }
        }
    }

    fun fetchCuesForTrack(track: SubtitleTrack) {
        if (track.url.isBlank()) return
        val translateTo = if (_uiState.value.isAutoTranslateEnabled) _uiState.value.autoTranslateLanguageTag else null
        val cached = getCachedCues(track, translateTo)
        if (!cached.isNullOrEmpty()) {
            fetchCuesJob?.cancel()
            _uiState.value = _uiState.value.copy(
                selectedSubtitleTrack = track,
                subtitleCues = cached,
                isSubtitleLoading = false
            )
            return
        }
        fetchCuesJob?.cancel()
        fetchCuesJob = viewModelScope.launch {
            val expectedSource = _uiState.value.sourceVideoUrl
            _uiState.value = _uiState.value.copy(
                selectedSubtitleTrack = track,
                isSubtitleLoading = true
            )
            val cues = SubtitleExtractor.fetchCues(track, translateTo)
            putCachedCues(track, translateTo, cues)
            val current = _uiState.value
            if (current.sourceVideoUrl == expectedSource && current.selectedSubtitleTrack?.url == track.url) {
                _uiState.value = current.copy(
                    selectedSubtitleTrack = track,
                    subtitleCues = cues,
                    isSubtitleLoading = false
                )
            }
        }
    }
    
    private fun loadComments(videoUrl: String) {
        _uiState.value = _uiState.value.copy(isLoadingComments = true)
        viewModelScope.launch {
            try {
                val (commentsList, disabled) = withContext(Dispatchers.IO) {
                    val extractor = ServiceList.YouTube.getCommentsExtractor(videoUrl)
                    val cInfo = org.schabi.newpipe.extractor.comments.CommentsInfo.getInfo(extractor)
                    if (cInfo.isCommentsDisabled) {
                        emptyList<org.schabi.newpipe.extractor.comments.CommentsInfoItem>() to true
                    } else {
                        val items = cInfo.relatedItems ?: emptyList()
                        // YouTube recent Innertube changes put author avatar URLs inside frameworkUpdates entityBatchUpdate
                        // Extract avatars by commentId and author displayName if uploaderAvatars was not populated by extractor
                        try {
                            val ajaxField = extractor.javaClass.getDeclaredField("ajaxJson").apply { isAccessible = true }
                            val ajaxJson = ajaxField.get(extractor)
                            if (ajaxJson != null) {
                                val getObjectMethod = ajaxJson.javaClass.getMethod("getObject", String::class.java)
                                val getArrayMethod = ajaxJson.javaClass.getMethod("getArray", String::class.java)
                                val getStringMethod = ajaxJson.javaClass.getMethod("getString", String::class.java)
                                val hasMethod = ajaxJson.javaClass.getMethod("has", String::class.java)

                                val fu = getObjectMethod.invoke(ajaxJson, "frameworkUpdates")
                                val ebu = if (fu != null) getObjectMethod.invoke(fu, "entityBatchUpdate") else null
                                val muts = if (ebu != null) getArrayMethod.invoke(ebu, "mutations") as? List<*> else null
                                val avatarMap = mutableMapOf<String, String>()

                                if (muts != null) {
                                    for (m in muts) {
                                        if (m == null) continue
                                        val payload = getObjectMethod.invoke(m, "payload")
                                        val hasCommentPayload = payload != null && (hasMethod.invoke(payload, "commentEntityPayload") as? Boolean == true)
                                        if (hasCommentPayload) {
                                            val cp = getObjectMethod.invoke(payload, "commentEntityPayload")
                                            if (cp != null) {
                                                val props = getObjectMethod.invoke(cp, "properties")
                                                val cId = if (props != null) getStringMethod.invoke(props, "commentId") as? String else null
                                                val author = getObjectMethod.invoke(cp, "author")
                                                val avUrl = if (author != null) getStringMethod.invoke(author, "avatarThumbnailUrl") as? String else null
                                                val dispName = if (author != null) getStringMethod.invoke(author, "displayName") as? String else null

                                                if (!avUrl.isNullOrEmpty()) {
                                                    if (!cId.isNullOrEmpty()) avatarMap[cId] = avUrl
                                                    if (!dispName.isNullOrEmpty()) avatarMap[dispName] = avUrl
                                                }
                                            }
                                        }
                                    }
                                }

                                if (avatarMap.isNotEmpty()) {
                                    items.forEach { item ->
                                        val existingAvatar = item.uploaderAvatars?.firstOrNull()?.url
                                        if (existingAvatar.isNullOrEmpty()) {
                                            val foundUrl = avatarMap[item.commentId] ?: avatarMap[item.uploaderName]
                                            if (!foundUrl.isNullOrEmpty()) {
                                                val image = org.schabi.newpipe.extractor.Image(
                                                    foundUrl,
                                                    88,
                                                    88,
                                                    org.schabi.newpipe.extractor.Image.ResolutionLevel.MEDIUM
                                                )
                                                item.uploaderAvatars = listOf(image)
                                                item.thumbnails = listOf(image)
                                            }
                                        }
                                    }
                                }
                            }
                        } catch (e: Exception) {
                            // Non-fatal, fallback gracefully
                        }
                        items to false
                    }
                }
                _uiState.value = _uiState.value.copy(
                    comments = commentsList,
                    commentsDisabled = disabled,
                    isLoadingComments = false
                )
            } catch (e: Exception) {
                _uiState.value = _uiState.value.copy(
                    isLoadingComments = false,
                    // If comments fail, just leave them empty, no need to break the player
                )
            }
        }
    }
}

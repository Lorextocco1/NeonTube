package com.example.downloads

import android.content.Context
import android.net.Uri
import android.webkit.MimeTypeMap
import com.example.data.AppDatabase
import com.example.data.DownloadDao
import com.example.data.DownloadedItemEntity
import com.example.data.DownloadedPlaylistEntity
import com.example.newpipe.OkHttpDownloader
import com.example.subtitles.SubtitleExtractor
import com.example.subtitles.SubtitleTrack
import com.example.utils.FormatUtils
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import org.schabi.newpipe.extractor.NewPipe
import org.schabi.newpipe.extractor.ServiceList
import org.schabi.newpipe.extractor.channel.ChannelInfo
import org.schabi.newpipe.extractor.comments.CommentsInfo
import org.schabi.newpipe.extractor.comments.CommentsInfoItem
import org.schabi.newpipe.extractor.playlist.PlaylistInfo
import org.schabi.newpipe.extractor.stream.AudioStream
import org.schabi.newpipe.extractor.stream.AudioTrackType
import org.schabi.newpipe.extractor.stream.DeliveryMethod
import org.schabi.newpipe.extractor.stream.Stream
import org.schabi.newpipe.extractor.stream.StreamInfo
import org.schabi.newpipe.extractor.stream.StreamInfoItem
import org.schabi.newpipe.extractor.stream.VideoStream
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicLong

class NeonDownloadManager private constructor(context: Context) {

    private val appContext = context.applicationContext
    private val dao: DownloadDao = AppDatabase.getInstance(appContext).downloadDao()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    // Short-timeout client for ranged chunks, images, and subtitle VTT fetches
    private val chunkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .writeTimeout(20, TimeUnit.SECONDS)
        .callTimeout(35, TimeUnit.SECONDS)
        .followRedirects(true)
        .retryOnConnectionFailure(true)
        .build()

    // Unbounded total-duration client for non-ranged 200 OK fallback streams
    private val streamHttpClient = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .writeTimeout(20, TimeUnit.SECONDS)
        .followRedirects(true)
        .retryOnConnectionFailure(true)
        .build()

    private val activeJobs = ConcurrentHashMap<String, Job>()

    init {
        if (NewPipe.getDownloader() == null) {
            NewPipe.init(OkHttpDownloader())
        }
    }

    suspend fun inspectSingleVideo(target: DownloadTarget.SingleVideo): InspectedStreamOptions {
        val info = withContext(Dispatchers.IO) {
            if (NewPipe.getDownloader() == null) NewPipe.init(OkHttpDownloader())
            StreamInfo.getInfo(ServiceList.YouTube, target.videoUrl)
        }

        val videoOptions = extractBestVideoOptions(info)
        val audioOptions = extractBestAudioOptions(info)

        val dubbingOptions: List<DubbingOption> = audioOptions
            .distinctBy { it.dubbingKey }
            .map {
                DubbingOption(
                    key = it.dubbingKey,
                    label = it.dubbingLabel,
                    isAutoDubbed = it.isAutoDubbed,
                    languageTag = it.languageTag
                )
            }
            .sortedWith(
                compareBy<DubbingOption> {
                    when (it.key) {
                        "ORIGINAL" -> 0
                        else -> if (it.isAutoDubbed) 1 else 2
                    }
                }.thenBy { it.label }
            )
            .ifEmpty {
                listOf(DubbingOption("ORIGINAL", "Originale", isAutoDubbed = false))
            }

        val bestThumb = info.thumbnails?.maxByOrNull { it.width }?.url ?: target.thumbnailUrl
        val avatar = info.uploaderAvatars?.firstOrNull()?.url ?: target.avatarUrl
        val isShort = target.isShort || info.isShortFormContent || target.videoUrl.contains("/shorts/")

        return InspectedStreamOptions(
            videoUrl = target.videoUrl,
            title = info.name ?: target.title,
            author = info.uploaderName ?: target.author,
            thumbnailUrl = bestThumb,
            avatarUrl = avatar,
            isShort = isShort,
            videoOptions = videoOptions,
            audioOptions = audioOptions,
            dubbingOptions = dubbingOptions,
            hasMultipleDubbingTracks = dubbingOptions.size > 1
        )
    }

    fun enqueueSingleDownload(
        target: DownloadTarget.SingleVideo,
        includeVideo: Boolean,
        selectedVideo: DownloadVideoOption?,
        selectedAudio: DownloadAudioOption?,
        selectedDubbing: DubbingOption?
    ) {
        val downloadId = DownloadedItemEntity.buildDownloadId(target.videoUrl, null)
        activeJobs[downloadId]?.cancel()

        val job = scope.launch {
            val isAudioOnly = !includeVideo
            val initialEntity = DownloadedItemEntity(
                downloadId = downloadId,
                videoUrl = target.videoUrl,
                playlistId = null,
                playlistOrderIndex = 0,
                title = target.title.ifBlank { "Video" },
                author = target.author.ifBlank { "Canale" },
                channelUrl = target.channelUrl,
                duration = target.duration,
                isShort = target.isShort,
                isAudioOnly = isAudioOnly,
                videoQualityLabel = if (isAudioOnly) "Solo Audio" else (selectedVideo?.label ?: "Auto"),
                audioQualityLabel = selectedAudio?.label ?: "Auto",
                dubbingLabel = selectedDubbing?.label ?: "Originale",
                status = DownloadStatus.DOWNLOADING,
                progress = 0.01f
            )
            dao.upsertItem(initialEntity)

            try {
                val info = withTimeout(25_000L) {
                    if (NewPipe.getDownloader() == null) NewPipe.init(OkHttpDownloader())
                    StreamInfo.getInfo(ServiceList.YouTube, target.videoUrl)
                }
                val videoOptions = extractBestVideoOptions(info)
                val audioOptions = extractBestAudioOptions(info)

                val chosenVideoCandidates = if (includeVideo) {
                    buildOrderedVideoCandidates(
                        videoOptions = videoOptions,
                        explicitVideo = selectedVideo,
                        maxHeight = Int.MAX_VALUE
                    )
                } else {
                    emptyList()
                }
                val primaryVideoFormat = chosenVideoCandidates.firstOrNull()?.formatName

                val chosenAudioCandidates = buildOrderedAudioCandidates(
                    audioOptions = audioOptions,
                    preferredVideoFormat = primaryVideoFormat,
                    explicitAudio = selectedAudio,
                    dubbingPreference = selectedDubbing,
                    qualityTier = "HIGH"
                )
                if (chosenAudioCandidates.isEmpty()) {
                    throw IllegalStateException("Nessuna traccia audio scaricabile trovata")
                }

                val categoryFolder = when {
                    isAudioOnly -> "Audio"
                    target.isShort || info.isShortFormContent || target.videoUrl.contains("/shorts/") -> "Shorts"
                    else -> "Video"
                }
                val itemSlug = "${DownloadStorageWriter.sanitizeFileName(info.name ?: target.title)}_${System.currentTimeMillis() % 100000}"
                val folderSegments = listOf(categoryFolder, itemSlug)

                executeItemDownload(
                    downloadId = downloadId,
                    playlistId = null,
                    orderIndex = 0,
                    videoUrl = target.videoUrl,
                    info = info,
                    fallbackThumbnail = target.thumbnailUrl,
                    fallbackAvatar = target.avatarUrl,
                    isShort = target.isShort || info.isShortFormContent || target.videoUrl.contains("/shorts/"),
                    isAudioOnly = isAudioOnly,
                    videoCandidates = chosenVideoCandidates,
                    audioCandidates = chosenAudioCandidates,
                    folderSegments = folderSegments
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                dao.updateItemProgress(
                    downloadId = downloadId,
                    status = DownloadStatus.FAILED,
                    progress = 0f,
                    bytesDownloaded = 0L,
                    totalBytes = 0L,
                    errorMessage = e.message ?: "Download non riuscito"
                )
            } finally {
                activeJobs.remove(downloadId)
            }
        }
        activeJobs[downloadId] = job
    }

    fun enqueuePlaylistDownload(
        target: DownloadTarget.Playlist,
        includeVideo: Boolean,
        targetMaxHeight: Int,
        targetVideoLabel: String,
        targetAudioQualityTier: String,
        targetAudioLabel: String,
        preferredDubbing: DubbingOption
    ) {
        val jobKey = "playlist|${target.playlistUrl}"
        activeJobs[jobKey]?.cancel()

        val job = scope.launch {
            val isAudioOnly = !includeVideo
            val initialPlaylist = DownloadedPlaylistEntity(
                playlistUrl = target.playlistUrl,
                title = target.title.ifBlank { "Playlist" },
                author = target.author.ifBlank { "Canale" },
                channelUrl = target.channelUrl,
                totalCount = target.videoCount.toInt().coerceAtLeast(0),
                completedCount = 0,
                isAudioOnly = isAudioOnly,
                targetVideoQuality = if (isAudioOnly) "Solo Audio" else targetVideoLabel,
                targetAudioQuality = targetAudioLabel,
                preferredDubbing = preferredDubbing.label,
                status = DownloadStatus.DOWNLOADING,
                progress = 0.01f
            )
            dao.upsertPlaylist(initialPlaylist)

            try {
                if (NewPipe.getDownloader() == null) NewPipe.init(OkHttpDownloader())
                val pInfo = withTimeout(25_000L) {
                    PlaylistInfo.getInfo(ServiceList.YouTube, target.playlistUrl)
                }
                val collectedItems = mutableListOf<StreamInfoItem>()
                collectedItems.addAll(pInfo.relatedItems.filterIsInstance<StreamInfoItem>())

                var nextPage = pInfo.nextPage
                var pageGuard = 0
                while (nextPage != null && collectedItems.size < 80 && pageGuard < 4) {
                    pageGuard++
                    val more = withTimeoutOrNull(12_000L) {
                        runCatching {
                            PlaylistInfo.getMoreItems(ServiceList.YouTube, target.playlistUrl, nextPage)
                        }.getOrNull()
                    } ?: break
                    collectedItems.addAll(more.items.filterIsInstance<StreamInfoItem>())
                    nextPage = more.nextPage
                }

                val validItems = collectedItems.filter { !it.url.isNullOrBlank() }
                if (validItems.isEmpty()) {
                    throw IllegalStateException("La playlist non contiene elementi scaricabili")
                }

                val playlistTitle = pInfo.name ?: target.title.ifBlank { "Playlist" }
                val playlistFolder = DownloadStorageWriter.sanitizeFileName(playlistTitle)
                val plFolderSegments = listOf("Playlists", playlistFolder)

                val thumbUrl = pInfo.thumbnails?.maxByOrNull { it.width }?.url ?: target.thumbnailUrl
                var avatarUrl = pInfo.uploaderAvatars?.firstOrNull()?.url ?: target.avatarUrl
                if (avatarUrl.isBlank() && !pInfo.uploaderUrl.isNullOrBlank()) {
                    avatarUrl = withTimeoutOrNull(8_000L) {
                        runCatching {
                            ChannelInfo.getInfo(ServiceList.YouTube, pInfo.uploaderUrl).avatars?.firstOrNull()?.url ?: ""
                        }.getOrDefault("")
                    } ?: ""
                }

                val localPlThumb = withTimeoutOrNull(10_000L) {
                    downloadImageToDestination(thumbUrl, plFolderSegments, "playlist_cover.jpg")
                }
                val localPlAvatar = withTimeoutOrNull(10_000L) {
                    downloadImageToDestination(avatarUrl, plFolderSegments, "playlist_avatar.jpg")
                }

                val total = validItems.size.coerceAtLeast(1)
                dao.upsertPlaylist(
                    initialPlaylist.copy(
                        title = playlistTitle,
                        author = pInfo.uploaderName ?: target.author.ifBlank { "Canale" },
                        channelUrl = pInfo.uploaderUrl ?: target.channelUrl,
                        thumbnailUri = localPlThumb?.toString(),
                        avatarUri = localPlAvatar?.toString(),
                        totalCount = total,
                        completedCount = 0,
                        status = DownloadStatus.DOWNLOADING,
                        progress = 0.02f
                    )
                )

                var succeededCount = 0
                var processedCount = 0

                for ((index, item) in validItems.withIndex()) {
                    currentCoroutineContext().ensureActive()
                    val itemUrl = item.url ?: continue
                    val downloadId = DownloadedItemEntity.buildDownloadId(itemUrl, target.playlistUrl, index)
                    val isShort = item.isShortFormContent || itemUrl.contains("/shorts/")

                    dao.upsertItem(
                        DownloadedItemEntity(
                            downloadId = downloadId,
                            videoUrl = itemUrl,
                            playlistId = target.playlistUrl,
                            playlistOrderIndex = index,
                            title = item.name ?: "Video ${index + 1}",
                            author = item.uploaderName ?: playlistTitle,
                            channelUrl = item.uploaderUrl ?: "",
                            duration = if (item.duration > 0) FormatUtils.formatTime(item.duration * 1000L) else "",
                            isShort = isShort,
                            isAudioOnly = isAudioOnly,
                            videoQualityLabel = if (isAudioOnly) "Solo Audio" else targetVideoLabel,
                            audioQualityLabel = targetAudioLabel,
                            dubbingLabel = preferredDubbing.label,
                            status = DownloadStatus.DOWNLOADING,
                            progress = 0.02f
                        )
                    )

                    try {
                        val info = withTimeout(25_000L) {
                            StreamInfo.getInfo(ServiceList.YouTube, itemUrl)
                        }
                        val videoOptions = extractBestVideoOptions(info)
                        val audioOptions = extractBestAudioOptions(info)

                        val chosenVideoCandidates = if (includeVideo) {
                            buildOrderedVideoCandidates(
                                videoOptions = videoOptions,
                                explicitVideo = null,
                                maxHeight = targetMaxHeight
                            )
                        } else {
                            emptyList()
                        }
                        val primaryVideoFormat = chosenVideoCandidates.firstOrNull()?.formatName

                        val chosenAudioCandidates = buildOrderedAudioCandidates(
                            audioOptions = audioOptions,
                            preferredVideoFormat = primaryVideoFormat,
                            explicitAudio = null,
                            dubbingPreference = preferredDubbing,
                            qualityTier = targetAudioQualityTier
                        )

                        if (chosenAudioCandidates.isNotEmpty()) {
                            val episodeFolder = "${String.format(Locale.US, "%02d", index + 1)}_${DownloadStorageWriter.sanitizeFileName(info.name ?: item.name ?: "item")}"
                            executeItemDownload(
                                downloadId = downloadId,
                                playlistId = target.playlistUrl,
                                orderIndex = index,
                                videoUrl = itemUrl,
                                info = info,
                                fallbackThumbnail = item.thumbnails?.firstOrNull()?.url ?: "",
                                fallbackAvatar = item.uploaderAvatars?.firstOrNull()?.url ?: "",
                                isShort = isShort || info.isShortFormContent,
                                isAudioOnly = isAudioOnly,
                                videoCandidates = chosenVideoCandidates,
                                audioCandidates = chosenAudioCandidates,
                                folderSegments = plFolderSegments + episodeFolder
                            )
                            succeededCount++
                        } else {
                            dao.updateItemProgress(
                                downloadId = downloadId,
                                status = DownloadStatus.FAILED,
                                progress = 0f,
                                bytesDownloaded = 0L,
                                totalBytes = 0L,
                                errorMessage = "Nessuna traccia audio compatibile"
                            )
                        }
                    } catch (cancel: CancellationException) {
                        throw cancel
                    } catch (itemError: Throwable) {
                        dao.updateItemProgress(
                            downloadId = downloadId,
                            status = DownloadStatus.FAILED,
                            progress = 0f,
                            bytesDownloaded = 0L,
                            totalBytes = 0L,
                            errorMessage = itemError.message ?: "Errore episodio"
                        )
                    }

                    processedCount++
                    dao.updatePlaylistProgress(
                        playlistUrl = target.playlistUrl,
                        status = DownloadStatus.DOWNLOADING,
                        totalCount = total,
                        completedCount = succeededCount,
                        progress = (processedCount.toFloat() / total.toFloat()).coerceIn(0.05f, 0.99f)
                    )
                }

                if (succeededCount > 0) {
                    dao.updatePlaylistProgress(
                        playlistUrl = target.playlistUrl,
                        status = DownloadStatus.COMPLETED,
                        totalCount = total,
                        completedCount = succeededCount,
                        progress = 1f
                    )
                } else {
                    dao.updatePlaylistProgress(
                        playlistUrl = target.playlistUrl,
                        status = DownloadStatus.FAILED,
                        totalCount = total,
                        completedCount = 0,
                        progress = 0f,
                        errorMessage = "Impossibile scaricare gli elementi della playlist"
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                dao.updatePlaylistProgress(
                    playlistUrl = target.playlistUrl,
                    status = DownloadStatus.FAILED,
                    totalCount = target.videoCount.toInt().coerceAtLeast(0),
                    completedCount = 0,
                    progress = 0f,
                    errorMessage = e.message ?: "Errore nel download della playlist"
                )
            } finally {
                activeJobs.remove(jobKey)
            }
        }
        activeJobs[jobKey] = job
    }

    fun deleteStandaloneItem(downloadId: String) {
        activeJobs[downloadId]?.cancel()
        activeJobs.remove(downloadId)
        scope.launch {
            val item = dao.getByDownloadId(downloadId)
            if (item != null) {
                DownloadStorageWriter.deleteUriQuietly(appContext, item.videoUri)
                DownloadStorageWriter.deleteUriQuietly(appContext, item.audioUri)
                DownloadStorageWriter.deleteUriQuietly(appContext, item.thumbnailUri)
                DownloadStorageWriter.deleteUriQuietly(appContext, item.avatarUri)
            }
            dao.deleteItemById(downloadId)
        }
    }

    fun deletePlaylist(playlistUrl: String) {
        val jobKey = "playlist|$playlistUrl"
        activeJobs[jobKey]?.cancel()
        activeJobs.remove(jobKey)
        scope.launch {
            val items = dao.getPlaylistItemsOnce(playlistUrl)
            items.forEach { item ->
                DownloadStorageWriter.deleteUriQuietly(appContext, item.videoUri)
                DownloadStorageWriter.deleteUriQuietly(appContext, item.audioUri)
                DownloadStorageWriter.deleteUriQuietly(appContext, item.thumbnailUri)
                DownloadStorageWriter.deleteUriQuietly(appContext, item.avatarUri)
            }
            dao.deleteItemsForPlaylist(playlistUrl)
            dao.deletePlaylistByUrl(playlistUrl)
        }
    }

    private suspend fun executeItemDownload(
        downloadId: String,
        playlistId: String?,
        orderIndex: Int,
        videoUrl: String,
        info: StreamInfo,
        fallbackThumbnail: String,
        fallbackAvatar: String,
        isShort: Boolean,
        isAudioOnly: Boolean,
        videoCandidates: List<DownloadVideoOption>,
        audioCandidates: List<DownloadAudioOption>,
        folderSegments: List<String>
    ) {
        val totalBytes = AtomicLong(0L)
        val downloadedBytes = AtomicLong(0L)

        var videoUri: Uri? = null
        var audioUri: Uri? = null
        var thumbUri: Uri? = null
        var avatarUri: Uri? = null

        val dateFormatter = DateTimeFormatter.ofPattern("dd MMM yyyy")
        val timeFormatter = DateTimeFormatter.ofPattern("HH:mm")
        val odt = info.uploadDate?.offsetDateTime()

        val bestThumbnailUrl = info.thumbnails?.maxByOrNull { it.width }?.url ?: fallbackThumbnail
        var bestAvatarUrl = info.uploaderAvatars?.firstOrNull()?.url ?: fallbackAvatar
        if (bestAvatarUrl.isBlank() && !info.uploaderUrl.isNullOrBlank()) {
            bestAvatarUrl = withTimeoutOrNull(8_000L) {
                runCatching {
                    ChannelInfo.getInfo(ServiceList.YouTube, info.uploaderUrl).avatars?.firstOrNull()?.url ?: ""
                }.getOrDefault("")
            } ?: ""
        }

        try {
            coroutineScope {
                val progressTicker = launch {
                    while (isActive) {
                        val total = totalBytes.get()
                        val done = downloadedBytes.get()
                        val progress = if (total > 0L) (done.toFloat() / total.toFloat()).coerceIn(0.02f, 0.96f) else 0.1f
                        dao.updateItemProgress(
                            downloadId = downloadId,
                            status = DownloadStatus.DOWNLOADING,
                            progress = progress,
                            bytesDownloaded = done,
                            totalBytes = total
                        )
                        delay(250L)
                    }
                }

                try {
                    val videoJob = if (!isAudioOnly && videoCandidates.isNotEmpty()) {
                        async {
                            downloadFirstWorkingVideo(
                                candidates = videoCandidates,
                                folderSegments = folderSegments,
                                totalCounter = totalBytes,
                                doneCounter = downloadedBytes
                            )
                        }
                    } else null

                    val audioJob = async {
                        downloadFirstWorkingAudio(
                            candidates = audioCandidates,
                            folderSegments = folderSegments,
                            totalCounter = totalBytes,
                            doneCounter = downloadedBytes
                        )
                    }

                    val thumbJob = async {
                        withTimeoutOrNull(10_000L) {
                            runCatching {
                                downloadImageToDestination(bestThumbnailUrl, folderSegments, "cover.jpg")
                            }.getOrNull()
                        }
                    }

                    val avatarJob = async {
                        withTimeoutOrNull(10_000L) {
                            runCatching {
                                downloadImageToDestination(bestAvatarUrl, folderSegments, "avatar.jpg")
                            }.getOrNull()
                        }
                    }

                    val commentsJob = async {
                        withTimeoutOrNull(12_000L) {
                            runCatching { fetchCommentsSafely(videoUrl) }.getOrDefault(emptyList())
                        } ?: emptyList()
                    }

                    val subtitlesJob = async {
                        withTimeoutOrNull(12_000L) {
                            runCatching { fetchOfflineSubtitlesSafely(info) }.getOrDefault(emptyList())
                        } ?: emptyList()
                    }

                    val videoResult = videoJob?.await()
                    val audioResult = audioJob.await()
                    videoUri = videoResult?.first
                    audioUri = audioResult.first
                    val usedVideoOption = videoResult?.second
                    val usedAudioOption = audioResult.second

                    thumbUri = thumbJob.await()
                    avatarUri = avatarJob.await()
                    val comments = commentsJob.await()
                    val subtitles = subtitlesJob.await()

                    val categoryLower = info.category?.lowercase() ?: ""
                    val baseTags = info.tags.orEmpty()
                    val persistedTags = if (
                        (categoryLower.contains("music") || categoryLower.contains("musica")) &&
                        baseTags.none { tag ->
                            val lower = tag.lowercase()
                            lower.contains("music") || lower.contains("musica")
                        }
                    ) {
                        baseTags + (info.category ?: "Music")
                    } else {
                        baseTags
                    }

                    val completedEntity = DownloadedItemEntity(
                        downloadId = downloadId,
                        videoUrl = videoUrl,
                        playlistId = playlistId,
                        playlistOrderIndex = orderIndex,
                        title = info.name ?: "Video",
                        author = info.uploaderName ?: "Canale",
                        channelUrl = info.uploaderUrl ?: "",
                        subscriberCount = info.uploaderSubscriberCount,
                        viewCount = info.viewCount,
                        likeCount = info.likeCount,
                        duration = if (info.duration > 0) FormatUtils.formatTime(info.duration * 1000L) else "",
                        uploadDate = odt?.format(dateFormatter) ?: info.textualUploadDate ?: "",
                        uploadTime = odt?.format(timeFormatter) ?: "",
                        description = info.description?.content ?: "",
                        tagsJson = OfflineMetadataCodec.encodeTags(persistedTags),
                        isShort = isShort,
                        isAudioOnly = isAudioOnly,
                        videoQualityLabel = if (isAudioOnly) "Solo Audio" else (usedVideoOption?.label ?: ""),
                        audioQualityLabel = usedAudioOption.label,
                        dubbingLabel = usedAudioOption.dubbingLabel,
                        videoUri = videoUri?.toString(),
                        audioUri = audioUri?.toString(),
                        thumbnailUri = thumbUri?.toString(),
                        avatarUri = avatarUri?.toString(),
                        commentsJson = OfflineMetadataCodec.encodeComments(comments),
                        subtitlesJson = OfflineMetadataCodec.encodeSubtitles(subtitles),
                        status = DownloadStatus.COMPLETED,
                        progress = 1f,
                        bytesDownloaded = downloadedBytes.get(),
                        totalBytes = totalBytes.get().coerceAtLeast(downloadedBytes.get()),
                        errorMessage = null
                    )
                    dao.upsertItem(completedEntity)
                } finally {
                    progressTicker.cancel()
                }
            }
        } catch (e: Exception) {
            DownloadStorageWriter.deleteUriQuietly(appContext, videoUri?.toString())
            DownloadStorageWriter.deleteUriQuietly(appContext, audioUri?.toString())
            DownloadStorageWriter.deleteUriQuietly(appContext, thumbUri?.toString())
            DownloadStorageWriter.deleteUriQuietly(appContext, avatarUri?.toString())
            throw e
        }
    }

    private suspend fun downloadFirstWorkingVideo(
        candidates: List<DownloadVideoOption>,
        folderSegments: List<String>,
        totalCounter: AtomicLong,
        doneCounter: AtomicLong
    ): Pair<Uri, DownloadVideoOption> {
        var lastError: Exception? = null
        for (candidate in candidates) {
            currentCoroutineContext().ensureActive()
            val (ext, mime) = mediaExtensionAndMime(candidate.formatName, isAudio = false)
            try {
                val uri = streamUrlToStorage(
                    url = candidate.streamUrl,
                    folderSegments = folderSegments,
                    fileName = "video.$ext",
                    mimeType = mime,
                    totalCounter = totalCounter,
                    doneCounter = doneCounter
                )
                return uri to candidate
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                lastError = e
            }
        }
        throw lastError ?: IOException("Impossibile scaricare la traccia video")
    }

    private suspend fun downloadFirstWorkingAudio(
        candidates: List<DownloadAudioOption>,
        folderSegments: List<String>,
        totalCounter: AtomicLong,
        doneCounter: AtomicLong
    ): Pair<Uri, DownloadAudioOption> {
        var lastError: Exception? = null
        for (candidate in candidates) {
            currentCoroutineContext().ensureActive()
            val (ext, mime) = mediaExtensionAndMime(candidate.formatName, isAudio = true)
            try {
                val uri = streamUrlToStorage(
                    url = candidate.streamUrl,
                    folderSegments = folderSegments,
                    fileName = "audio.$ext",
                    mimeType = mime,
                    totalCounter = totalCounter,
                    doneCounter = doneCounter
                )
                return uri to candidate
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                lastError = e
            }
        }
        throw lastError ?: IOException("Impossibile scaricare la traccia audio")
    }

    private suspend fun streamUrlToStorage(
        url: String,
        folderSegments: List<String>,
        fileName: String,
        mimeType: String,
        totalCounter: AtomicLong,
        doneCounter: AtomicLong
    ): Uri {
        val urlClen = Regex("[?&]clen=(\\d+)").find(url)?.groupValues?.getOrNull(1)?.toLongOrNull() ?: -1L
        var useClientUa = true
        var addedTotalToCounter = 0L
        var bytesWrittenForThisFile = 0L

        try {
            // Probe / fetch chunk 0 using HTTP Range to bypass YouTube single-stream throttling
            var chunk0Bytes: ByteArray? = null
            var isRanged = false
            var totalSize = urlClen

            var probeAttempt = 0
            while (probeAttempt < 3) {
                currentCoroutineContext().ensureActive()
                val reqBuilder = Request.Builder()
                    .url(url)
                    .header("Range", "bytes=0-${CHUNK_BYTES - 1}")
                if (useClientUa) {
                    reqBuilder.header("User-Agent", resolveUserAgentForUrl(url))
                }
                val resp = try {
                    chunkHttpClient.newCall(reqBuilder.build()).execute()
                } catch (io: IOException) {
                    probeAttempt++
                    if (probeAttempt >= 3) throw io
                    delay(450L * probeAttempt)
                    continue
                }

                resp.use { response ->
                    if (response.code == 403 || response.code == 401) {
                        if (useClientUa) {
                            useClientUa = false
                            probeAttempt++
                            return@use
                        }
                        throw IOException("HTTP ${response.code} durante il download")
                    }
                    if (response.code == 206) {
                        isRanged = true
                        val contentRange = response.header("Content-Range")
                        val parsedTotal = parseTotalFromContentRange(contentRange)
                        if (parsedTotal > 0L) {
                            totalSize = parsedTotal
                        }
                        val body = response.body ?: throw IOException("Risposta vuota dal server")
                        val bytes = body.bytes()
                        if (bytes.isEmpty()) {
                            throw IOException("Chunk iniziale vuoto")
                        }
                        if (looksLikeManifestOrHtml(bytes)) {
                            throw IOException("Flusso non diretto (manifest o pagina HTML)")
                        }
                        if (totalSize <= 0L) {
                            totalSize = bytes.size.toLong()
                        }
                        chunk0Bytes = bytes
                        return@use
                    } else if (response.isSuccessful) {
                        // Server ignored Range and returned 200 OK -> stream full body safely via streamHttpClient logic
                        val body = response.body ?: throw IOException("Risposta vuota dal server")
                        val contentLen = body.contentLength()
                        if (contentLen > 0L) {
                            totalSize = contentLen
                        }
                        if (totalSize > 0L) {
                            totalCounter.addAndGet(totalSize)
                            addedTotalToCounter = totalSize
                        }
                        return DownloadStorageWriter.writeToConfiguredDestination(
                            context = appContext,
                            folderSegments = folderSegments,
                            fileName = fileName,
                            mimeType = mimeType
                        ) { out ->
                            body.byteStream().use { input ->
                                val buffer = ByteArray(16 * 1024)
                                var checkedHeader = false
                                var read: Int
                                while (input.read(buffer).also { read = it } != -1) {
                                    currentCoroutineContext().ensureActive()
                                    if (!checkedHeader) {
                                        checkedHeader = true
                                        if (looksLikeManifestOrHtml(buffer, read)) {
                                            throw IOException("Flusso non diretto (manifest o HTML)")
                                        }
                                    }
                                    out.write(buffer, 0, read)
                                    bytesWrittenForThisFile += read.toLong()
                                    doneCounter.addAndGet(read.toLong())
                                }
                            }
                            if (bytesWrittenForThisFile <= 0L) {
                                throw IOException("File scaricato vuoto")
                            }
                        }
                    } else {
                        throw IOException("HTTP ${response.code} durante il download")
                    }
                }
                if (chunk0Bytes != null) break
            }

            val firstChunk = chunk0Bytes ?: throw IOException("Impossibile scaricare il segmento iniziale")
            if (!isRanged || totalSize <= 0L) {
                throw IOException("Impossibile determinare la dimensione del flusso")
            }

            totalCounter.addAndGet(totalSize)
            addedTotalToCounter = totalSize

            return DownloadStorageWriter.writeToConfiguredDestination(
                context = appContext,
                folderSegments = folderSegments,
                fileName = fileName,
                mimeType = mimeType
            ) { out ->
                out.write(firstChunk)
                bytesWrittenForThisFile += firstChunk.size.toLong()
                doneCounter.addAndGet(firstChunk.size.toLong())

                var offset = firstChunk.size.toLong()
                while (offset < totalSize) {
                    currentCoroutineContext().ensureActive()
                    val end = minOf(offset + CHUNK_BYTES - 1, totalSize - 1)
                    val chunkData = fetchRangeChunkWithRetry(
                        url = url,
                        start = offset,
                        end = end,
                        useClientUa = useClientUa
                    )
                    if (chunkData.isEmpty()) {
                        throw IOException("Segmento vuoto ricevuto all'offset $offset")
                    }
                    out.write(chunkData)
                    bytesWrittenForThisFile += chunkData.size.toLong()
                    doneCounter.addAndGet(chunkData.size.toLong())
                    offset += chunkData.size.toLong()
                }

                if (bytesWrittenForThisFile < totalSize) {
                    throw IOException("Download incompleto ($bytesWrittenForThisFile / $totalSize byte)")
                }
            }
        } catch (e: Exception) {
            if (addedTotalToCounter > 0L) {
                totalCounter.addAndGet(-addedTotalToCounter)
            }
            if (bytesWrittenForThisFile > 0L) {
                doneCounter.addAndGet(-bytesWrittenForThisFile)
            }
            throw e
        }
    }

    private suspend fun fetchRangeChunkWithRetry(
        url: String,
        start: Long,
        end: Long,
        useClientUa: Boolean
    ): ByteArray {
        var lastError: Exception? = null
        for (attempt in 1..3) {
            currentCoroutineContext().ensureActive()
            val reqBuilder = Request.Builder()
                .url(url)
                .header("Range", "bytes=$start-$end")
            if (useClientUa) {
                reqBuilder.header("User-Agent", resolveUserAgentForUrl(url))
            }
            try {
                chunkHttpClient.newCall(reqBuilder.build()).execute().use { response ->
                    if (!response.isSuccessful && response.code != 206) {
                        throw IOException("HTTP ${response.code} sul segmento $start-$end")
                    }
                    val body = response.body ?: throw IOException("Body vuoto sul segmento $start-$end")
                    val bytes = readAllBytesFromStream(body.byteStream())
                    if (bytes.isEmpty()) {
                        throw IOException("Segmento vuoto $start-$end")
                    }
                    return bytes
                }
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (e: Exception) {
                lastError = e
                if (attempt < 3) {
                    delay(450L * attempt)
                }
            }
        }
        throw lastError ?: IOException("Errore segmento $start-$end")
    }

    private fun readAllBytesFromStream(input: java.io.InputStream): ByteArray {
        val baos = ByteArrayOutputStream()
        val buf = ByteArray(16 * 1024)
        input.use { stream ->
            var n: Int
            while (stream.read(buf).also { n = it } != -1) {
                baos.write(buf, 0, n)
            }
        }
        return baos.toByteArray()
    }

    private fun parseTotalFromContentRange(header: String?): Long {
        if (header.isNullOrBlank()) return -1L
        val slashPart = header.substringAfterLast('/', "").trim()
        return slashPart.toLongOrNull() ?: -1L
    }

    private fun looksLikeManifestOrHtml(bytes: ByteArray, length: Int = bytes.size): Boolean {
        val sampleLen = minOf(length, 64)
        if (sampleLen <= 0) return true
        val head = String(bytes, 0, sampleLen, Charsets.UTF_8).trimStart()
        return head.startsWith("#EXTM3U", ignoreCase = true) ||
            head.startsWith("<MPD", ignoreCase = true) ||
            head.startsWith("<?xml", ignoreCase = true) ||
            head.startsWith("<!DOCTYPE", ignoreCase = true) ||
            head.startsWith("<html", ignoreCase = true)
    }

    private suspend fun downloadImageToDestination(
        url: String,
        folderSegments: List<String>,
        fileName: String
    ): Uri? {
        if (url.isBlank() || !url.startsWith("http")) return null
        return try {
            val request = Request.Builder()
                .url(url)
                .header("User-Agent", WEB_CHROME_UA)
                .build()
            chunkHttpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return null
                val body = response.body ?: return null
                val contentType = response.header("Content-Type") ?: "image/jpeg"
                val ext = MimeTypeMap.getSingleton().getExtensionFromMimeType(contentType) ?: "jpg"
                val finalName = fileName.substringBeforeLast('.') + "." + ext
                DownloadStorageWriter.writeToConfiguredDestination(
                    context = appContext,
                    folderSegments = folderSegments,
                    fileName = finalName,
                    mimeType = contentType
                ) { out ->
                    body.byteStream().use { input -> input.copyTo(out) }
                }
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun fetchCommentsSafely(videoUrl: String): List<CommentsInfoItem> {
        return try {
            val extractor = ServiceList.YouTube.getCommentsExtractor(videoUrl)
            val cInfo = CommentsInfo.getInfo(extractor)
            if (cInfo.isCommentsDisabled) {
                emptyList()
            } else {
                val items = cInfo.relatedItems ?: emptyList()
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
                                val hasComment = payload != null && (hasMethod.invoke(payload, "commentEntityPayload") as? Boolean == true)
                                if (hasComment) {
                                    val cp = getObjectMethod.invoke(payload, "commentEntityPayload") ?: continue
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
                        if (avatarMap.isNotEmpty()) {
                            items.forEach { item ->
                                if (item.uploaderAvatars.isNullOrEmpty()) {
                                    val found = avatarMap[item.commentId] ?: avatarMap[item.uploaderName]
                                    if (!found.isNullOrEmpty()) {
                                        val img = org.schabi.newpipe.extractor.Image(
                                            found,
                                            88,
                                            88,
                                            org.schabi.newpipe.extractor.Image.ResolutionLevel.MEDIUM
                                        )
                                        item.uploaderAvatars = listOf(img)
                                        item.thumbnails = listOf(img)
                                    }
                                }
                            }
                        }
                    }
                } catch (_: Exception) {
                }
                items.take(60)
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun fetchOfflineSubtitlesSafely(info: StreamInfo): List<SubtitleTrack> {
        val rawTracks = SubtitleExtractor.extractTracksFromStreamInfo(info)
        if (rawTracks.isEmpty()) return emptyList()

        val prioritized = buildList {
            SubtitleExtractor.findBestCandidateTrack(rawTracks, "it")?.let { add(it) }
            SubtitleExtractor.findBestCandidateTrack(rawTracks, "en")?.let { en ->
                if (none { it.languageTag == en.languageTag && it.isAutoGenerated == en.isAutoGenerated }) {
                    add(en)
                }
            }
            rawTracks.forEach { track ->
                if (size < 3 && none { it.languageTag == track.languageTag && it.isAutoGenerated == track.isAutoGenerated }) {
                    add(track)
                }
            }
        }

        return prioritized.mapNotNull { track ->
            val rawUrl = track.url
            if (rawUrl.isBlank()) return@mapNotNull null
            if (!rawUrl.startsWith("http")) {
                return@mapNotNull track
            }
            val text = SubtitleExtractor.fetchRawSubtitleContent(track)
            if (!text.isNullOrBlank()) {
                track.copy(url = text)
            } else {
                null
            }
        }
    }

    private fun isDirectProgressiveStream(stream: Stream): Boolean {
        if (!stream.isUrl) return false
        val url = stream.content ?: return false
        if (!url.startsWith("http")) return false
        val method = stream.deliveryMethod
        if (method != DeliveryMethod.PROGRESSIVE_HTTP) return false
        return !url.contains(".m3u8", ignoreCase = true) &&
            !url.contains("/manifest/hls", ignoreCase = true) &&
            !url.contains("/manifest/dash", ignoreCase = true)
    }

    private fun extractBestVideoOptions(info: StreamInfo): List<DownloadVideoOption> {
        val progressiveVideoOnly = info.videoOnlyStreams.orEmpty().filter { isDirectProgressiveStream(it) }
        val progressiveMuxed = info.videoStreams.orEmpty().filter { isDirectProgressiveStream(it) }
        val pool = progressiveVideoOnly.ifEmpty { progressiveMuxed }
        return buildVideoOptions(pool)
    }

    private fun extractBestAudioOptions(info: StreamInfo): List<DownloadAudioOption> {
        val raw = info.audioStreams.orEmpty()
        val progressive = raw.filter { isDirectProgressiveStream(it) }
        val fallbackNonManifest = if (progressive.isEmpty()) {
            raw.filter { stream ->
                val url = stream.content ?: ""
                stream.isUrl &&
                    url.startsWith("http") &&
                    stream.deliveryMethod != DeliveryMethod.HLS &&
                    !url.contains(".m3u8", ignoreCase = true) &&
                    !url.contains("/manifest/hls", ignoreCase = true)
            }
        } else {
            progressive
        }
        return buildAudioOptions(fallbackNonManifest)
    }

    private fun buildVideoOptions(streams: List<VideoStream>): List<DownloadVideoOption> {
        val mapped = streams.mapNotNull { stream ->
            val url = stream.content?.takeIf { it.startsWith("http") } ?: return@mapNotNull null
            val formatName = stream.format?.name ?: "MPEG_4"
            val height = if (stream.height > 0) stream.height else parseResolutionHeight(stream.resolution)
            val fps = stream.fps.coerceAtLeast(0)
            val resLabel = stream.resolution?.takeIf { it.isNotBlank() } ?: if (height > 0) "${height}p" else "Auto"
            val formatTag = if (formatName == "MPEG_4") "MP4" else formatName
            val fpsPart = if (fps > 30) "${fps}fps " else ""
            val label = "$resLabel • ${fpsPart}$formatTag"
            DownloadVideoOption(
                qualityKey = "${resLabel}_${formatName}_$fps",
                resolution = resLabel,
                height = height,
                fps = fps,
                formatName = formatName,
                codec = stream.codec ?: "",
                bitrate = stream.bitrate,
                label = label,
                streamUrl = url,
                isVideoOnly = stream.isVideoOnly
            )
        }

        return mapped
            .sortedWith(
                compareByDescending<DownloadVideoOption> { it.height }
                    .thenBy { if (it.formatName == "MPEG_4") 0 else 1 }
                    .thenByDescending { it.fps }
                    .thenByDescending { it.bitrate }
            )
            .distinctBy { "${it.height}_${it.fps}" }
    }

    private fun buildAudioOptions(streams: List<AudioStream>): List<DownloadAudioOption> {
        val mapped = streams.mapNotNull { stream ->
            val url = stream.content?.takeIf { it.startsWith("http") } ?: return@mapNotNull null
            val formatName = stream.format?.name ?: "M4A"
            val kbps = (if (stream.averageBitrate > 0) stream.averageBitrate else stream.bitrate / 1000)
                .coerceAtLeast(48)
            val trackType = stream.audioTrackType
            val locale = stream.audioLocale
            val trackName = stream.audioTrackName?.trim()

            val (dubbingKey, dubbingLabel, isAutoDubbed, langTag) = when {
                trackType == AudioTrackType.ORIGINAL || (trackType == null && locale == null && trackName.isNullOrBlank()) -> {
                    val label = if (!trackName.isNullOrBlank()) "$trackName (Originale)" else "Originale"
                    Quad("ORIGINAL", label, false, locale?.language)
                }
                else -> {
                    val lang = locale?.language?.lowercase()
                    val langDisplay = locale?.getDisplayLanguage(Locale.ITALIAN)
                        ?.replaceFirstChar { it.uppercase() }
                    val baseName = trackName?.takeIf { it.isNotBlank() } ?: langDisplay ?: "Altra lingua"
                    val isDub = trackType == AudioTrackType.DUBBED
                    val suffix = if (isDub) " (Autodoppiato)" else ""
                    val key = "${trackType?.name ?: "ALT"}_${lang ?: baseName.lowercase()}"
                    Quad(key, "$baseName$suffix", isDub, lang)
                }
            }

            val friendlyFormat = when {
                formatName.contains("M4A") || formatName.contains("MP4") -> "M4A (YouTube Ufficiale)"
                formatName.contains("OPUS") || formatName.contains("WEBM") -> "OPUS/WebM"
                else -> formatName
            }
            val label = "${kbps} kbps • $friendlyFormat"

            DownloadAudioOption(
                optionKey = "${dubbingKey}_${formatName}_$kbps",
                bitrate = kbps,
                formatName = formatName,
                codec = stream.codec ?: "",
                dubbingKey = dubbingKey,
                dubbingLabel = dubbingLabel,
                isAutoDubbed = isAutoDubbed,
                languageTag = langTag,
                label = label,
                streamUrl = url
            )
        }

        return mapped.sortedWith(
            compareBy<DownloadAudioOption> {
                if (it.dubbingKey == "ORIGINAL") 0 else 1
            }.thenBy {
                if (it.formatName.contains("M4A") || it.formatName.contains("MP4")) 0 else 1
            }.thenByDescending { it.bitrate }
        )
    }

    private fun buildOrderedVideoCandidates(
        videoOptions: List<DownloadVideoOption>,
        explicitVideo: DownloadVideoOption?,
        maxHeight: Int
    ): List<DownloadVideoOption> {
        if (videoOptions.isEmpty()) return emptyList()
        val preferred = if (explicitVideo != null) {
            videoOptions.firstOrNull { it.qualityKey == explicitVideo.qualityKey } ?: explicitVideo
        } else {
            videoOptions.firstOrNull { it.height <= maxHeight } ?: videoOptions.lastOrNull()
        }
        val ordered = mutableListOf<DownloadVideoOption>()
        if (preferred != null) ordered.add(preferred)
        videoOptions.forEach { opt ->
            if (ordered.none { it.streamUrl == opt.streamUrl }) {
                ordered.add(opt)
            }
        }
        return ordered.take(4)
    }

    private fun buildOrderedAudioCandidates(
        audioOptions: List<DownloadAudioOption>,
        preferredVideoFormat: String?,
        explicitAudio: DownloadAudioOption?,
        dubbingPreference: DubbingOption?,
        qualityTier: String
    ): List<DownloadAudioOption> {
        if (audioOptions.isEmpty()) return emptyList()

        val dubFiltered = if (dubbingPreference != null) {
            when (dubbingPreference.key) {
                "ORIGINAL" -> audioOptions.filter { it.dubbingKey == "ORIGINAL" }
                "DEFAULT" -> audioOptions
                else -> {
                    val exact = audioOptions.filter {
                        it.dubbingKey == dubbingPreference.key ||
                            (dubbingPreference.languageTag != null && it.languageTag.equals(dubbingPreference.languageTag, ignoreCase = true))
                    }
                    exact.ifEmpty {
                        audioOptions.filter { it.dubbingKey == "ORIGINAL" }
                    }
                }
            }
        } else {
            audioOptions
        }.ifEmpty { audioOptions }

        val formatAligned = when (preferredVideoFormat) {
            "WEBM" -> dubFiltered.filter { it.formatName.contains("WEBM") || it.formatName.contains("OPUS") }
            else -> dubFiltered.filter { it.formatName.contains("M4A") || it.formatName.contains("MP4") }
        }.ifEmpty { dubFiltered }

        val sortedByBitrate = formatAligned.sortedByDescending { it.bitrate }
        val primaryPick = when {
            explicitAudio != null -> {
                dubFiltered.firstOrNull { it.optionKey == explicitAudio.optionKey }
                    ?: dubFiltered.firstOrNull { it.dubbingKey == explicitAudio.dubbingKey && it.bitrate == explicitAudio.bitrate }
                    ?: sortedByBitrate.firstOrNull()
            }
            qualityTier == "LOW" -> sortedByBitrate.lastOrNull()
            qualityTier == "MEDIUM" -> sortedByBitrate.getOrElse(sortedByBitrate.size / 2) { sortedByBitrate.first() }
            else -> sortedByBitrate.firstOrNull()
        }

        val candidates = mutableListOf<DownloadAudioOption>()
        if (primaryPick != null) candidates.add(primaryPick)
        sortedByBitrate.forEach { opt ->
            if (candidates.none { it.streamUrl == opt.streamUrl }) candidates.add(opt)
        }
        dubFiltered.forEach { opt ->
            if (candidates.none { it.streamUrl == opt.streamUrl }) candidates.add(opt)
        }
        audioOptions.forEach { opt ->
            if (candidates.none { it.streamUrl == opt.streamUrl }) candidates.add(opt)
        }
        return candidates.take(4)
    }

    private fun resolveUserAgentForUrl(url: String): String {
        return when {
            url.contains("c=ANDROID", ignoreCase = true) ->
                "com.google.android.youtube/19.29.37 (Linux; U; Android 14) gzip"
            url.contains("c=IOS", ignoreCase = true) ->
                "com.google.ios.youtube/19.29.1 (iPhone16,2; U; CPU iOS 17_5_1 like Mac OS X)"
            url.contains("c=TVHTML5", ignoreCase = true) ->
                "Mozilla/5.0 (ChromiumStylePlatform) Cobalt/Version"
            else -> WEB_CHROME_UA
        }
    }

    private fun parseResolutionHeight(resolution: String?): Int {
        if (resolution.isNullOrBlank()) return 0
        return Regex("(\\d{3,4})p").find(resolution)?.groupValues?.getOrNull(1)?.toIntOrNull() ?: 0
    }

    private fun mediaExtensionAndMime(formatName: String, isAudio: Boolean): Pair<String, String> {
        return if (isAudio) {
            when {
                formatName.contains("M4A") || formatName.contains("MP4") -> "m4a" to "audio/mp4"
                formatName.contains("MP3") -> "mp3" to "audio/mpeg"
                else -> "webm" to "audio/webm"
            }
        } else {
            if (formatName.contains("WEBM")) {
                "webm" to "video/webm"
            } else {
                "mp4" to "video/mp4"
            }
        }
    }

    private data class Quad(
        val key: String,
        val label: String,
        val isAutoDubbed: Boolean,
        val languageTag: String?
    )

    companion object {
        private const val CHUNK_BYTES = 1_048_576L // 1 MB per HTTP Range chunk
        private const val WEB_CHROME_UA =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Safari/537.36"

        @Volatile
        private var INSTANCE: NeonDownloadManager? = null

        fun getInstance(context: Context): NeonDownloadManager {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: NeonDownloadManager(context).also { INSTANCE = it }
            }
        }
    }
}

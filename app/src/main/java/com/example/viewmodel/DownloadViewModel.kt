package com.example.viewmodel

import android.app.Application
import android.net.Uri
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.AppDatabase
import com.example.data.DownloadRepository
import com.example.data.DownloadedItemEntity
import com.example.data.DownloadedPlaylistEntity
import com.example.data.OfflineCustomPlaylistSummary
import com.example.downloads.DownloadAudioOption
import com.example.downloads.DownloadPreferences
import com.example.downloads.DownloadStatus
import com.example.downloads.DownloadStorageMode
import com.example.downloads.DownloadTarget
import com.example.downloads.DownloadVideoOption
import com.example.downloads.DubbingOption
import com.example.downloads.InspectedStreamOptions
import com.example.downloads.NeonDownloadManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class DownloadConfigSheetState(
    val target: DownloadTarget,
    val isLoadingOptions: Boolean = false,
    val inspected: InspectedStreamOptions? = null,
    val error: String? = null
)

data class DownloadUiState(
    val shorts: List<DownloadedItemEntity> = emptyList(),
    val videos: List<DownloadedItemEntity> = emptyList(),
    val playlists: List<DownloadedPlaylistEntity> = emptyList(),
    val offlineCustomPlaylists: List<OfflineCustomPlaylistSummary> = emptyList(),
    val audioTracks: List<DownloadedItemEntity> = emptyList(),
    val downloadedVideoUrls: Set<String> = emptySet(),
    val downloadedPlaylistUrls: Set<String> = emptySet(),
    val activeDownloadCount: Int = 0,
    val storageMode: DownloadStorageMode = DownloadStorageMode.INTERNAL,
    val customFolderName: String = "Cartella selezionata"
)

@Immutable
data class DownloadCompositionState(
    val downloadedVideoUrls: Set<String> = emptySet(),
    val downloadedPlaylistUrls: Set<String> = emptySet(),
    val onRequestDownload: (DownloadTarget) -> Unit = {},
    val onOpenOfflinePlaylistPicker: (String) -> Unit = {}
)

val LocalDownloadState = staticCompositionLocalOf { DownloadCompositionState() }

@OptIn(ExperimentalCoroutinesApi::class)
class DownloadViewModel(application: Application) : AndroidViewModel(application) {
    private val appContext = application.applicationContext
    private val dao = AppDatabase.getInstance(appContext).downloadDao()
    private val repository = DownloadRepository(dao, appContext)
    private val manager = NeonDownloadManager.getInstance(appContext)

    private val storageTick = MutableStateFlow(0)

    private val _dialogState = MutableStateFlow<DownloadConfigSheetState?>(null)
    val dialogState: StateFlow<DownloadConfigSheetState?> = _dialogState.asStateFlow()

    private val _offlinePickerTarget = MutableStateFlow<DownloadedItemEntity?>(null)
    val offlinePickerTarget: StateFlow<DownloadedItemEntity?> = _offlinePickerTarget.asStateFlow()

    val offlinePickerMembershipIds: StateFlow<Set<String>> = _offlinePickerTarget
        .flatMapLatest { target ->
            if (target == null || target.downloadId.isBlank()) {
                flowOf(emptySet())
            } else {
                repository.observeOfflineCustomPlaylistIdsForItem(target.downloadId)
            }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptySet()
        )

    private val mergedPlaylistsFlow: Flow<Pair<List<DownloadedPlaylistEntity>, List<OfflineCustomPlaylistSummary>>> =
        combine(
            repository.downloadedPlaylists,
            repository.offlineCustomPlaylists
        ) { downloadedPlaylists, customOffline ->
            val combined = (customOffline.map { it.toDownloadedPlaylistEntity() } + downloadedPlaylists)
                .sortedByDescending { it.createdAt }
            combined to customOffline
        }

    val uiState: StateFlow<DownloadUiState> = combine(
        repository.standaloneShorts,
        repository.standaloneVideos,
        mergedPlaylistsFlow,
        repository.standaloneAudio,
        combine(
            repository.standaloneCompletedVideoUrls,
            repository.completedPlaylistUrls,
            storageTick
        ) { videoUrls, playlistUrls, _ ->
            Triple(
                videoUrls.toSet(),
                playlistUrls.toSet(),
                DownloadPreferences.getStorageMode(appContext) to DownloadPreferences.getCustomFolderLabel(appContext)
            )
        }
    ) { shorts, videos, playlistsPair, audio, extra ->
        val (mergedPlaylists, customOfflinePlaylists) = playlistsPair
        val (videoUrlSet, playlistUrlSet, storageInfo) = extra
        val activeItems = (shorts + videos + audio).count {
            it.status == DownloadStatus.DOWNLOADING || it.status == DownloadStatus.QUEUED
        }
        val activePlaylists = mergedPlaylists.count {
            it.status == DownloadStatus.DOWNLOADING || it.status == DownloadStatus.QUEUED
        }
        DownloadUiState(
            shorts = shorts,
            videos = videos,
            playlists = mergedPlaylists,
            offlineCustomPlaylists = customOfflinePlaylists,
            audioTracks = audio,
            downloadedVideoUrls = videoUrlSet,
            downloadedPlaylistUrls = playlistUrlSet,
            activeDownloadCount = activeItems + activePlaylists,
            storageMode = storageInfo.first,
            customFolderName = storageInfo.second
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = DownloadUiState(
            storageMode = DownloadPreferences.getStorageMode(appContext),
            customFolderName = DownloadPreferences.getCustomFolderLabel(appContext)
        )
    )

    fun observePlaylistItems(playlistUrl: String): Flow<List<DownloadedItemEntity>> =
        repository.getPlaylistItems(playlistUrl)

    fun openDownloadDialog(target: DownloadTarget) {
        when (target) {
            is DownloadTarget.Playlist -> {
                _dialogState.value = DownloadConfigSheetState(
                    target = target,
                    isLoadingOptions = false,
                    inspected = null
                )
            }
            is DownloadTarget.SingleVideo -> {
                _dialogState.value = DownloadConfigSheetState(
                    target = target,
                    isLoadingOptions = true,
                    inspected = null
                )
                viewModelScope.launch {
                    try {
                        val inspected = manager.inspectSingleVideo(target)
                        if (_dialogState.value?.target == target) {
                            _dialogState.value = DownloadConfigSheetState(
                                target = target,
                                isLoadingOptions = false,
                                inspected = inspected
                            )
                        }
                    } catch (e: Exception) {
                        if (_dialogState.value?.target == target) {
                            _dialogState.value = DownloadConfigSheetState(
                                target = target,
                                isLoadingOptions = false,
                                error = e.message ?: "Impossibile analizzare i flussi di questo contenuto"
                            )
                        }
                    }
                }
            }
        }
    }

    fun dismissDownloadDialog() {
        _dialogState.value = null
    }

    fun openOfflinePlaylistPicker(item: DownloadedItemEntity) {
        if (item.downloadId.isBlank() || item.status != DownloadStatus.COMPLETED) return
        _offlinePickerTarget.value = item
    }

    fun openOfflinePlaylistPickerByDownloadId(downloadId: String) {
        if (downloadId.isBlank()) return
        viewModelScope.launch {
            val item = withContext(Dispatchers.IO) { repository.getByDownloadId(downloadId) }
            if (item != null && item.status == DownloadStatus.COMPLETED) {
                _offlinePickerTarget.value = item
            }
        }
    }

    fun dismissOfflinePlaylistPicker() {
        _offlinePickerTarget.value = null
    }

    fun createOfflineCustomPlaylistAndAdd(title: String) {
        val target = _offlinePickerTarget.value ?: return
        viewModelScope.launch {
            repository.createOfflineCustomPlaylistWithItem(title, target)
        }
    }

    fun toggleTargetInOfflineCustomPlaylist(playlistId: String) {
        val target = _offlinePickerTarget.value ?: return
        viewModelScope.launch {
            repository.toggleItemInOfflineCustomPlaylist(playlistId, target)
        }
    }

    fun removeItemFromOfflineCustomPlaylist(playlistId: String, downloadId: String) {
        viewModelScope.launch {
            repository.removeItemFromOfflineCustomPlaylist(playlistId, downloadId)
        }
    }

    fun renameOfflineCustomPlaylist(playlistId: String, newTitle: String) {
        viewModelScope.launch {
            repository.renameOfflineCustomPlaylist(playlistId, newTitle)
        }
    }

    fun startSingleDownload(
        target: DownloadTarget.SingleVideo,
        includeVideo: Boolean,
        selectedVideo: DownloadVideoOption?,
        selectedAudio: DownloadAudioOption?,
        selectedDubbing: DubbingOption?
    ) {
        manager.enqueueSingleDownload(
            target = target,
            includeVideo = includeVideo,
            selectedVideo = selectedVideo,
            selectedAudio = selectedAudio,
            selectedDubbing = selectedDubbing
        )
        _dialogState.value = null
    }

    fun startPlaylistDownload(
        target: DownloadTarget.Playlist,
        includeVideo: Boolean,
        targetMaxHeight: Int,
        targetVideoLabel: String,
        targetAudioQualityTier: String,
        targetAudioLabel: String,
        preferredDubbing: DubbingOption
    ) {
        manager.enqueuePlaylistDownload(
            target = target,
            includeVideo = includeVideo,
            targetMaxHeight = targetMaxHeight,
            targetVideoLabel = targetVideoLabel,
            targetAudioQualityTier = targetAudioQualityTier,
            targetAudioLabel = targetAudioLabel,
            preferredDubbing = preferredDubbing
        )
        _dialogState.value = null
    }

    fun deleteStandaloneItem(downloadId: String) {
        viewModelScope.launch(Dispatchers.IO) {
            dao.deleteOfflineCustomPlaylistMembershipsForItem(downloadId)
        }
        manager.deleteStandaloneItem(downloadId)
    }

    fun deletePlaylist(playlistUrl: String) {
        if (playlistUrl.startsWith(com.example.data.OFFLINE_CUSTOM_PLAYLIST_PREFIX)) {
            viewModelScope.launch {
                repository.deletePlaylist(playlistUrl)
            }
            return
        }
        manager.deletePlaylist(playlistUrl)
    }

    fun setInternalStorage() {
        DownloadPreferences.setInternalStorage(appContext)
        storageTick.value++
    }

    fun setCustomFolderUri(uri: Uri) {
        DownloadPreferences.setCustomFolderUri(appContext, uri)
        storageTick.value++
    }
}

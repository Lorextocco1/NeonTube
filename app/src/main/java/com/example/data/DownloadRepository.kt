package com.example.data

import android.content.Context
import com.example.downloads.DownloadStorageWriter
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class DownloadRepository(
    private val dao: DownloadDao,
    private val context: Context
) {
    val standaloneShorts: Flow<List<DownloadedItemEntity>> = dao.getStandaloneShorts()
    val standaloneVideos: Flow<List<DownloadedItemEntity>> = dao.getStandaloneVideos()
    val standaloneAudio: Flow<List<DownloadedItemEntity>> = dao.getStandaloneAudio()
    val downloadedPlaylists: Flow<List<DownloadedPlaylistEntity>> = dao.getDownloadedPlaylists()
    val offlineCustomPlaylists: Flow<List<OfflineCustomPlaylistSummary>> = dao.getOfflineCustomPlaylistSummaries()
    val standaloneCompletedVideoUrls: Flow<List<String>> = dao.getStandaloneCompletedVideoUrls()
    val completedPlaylistUrls: Flow<List<String>> = dao.getCompletedPlaylistUrls()

    fun getPlaylistItems(playlistUrl: String): Flow<List<DownloadedItemEntity>> =
        if (playlistUrl.startsWith(OFFLINE_CUSTOM_PLAYLIST_PREFIX)) {
            dao.getOfflineCustomPlaylistItems(playlistUrl)
        } else {
            dao.getPlaylistItemsFlow(playlistUrl)
        }

    fun observeOfflineCustomPlaylistIdsForItem(downloadId: String): Flow<Set<String>> =
        dao.getOfflineCustomPlaylistIdsForItem(downloadId).map { it.toSet() }

    suspend fun getByDownloadId(downloadId: String): DownloadedItemEntity? =
        dao.getByDownloadId(downloadId)

    suspend fun getLatestCompletedByVideoUrl(videoUrl: String): DownloadedItemEntity? =
        dao.getLatestCompletedByVideoUrl(videoUrl)

    suspend fun createOfflineCustomPlaylistWithItem(title: String, item: DownloadedItemEntity): String? {
        val cleanTitle = title.trim()
        if (cleanTitle.isBlank() || item.downloadId.isBlank()) return null
        val now = System.currentTimeMillis()
        val playlistId = "$OFFLINE_CUSTOM_PLAYLIST_PREFIX${java.util.UUID.randomUUID()}"
        dao.upsertOfflineCustomPlaylist(
            OfflineCustomPlaylistEntity(
                playlistId = playlistId,
                title = cleanTitle,
                thumbnailUri = item.thumbnailUri,
                createdAt = now,
                updatedAt = now
            )
        )
        dao.upsertOfflineCustomPlaylistItem(
            OfflineCustomPlaylistItemEntity(
                playlistId = playlistId,
                downloadId = item.downloadId,
                orderIndex = 0,
                addedAt = now
            )
        )
        return playlistId
    }

    suspend fun toggleItemInOfflineCustomPlaylist(playlistId: String, item: DownloadedItemEntity): Boolean {
        if (playlistId.isBlank() || item.downloadId.isBlank()) return false
        val exists = dao.isItemInOfflineCustomPlaylist(playlistId, item.downloadId)
        val now = System.currentTimeMillis()
        return if (exists) {
            dao.deleteOfflineCustomPlaylistItem(playlistId, item.downloadId)
            val fallbackThumb = dao.getFirstOfflineCustomPlaylistThumbnail(playlistId)
            dao.updateOfflineCustomPlaylistThumbnail(playlistId, fallbackThumb, now)
            false
        } else {
            val nextOrder = (dao.getMaxOfflineCustomPlaylistOrderIndex(playlistId) ?: -1) + 1
            dao.upsertOfflineCustomPlaylistItem(
                OfflineCustomPlaylistItemEntity(
                    playlistId = playlistId,
                    downloadId = item.downloadId,
                    orderIndex = nextOrder,
                    addedAt = now
                )
            )
            val currentThumb = dao.getFirstOfflineCustomPlaylistThumbnail(playlistId) ?: item.thumbnailUri
            dao.updateOfflineCustomPlaylistThumbnail(playlistId, currentThumb, now)
            true
        }
    }

    suspend fun removeItemFromOfflineCustomPlaylist(playlistId: String, downloadId: String) {
        dao.deleteOfflineCustomPlaylistItem(playlistId, downloadId)
        val fallbackThumb = dao.getFirstOfflineCustomPlaylistThumbnail(playlistId)
        dao.updateOfflineCustomPlaylistThumbnail(playlistId, fallbackThumb, System.currentTimeMillis())
    }

    suspend fun renameOfflineCustomPlaylist(playlistId: String, newTitle: String) {
        val clean = newTitle.trim()
        if (clean.isNotBlank()) {
            dao.renameOfflineCustomPlaylist(playlistId, clean, System.currentTimeMillis())
        }
    }

    suspend fun deleteStandaloneItem(downloadId: String) {
        dao.deleteOfflineCustomPlaylistMembershipsForItem(downloadId)
        val item = dao.getByDownloadId(downloadId)
        if (item != null) {
            DownloadStorageWriter.deleteUriQuietly(context, item.videoUri)
            DownloadStorageWriter.deleteUriQuietly(context, item.audioUri)
            DownloadStorageWriter.deleteUriQuietly(context, item.thumbnailUri)
            DownloadStorageWriter.deleteUriQuietly(context, item.avatarUri)
        }
        dao.deleteItemById(downloadId)
    }

    suspend fun deletePlaylist(playlistUrl: String) {
        if (playlistUrl.startsWith(OFFLINE_CUSTOM_PLAYLIST_PREFIX)) {
            dao.deleteAllItemsForOfflineCustomPlaylist(playlistUrl)
            dao.deleteOfflineCustomPlaylist(playlistUrl)
            return
        }
        val items = dao.getPlaylistItemsOnce(playlistUrl)
        items.forEach { item ->
            dao.deleteOfflineCustomPlaylistMembershipsForItem(item.downloadId)
            DownloadStorageWriter.deleteUriQuietly(context, item.videoUri)
            DownloadStorageWriter.deleteUriQuietly(context, item.audioUri)
            DownloadStorageWriter.deleteUriQuietly(context, item.thumbnailUri)
            DownloadStorageWriter.deleteUriQuietly(context, item.avatarUri)
        }
        dao.deleteItemsForPlaylist(playlistUrl)
        dao.deletePlaylistByUrl(playlistUrl)
    }
}

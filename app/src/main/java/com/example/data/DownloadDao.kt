package com.example.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface DownloadDao {

    @Query("SELECT * FROM downloaded_items WHERE playlistId IS NULL AND isShort = 1 AND isAudioOnly = 0 ORDER BY createdAt DESC")
    fun getStandaloneShorts(): Flow<List<DownloadedItemEntity>>

    @Query("SELECT * FROM downloaded_items WHERE playlistId IS NULL AND isShort = 0 AND isAudioOnly = 0 ORDER BY createdAt DESC")
    fun getStandaloneVideos(): Flow<List<DownloadedItemEntity>>

    @Query("SELECT * FROM downloaded_items WHERE playlistId IS NULL AND isAudioOnly = 1 ORDER BY createdAt DESC")
    fun getStandaloneAudio(): Flow<List<DownloadedItemEntity>>

    @Query("SELECT * FROM downloaded_playlists ORDER BY createdAt DESC")
    fun getDownloadedPlaylists(): Flow<List<DownloadedPlaylistEntity>>

    @Query("SELECT * FROM downloaded_items WHERE playlistId = :playlistUrl ORDER BY playlistOrderIndex ASC, createdAt ASC")
    fun getPlaylistItemsFlow(playlistUrl: String): Flow<List<DownloadedItemEntity>>

    @Query("SELECT * FROM downloaded_items WHERE playlistId = :playlistUrl ORDER BY playlistOrderIndex ASC, createdAt ASC")
    suspend fun getPlaylistItemsOnce(playlistUrl: String): List<DownloadedItemEntity>

    @Query("SELECT * FROM downloaded_items WHERE downloadId = :downloadId LIMIT 1")
    suspend fun getByDownloadId(downloadId: String): DownloadedItemEntity?

    @Query("SELECT * FROM downloaded_items WHERE videoUrl = :videoUrl AND status = 'COMPLETED' ORDER BY CASE WHEN playlistId IS NULL THEN 0 ELSE 1 END, createdAt DESC LIMIT 1")
    suspend fun getLatestCompletedByVideoUrl(videoUrl: String): DownloadedItemEntity?

    @Query("SELECT videoUrl FROM downloaded_items WHERE playlistId IS NULL AND status = 'COMPLETED'")
    fun getStandaloneCompletedVideoUrls(): Flow<List<String>>

    @Query("SELECT playlistUrl FROM downloaded_playlists WHERE status = 'COMPLETED'")
    fun getCompletedPlaylistUrls(): Flow<List<String>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertItem(item: DownloadedItemEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertPlaylist(playlist: DownloadedPlaylistEntity)

    @Query("UPDATE downloaded_items SET status = :status, progress = :progress, bytesDownloaded = :bytesDownloaded, totalBytes = :totalBytes, errorMessage = :errorMessage WHERE downloadId = :downloadId")
    suspend fun updateItemProgress(
        downloadId: String,
        status: String,
        progress: Float,
        bytesDownloaded: Long,
        totalBytes: Long,
        errorMessage: String? = null
    )

    @Query("UPDATE downloaded_playlists SET status = :status, totalCount = :totalCount, completedCount = :completedCount, progress = :progress, thumbnailUri = COALESCE(:thumbnailUri, thumbnailUri), avatarUri = COALESCE(:avatarUri, avatarUri), errorMessage = :errorMessage WHERE playlistUrl = :playlistUrl")
    suspend fun updatePlaylistProgress(
        playlistUrl: String,
        status: String,
        totalCount: Int,
        completedCount: Int,
        progress: Float,
        thumbnailUri: String? = null,
        avatarUri: String? = null,
        errorMessage: String? = null
    )

    @Query("DELETE FROM downloaded_items WHERE downloadId = :downloadId")
    suspend fun deleteItemById(downloadId: String)

    @Query("DELETE FROM downloaded_items WHERE playlistId = :playlistUrl")
    suspend fun deleteItemsForPlaylist(playlistUrl: String)

    @Query("DELETE FROM downloaded_playlists WHERE playlistUrl = :playlistUrl")
    suspend fun deletePlaylistByUrl(playlistUrl: String)

    // Offline Custom Playlists (isolated inside Contenuti Scaricati)
    @Query(
        """
        SELECT p.playlistId AS playlistId,
               p.title AS title,
               COALESCE(
                   NULLIF(p.thumbnailUri, ''),
                   (SELECT d2.thumbnailUri FROM offline_custom_playlist_items i2
                    INNER JOIN downloaded_items d2 ON i2.downloadId = d2.downloadId
                    WHERE i2.playlistId = p.playlistId AND d2.thumbnailUri IS NOT NULL AND d2.thumbnailUri != ''
                    ORDER BY i2.orderIndex ASC, i2.addedAt ASC LIMIT 1)
               ) AS thumbnailUri,
               COUNT(d.downloadId) AS itemCount,
               p.createdAt AS createdAt,
               p.updatedAt AS updatedAt
        FROM offline_custom_playlists p
        LEFT JOIN offline_custom_playlist_items i ON p.playlistId = i.playlistId
        LEFT JOIN downloaded_items d ON i.downloadId = d.downloadId
        GROUP BY p.playlistId
        ORDER BY p.updatedAt DESC, p.createdAt DESC
        """
    )
    fun getOfflineCustomPlaylistSummaries(): Flow<List<OfflineCustomPlaylistSummary>>

    @Query(
        """
        SELECT d.* FROM downloaded_items d
        INNER JOIN offline_custom_playlist_items i ON d.downloadId = i.downloadId
        WHERE i.playlistId = :playlistId
        ORDER BY i.orderIndex ASC, i.addedAt ASC
        """
    )
    fun getOfflineCustomPlaylistItems(playlistId: String): Flow<List<DownloadedItemEntity>>

    @Query("SELECT playlistId FROM offline_custom_playlist_items WHERE downloadId = :downloadId")
    fun getOfflineCustomPlaylistIdsForItem(downloadId: String): Flow<List<String>>

    @Query("SELECT EXISTS(SELECT 1 FROM offline_custom_playlist_items WHERE playlistId = :playlistId AND downloadId = :downloadId)")
    suspend fun isItemInOfflineCustomPlaylist(playlistId: String, downloadId: String): Boolean

    @Query("SELECT MAX(orderIndex) FROM offline_custom_playlist_items WHERE playlistId = :playlistId")
    suspend fun getMaxOfflineCustomPlaylistOrderIndex(playlistId: String): Int?

    @Query(
        """
        SELECT d.thumbnailUri FROM offline_custom_playlist_items i
        INNER JOIN downloaded_items d ON i.downloadId = d.downloadId
        WHERE i.playlistId = :playlistId AND d.thumbnailUri IS NOT NULL AND d.thumbnailUri != ''
        ORDER BY i.orderIndex ASC, i.addedAt ASC LIMIT 1
        """
    )
    suspend fun getFirstOfflineCustomPlaylistThumbnail(playlistId: String): String?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertOfflineCustomPlaylist(playlist: OfflineCustomPlaylistEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertOfflineCustomPlaylistItem(item: OfflineCustomPlaylistItemEntity)

    @Query("DELETE FROM offline_custom_playlist_items WHERE playlistId = :playlistId AND downloadId = :downloadId")
    suspend fun deleteOfflineCustomPlaylistItem(playlistId: String, downloadId: String)

    @Query("DELETE FROM offline_custom_playlist_items WHERE downloadId = :downloadId")
    suspend fun deleteOfflineCustomPlaylistMembershipsForItem(downloadId: String)

    @Query("DELETE FROM offline_custom_playlist_items WHERE playlistId = :playlistId")
    suspend fun deleteAllItemsForOfflineCustomPlaylist(playlistId: String)

    @Query("DELETE FROM offline_custom_playlists WHERE playlistId = :playlistId")
    suspend fun deleteOfflineCustomPlaylist(playlistId: String)

    @Query("UPDATE offline_custom_playlists SET title = :title, updatedAt = :updatedAt WHERE playlistId = :playlistId")
    suspend fun renameOfflineCustomPlaylist(playlistId: String, title: String, updatedAt: Long)

    @Query("UPDATE offline_custom_playlists SET thumbnailUri = :thumbnailUri, updatedAt = :updatedAt WHERE playlistId = :playlistId")
    suspend fun updateOfflineCustomPlaylistThumbnail(playlistId: String, thumbnailUri: String?, updatedAt: Long)
}

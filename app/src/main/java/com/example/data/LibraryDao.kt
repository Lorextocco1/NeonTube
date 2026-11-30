package com.example.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface LibraryDao {
    // Watch History (ordered by most recently watched)
    @Query("SELECT * FROM watch_history ORDER BY watchedAt DESC")
    fun getWatchHistory(): Flow<List<WatchHistoryItem>>

    @Query("SELECT * FROM watch_history WHERE videoUrl LIKE 'http%' ORDER BY watchedAt DESC LIMIT :limit")
    suspend fun getRecentWatchHistoryOnce(limit: Int = 8): List<WatchHistoryItem>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertWatchHistory(item: WatchHistoryItem)

    @Query("DELETE FROM watch_history WHERE videoUrl = :videoUrl")
    suspend fun deleteWatchHistoryItem(videoUrl: String)

    @Query("DELETE FROM watch_history")
    suspend fun clearWatchHistory()

    // Watch Later (ordered by last added)
    @Query("SELECT * FROM watch_later ORDER BY savedAt DESC")
    fun getWatchLater(): Flow<List<WatchLaterItem>>

    @Query("SELECT * FROM watch_later WHERE videoUrl LIKE 'http%' ORDER BY savedAt DESC LIMIT :limit")
    suspend fun getRecentWatchLaterOnce(limit: Int = 6): List<WatchLaterItem>

    @Query("SELECT videoUrl FROM watch_later")
    fun getWatchLaterUrls(): Flow<List<String>>

    @Query("SELECT EXISTS(SELECT 1 FROM watch_later WHERE videoUrl = :videoUrl)")
    suspend fun isInWatchLater(videoUrl: String): Boolean

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertWatchLater(item: WatchLaterItem)

    @Query("DELETE FROM watch_later WHERE videoUrl = :videoUrl")
    suspend fun deleteWatchLater(videoUrl: String)

    // Saved Playlists (ordered by last added)
    @Query("SELECT * FROM saved_playlists ORDER BY savedAt DESC")
    fun getSavedPlaylists(): Flow<List<SavedPlaylistItem>>

    @Query("SELECT playlistUrl FROM saved_playlists")
    fun getSavedPlaylistUrls(): Flow<List<String>>

    @Query("SELECT EXISTS(SELECT 1 FROM saved_playlists WHERE playlistUrl = :playlistUrl)")
    suspend fun isPlaylistSaved(playlistUrl: String): Boolean

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSavedPlaylist(item: SavedPlaylistItem)

    @Query("DELETE FROM saved_playlists WHERE playlistUrl = :playlistUrl")
    suspend fun deleteSavedPlaylist(playlistUrl: String)

    @Query("SELECT avatarUrl FROM watch_history WHERE videoUrl = :videoUrl LIMIT 1")
    suspend fun getWatchHistoryAvatar(videoUrl: String): String?

    @Query("SELECT watchedAt FROM watch_history WHERE videoUrl = :videoUrl LIMIT 1")
    suspend fun getWatchHistoryTimestamp(videoUrl: String): Long?

    @Query("SELECT avatarUrl FROM watch_later WHERE videoUrl = :videoUrl LIMIT 1")
    suspend fun getWatchLaterAvatar(videoUrl: String): String?

    @Query("SELECT avatarUrl FROM saved_playlists WHERE playlistUrl = :playlistUrl LIMIT 1")
    suspend fun getSavedPlaylistAvatar(playlistUrl: String): String?

    @Query("UPDATE watch_history SET avatarUrl = :avatarUrl, channelUrl = CASE WHEN channelUrl = '' THEN :channelUrl ELSE channelUrl END WHERE videoUrl = :videoUrl")
    suspend fun updateWatchHistoryChannelMeta(videoUrl: String, avatarUrl: String, channelUrl: String)

    @Query("UPDATE watch_later SET avatarUrl = :avatarUrl, channelUrl = CASE WHEN channelUrl = '' THEN :channelUrl ELSE channelUrl END WHERE videoUrl = :videoUrl")
    suspend fun updateWatchLaterChannelMeta(videoUrl: String, avatarUrl: String, channelUrl: String)

    @Query("UPDATE saved_playlists SET avatarUrl = :avatarUrl, channelUrl = CASE WHEN channelUrl = '' THEN :channelUrl ELSE channelUrl END WHERE playlistUrl = :playlistUrl")
    suspend fun updateSavedPlaylistChannelMeta(playlistUrl: String, avatarUrl: String, channelUrl: String)

    // Custom User Playlists
    @Query(
        """
        SELECT p.playlistId AS playlistId,
               p.title AS title,
               COALESCE(
                   NULLIF(p.thumbnailUrl, ''),
                   (SELECT i2.thumbnailUrl FROM custom_playlist_items i2
                    WHERE i2.playlistId = p.playlistId AND i2.thumbnailUrl != ''
                    ORDER BY i2.orderIndex ASC, i2.addedAt ASC LIMIT 1),
                   ''
               ) AS thumbnailUrl,
               p.youtubePlaylistId AS youtubePlaylistId,
               COUNT(i.videoUrl) AS itemCount,
               p.createdAt AS createdAt,
               p.updatedAt AS updatedAt
        FROM custom_playlists p
        LEFT JOIN custom_playlist_items i ON p.playlistId = i.playlistId
        GROUP BY p.playlistId
        ORDER BY p.updatedAt DESC, p.createdAt DESC
        """
    )
    fun getCustomPlaylistSummaries(): Flow<List<CustomPlaylistSummary>>

    @Query(
        """
        SELECT p.playlistId AS playlistId,
               p.title AS title,
               COALESCE(
                   NULLIF(p.thumbnailUrl, ''),
                   (SELECT i2.thumbnailUrl FROM custom_playlist_items i2
                    WHERE i2.playlistId = p.playlistId AND i2.thumbnailUrl != ''
                    ORDER BY i2.orderIndex ASC, i2.addedAt ASC LIMIT 1),
                   ''
               ) AS thumbnailUrl,
               p.youtubePlaylistId AS youtubePlaylistId,
               COUNT(i.videoUrl) AS itemCount,
               p.createdAt AS createdAt,
               p.updatedAt AS updatedAt
        FROM custom_playlists p
        LEFT JOIN custom_playlist_items i ON p.playlistId = i.playlistId
        WHERE p.playlistId = :playlistId
        GROUP BY p.playlistId
        """
    )
    fun observeCustomPlaylistSummary(playlistId: String): Flow<CustomPlaylistSummary?>

    @Query("SELECT * FROM custom_playlist_items WHERE playlistId = :playlistId ORDER BY orderIndex ASC, addedAt ASC")
    fun getCustomPlaylistItems(playlistId: String): Flow<List<CustomPlaylistItemEntity>>

    @Query("SELECT playlistId FROM custom_playlist_items WHERE videoUrl = :videoUrl")
    fun getCustomPlaylistIdsForVideo(videoUrl: String): Flow<List<String>>

    @Query("SELECT EXISTS(SELECT 1 FROM custom_playlist_items WHERE playlistId = :playlistId AND videoUrl = :videoUrl)")
    suspend fun isVideoInCustomPlaylist(playlistId: String, videoUrl: String): Boolean

    @Query("SELECT MAX(orderIndex) FROM custom_playlist_items WHERE playlistId = :playlistId")
    suspend fun getMaxCustomPlaylistOrderIndex(playlistId: String): Int?

    @Query("SELECT thumbnailUrl FROM custom_playlist_items WHERE playlistId = :playlistId AND thumbnailUrl != '' ORDER BY orderIndex ASC, addedAt ASC LIMIT 1")
    suspend fun getFirstCustomPlaylistThumbnail(playlistId: String): String?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCustomPlaylist(playlist: CustomPlaylistEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCustomPlaylistItem(item: CustomPlaylistItemEntity)

    @Query("DELETE FROM custom_playlist_items WHERE playlistId = :playlistId AND videoUrl = :videoUrl")
    suspend fun deleteCustomPlaylistItem(playlistId: String, videoUrl: String)

    @Query("DELETE FROM custom_playlist_items WHERE playlistId = :playlistId")
    suspend fun deleteAllItemsForCustomPlaylist(playlistId: String)

    @Query("DELETE FROM custom_playlists WHERE playlistId = :playlistId")
    suspend fun deleteCustomPlaylist(playlistId: String)

    @Query("UPDATE custom_playlists SET title = :title, updatedAt = :updatedAt WHERE playlistId = :playlistId")
    suspend fun renameCustomPlaylist(playlistId: String, title: String, updatedAt: Long)

    @Query("UPDATE custom_playlists SET thumbnailUrl = :thumbnailUrl, updatedAt = :updatedAt WHERE playlistId = :playlistId")
    suspend fun updateCustomPlaylistThumbnail(playlistId: String, thumbnailUrl: String, updatedAt: Long)

    @Query("SELECT * FROM custom_playlists WHERE playlistId = :playlistId LIMIT 1")
    suspend fun getCustomPlaylistEntity(playlistId: String): CustomPlaylistEntity?

    @Query("SELECT youtubePlaylistId FROM custom_playlists WHERE playlistId = :playlistId LIMIT 1")
    suspend fun getCustomPlaylistYoutubeId(playlistId: String): String?

    @Query("UPDATE custom_playlists SET youtubePlaylistId = :youtubePlaylistId WHERE playlistId = :playlistId")
    suspend fun setCustomPlaylistYoutubeId(playlistId: String, youtubePlaylistId: String)

    @Query("SELECT * FROM custom_playlists WHERE youtubePlaylistId = ''")
    suspend fun getUnsyncedCustomPlaylists(): List<CustomPlaylistEntity>

    @Query("SELECT * FROM custom_playlist_items WHERE playlistId = :playlistId ORDER BY orderIndex ASC, addedAt ASC")
    suspend fun getCustomPlaylistItemsOnce(playlistId: String): List<CustomPlaylistItemEntity>
}

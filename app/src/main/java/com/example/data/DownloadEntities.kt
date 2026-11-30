package com.example.data

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.example.VideoMock
import com.example.downloads.DownloadStatus

@Entity(tableName = "downloaded_items")
data class DownloadedItemEntity(
    @PrimaryKey val downloadId: String,
    val videoUrl: String,
    val playlistId: String? = null,
    val playlistOrderIndex: Int = 0,
    val title: String,
    val author: String,
    val channelUrl: String = "",
    val subscriberCount: Long = 0L,
    val viewCount: Long = 0L,
    val likeCount: Long = 0L,
    val duration: String = "",
    val uploadDate: String = "",
    val uploadTime: String = "",
    val description: String = "",
    val tagsJson: String = "[]",
    val isShort: Boolean = false,
    val isAudioOnly: Boolean = false,
    val videoQualityLabel: String = "",
    val audioQualityLabel: String = "",
    val dubbingLabel: String = "",
    val videoUri: String? = null,
    val audioUri: String? = null,
    val thumbnailUri: String? = null,
    val avatarUri: String? = null,
    val commentsJson: String = "[]",
    val subtitlesJson: String = "[]",
    val status: String,
    val progress: Float = 0f,
    val bytesDownloaded: Long = 0L,
    val totalBytes: Long = 0L,
    val errorMessage: String? = null,
    val createdAt: Long = System.currentTimeMillis()
) {
    fun toOfflineVideoMock(playlistQueueKey: String? = null): VideoMock {
        val offlineId = "offline://$downloadId"
        return VideoMock(
            id = offlineId,
            title = title,
            author = author,
            views = if (viewCount > 0L) "${com.example.utils.FormatUtils.formatNumber(viewCount)} visualizzazioni" else "Offline",
            duration = duration,
            thumbnailUrl = thumbnailUri ?: "",
            avatarUrl = avatarUri ?: "",
            isPlaylist = false,
            isMusic = isAudioOnly,
            isShort = isShort && !isAudioOnly,
            channelUrl = channelUrl
        )
    }

    companion object {
        fun buildDownloadId(videoUrl: String, playlistId: String?, orderIndex: Int = 0): String {
            return if (playlistId.isNullOrBlank()) {
                "single|$videoUrl"
            } else {
                "pl|$playlistId|$orderIndex|$videoUrl"
            }
        }
    }
}

@Entity(tableName = "downloaded_playlists")
data class DownloadedPlaylistEntity(
    @PrimaryKey val playlistUrl: String,
    val title: String,
    val author: String,
    val channelUrl: String = "",
    val thumbnailUri: String? = null,
    val avatarUri: String? = null,
    val totalCount: Int = 0,
    val completedCount: Int = 0,
    val isAudioOnly: Boolean = false,
    val targetVideoQuality: String = "",
    val targetAudioQuality: String = "",
    val preferredDubbing: String = "",
    val status: String,
    val progress: Float = 0f,
    val errorMessage: String? = null,
    val createdAt: Long = System.currentTimeMillis()
)

const val OFFLINE_CUSTOM_PLAYLIST_PREFIX = "offline_pl://"

@Entity(tableName = "offline_custom_playlists")
data class OfflineCustomPlaylistEntity(
    @PrimaryKey val playlistId: String,
    val title: String,
    val thumbnailUri: String? = null,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "offline_custom_playlist_items",
    primaryKeys = ["playlistId", "downloadId"],
    indices = [
        Index(value = ["playlistId"]),
        Index(value = ["downloadId"])
    ]
)
data class OfflineCustomPlaylistItemEntity(
    val playlistId: String,
    val downloadId: String,
    val orderIndex: Int = 0,
    val addedAt: Long = System.currentTimeMillis()
)

data class OfflineCustomPlaylistSummary(
    val playlistId: String,
    val title: String,
    val thumbnailUri: String?,
    val itemCount: Int,
    val createdAt: Long,
    val updatedAt: Long
) {
    fun toDownloadedPlaylistEntity(): DownloadedPlaylistEntity = DownloadedPlaylistEntity(
        playlistUrl = playlistId,
        title = title,
        author = "Playlist offline",
        channelUrl = "",
        thumbnailUri = thumbnailUri?.takeIf { it.isNotBlank() },
        avatarUri = null,
        totalCount = itemCount,
        completedCount = itemCount,
        isAudioOnly = false,
        targetVideoQuality = "Offline",
        targetAudioQuality = "",
        preferredDubbing = if (itemCount == 1) "1 elemento" else "$itemCount elementi",
        status = DownloadStatus.COMPLETED,
        progress = 1f,
        errorMessage = null,
        createdAt = updatedAt
    )
}

package com.example.data

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.example.VideoMock

@Entity(tableName = "watch_history")
data class WatchHistoryItem(
    @PrimaryKey val videoUrl: String,
    val title: String,
    val author: String,
    val views: String = "",
    val duration: String = "",
    val thumbnailUrl: String = "",
    val avatarUrl: String = "",
    val channelUrl: String = "",
    val isShort: Boolean = false,
    val isMusic: Boolean = false,
    val watchedAt: Long = System.currentTimeMillis()
) {
    fun toVideoMock(): VideoMock = VideoMock(
        id = videoUrl,
        title = title,
        author = author,
        views = views,
        duration = duration,
        thumbnailUrl = thumbnailUrl,
        avatarUrl = avatarUrl,
        isPlaylist = false,
        isMusic = isMusic,
        isShort = isShort,
        channelUrl = channelUrl
    )
}

@Entity(tableName = "watch_later")
data class WatchLaterItem(
    @PrimaryKey val videoUrl: String,
    val title: String,
    val author: String,
    val views: String = "",
    val duration: String = "",
    val thumbnailUrl: String = "",
    val avatarUrl: String = "",
    val channelUrl: String = "",
    val isShort: Boolean = false,
    val isMusic: Boolean = false,
    val savedAt: Long = System.currentTimeMillis()
) {
    fun toVideoMock(): VideoMock = VideoMock(
        id = videoUrl,
        title = title,
        author = author,
        views = views,
        duration = duration,
        thumbnailUrl = thumbnailUrl,
        avatarUrl = avatarUrl,
        isPlaylist = false,
        isMusic = isMusic,
        isShort = isShort,
        channelUrl = channelUrl
    )
}

@Entity(tableName = "saved_playlists")
data class SavedPlaylistItem(
    @PrimaryKey val playlistUrl: String,
    val title: String,
    val author: String,
    val thumbnailUrl: String = "",
    val avatarUrl: String = "",
    val channelUrl: String = "",
    val videoCount: Long = 0L,
    val savedAt: Long = System.currentTimeMillis()
) {
    fun toVideoMock(): VideoMock = VideoMock(
        id = playlistUrl,
        title = title,
        author = author,
        views = if (videoCount > 0) "$videoCount video" else "Playlist",
        duration = "",
        thumbnailUrl = thumbnailUrl,
        avatarUrl = avatarUrl,
        isPlaylist = true,
        videoCount = videoCount,
        channelUrl = channelUrl
    )
}

const val LOCAL_CUSTOM_PLAYLIST_PREFIX = "local_pl://"

@Entity(tableName = "custom_playlists")
data class CustomPlaylistEntity(
    @PrimaryKey val playlistId: String,
    val title: String,
    val thumbnailUrl: String = "",
    val youtubePlaylistId: String = "",
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "custom_playlist_items",
    primaryKeys = ["playlistId", "videoUrl"],
    indices = [Index(value = ["playlistId"])]
)
data class CustomPlaylistItemEntity(
    val playlistId: String,
    val videoUrl: String,
    val title: String,
    val author: String,
    val views: String = "",
    val duration: String = "",
    val thumbnailUrl: String = "",
    val avatarUrl: String = "",
    val channelUrl: String = "",
    val isShort: Boolean = false,
    val isMusic: Boolean = false,
    val orderIndex: Int = 0,
    val addedAt: Long = System.currentTimeMillis()
) {
    fun toVideoMock(): VideoMock = VideoMock(
        id = videoUrl,
        title = title,
        author = author,
        views = views,
        duration = duration,
        thumbnailUrl = thumbnailUrl,
        avatarUrl = avatarUrl,
        isPlaylist = false,
        isMusic = isMusic,
        isShort = isShort,
        channelUrl = channelUrl
    )
}

data class CustomPlaylistSummary(
    val playlistId: String,
    val title: String,
    val thumbnailUrl: String,
    val youtubePlaylistId: String = "",
    val itemCount: Int,
    val createdAt: Long,
    val updatedAt: Long
) {
    fun toVideoMock(): VideoMock = VideoMock(
        id = playlistId,
        title = title,
        author = "Le tue playlist",
        views = if (itemCount == 1) "1 elemento" else "$itemCount elementi",
        duration = "",
        thumbnailUrl = thumbnailUrl,
        avatarUrl = "",
        isPlaylist = true,
        videoCount = itemCount.toLong(),
        channelUrl = ""
    )
}

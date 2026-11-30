package com.example.data

import com.example.VideoMock
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class LibraryRepository(private val libraryDao: LibraryDao) {
    val watchHistory: Flow<List<WatchHistoryItem>> = libraryDao.getWatchHistory()
    val watchLater: Flow<List<WatchLaterItem>> = libraryDao.getWatchLater()
    val savedPlaylists: Flow<List<SavedPlaylistItem>> = libraryDao.getSavedPlaylists()

    val watchLaterIds: Flow<Set<String>> = libraryDao.getWatchLaterUrls().map { it.toSet() }
    val savedPlaylistIds: Flow<Set<String>> = libraryDao.getSavedPlaylistUrls().map { it.toSet() }

    suspend fun recordWatchHistory(video: VideoMock) {
        if (video.id.isBlank() || video.isPlaylist) return
        val resolvedAvatar = ChannelAvatarResolver.normalizeUrl(video.avatarUrl)
            .ifBlank { ChannelAvatarResolver.lookupCached(video.channelUrl, video.author) }
            .ifBlank { libraryDao.getWatchHistoryAvatar(video.id).orEmpty() }
        if (resolvedAvatar.isNotBlank()) {
            ChannelAvatarResolver.cacheKnown(video.channelUrl, video.author, resolvedAvatar)
        }
        libraryDao.insertWatchHistory(
            WatchHistoryItem(
                videoUrl = video.id,
                title = video.title.ifBlank { "Video" },
                author = video.author.ifBlank { "Canale" },
                views = video.views,
                duration = video.duration,
                thumbnailUrl = video.thumbnailUrl,
                avatarUrl = resolvedAvatar,
                channelUrl = video.channelUrl,
                isShort = video.isShort,
                isMusic = video.isMusic,
                watchedAt = System.currentTimeMillis()
            )
        )
    }

    suspend fun toggleWatchLater(video: VideoMock): Boolean {
        if (video.id.isBlank() || video.isPlaylist) return false
        val exists = libraryDao.isInWatchLater(video.id)
        return if (exists) {
            libraryDao.deleteWatchLater(video.id)
            false
        } else {
            val resolvedAvatar = ChannelAvatarResolver.normalizeUrl(video.avatarUrl)
                .ifBlank { ChannelAvatarResolver.lookupCached(video.channelUrl, video.author) }
            if (resolvedAvatar.isNotBlank()) {
                ChannelAvatarResolver.cacheKnown(video.channelUrl, video.author, resolvedAvatar)
            }
            libraryDao.insertWatchLater(
                WatchLaterItem(
                    videoUrl = video.id,
                    title = video.title.ifBlank { "Video" },
                    author = video.author.ifBlank { "Canale" },
                    views = video.views,
                    duration = video.duration,
                    thumbnailUrl = video.thumbnailUrl,
                    avatarUrl = resolvedAvatar,
                    channelUrl = video.channelUrl,
                    isShort = video.isShort,
                    isMusic = video.isMusic,
                    savedAt = System.currentTimeMillis()
                )
            )
            true
        }
    }

    suspend fun toggleSavedPlaylist(playlist: VideoMock): Boolean {
        if (playlist.id.isBlank()) return false
        val exists = libraryDao.isPlaylistSaved(playlist.id)
        return if (exists) {
            libraryDao.deleteSavedPlaylist(playlist.id)
            false
        } else {
            val resolvedAvatar = ChannelAvatarResolver.normalizeUrl(playlist.avatarUrl)
                .ifBlank { ChannelAvatarResolver.lookupCached(playlist.channelUrl, playlist.author) }
            if (resolvedAvatar.isNotBlank()) {
                ChannelAvatarResolver.cacheKnown(playlist.channelUrl, playlist.author, resolvedAvatar)
            }
            libraryDao.insertSavedPlaylist(
                SavedPlaylistItem(
                    playlistUrl = playlist.id,
                    title = playlist.title.ifBlank { "Playlist" },
                    author = playlist.author.ifBlank { "Canale" },
                    thumbnailUrl = playlist.thumbnailUrl,
                    avatarUrl = resolvedAvatar,
                    channelUrl = playlist.channelUrl,
                    videoCount = playlist.videoCount,
                    savedAt = System.currentTimeMillis()
                )
            )
            true
        }
    }

    val customPlaylists: Flow<List<CustomPlaylistSummary>> = libraryDao.getCustomPlaylistSummaries()

    fun observeCustomPlaylistSummary(playlistId: String): Flow<CustomPlaylistSummary?> =
        libraryDao.observeCustomPlaylistSummary(playlistId)

    fun observeCustomPlaylistItems(playlistId: String): Flow<List<CustomPlaylistItemEntity>> =
        libraryDao.getCustomPlaylistItems(playlistId)

    fun observeCustomPlaylistIdsForVideo(videoUrl: String): Flow<Set<String>> =
        libraryDao.getCustomPlaylistIdsForVideo(videoUrl).map { it.toSet() }

    suspend fun createCustomPlaylistWithVideo(title: String, video: VideoMock): String? {
        val cleanTitle = title.trim()
        if (cleanTitle.isBlank() || video.id.isBlank() || video.isPlaylist || video.id.startsWith("offline://")) {
            return null
        }
        val now = System.currentTimeMillis()
        val playlistId = "$LOCAL_CUSTOM_PLAYLIST_PREFIX${java.util.UUID.randomUUID()}"
        val resolvedAvatar = resolveAndCacheAvatar(video)
        libraryDao.upsertCustomPlaylist(
            CustomPlaylistEntity(
                playlistId = playlistId,
                title = cleanTitle,
                thumbnailUrl = video.thumbnailUrl,
                createdAt = now,
                updatedAt = now
            )
        )
        libraryDao.upsertCustomPlaylistItem(
            CustomPlaylistItemEntity(
                playlistId = playlistId,
                videoUrl = video.id,
                title = video.title.ifBlank { "Video" },
                author = video.author.ifBlank { "Canale" },
                views = video.views,
                duration = video.duration,
                thumbnailUrl = video.thumbnailUrl,
                avatarUrl = resolvedAvatar,
                channelUrl = video.channelUrl,
                isShort = video.isShort,
                isMusic = video.isMusic,
                orderIndex = 0,
                addedAt = now
            )
        )
        return playlistId
    }

    suspend fun toggleVideoInCustomPlaylist(playlistId: String, video: VideoMock): Boolean {
        if (playlistId.isBlank() || video.id.isBlank() || video.isPlaylist || video.id.startsWith("offline://")) {
            return false
        }
        val exists = libraryDao.isVideoInCustomPlaylist(playlistId, video.id)
        val now = System.currentTimeMillis()
        return if (exists) {
            libraryDao.deleteCustomPlaylistItem(playlistId, video.id)
            val fallbackThumb = libraryDao.getFirstCustomPlaylistThumbnail(playlistId).orEmpty()
            libraryDao.updateCustomPlaylistThumbnail(playlistId, fallbackThumb, now)
            false
        } else {
            val nextOrder = (libraryDao.getMaxCustomPlaylistOrderIndex(playlistId) ?: -1) + 1
            val resolvedAvatar = resolveAndCacheAvatar(video)
            libraryDao.upsertCustomPlaylistItem(
                CustomPlaylistItemEntity(
                    playlistId = playlistId,
                    videoUrl = video.id,
                    title = video.title.ifBlank { "Video" },
                    author = video.author.ifBlank { "Canale" },
                    views = video.views,
                    duration = video.duration,
                    thumbnailUrl = video.thumbnailUrl,
                    avatarUrl = resolvedAvatar,
                    channelUrl = video.channelUrl,
                    isShort = video.isShort,
                    isMusic = video.isMusic,
                    orderIndex = nextOrder,
                    addedAt = now
                )
            )
            val currentThumb = libraryDao.getFirstCustomPlaylistThumbnail(playlistId).orEmpty()
            libraryDao.updateCustomPlaylistThumbnail(playlistId, currentThumb.ifBlank { video.thumbnailUrl }, now)
            true
        }
    }

    suspend fun removeVideoFromCustomPlaylist(playlistId: String, videoUrl: String) {
        libraryDao.deleteCustomPlaylistItem(playlistId, videoUrl)
        val fallbackThumb = libraryDao.getFirstCustomPlaylistThumbnail(playlistId).orEmpty()
        libraryDao.updateCustomPlaylistThumbnail(playlistId, fallbackThumb, System.currentTimeMillis())
    }

    suspend fun renameCustomPlaylist(playlistId: String, newTitle: String) {
        val clean = newTitle.trim()
        if (clean.isNotBlank()) {
            libraryDao.renameCustomPlaylist(playlistId, clean, System.currentTimeMillis())
        }
    }

    suspend fun getCustomPlaylistYoutubeId(playlistId: String): String? =
        libraryDao.getCustomPlaylistYoutubeId(playlistId)

    suspend fun deleteCustomPlaylist(playlistId: String) {
        libraryDao.deleteAllItemsForCustomPlaylist(playlistId)
        libraryDao.deleteCustomPlaylist(playlistId)
    }

    private suspend fun resolveAndCacheAvatar(video: VideoMock): String {
        val resolved = ChannelAvatarResolver.normalizeUrl(video.avatarUrl)
            .ifBlank { ChannelAvatarResolver.lookupCached(video.channelUrl, video.author) }
            .ifBlank { libraryDao.getWatchHistoryAvatar(video.id).orEmpty() }
            .ifBlank { libraryDao.getWatchLaterAvatar(video.id).orEmpty() }
        if (resolved.isNotBlank()) {
            ChannelAvatarResolver.cacheKnown(video.channelUrl, video.author, resolved)
        }
        return resolved
    }
}

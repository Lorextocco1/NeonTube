package com.example

import com.example.data.CustomPlaylistItemEntity
import com.example.data.CustomPlaylistSummary
import com.example.data.DownloadedItemEntity
import com.example.data.LOCAL_CUSTOM_PLAYLIST_PREFIX
import com.example.data.OFFLINE_CUSTOM_PLAYLIST_PREFIX
import com.example.data.OfflineCustomPlaylistSummary
import com.example.downloads.DownloadStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CustomPlaylistModelTest {

    @Test
    fun baseAndOfflineCustomPlaylistPrefixesRemainIsolated() {
        assertFalse(LOCAL_CUSTOM_PLAYLIST_PREFIX == OFFLINE_CUSTOM_PLAYLIST_PREFIX)
        assertTrue(LOCAL_CUSTOM_PLAYLIST_PREFIX.startsWith("local_pl://"))
        assertTrue(OFFLINE_CUSTOM_PLAYLIST_PREFIX.startsWith("offline_pl://"))
    }

    @Test
    fun customPlaylistSummary_mapsToPlaylistVideoMock() {
        val summary = CustomPlaylistSummary(
            playlistId = "${LOCAL_CUSTOM_PLAYLIST_PREFIX}abc123",
            title = "Preferiti Neon",
            thumbnailUrl = "https://img.example/cover.jpg",
            youtubePlaylistId = "PLxyz1234567890",
            itemCount = 4,
            createdAt = 100000L,
            updatedAt = 123456L
        )
        val mock = summary.toVideoMock()
        assertEquals(summary.playlistId, mock.id)
        assertEquals("Preferiti Neon", mock.title)
        assertTrue(mock.isPlaylist)
        assertEquals(4L, mock.videoCount)
        assertEquals("https://img.example/cover.jpg", mock.thumbnailUrl)
        assertEquals("4 elementi", mock.views)
        assertEquals("PLxyz1234567890", summary.youtubePlaylistId)
    }

    @Test
    fun customPlaylistEntity_defaultsYoutubePlaylistIdToEmpty() {
        val entity = com.example.data.CustomPlaylistEntity(
            playlistId = "${LOCAL_CUSTOM_PLAYLIST_PREFIX}local1",
            title = "Musica Live",
            thumbnailUrl = "https://img.example/1.jpg",
            createdAt = 10L,
            updatedAt = 20L
        )
        assertEquals("", entity.youtubePlaylistId)
    }

    @Test
    fun offlineCustomPlaylistSummary_mapsToDownloadedPlaylistEntity() {
        val summary = OfflineCustomPlaylistSummary(
            playlistId = "${OFFLINE_CUSTOM_PLAYLIST_PREFIX}off999",
            title = "Viaggio Aereo",
            thumbnailUri = "file:///storage/thumb.jpg",
            itemCount = 3,
            createdAt = 100L,
            updatedAt = 200L
        )
        val entity = summary.toDownloadedPlaylistEntity()
        assertEquals(summary.playlistId, entity.playlistUrl)
        assertEquals("Viaggio Aereo", entity.title)
        assertEquals("Playlist offline", entity.author)
        assertEquals(3, entity.totalCount)
        assertEquals(3, entity.completedCount)
        assertEquals(DownloadStatus.COMPLETED, entity.status)
    }

    @Test
    fun customPlaylistItemEntity_preservesShortAndVideoFlags() {
        val shortItem = CustomPlaylistItemEntity(
            playlistId = "${LOCAL_CUSTOM_PLAYLIST_PREFIX}1",
            videoUrl = "https://youtube.com/shorts/xyz",
            title = "Short test",
            author = "Creator",
            views = "1K",
            duration = "",
            thumbnailUrl = "thumb",
            avatarUrl = "avatar",
            channelUrl = "https://youtube.com/@creator",
            isShort = true,
            isMusic = false,
            addedAt = 500L
        )
        val mock = shortItem.toVideoMock()
        assertTrue(mock.isShort)
        assertFalse(mock.isPlaylist)
        assertEquals("https://youtube.com/shorts/xyz", mock.id)
    }

    @Test
    fun downloadedItemEntity_setsIsMusicOnlyForAudioOnlyTracks() {
        val fullVideoWithMusicTag = DownloadedItemEntity(
            downloadId = "single|https://youtube.com/watch?v=vid1",
            videoUrl = "https://youtube.com/watch?v=vid1",
            title = "Live Concert Video",
            author = "Band",
            tagsJson = "[\"music\",\"musica\",\"live\"]",
            isAudioOnly = false,
            status = DownloadStatus.COMPLETED
        )
        val audioOnlySong = DownloadedItemEntity(
            downloadId = "single|https://youtube.com/watch?v=aud1",
            videoUrl = "https://youtube.com/watch?v=aud1",
            title = "Studio Track",
            author = "Artist",
            tagsJson = "[]",
            isAudioOnly = true,
            status = DownloadStatus.COMPLETED
        )

        assertFalse(fullVideoWithMusicTag.toOfflineVideoMock().isMusic)
        assertTrue(audioOnlySong.toOfflineVideoMock().isMusic)
    }
}

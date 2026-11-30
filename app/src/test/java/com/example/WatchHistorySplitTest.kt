package com.example

import com.example.data.WatchHistoryItem
import com.example.viewmodel.LibraryViewModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WatchHistorySplitTest {

    @Test
    fun splitWatchHistoryByType_isolatesVideosAndShortsWhilePreservingOrder() {
        val mixed = buildList {
            for (i in 1..20) {
                add(
                    WatchHistoryItem(
                        videoUrl = "https://www.youtube.com/shorts/s$i",
                        title = "Short $i",
                        author = "Creator",
                        views = "1K",
                        duration = "",
                        thumbnailUrl = "",
                        isShort = true,
                        watchedAt = 10_000L - i
                    )
                )
            }
            add(
                WatchHistoryItem(
                    videoUrl = "https://www.youtube.com/watch?v=v1",
                    title = "Video 1",
                    author = "Creator",
                    views = "5K",
                    duration = "10:00",
                    thumbnailUrl = "",
                    isShort = false,
                    watchedAt = 9_000L
                )
            )
            add(
                WatchHistoryItem(
                    videoUrl = "https://www.youtube.com/watch?v=v2",
                    title = "Video 2",
                    author = "Creator",
                    views = "2K",
                    duration = "4:20",
                    thumbnailUrl = "",
                    isShort = false,
                    watchedAt = 8_000L
                )
            )
        }

        val (videos, shorts) = LibraryViewModel.splitWatchHistoryByType(mixed)

        assertEquals(20, shorts.size)
        assertEquals(2, videos.size)
        assertTrue(shorts.all { it.isShort })
        assertTrue(videos.none { it.isShort })
        assertEquals(
            listOf(
                "https://www.youtube.com/watch?v=v1",
                "https://www.youtube.com/watch?v=v2"
            ),
            videos.map { it.videoUrl }
        )
        assertEquals("https://www.youtube.com/shorts/s1", shorts.first().videoUrl)
        assertEquals("https://www.youtube.com/shorts/s20", shorts.last().videoUrl)
    }

    @Test
    fun splitWatchHistoryByType_mapsEntitiesToVideoMockWithMatchingShortFlag() {
        val items = listOf(
            WatchHistoryItem(
                videoUrl = "https://www.youtube.com/watch?v=abc12345678",
                title = "Regular Video",
                author = "Author A",
                views = "10K",
                duration = "8:15",
                thumbnailUrl = "https://i.ytimg.com/vi/abc12345678/hqdefault.jpg",
                isShort = false,
                watchedAt = 2000L
            ),
            WatchHistoryItem(
                videoUrl = "https://www.youtube.com/shorts/xyz98765432",
                title = "Short Video",
                author = "Author B",
                views = "50K",
                duration = "",
                thumbnailUrl = "https://i.ytimg.com/vi/xyz98765432/hqdefault.jpg",
                isShort = true,
                watchedAt = 1000L
            )
        )

        val (videos, shorts) = LibraryViewModel.splitWatchHistoryByType(items)
        val videoMocks = videos.map { it.toVideoMock() }
        val shortMocks = shorts.map { it.toVideoMock() }

        assertEquals(1, videoMocks.size)
        assertFalse(videoMocks.first().isShort)
        assertEquals("Regular Video", videoMocks.first().title)

        assertEquals(1, shortMocks.size)
        assertTrue(shortMocks.first().isShort)
        assertEquals("Short Video", shortMocks.first().title)
    }
}

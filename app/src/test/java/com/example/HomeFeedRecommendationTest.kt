package com.example

import com.example.viewmodel.VideoViewModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class HomeFeedRecommendationTest {

    private fun sampleVideo(id: String, title: String = id) = VideoMock(
        id = id,
        title = title,
        author = "Creator",
        views = "1K vis.",
        duration = "5:00",
        thumbnailUrl = "https://img.example/$id.jpg"
    )

    @Test
    fun interleaveRecommendations_mixesBucketsRoundRobinAndDeduplicates() {
        val bucketA = listOf(
            sampleVideo("https://www.youtube.com/watch?v=a1"),
            sampleVideo("https://www.youtube.com/watch?v=shared"),
            sampleVideo("https://www.youtube.com/watch?v=a3")
        )
        val bucketB = listOf(
            sampleVideo("https://www.youtube.com/watch?v=b1"),
            sampleVideo("https://www.youtube.com/watch?v=shared"),
            sampleVideo("https://www.youtube.com/watch?v=b3")
        )

        val result = VideoViewModel.interleaveRecommendations(
            buckets = listOf(bucketA, bucketB),
            excludedIds = setOf("https://www.youtube.com/watch?v=a3")
        )

        assertEquals(
            listOf(
                "https://www.youtube.com/watch?v=a1",
                "https://www.youtube.com/watch?v=b1",
                "https://www.youtube.com/watch?v=shared",
                "https://www.youtube.com/watch?v=b3"
            ),
            result.map { it.id }
        )
    }

    @Test
    fun interleaveRecommendations_handlesEmptyBuckets() {
        val result = VideoViewModel.interleaveRecommendations(emptyList())
        assertTrue(result.isEmpty())
    }
}

package com.example

import com.example.viewmodel.ChannelCandidateStatus
import com.example.viewmodel.ChannelFeedEntry
import com.example.viewmodel.ChannelViewModel
import com.example.viewmodel.SubscriptionFeedItem
import com.example.viewmodel.SubscriptionsViewModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FeedPaginationTest {

    private fun sampleVideo(id: String, isShort: Boolean = false) = VideoMock(
        id = id,
        title = "Title $id",
        author = "Creator",
        views = "1K vis.",
        duration = if (isShort) "" else "4:20",
        thumbnailUrl = "https://img.example/$id.jpg",
        isShort = isShort
    )

    @Test
    fun channelNormalizeTabEntries_assignsDescendingTimestampsForUndatedShorts() {
        val anchor = 1_700_000_000_000L
        val entries = listOf(
            ChannelFeedEntry(sampleVideo("s1", isShort = true), publishedTimestamp = 0L),
            ChannelFeedEntry(sampleVideo("s2", isShort = true), publishedTimestamp = 0L),
            ChannelFeedEntry(sampleVideo("s3", isShort = true), publishedTimestamp = 0L)
        )

        val normalized = ChannelViewModel.normalizeTabEntries(entries, anchorTimestamp = anchor)

        assertEquals(3, normalized.size)
        assertTrue(normalized[0].publishedTimestamp < anchor)
        assertTrue(normalized[0].publishedTimestamp > normalized[1].publishedTimestamp)
        assertTrue(normalized[1].publishedTimestamp > normalized[2].publishedTimestamp)
    }

    @Test
    fun channelMergeChannelEntries_appendsOlderPageWithoutReorderingExistingOrExceedingCap() {
        val page1 = listOf(
            ChannelFeedEntry(sampleVideo("v1"), 5000L),
            ChannelFeedEntry(sampleVideo("v2"), 3000L)
        )
        val page2 = listOf(
            ChannelFeedEntry(sampleVideo("v2"), 3000L), // duplicate
            ChannelFeedEntry(sampleVideo("v3"), 4000L), // even if dated slightly higher, page 2 appends after page 1
            ChannelFeedEntry(sampleVideo("v4"), 1000L)
        )

        val merged = ChannelViewModel.mergeChannelEntries(
            existing = page1,
            incoming = page2,
            maxItems = 3
        )

        assertEquals(listOf("v1", "v2", "v3"), merged.map { it.video.id })
    }

    @Test
    fun subscriptionsPlanUnifiedStep_loadsUnloadedChannelsAndPrioritizesNewestOldestTail() {
        val candidates = listOf(
            ChannelCandidateStatus("ch1", isLoaded = true, isInFlight = false, hasMorePages = true, itemCount = 30, oldestTimestamp = 100L),
            ChannelCandidateStatus("ch2", isLoaded = true, isInFlight = false, hasMorePages = true, itemCount = 30, oldestTimestamp = 900L),
            ChannelCandidateStatus("ch3", isLoaded = true, isInFlight = true, hasMorePages = true, itemCount = 30, oldestTimestamp = 999L),
            ChannelCandidateStatus("ch4", isLoaded = true, isInFlight = false, hasMorePages = false, itemCount = 30, oldestTimestamp = 950L),
            ChannelCandidateStatus("ch5", isLoaded = true, isInFlight = false, hasMorePages = true, itemCount = 180, oldestTimestamp = 980L),
            ChannelCandidateStatus("ch21", isLoaded = false, isInFlight = false, hasMorePages = false, itemCount = 0, oldestTimestamp = 0L),
            ChannelCandidateStatus("ch22", isLoaded = false, isInFlight = true, hasMorePages = false, itemCount = 0, oldestTimestamp = 0L),
            ChannelCandidateStatus("ch23", isLoaded = false, isInFlight = false, hasMorePages = false, itemCount = 0, oldestTimestamp = 0L)
        )

        val plan = SubscriptionsViewModel.planUnifiedPaginationStep(
            candidates = candidates,
            newChannelsBatchSize = 6,
            olderPagesBatchSize = 4,
            maxPerChannelUnified = 180,
            totalCachedItems = 150,
            maxTotalCachedItems = 900
        )

        assertEquals(listOf("ch21", "ch23"), plan.newChannelUrls)
        assertEquals(listOf("ch2", "ch1"), plan.olderPageChannelUrls)
    }

    @Test
    fun subscriptionsPlanUnifiedStep_stopsOlderPagesAtMemoryCap() {
        val candidates = listOf(
            ChannelCandidateStatus("ch1", isLoaded = true, isInFlight = false, hasMorePages = true, itemCount = 50, oldestTimestamp = 500L),
            ChannelCandidateStatus("ch21", isLoaded = false, isInFlight = false, hasMorePages = false, itemCount = 0, oldestTimestamp = 0L)
        )

        val plan = SubscriptionsViewModel.planUnifiedPaginationStep(
            candidates = candidates,
            totalCachedItems = 900,
            maxTotalCachedItems = 900
        )

        assertEquals(listOf("ch21"), plan.newChannelUrls)
        assertTrue(plan.olderPageChannelUrls.isEmpty())
    }

    @Test
    fun subscriptionsNormalizeFeedItemTimestamps_preservesOrderForMissingDates() {
        val anchor = 2_000_000L
        val items = listOf(
            SubscriptionFeedItem(sampleVideo("a"), "ch1", isShort = false, publishedTimestamp = 1_500_000L),
            SubscriptionFeedItem(sampleVideo("b", isShort = true), "ch1", isShort = true, publishedTimestamp = 0L),
            SubscriptionFeedItem(sampleVideo("c", isShort = true), "ch1", isShort = true, publishedTimestamp = 0L)
        )

        val normalized = SubscriptionsViewModel.normalizeFeedItemTimestamps(items, anchorTimestamp = anchor)

        assertEquals(1_500_000L, normalized[0].publishedTimestamp)
        assertTrue(normalized[1].publishedTimestamp < 1_500_000L)
        assertTrue(normalized[2].publishedTimestamp < normalized[1].publishedTimestamp)
    }
}

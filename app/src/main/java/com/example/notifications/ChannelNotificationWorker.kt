package com.example.notifications

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.example.data.AppDatabase
import com.example.data.SubscriptionRepository
import com.example.newpipe.OkHttpDownloader
import org.schabi.newpipe.extractor.NewPipe
import org.schabi.newpipe.extractor.ServiceList
import org.schabi.newpipe.extractor.channel.ChannelInfo
import org.schabi.newpipe.extractor.channel.tabs.ChannelTabInfo
import org.schabi.newpipe.extractor.channel.tabs.ChannelTabs
import org.schabi.newpipe.extractor.stream.StreamInfoItem
import org.schabi.newpipe.extractor.stream.StreamType

class ChannelNotificationWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        if (!NeonNotificationManager.hasNotificationPermission(applicationContext)) {
            return Result.success()
        }

        val repository = SubscriptionRepository(
            AppDatabase.getInstance(applicationContext).subscriptionDao()
        )
        val channels = repository.getNotificationEnabledChannels()
        if (channels.isEmpty()) {
            return Result.success()
        }

        synchronized(ChannelNotificationWorker::class.java) {
            if (NewPipe.getDownloader() == null) {
                NewPipe.init(OkHttpDownloader())
            }
        }

        for (channel in channels) {
            try {
                val info = ChannelInfo.getInfo(ServiceList.YouTube, channel.channelUrl)
                val channelName = info.name?.takeIf { it.isNotBlank() } ?: channel.channelName
                val avatarUrl = info.avatars.maxByOrNull { it.width }?.url
                    ?: info.avatars.firstOrNull()?.url
                    ?: channel.avatarUrl

                val videosTab = info.tabs.firstOrNull { tab ->
                    tab.contentFilters.any { it.equals(ChannelTabs.VIDEOS, ignoreCase = true) }
                }
                val shortsTab = info.tabs.firstOrNull { tab ->
                    tab.contentFilters.any { it.equals(ChannelTabs.SHORTS, ignoreCase = true) }
                }

                var latestVideo: StreamInfoItem? = null
                var latestShort: StreamInfoItem? = null

                if (videosTab != null) {
                    try {
                        val tabInfo = ChannelTabInfo.getInfo(ServiceList.YouTube, videosTab)
                        val streams = tabInfo.relatedItems.filterIsInstance<StreamInfoItem>()
                        latestVideo = streams.firstOrNull { item ->
                            val isShort = item.isShortFormContent || (item.url?.contains("/shorts/") == true)
                            val isUpcoming = item.streamType == StreamType.LIVE_STREAM && item.duration <= 0 && item.viewCount < 0
                            !isShort && !isUpcoming && !item.url.isNullOrBlank()
                        } ?: streams.firstOrNull {
                            !(it.isShortFormContent || (it.url?.contains("/shorts/") == true)) && !it.url.isNullOrBlank()
                        }
                        if (latestShort == null) {
                            latestShort = streams.firstOrNull {
                                (it.isShortFormContent || (it.url?.contains("/shorts/") == true)) && !it.url.isNullOrBlank()
                            }
                        }
                    } catch (_: Exception) {}
                }

                if (shortsTab != null) {
                    try {
                        val tabInfo = ChannelTabInfo.getInfo(ServiceList.YouTube, shortsTab)
                        val firstShort = tabInfo.relatedItems
                            .filterIsInstance<StreamInfoItem>()
                            .firstOrNull { !it.url.isNullOrBlank() }
                        if (firstShort != null) {
                            latestShort = firstShort
                        }
                    } catch (_: Exception) {}
                }

                var nextNotifiedVideoUrl = channel.lastNotifiedVideoUrl
                var nextNotifiedShortUrl = channel.lastNotifiedShortUrl

                val newestVideoUrl = latestVideo?.url
                if (!newestVideoUrl.isNullOrBlank()) {
                    if (channel.lastNotifiedVideoUrl != null && newestVideoUrl != channel.lastNotifiedVideoUrl) {
                        val thumb = latestVideo.thumbnails.maxByOrNull { it.width }?.url
                            ?: latestVideo.thumbnails.firstOrNull()?.url
                            ?: ""
                        NeonNotificationManager.showNewContentNotification(
                            context = applicationContext,
                            channelName = channelName,
                            channelUrl = channel.channelUrl,
                            avatarUrl = avatarUrl,
                            contentTitle = latestVideo.name ?: "Nuovo video",
                            contentUrl = newestVideoUrl,
                            thumbnailUrl = thumb,
                            isShort = false,
                            isTest = false
                        )
                    }
                    nextNotifiedVideoUrl = newestVideoUrl
                }

                val newestShortUrl = latestShort?.url
                if (!newestShortUrl.isNullOrBlank()) {
                    if (channel.lastNotifiedShortUrl != null && newestShortUrl != channel.lastNotifiedShortUrl) {
                        val thumb = latestShort.thumbnails.maxByOrNull { it.width }?.url
                            ?: latestShort.thumbnails.firstOrNull()?.url
                            ?: ""
                        NeonNotificationManager.showNewContentNotification(
                            context = applicationContext,
                            channelName = channelName,
                            channelUrl = channel.channelUrl,
                            avatarUrl = avatarUrl,
                            contentTitle = latestShort.name ?: "Nuovo Short",
                            contentUrl = newestShortUrl,
                            thumbnailUrl = thumb,
                            isShort = true,
                            isTest = false
                        )
                    }
                    nextNotifiedShortUrl = newestShortUrl
                }

                if (nextNotifiedVideoUrl != channel.lastNotifiedVideoUrl ||
                    nextNotifiedShortUrl != channel.lastNotifiedShortUrl
                ) {
                    repository.updateLastNotified(
                        channelUrl = channel.channelUrl,
                        videoUrl = nextNotifiedVideoUrl,
                        shortUrl = nextNotifiedShortUrl
                    )
                }
            } catch (_: Exception) {
                // Continue checking remaining bell-enabled channels
            }
        }

        return Result.success()
    }
}

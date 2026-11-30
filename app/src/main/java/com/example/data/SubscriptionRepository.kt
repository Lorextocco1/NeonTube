package com.example.data

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first

class SubscriptionRepository(private val subscriptionDao: SubscriptionDao) {
    val allChannels: Flow<List<SubscribedChannel>> = subscriptionDao.getAllChannels()
    val hasAnyNotificationsEnabled: Flow<Boolean> = subscriptionDao.hasAnyNotificationsEnabled()

    fun isSubscribed(channelUrl: String): Flow<Boolean> =
        subscriptionDao.isSubscribed(channelUrl)

    fun observeChannel(channelUrl: String): Flow<SubscribedChannel?> =
        subscriptionDao.observeChannel(channelUrl)

    suspend fun getChannel(channelUrl: String): SubscribedChannel? =
        subscriptionDao.getChannel(channelUrl)

    suspend fun getNotificationEnabledChannels(): List<SubscribedChannel> =
        subscriptionDao.getNotificationEnabledChannels()

    suspend fun setNotificationsEnabled(channelUrl: String, enabled: Boolean) {
        subscriptionDao.setNotificationsEnabled(channelUrl, enabled)
    }

    suspend fun updateLastNotified(channelUrl: String, videoUrl: String?, shortUrl: String?) {
        subscriptionDao.updateLastNotified(channelUrl, videoUrl, shortUrl)
    }

    suspend fun subscribe(channel: SubscribedChannel) {
        subscriptionDao.insertChannel(channel)
    }

    suspend fun unsubscribe(channelUrl: String) {
        subscriptionDao.deleteChannel(channelUrl)
    }

    suspend fun toggleSubscription(channel: SubscribedChannel): Boolean {
        val currentlySubscribed = subscriptionDao.isSubscribed(channel.channelUrl).first()
        return if (currentlySubscribed) {
            subscriptionDao.deleteChannel(channel.channelUrl)
            false
        } else {
            subscriptionDao.insertChannel(channel)
            true
        }
    }
}

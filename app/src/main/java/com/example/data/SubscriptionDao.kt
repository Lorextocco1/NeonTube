package com.example.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface SubscriptionDao {
    @Query("SELECT * FROM subscribed_channels ORDER BY subscribedAt DESC")
    fun getAllChannels(): Flow<List<SubscribedChannel>>

    @Query("SELECT * FROM subscribed_channels ORDER BY subscribedAt DESC LIMIT :limit")
    suspend fun getRecentChannelsOnce(limit: Int = 6): List<SubscribedChannel>

    @Query("SELECT EXISTS(SELECT 1 FROM subscribed_channels WHERE channelUrl = :channelUrl)")
    fun isSubscribed(channelUrl: String): Flow<Boolean>

    @Query("SELECT * FROM subscribed_channels WHERE channelUrl = :channelUrl LIMIT 1")
    fun observeChannel(channelUrl: String): Flow<SubscribedChannel?>

    @Query("SELECT * FROM subscribed_channels WHERE channelUrl = :channelUrl LIMIT 1")
    suspend fun getChannel(channelUrl: String): SubscribedChannel?

    @Query("SELECT * FROM subscribed_channels WHERE notificationsEnabled = 1")
    suspend fun getNotificationEnabledChannels(): List<SubscribedChannel>

    @Query("SELECT EXISTS(SELECT 1 FROM subscribed_channels WHERE notificationsEnabled = 1)")
    fun hasAnyNotificationsEnabled(): Flow<Boolean>

    @Query("UPDATE subscribed_channels SET notificationsEnabled = :enabled WHERE channelUrl = :channelUrl")
    suspend fun setNotificationsEnabled(channelUrl: String, enabled: Boolean)

    @Query("UPDATE subscribed_channels SET lastNotifiedVideoUrl = :videoUrl, lastNotifiedShortUrl = :shortUrl WHERE channelUrl = :channelUrl")
    suspend fun updateLastNotified(channelUrl: String, videoUrl: String?, shortUrl: String?)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertChannel(channel: SubscribedChannel)

    @Query("DELETE FROM subscribed_channels WHERE channelUrl = :channelUrl")
    suspend fun deleteChannel(channelUrl: String)
}

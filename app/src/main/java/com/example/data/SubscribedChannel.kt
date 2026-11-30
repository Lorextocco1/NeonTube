package com.example.data

import androidx.compose.runtime.Immutable
import androidx.room.Entity
import androidx.room.PrimaryKey

@Immutable
@Entity(tableName = "subscribed_channels")
data class SubscribedChannel(
    @PrimaryKey val channelUrl: String,
    val channelName: String,
    val avatarUrl: String,
    val subscriberCount: Long = 0L,
    val subscribedAt: Long = System.currentTimeMillis(),
    val notificationsEnabled: Boolean = false,
    val lastNotifiedVideoUrl: String? = null,
    val lastNotifiedShortUrl: String? = null
)

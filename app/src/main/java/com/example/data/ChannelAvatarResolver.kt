package com.example.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.schabi.newpipe.extractor.ServiceList
import org.schabi.newpipe.extractor.channel.ChannelInfo
import org.schabi.newpipe.extractor.playlist.PlaylistInfo
import org.schabi.newpipe.extractor.stream.StreamInfo
import java.util.Collections
import java.util.concurrent.ConcurrentHashMap

object ChannelAvatarResolver {
    private val byChannelUrl = ConcurrentHashMap<String, String>()
    private val byAuthorName = ConcurrentHashMap<String, String>()
    private val attemptedKeys: MutableSet<String> = Collections.synchronizedSet(mutableSetOf())

    fun normalizeUrl(raw: String?): String {
        val trimmed = raw?.trim().orEmpty()
        return when {
            trimmed.startsWith("//") -> "https:$trimmed"
            else -> trimmed
        }
    }

    fun normalizeChannelKey(channelUrl: String?): String {
        return channelUrl?.trim()?.trimEnd('/')?.lowercase().orEmpty()
    }

    fun seedFromChannels(channels: List<SubscribedChannel>) {
        channels.forEach { channel ->
            cacheKnown(
                channelUrl = channel.channelUrl,
                author = channel.channelName,
                avatarUrl = channel.avatarUrl
            )
        }
    }

    fun cacheKnown(channelUrl: String?, author: String?, avatarUrl: String?) {
        val cleanAvatar = normalizeUrl(avatarUrl)
        if (cleanAvatar.isBlank()) return
        val urlKey = normalizeChannelKey(channelUrl)
        if (urlKey.isNotEmpty()) {
            byChannelUrl[urlKey] = cleanAvatar
        }
        val authorKey = author?.trim()?.lowercase().orEmpty()
        if (authorKey.isNotEmpty() && authorKey != "canale" && authorKey != "sconosciuto" && authorKey != "shorts" && authorKey != "playlist") {
            byAuthorName.putIfAbsent(authorKey, cleanAvatar)
        }
    }

    fun lookupCached(channelUrl: String?, author: String?): String {
        val urlKey = normalizeChannelKey(channelUrl)
        if (urlKey.isNotEmpty()) {
            byChannelUrl[urlKey]?.let { if (it.isNotBlank()) return it }
        }
        val authorKey = author?.trim()?.lowercase().orEmpty()
        if (authorKey.isNotEmpty()) {
            byAuthorName[authorKey]?.let { if (it.isNotBlank()) return it }
        }
        return ""
    }

    suspend fun resolveChannelAvatar(channelUrl: String, author: String = ""): String {
        val cached = lookupCached(channelUrl, author)
        if (cached.isNotBlank()) return cached

        val urlKey = normalizeChannelKey(channelUrl)
        if (urlKey.isEmpty() || !attemptedKeys.add("ch:$urlKey")) {
            return ""
        }

        return withContext(Dispatchers.IO) {
            try {
                val info = ChannelInfo.getInfo(ServiceList.YouTube, channelUrl)
                val avatar = normalizeUrl(
                    info.avatars.maxByOrNull { it.width }?.url ?: info.avatars.firstOrNull()?.url
                )
                val resolvedName = info.name?.takeIf { it.isNotBlank() } ?: author
                if (avatar.isNotBlank()) {
                    cacheKnown(channelUrl, resolvedName, avatar)
                    cacheKnown(info.url, resolvedName, avatar)
                }
                avatar
            } catch (_: Exception) {
                ""
            }
        }
    }

    suspend fun resolveItemAvatar(
        itemUrl: String,
        channelUrl: String,
        author: String,
        isPlaylist: Boolean
    ): Pair<String, String> {
        val cached = lookupCached(channelUrl, author)
        if (cached.isNotBlank()) {
            return cached to channelUrl
        }

        if (channelUrl.isNotBlank()) {
            val fromChannel = resolveChannelAvatar(channelUrl, author)
            if (fromChannel.isNotBlank()) {
                return fromChannel to channelUrl
            }
        }

        if (!itemUrl.startsWith("http")) {
            return "" to channelUrl
        }

        val itemKey = "item:${itemUrl.trim()}"
        if (!attemptedKeys.add(itemKey)) {
            return "" to channelUrl
        }

        return withContext(Dispatchers.IO) {
            try {
                if (isPlaylist) {
                    val pInfo = PlaylistInfo.getInfo(ServiceList.YouTube, itemUrl)
                    val resolvedChannelUrl = pInfo.uploaderUrl?.takeIf { it.isNotBlank() } ?: channelUrl
                    val resolvedAuthor = pInfo.uploaderName?.takeIf { it.isNotBlank() } ?: author
                    var avatar = normalizeUrl(
                        pInfo.uploaderAvatars.maxByOrNull { it.width }?.url
                            ?: pInfo.uploaderAvatars.firstOrNull()?.url
                    )
                    if (avatar.isBlank() && resolvedChannelUrl.isNotBlank()) {
                        avatar = resolveChannelAvatar(resolvedChannelUrl, resolvedAuthor)
                    } else if (avatar.isNotBlank()) {
                        cacheKnown(resolvedChannelUrl, resolvedAuthor, avatar)
                    }
                    avatar to resolvedChannelUrl
                } else {
                    val sInfo = StreamInfo.getInfo(ServiceList.YouTube, itemUrl)
                    val resolvedChannelUrl = sInfo.uploaderUrl?.takeIf { it.isNotBlank() } ?: channelUrl
                    val resolvedAuthor = sInfo.uploaderName?.takeIf { it.isNotBlank() } ?: author
                    var avatar = normalizeUrl(
                        sInfo.uploaderAvatars.maxByOrNull { it.width }?.url
                            ?: sInfo.uploaderAvatars.firstOrNull()?.url
                    )
                    if (avatar.isBlank() && resolvedChannelUrl.isNotBlank()) {
                        avatar = resolveChannelAvatar(resolvedChannelUrl, resolvedAuthor)
                    } else if (avatar.isNotBlank()) {
                        cacheKnown(resolvedChannelUrl, resolvedAuthor, avatar)
                    }
                    avatar to resolvedChannelUrl
                }
            } catch (_: Exception) {
                "" to channelUrl
            }
        }
    }
}

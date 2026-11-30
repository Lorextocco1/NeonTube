package com.example.downloads

import com.example.subtitles.SubtitleTrack
import org.json.JSONArray
import org.json.JSONObject
import org.schabi.newpipe.extractor.Image
import org.schabi.newpipe.extractor.ServiceList
import org.schabi.newpipe.extractor.comments.CommentsInfoItem
import org.schabi.newpipe.extractor.stream.Description

object DownloadStatus {
    const val QUEUED = "QUEUED"
    const val DOWNLOADING = "DOWNLOADING"
    const val COMPLETED = "COMPLETED"
    const val FAILED = "FAILED"
}

sealed interface DownloadTarget {
    data class SingleVideo(
        val videoUrl: String,
        val title: String,
        val author: String,
        val thumbnailUrl: String,
        val avatarUrl: String = "",
        val isShort: Boolean = false,
        val duration: String = "",
        val views: String = "",
        val channelUrl: String = ""
    ) : DownloadTarget

    data class Playlist(
        val playlistUrl: String,
        val title: String,
        val author: String,
        val thumbnailUrl: String,
        val avatarUrl: String = "",
        val videoCount: Long = 0L,
        val channelUrl: String = ""
    ) : DownloadTarget
}

data class DubbingOption(
    val key: String,
    val label: String,
    val isAutoDubbed: Boolean,
    val languageTag: String? = null
)

data class DownloadVideoOption(
    val qualityKey: String,
    val resolution: String,
    val height: Int,
    val fps: Int,
    val formatName: String,
    val codec: String,
    val bitrate: Int,
    val label: String,
    val streamUrl: String,
    val isVideoOnly: Boolean
)

data class DownloadAudioOption(
    val optionKey: String,
    val bitrate: Int,
    val formatName: String,
    val codec: String,
    val dubbingKey: String,
    val dubbingLabel: String,
    val isAutoDubbed: Boolean,
    val languageTag: String?,
    val label: String,
    val streamUrl: String
)

data class InspectedStreamOptions(
    val videoUrl: String,
    val title: String,
    val author: String,
    val thumbnailUrl: String,
    val avatarUrl: String,
    val isShort: Boolean,
    val videoOptions: List<DownloadVideoOption>,
    val audioOptions: List<DownloadAudioOption>,
    val dubbingOptions: List<DubbingOption>,
    val hasMultipleDubbingTracks: Boolean
)

object PlaylistPresets {
    val videoQualities = listOf(
        "Massima (1080p)" to 1080,
        "1080p" to 1080,
        "720p" to 720,
        "480p" to 480,
        "360p" to 360
    )

    val audioQualities = listOf(
        "Alta (Compatibile M4A)" to "HIGH",
        "Media (Bilanciata)" to "MEDIUM",
        "Leggera (Risparmio)" to "LOW"
    )

    val dubbingPreferences = listOf(
        DubbingOption(key = "ORIGINAL", label = "Originale (Creator)", isAutoDubbed = false, languageTag = null),
        DubbingOption(key = "DUB_IT", label = "Italiano (Autodoppiato)", isAutoDubbed = true, languageTag = "it"),
        DubbingOption(key = "DUB_EN", label = "Inglese (Autodoppiato)", isAutoDubbed = true, languageTag = "en"),
        DubbingOption(key = "DUB_ES", label = "Spagnolo (Autodoppiato)", isAutoDubbed = true, languageTag = "es"),
        DubbingOption(key = "DEFAULT", label = "Predefinita YouTube", isAutoDubbed = false, languageTag = null)
    )
}

object OfflineMetadataCodec {

    fun encodeTags(tags: List<String>): String {
        val arr = JSONArray()
        tags.forEach { if (it.isNotBlank()) arr.put(it) }
        return arr.toString()
    }

    fun decodeTags(json: String): List<String> {
        if (json.isBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(json)
            buildList {
                for (i in 0 until arr.length()) {
                    val value = arr.optString(i)
                    if (value.isNotBlank()) add(value)
                }
            }
        }.getOrDefault(emptyList())
    }

    fun encodeComments(comments: List<CommentsInfoItem>): String {
        val arr = JSONArray()
        comments.take(60).forEach { item ->
            val obj = JSONObject()
            obj.put("commentId", item.commentId ?: "")
            obj.put("uploaderName", item.uploaderName ?: "Utente")
            obj.put("uploaderUrl", item.uploaderUrl ?: "")
            val avatar = item.uploaderAvatars?.firstOrNull()?.url
                ?: item.thumbnails?.firstOrNull()?.url
                ?: ""
            obj.put("avatarUrl", avatar)
            obj.put("text", item.commentText?.content ?: item.commentText?.toString() ?: "")
            obj.put("uploadDate", item.textualUploadDate ?: "")
            obj.put("likeCount", item.likeCount)
            obj.put("textualLikeCount", item.textualLikeCount ?: "")
            obj.put("isPinned", item.isPinned)
            obj.put("isHearted", item.isHeartedByUploader)
            obj.put("isChannelOwner", item.isChannelOwner)
            obj.put("replyCount", item.replyCount)
            arr.put(obj)
        }
        return arr.toString()
    }

    fun decodeComments(json: String): List<CommentsInfoItem> {
        if (json.isBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(json)
            val serviceId = ServiceList.YouTube.serviceId
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val uploader = obj.optString("uploaderName", "Utente")
                    val cId = obj.optString("commentId", "")
                    val item = CommentsInfoItem(serviceId, obj.optString("uploaderUrl", ""), uploader)
                    item.commentId = cId
                    item.uploaderName = uploader
                    item.uploaderUrl = obj.optString("uploaderUrl", "")
                    val avatar = obj.optString("avatarUrl", "")
                    if (avatar.isNotBlank()) {
                        val img = Image(avatar, 88, 88, Image.ResolutionLevel.MEDIUM)
                        item.uploaderAvatars = listOf(img)
                        item.thumbnails = listOf(img)
                    }
                    item.commentText = Description(obj.optString("text", ""), Description.PLAIN_TEXT)
                    item.textualUploadDate = obj.optString("uploadDate", "")
                    item.likeCount = obj.optInt("likeCount", 0)
                    item.textualLikeCount = obj.optString("textualLikeCount", "")
                    item.isPinned = obj.optBoolean("isPinned", false)
                    item.isHeartedByUploader = obj.optBoolean("isHearted", false)
                    item.isChannelOwner = obj.optBoolean("isChannelOwner", false)
                    item.replyCount = obj.optInt("replyCount", 0)
                    add(item)
                }
            }
        }.getOrDefault(emptyList())
    }

    fun encodeSubtitles(tracks: List<SubtitleTrack>): String {
        val arr = JSONArray()
        tracks.forEach { track ->
            val obj = JSONObject()
            obj.put("languageTag", track.languageTag)
            obj.put("displayName", track.displayName)
            obj.put("isAutoGenerated", track.isAutoGenerated)
            obj.put("url", track.url)
            obj.put("extension", track.extension)
            arr.put(obj)
        }
        return arr.toString()
    }

    fun decodeSubtitles(json: String): List<SubtitleTrack> {
        if (json.isBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(json)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val rawUrl = obj.optString("url", "")
                    if (rawUrl.isNotBlank()) {
                        add(
                            SubtitleTrack(
                                languageTag = obj.optString("languageTag", ""),
                                displayName = obj.optString("displayName", "Sottotitolo"),
                                isAutoGenerated = obj.optBoolean("isAutoGenerated", false),
                                url = rawUrl,
                                extension = obj.optString("extension", "vtt")
                            )
                        )
                    }
                }
            }
        }.getOrDefault(emptyList())
    }
}

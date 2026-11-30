package com.example.player

import android.content.Context
import android.content.SharedPreferences
import org.schabi.newpipe.extractor.stream.AudioStream
import org.schabi.newpipe.extractor.stream.AudioTrackType
import org.schabi.newpipe.extractor.stream.DeliveryMethod
import org.schabi.newpipe.extractor.stream.Stream
import org.schabi.newpipe.extractor.stream.StreamInfo
import org.schabi.newpipe.extractor.stream.VideoStream
import java.util.Locale

data class AudioTrackOption(
    val trackKey: String,
    val displayName: String,
    val languageTag: String?,
    val isOriginal: Boolean,
    val isAutoDubbed: Boolean,
    val streamUrl: String,
    val formatName: String,
    val codec: String,
    val bitrateKbps: Int
)

object AudioDubPreferences {
    private const val PREFS_NAME = "audio_dub_preferences"
    private const val KEY_AUTO_DUB_ENABLED = "auto_dub_enabled"
    private const val KEY_DUB_LANG_TAG = "auto_dub_lang_tag"
    private const val KEY_DUB_LANG_NAME = "auto_dub_lang_name"

    val availableDubLanguages: List<Pair<String, String>> = listOf(
        "it" to "Italiano",
        "en" to "Inglese",
        "es" to "Spagnolo",
        "fr" to "Francese",
        "de" to "Tedesco",
        "pt" to "Portoghese",
        "ja" to "Giapponese",
        "ko" to "Coreano",
        "hi" to "Hindi",
        "ar" to "Arabo",
        "ru" to "Russo",
        "zh" to "Cinese"
    )

    private fun getPrefs(context: Context): SharedPreferences {
        return context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    }

    fun isAutoDubEnabled(context: Context): Boolean {
        return getPrefs(context).getBoolean(KEY_AUTO_DUB_ENABLED, true)
    }

    fun setAutoDubEnabled(context: Context, enabled: Boolean) {
        getPrefs(context).edit().putBoolean(KEY_AUTO_DUB_ENABLED, enabled).apply()
    }

    fun getPreferredLanguageTag(context: Context): String {
        return getPrefs(context).getString(KEY_DUB_LANG_TAG, "it") ?: "it"
    }

    fun getPreferredLanguageName(context: Context): String {
        return getPrefs(context).getString(KEY_DUB_LANG_NAME, "Italiano") ?: "Italiano"
    }

    fun setPreferredLanguage(context: Context, langTag: String, langName: String) {
        getPrefs(context).edit()
            .putString(KEY_DUB_LANG_TAG, langTag)
            .putString(KEY_DUB_LANG_NAME, langName)
            .apply()
    }
}

object AudioDubExtractor {

    private fun isDirectProgressiveStream(stream: Stream): Boolean {
        if (!stream.isUrl) return false
        val url = stream.content?.takeIf { it.isNotBlank() } ?: return false
        if (!url.startsWith("http", ignoreCase = true)) return false
        if (stream.deliveryMethod != DeliveryMethod.PROGRESSIVE_HTTP) return false
        return !url.contains(".m3u8", ignoreCase = true) &&
            !url.contains("/manifest/hls", ignoreCase = true) &&
            !url.contains("/manifest/dash", ignoreCase = true)
    }

    private fun isNonHlsStream(stream: Stream): Boolean {
        if (!stream.isUrl) return false
        val url = stream.content?.takeIf { it.isNotBlank() } ?: return false
        if (!url.startsWith("http", ignoreCase = true)) return false
        return stream.deliveryMethod != DeliveryMethod.HLS &&
            !url.contains(".m3u8", ignoreCase = true) &&
            !url.contains("/manifest/hls", ignoreCase = true)
    }

    fun extractAudioTracks(info: StreamInfo): List<AudioTrackOption> {
        val raw = runCatching { info.audioStreams.orEmpty() }.getOrDefault(emptyList())
        if (raw.isEmpty()) return emptyList()

        val usable = raw.filter { isDirectProgressiveStream(it) }.ifEmpty {
            raw.filter { isNonHlsStream(it) }
        }
        if (usable.isEmpty()) return emptyList()

        val candidates = usable.mapNotNull { stream ->
            val url = stream.content?.takeIf { it.startsWith("http", ignoreCase = true) } ?: return@mapNotNull null
            val formatName = stream.format?.name ?: "M4A"
            val codec = stream.codec ?: ""
            val kbps = (if (stream.averageBitrate > 0) stream.averageBitrate else stream.bitrate / 1000)
                .coerceAtLeast(48)

            val trackType = stream.audioTrackType
            val locale = stream.audioLocale
            val rawTrackName = stream.audioTrackName?.trim()
            val trackId = stream.audioTrackId?.trim()

            val langTag = locale?.language?.lowercase()?.takeIf { it.isNotBlank() }
                ?: trackId?.substringBefore(".")?.substringBefore("-")?.lowercase()?.takeIf { it.length in 2..3 }

            val langDisplay = locale?.getDisplayLanguage(Locale.ITALIAN)
                ?.takeIf { it.isNotBlank() }
                ?.replaceFirstChar { it.uppercase() }
                ?: rawTrackName?.takeIf { it.isNotBlank() }

            val looksOriginalByMeta = trackType == AudioTrackType.ORIGINAL ||
                (rawTrackName?.contains("origin", ignoreCase = true) == true) ||
                (trackId?.endsWith(".4") == true && trackType == null) ||
                (trackType == null && locale == null && rawTrackName.isNullOrBlank() && trackId.isNullOrBlank())

            val looksDescriptive = trackType == AudioTrackType.DESCRIPTIVE ||
                (rawTrackName?.contains("descript", ignoreCase = true) == true)

            val looksSecondary = trackType == AudioTrackType.SECONDARY

            val (trackKey, displayName, isOriginal, isAutoDubbed) = when {
                looksOriginalByMeta -> {
                    val label = if (!langDisplay.isNullOrBlank() && !langDisplay.contains("origin", ignoreCase = true)) {
                        "Originale ($langDisplay)"
                    } else {
                        "Originale"
                    }
                    Quad("ORIGINAL", label, true, false)
                }
                looksDescriptive -> {
                    val base = langDisplay ?: "Audio"
                    Quad("DESC_${langTag ?: base.lowercase()}", "$base (Audiodescrizione)", false, false)
                }
                looksSecondary -> {
                    val base = langDisplay ?: "Secondaria"
                    Quad("SEC_${langTag ?: base.lowercase()}", "$base (Secondaria)", false, false)
                }
                else -> {
                    val base = (langDisplay ?: "Altra lingua")
                        .replace(Regex("\\s*\\((?:auto-?dubbed|autodoppiato|dubbed)\\)", RegexOption.IGNORE_CASE), "")
                        .trim()
                        .ifBlank { "Altra lingua" }
                    val isDub = trackType == AudioTrackType.DUBBED ||
                        trackType == null ||
                        (rawTrackName?.contains("dub", ignoreCase = true) == true) ||
                        (rawTrackName?.contains("doppi", ignoreCase = true) == true)
                    val suffix = if (isDub) " (Autodoppiato)" else ""
                    val key = "DUB_${langTag ?: base.lowercase()}"
                    Quad(key, "$base$suffix", false, isDub)
                }
            }

            AudioTrackOption(
                trackKey = trackKey,
                displayName = displayName,
                languageTag = langTag,
                isOriginal = isOriginal,
                isAutoDubbed = isAutoDubbed,
                streamUrl = url,
                formatName = formatName,
                codec = codec,
                bitrateKbps = kbps
            )
        }

        // Keep the most reliable stream per logical track (M4A/AAC preferred for ExoPlayer compatibility, then higher bitrate)
        return candidates
            .groupBy { it.trackKey }
            .values
            .mapNotNull { group ->
                group.sortedWith(
                    compareBy<AudioTrackOption> {
                        if (it.formatName.contains("M4A", ignoreCase = true) ||
                            it.formatName.contains("MP4", ignoreCase = true) ||
                            it.codec.contains("mp4a", ignoreCase = true)
                        ) 0 else 1
                    }.thenByDescending { it.bitrateKbps }
                ).firstOrNull()
            }
            .sortedWith(
                compareBy<AudioTrackOption> { if (it.isOriginal) 0 else 1 }
                    .thenBy { if (it.languageTag == "it") 0 else 1 }
                    .thenBy { it.displayName }
            )
    }

    fun selectBestVideoStream(info: StreamInfo, preferVideoOnly: Boolean): VideoStream? {
        if (preferVideoOnly) {
            val videoOnly = runCatching { info.videoOnlyStreams.orEmpty() }.getOrDefault(emptyList())
            val progressive = videoOnly.filter { isDirectProgressiveStream(it) }
                .ifEmpty { videoOnly.filter { isNonHlsStream(it) } }
            if (progressive.isNotEmpty()) {
                return progressive.sortedWith(
                    compareBy<VideoStream> { codecPriority(it) }
                        .thenBy { resolutionBucketPriority(it) }
                        .thenByDescending { parseHeight(it) }
                        .thenByDescending { it.fps }
                        .thenByDescending { it.bitrate }
                ).firstOrNull()
            }
            return null
        }

        val muxed = runCatching { info.videoStreams.orEmpty() }.getOrDefault(emptyList())
        return muxed
            .filter { isNonHlsStream(it) }
            .ifEmpty { muxed }
            .sortedWith(
                compareBy<VideoStream> { codecPriority(it) }
                    .thenByDescending { parseHeight(it) }
                    .thenByDescending { it.bitrate }
            )
            .firstOrNull()
    }

    fun chooseInitialAudioTrack(
        tracks: List<AudioTrackOption>,
        autoDubEnabled: Boolean,
        preferredLanguageTag: String
    ): AudioTrackOption? {
        if (tracks.isEmpty()) return null
        val original = tracks.firstOrNull { it.isOriginal }
        if (!autoDubEnabled) {
            return original ?: tracks.firstOrNull()
        }

        val normalizedPref = preferredLanguageTag.substringBefore("-").lowercase()
        // If original audio is already in the user's preferred language, never replace it with a dub
        if (original?.languageTag?.substringBefore("-")?.equals(normalizedPref, ignoreCase = true) == true) {
            return original
        }

        val matchingDub = tracks.firstOrNull { track ->
            !track.isOriginal &&
                track.languageTag?.substringBefore("-")?.equals(normalizedPref, ignoreCase = true) == true
        }
        return matchingDub ?: original ?: tracks.firstOrNull()
    }

    private fun codecPriority(stream: VideoStream): Int {
        val codec = stream.codec?.lowercase().orEmpty()
        val format = stream.format?.name?.uppercase().orEmpty()
        return when {
            codec.startsWith("avc") || (format == "MPEG_4" && !codec.startsWith("av01")) -> 0
            codec.startsWith("vp9") || codec.startsWith("vp09") || format == "WEBM" -> 1
            else -> 2
        }
    }

    private fun resolutionBucketPriority(stream: VideoStream): Int {
        val h = parseHeight(stream)
        return when {
            h in 720..1080 -> 0
            h in 480..719 -> 1
            h > 1080 -> 2
            h in 360..479 -> 3
            else -> 4
        }
    }

    private fun parseHeight(stream: VideoStream): Int {
        if (stream.height > 0) return stream.height
        val res = stream.resolution ?: return 0
        return Regex("(\\d{3,4})p").find(res)?.groupValues?.getOrNull(1)?.toIntOrNull() ?: 0
    }

    private data class Quad(
        val key: String,
        val displayName: String,
        val isOriginal: Boolean,
        val isAutoDubbed: Boolean
    )
}

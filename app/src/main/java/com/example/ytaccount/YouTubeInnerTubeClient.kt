package com.example.ytaccount

import android.net.Uri
import com.example.VideoMock
import com.example.data.SubscribedChannel
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.concurrent.TimeUnit

data class ActivePlaybackTrackingSession(
    val videoId: String,
    val playlistId: String?,
    val cpn: String,
    val watchtimeBaseUrl: String,
    val clientVersion: String
)

data class YouTubeAccountProfile(
    val name: String = "",
    val handle: String = "",
    val avatarUrl: String = ""
)

data class InnerTubeHomeFeedPage(
    val videos: List<VideoMock>,
    val nextContinuation: String?
)

class YouTubeAuthExpiredException(message: String) : Exception(message)

/**
 * Litube-inspired authenticated InnerTube client.
 * Uses browser session cookies + SAPISIDHASH Authorization header against YouTube's
 * standard WEB InnerTube endpoints without altering the rest of the app.
 */
object YouTubeInnerTubeClient {
    private const val ORIGIN = "https://www.youtube.com"
    private const val DEFAULT_CLIENT_VERSION = "2.20250201.01.00"
    private const val WEB_USER_AGENT =
        "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"
    private const val DESKTOP_USER_AGENT =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"

    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    private val client: OkHttpClient = OkHttpClient.Builder()
        .readTimeout(25, TimeUnit.SECONDS)
        .connectTimeout(20, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    data class SessionConfig(
        val apiKey: String?,
        val clientVersion: String,
        val visitorData: String?,
        val delegatedSessionId: String?
    )

    fun fetchSessionConfig(cookieHeader: String): SessionConfig {
        val request = Request.Builder()
            .url("https://www.youtube.com/feed/subscriptions")
            .header("Cookie", cookieHeader)
            .header("User-Agent", DESKTOP_USER_AGENT)
            .header("Accept-Language", "it-IT,it;q=0.9,en;q=0.8")
            .build()

        val html = try {
            client.newCall(request).execute().use { resp ->
                if (!resp.isSuccessful) "" else resp.body?.string().orEmpty()
            }
        } catch (_: Exception) {
            ""
        }

        val apiKey = Regex("\"INNERTUBE_API_KEY\":\"([^\"]+)\"").find(html)?.groupValues?.get(1)
        val clientVersion = Regex("\"INNERTUBE_CONTEXT_CLIENT_VERSION\":\"([^\"]+)\"")
            .find(html)?.groupValues?.get(1) ?: DEFAULT_CLIENT_VERSION
        val visitorData = Regex("\"VISITOR_DATA\":\"([^\"]+)\"").find(html)?.groupValues?.get(1)
        val delegatedSessionId = Regex("\"DELEGATED_SESSION_ID\":\"([^\"]+)\"")
            .find(html)?.groupValues?.get(1)

        return SessionConfig(
            apiKey = apiKey,
            clientVersion = clientVersion,
            visitorData = visitorData,
            delegatedSessionId = delegatedSessionId
        )
    }

    fun fetchAccountProfile(
        cookieHeader: String,
        sapisid: String,
        config: SessionConfig
    ): YouTubeAccountProfile {
        val json = postInnerTube(
            endpoint = "account/account_menu",
            cookieHeader = cookieHeader,
            sapisid = sapisid,
            config = config,
            payloadExtra = JSONObject()
        ) ?: return YouTubeAccountProfile()

        var profile = YouTubeAccountProfile()
        walkJson(json) { obj ->
            if (profile.name.isBlank() && obj.has("activeAccountHeaderRenderer")) {
                val header = obj.optJSONObject("activeAccountHeaderRenderer")
                if (header != null) {
                    val name = extractText(header.optJSONObject("accountName"))
                    val handle = extractText(header.optJSONObject("channelHandle"))
                        .ifBlank { extractText(header.optJSONObject("email")) }
                    val avatar = bestThumbnailUrl(header.optJSONObject("accountPhoto"))
                    if (name.isNotBlank() || handle.isNotBlank()) {
                        profile = YouTubeAccountProfile(
                            name = name,
                            handle = handle,
                            avatarUrl = avatar
                        )
                    }
                }
            }
        }
        return profile
    }

    fun fetchSubscribedChannels(
        cookieHeader: String,
        sapisid: String,
        config: SessionConfig,
        maxPages: Int = 5
    ): List<SubscribedChannel> {
        val results = LinkedHashMap<String, SubscribedChannel>()
        var continuation: String? = null
        var page = 0

        while (page < maxPages) {
            val payload = JSONObject().apply {
                if (continuation == null) {
                    put("browseId", "FEchannels")
                } else {
                    put("continuation", continuation)
                }
            }
            val json = postInnerTube(
                endpoint = "browse",
                cookieHeader = cookieHeader,
                sapisid = sapisid,
                config = config,
                payloadExtra = payload
            ) ?: break

            val continuations = mutableListOf<String>()
            walkJson(json) { obj ->
                parseChannelFromNode(obj)?.let { ch ->
                    results.putIfAbsent(ch.channelUrl, ch)
                }
                extractContinuation(obj)?.let { continuations.add(it) }
            }

            val next = continuations.firstOrNull { it != continuation }
            if (next.isNullOrBlank()) break
            continuation = next
            page++
        }

        return results.values.toList()
    }

    fun fetchWatchLater(
        cookieHeader: String,
        sapisid: String,
        config: SessionConfig,
        maxPages: Int = 3
    ): List<VideoMock> = fetchVideoFeed(
        browseId = "VLWL",
        cookieHeader = cookieHeader,
        sapisid = sapisid,
        config = config,
        maxPages = maxPages
    )

    fun fetchWatchHistory(
        cookieHeader: String,
        sapisid: String,
        config: SessionConfig,
        maxPages: Int = 4
    ): List<VideoMock> = fetchVideoFeed(
        browseId = "FEhistory",
        cookieHeader = cookieHeader,
        sapisid = sapisid,
        config = config,
        maxPages = maxPages
    )

    fun fetchSavedPlaylists(
        cookieHeader: String,
        sapisid: String,
        config: SessionConfig,
        maxPages: Int = 3
    ): List<VideoMock> {
        val firstTry = fetchPlaylistFeed("FEplaylist_aggregation", cookieHeader, sapisid, config, maxPages)
        if (firstTry.isNotEmpty()) return firstTry
        return fetchPlaylistFeed("FElibrary", cookieHeader, sapisid, config, 1)
    }

    /**
     * Fetches YouTube's official personalized Home recommendation feed ("FEwhat_to_watch")
     * or paginates it with [continuation]. Skips promoted/sponsored ad nodes and ignores
     * filter chip continuations so infinite scrolling loads true algorithmic Home recommendations.
     */
    fun fetchHomeFeedPage(
        continuation: String?,
        cookieHeader: String,
        sapisid: String,
        config: SessionConfig
    ): InnerTubeHomeFeedPage {
        val payload = JSONObject().apply {
            if (continuation.isNullOrBlank()) {
                put("browseId", "FEwhat_to_watch")
            } else {
                put("continuation", continuation)
            }
        }
        val json = postInnerTube(
            endpoint = "browse",
            cookieHeader = cookieHeader,
            sapisid = sapisid,
            config = config,
            payloadExtra = payload
        ) ?: return InnerTubeHomeFeedPage(videos = emptyList(), nextContinuation = null)

        val results = LinkedHashMap<String, VideoMock>()
        val feedContinuations = mutableListOf<String>()
        val fallbackContinuations = mutableListOf<String>()

        walkHomeFeedJson(json) { obj ->
            parseVideoFromNode(obj)?.let { video ->
                if (video.id.isNotBlank()) {
                    results.putIfAbsent(video.id, video)
                }
            }
            obj.optJSONObject("continuationItemRenderer")?.let { contItem ->
                val token = contItem.optJSONObject("continuationEndpoint")
                    ?.optJSONObject("continuationCommand")
                    ?.optString("token", "")
                    .orEmpty()
                    .ifBlank {
                        contItem.optJSONObject("button")
                            ?.optJSONObject("buttonRenderer")
                            ?.optJSONObject("command")
                            ?.optJSONObject("continuationCommand")
                            ?.optString("token", "")
                            .orEmpty()
                    }
                if (token.isNotBlank() && token != continuation) {
                    feedContinuations.add(token)
                }
            }
            obj.optJSONObject("nextContinuationData")?.optString("continuation", "")
                ?.takeIf { it.isNotBlank() && it != continuation }
                ?.let { fallbackContinuations.add(it) }
        }

        val nextToken = feedContinuations.lastOrNull() ?: fallbackContinuations.firstOrNull()
        return InnerTubeHomeFeedPage(
            videos = results.values.toList(),
            nextContinuation = nextToken
        )
    }

    /**
     * Reports video/playlist playback to YouTube's official playbackTracking endpoints
     * (videostatsPlaybackUrl + initial videostatsWatchtimeUrl) so watched videos & playlist items
     * appear in the connected Google/YouTube account watch history (FEhistory).
     */
    fun reportVideoPlayback(
        videoUrl: String,
        playlistUrl: String?,
        cookieHeader: String,
        sapisid: String,
        config: SessionConfig
    ): ActivePlaybackTrackingSession? {
        val videoId = extractVideoId(videoUrl) ?: return null
        val playlistId = playlistUrl?.let { extractPlaylistId(it) }
        val cpn = generateCpn()

        val payload = JSONObject().apply {
            put("videoId", videoId)
            put("cpn", cpn)
            if (!playlistId.isNullOrBlank()) {
                put("playlistId", playlistId)
            }
            put("playbackContext", JSONObject().apply {
                put("contentPlaybackContext", JSONObject().apply {
                    put("html5Preference", "HTML5_PREF_WANTS")
                    put("referer", "$ORIGIN/watch?v=$videoId")
                })
            })
        }

        val playerJson = postInnerTube(
            endpoint = "player",
            cookieHeader = cookieHeader,
            sapisid = sapisid,
            config = config,
            payloadExtra = payload
        ) ?: return null

        val playbackTracking = playerJson.optJSONObject("playbackTracking") ?: return null
        val playbackBaseUrl = playbackTracking
            .optJSONObject("videostatsPlaybackUrl")
            ?.optString("baseUrl", "")
            .orEmpty()
        val watchtimeBaseUrl = playbackTracking
            .optJSONObject("videostatsWatchtimeUrl")
            ?.optString("baseUrl", "")
            .orEmpty()

        if (playbackBaseUrl.isNotBlank()) {
            val playbackPingUrl = appendTrackingParams(
                baseUrl = playbackBaseUrl,
                params = buildMap {
                    put("ns", "yt")
                    put("el", "detailpage")
                    put("cpn", cpn)
                    put("ver", "2")
                    put("c", "WEB")
                    put("cver", config.clientVersion)
                    put("hl", "it")
                    put("gl", "IT")
                    put("fmt", "243")
                    if (!playlistId.isNullOrBlank()) {
                        put("list", playlistId)
                    }
                }
            )
            if (playbackPingUrl != null) {
                executeTrustedGet(playbackPingUrl, cookieHeader)
            }
        }

        if (watchtimeBaseUrl.isNotBlank()) {
            val initialWatchtimeUrl = appendTrackingParams(
                baseUrl = watchtimeBaseUrl,
                params = buildMap {
                    put("ns", "yt")
                    put("el", "detailpage")
                    put("cpn", cpn)
                    put("ver", "2")
                    put("c", "WEB")
                    put("cver", config.clientVersion)
                    put("hl", "it")
                    put("gl", "IT")
                    put("st", "0")
                    put("et", "5")
                    put("cmt", "5")
                    put("state", "playing")
                    if (!playlistId.isNullOrBlank()) {
                        put("list", playlistId)
                    }
                }
            )
            if (initialWatchtimeUrl != null) {
                executeTrustedGet(initialWatchtimeUrl, cookieHeader)
            }
            return ActivePlaybackTrackingSession(
                videoId = videoId,
                playlistId = playlistId,
                cpn = cpn,
                watchtimeBaseUrl = watchtimeBaseUrl,
                clientVersion = config.clientVersion
            )
        }

        return null
    }

    /**
     * Sends a periodic watchtime heartbeat so YouTube saves exact resume timestamps.
     */
    fun reportWatchtimeProgress(
        session: ActivePlaybackTrackingSession,
        startSec: Long,
        endSec: Long,
        cookieHeader: String
    ): Boolean {
        val safeStart = startSec.coerceAtLeast(0L)
        val safeEnd = endSec.coerceAtLeast(safeStart + 1L)
        val pingUrl = appendTrackingParams(
            baseUrl = session.watchtimeBaseUrl,
            params = buildMap {
                put("ns", "yt")
                put("el", "detailpage")
                put("cpn", session.cpn)
                put("ver", "2")
                put("c", "WEB")
                put("cver", session.clientVersion)
                put("hl", "it")
                put("gl", "IT")
                put("st", safeStart.toString())
                put("et", safeEnd.toString())
                put("cmt", safeEnd.toString())
                put("state", "playing")
                if (!session.playlistId.isNullOrBlank()) {
                    put("list", session.playlistId)
                }
            }
        ) ?: return false
        return executeTrustedGet(pingUrl, cookieHeader)
    }

    /**
     * Adds or removes a video from the account's Watch Later ("WL") playlist.
     */
    fun syncWatchLater(
        videoUrl: String,
        add: Boolean,
        cookieHeader: String,
        sapisid: String,
        config: SessionConfig
    ): Boolean {
        val videoId = extractVideoId(videoUrl) ?: return false
        val actionObj = JSONObject().apply {
            if (add) {
                put("action", "ACTION_ADD_VIDEO")
                put("addedVideoId", videoId)
            } else {
                put("action", "ACTION_REMOVE_VIDEO_BY_VIDEO_ID")
                put("removedVideoId", videoId)
            }
        }
        val payload = JSONObject().apply {
            put("playlistId", "WL")
            put("actions", JSONArray().put(actionObj))
        }
        return postInnerTube(
            endpoint = "browse/edit_playlist",
            cookieHeader = cookieHeader,
            sapisid = sapisid,
            config = config,
            payloadExtra = payload
        ) != null
    }

    /**
     * Saves or removes a playlist from the account library via YouTube's playlist like/save endpoint.
     */
    fun syncSavedPlaylist(
        playlistUrl: String,
        save: Boolean,
        cookieHeader: String,
        sapisid: String,
        config: SessionConfig
    ): Boolean {
        val playlistId = extractPlaylistId(playlistUrl) ?: return false
        if (playlistId == "WL" || playlistId == "LL" || playlistId == "LM") return false
        val payload = JSONObject().apply {
            put("target", JSONObject().apply {
                put("playlistId", playlistId)
            })
        }
        return postInnerTube(
            endpoint = if (save) "like/like" else "like/removelike",
            cookieHeader = cookieHeader,
            sapisid = sapisid,
            config = config,
            payloadExtra = payload
        ) != null
    }

    /**
     * Subscribes or unsubscribes on the connected YouTube account.
     */
    fun syncSubscription(
        channelUrl: String,
        subscribe: Boolean,
        cookieHeader: String,
        sapisid: String,
        config: SessionConfig
    ): Boolean {
        val channelId = resolveChannelBrowseId(channelUrl, cookieHeader, sapisid, config) ?: return false
        val payload = JSONObject().apply {
            put("channelIds", JSONArray().put(channelId))
            if (subscribe) {
                put("params", "EgIIAA%3D%3D")
            }
        }
        return postInnerTube(
            endpoint = if (subscribe) "subscription/subscribe" else "subscription/unsubscribe",
            cookieHeader = cookieHeader,
            sapisid = sapisid,
            config = config,
            payloadExtra = payload
        ) != null
    }

    private fun resolveChannelBrowseId(
        channelUrl: String,
        cookieHeader: String,
        sapisid: String,
        config: SessionConfig
    ): String? {
        val directMatch = Regex("(UC[A-Za-z0-9_-]{20,})").find(channelUrl)?.groupValues?.get(1)
        if (!directMatch.isNullOrBlank()) return directMatch

        val safeUrl = validateYouTubeWebUrl(channelUrl) ?: return null
        val json = postInnerTube(
            endpoint = "navigation/resolve_url",
            cookieHeader = cookieHeader,
            sapisid = sapisid,
            config = config,
            payloadExtra = JSONObject().put("url", safeUrl)
        ) ?: return null

        val resolvedId = json.optJSONObject("endpoint")
            ?.optJSONObject("browseEndpoint")
            ?.optString("browseId", "")
            .orEmpty()
        return resolvedId.takeIf { it.startsWith("UC") && it.length >= 16 }
    }

    /**
     * Creates a new playlist on the connected YouTube account and returns its YouTube playlistId (e.g. "PL...").
     */
    fun createPlaylist(
        title: String,
        videoUrls: List<String>,
        cookieHeader: String,
        sapisid: String,
        config: SessionConfig
    ): String? {
        val cleanTitle = title.trim()
        if (cleanTitle.isBlank()) return null
        val videoIds = videoUrls.mapNotNull { extractVideoId(it) }.distinct()
        val payload = JSONObject().apply {
            put("title", cleanTitle)
            put("privacyStatus", "PRIVATE")
            if (videoIds.isNotEmpty()) {
                put("videoIds", JSONArray(videoIds))
            }
        }
        val json = postInnerTube(
            endpoint = "playlist/create",
            cookieHeader = cookieHeader,
            sapisid = sapisid,
            config = config,
            payloadExtra = payload
        ) ?: return null

        val directId = json.optString("playlistId", "").trim()
        if (directId.isNotBlank()) return directId

        var foundId: String? = null
        walkJson(json) { obj ->
            if (foundId == null) {
                val candidate = obj.optString("createdPlaylistId", "")
                    .ifBlank { obj.optString("playlistId", "") }
                    .trim()
                if (candidate.startsWith("PL") && candidate.length >= 12) {
                    foundId = candidate
                }
            }
        }
        return foundId
    }

    /**
     * Adds or removes a video/Short from a specific YouTube playlist owned by the user.
     */
    fun editPlaylistVideo(
        youtubePlaylistId: String,
        videoUrl: String,
        add: Boolean,
        cookieHeader: String,
        sapisid: String,
        config: SessionConfig
    ): Boolean {
        val playlistId = extractPlaylistId(youtubePlaylistId) ?: return false
        if (playlistId == "WL" || playlistId == "LL" || playlistId == "LM") return false
        val videoId = extractVideoId(videoUrl) ?: return false

        val actionObj = JSONObject().apply {
            if (add) {
                put("action", "ACTION_ADD_VIDEO")
                put("addedVideoId", videoId)
            } else {
                put("action", "ACTION_REMOVE_VIDEO_BY_VIDEO_ID")
                put("removedVideoId", videoId)
            }
        }
        val payload = JSONObject().apply {
            put("playlistId", playlistId)
            put("actions", JSONArray().put(actionObj))
        }
        return postInnerTube(
            endpoint = "browse/edit_playlist",
            cookieHeader = cookieHeader,
            sapisid = sapisid,
            config = config,
            payloadExtra = payload
        ) != null
    }

    /**
     * Renames an existing playlist on the connected YouTube account.
     */
    fun renamePlaylist(
        youtubePlaylistId: String,
        newTitle: String,
        cookieHeader: String,
        sapisid: String,
        config: SessionConfig
    ): Boolean {
        val playlistId = extractPlaylistId(youtubePlaylistId) ?: return false
        val cleanTitle = newTitle.trim()
        if (cleanTitle.isBlank()) return false

        val actionObj = JSONObject().apply {
            put("action", "ACTION_SET_PLAYLIST_NAME")
            put("playlistName", cleanTitle)
        }
        val payload = JSONObject().apply {
            put("playlistId", playlistId)
            put("actions", JSONArray().put(actionObj))
        }
        return postInnerTube(
            endpoint = "browse/edit_playlist",
            cookieHeader = cookieHeader,
            sapisid = sapisid,
            config = config,
            payloadExtra = payload
        ) != null
    }

    /**
     * Deletes a playlist from the connected YouTube account.
     */
    fun deletePlaylist(
        youtubePlaylistId: String,
        cookieHeader: String,
        sapisid: String,
        config: SessionConfig
    ): Boolean {
        val playlistId = extractPlaylistId(youtubePlaylistId) ?: return false
        if (playlistId == "WL" || playlistId == "LL" || playlistId == "LM") return false
        val payload = JSONObject().apply {
            put("playlistId", playlistId)
        }
        return postInnerTube(
            endpoint = "playlist/delete",
            cookieHeader = cookieHeader,
            sapisid = sapisid,
            config = config,
            payloadExtra = payload
        ) != null
    }

    fun extractVideoId(urlOrId: String): String? {
        val trimmed = urlOrId.trim()
        if (trimmed.isBlank() || trimmed.startsWith("offline://")) return null
        if (Regex("^[A-Za-z0-9_-]{11}$").matches(trimmed)) return trimmed
        val uri = runCatching { Uri.parse(trimmed) }.getOrNull() ?: return null
        val host = uri.host?.lowercase().orEmpty()
        if (!isTrustedYouTubeHost(host)) return null

        uri.getQueryParameter("v")
            ?.takeIf { Regex("^[A-Za-z0-9_-]{11}$").matches(it) }
            ?.let { return it }

        val segments = uri.pathSegments.orEmpty()
        if (host == "youtu.be" && segments.isNotEmpty()) {
            return segments.firstOrNull()?.takeIf { Regex("^[A-Za-z0-9_-]{11}$").matches(it) }
        }
        if (segments.size >= 2 && segments[0] in setOf("shorts", "embed", "live", "v")) {
            return segments[1].takeIf { Regex("^[A-Za-z0-9_-]{11}$").matches(it) }
        }
        return null
    }

    fun extractPlaylistId(urlOrId: String): String? {
        val trimmed = urlOrId.trim()
        if (trimmed.isBlank() || trimmed.startsWith("offline://")) return null
        if (Regex("^[A-Za-z0-9_-]{10,}$").matches(trimmed)) return trimmed
        val uri = runCatching { Uri.parse(trimmed) }.getOrNull() ?: return null
        val host = uri.host?.lowercase().orEmpty()
        if (!isTrustedYouTubeHost(host)) return null
        return uri.getQueryParameter("list")
            ?.takeIf { Regex("^[A-Za-z0-9_-]{2,}$").matches(it) }
    }

    private fun validateYouTubeWebUrl(url: String): String? {
        val uri = runCatching { Uri.parse(url.trim()) }.getOrNull() ?: return null
        if (!uri.scheme.equals("https", ignoreCase = true)) return null
        val host = uri.host?.lowercase() ?: return null
        if (!isTrustedYouTubeHost(host)) return null
        return uri.toString()
    }

    private fun isTrustedYouTubeHost(host: String): Boolean {
        return host == "youtube.com" ||
            host.endsWith(".youtube.com") ||
            host == "youtu.be"
    }

    private fun appendTrackingParams(baseUrl: String, params: Map<String, String>): String? {
        val uri = runCatching { Uri.parse(baseUrl.trim()) }.getOrNull() ?: return null
        if (!uri.scheme.equals("https", ignoreCase = true)) return null
        val host = uri.host?.lowercase() ?: return null
        if (!isTrustedYouTubeHost(host)) return null

        val builder = uri.buildUpon()
        params.forEach { (key, value) ->
            if (uri.getQueryParameter(key) == null) {
                builder.appendQueryParameter(key, value)
            }
        }
        return builder.build().toString()
    }

    private fun executeTrustedGet(url: String, cookieHeader: String): Boolean {
        val uri = runCatching { Uri.parse(url) }.getOrNull() ?: return false
        val host = uri.host?.lowercase() ?: return false
        if (!uri.scheme.equals("https", ignoreCase = true) || !isTrustedYouTubeHost(host)) {
            return false
        }
        val req = Request.Builder()
            .url(url)
            .get()
            .header("Cookie", cookieHeader)
            .header("Origin", ORIGIN)
            .header("Referer", "$ORIGIN/")
            .header("User-Agent", DESKTOP_USER_AGENT)
            .build()

        return try {
            client.newCall(req).execute().use { resp ->
                if (resp.code == 401 || resp.code == 403) {
                    throw YouTubeAuthExpiredException("Sessione YouTube scaduta (${resp.code})")
                }
                resp.isSuccessful
            }
        } catch (expired: YouTubeAuthExpiredException) {
            throw expired
        } catch (_: Exception) {
            false
        }
    }

    private fun generateCpn(): String {
        val alphabet = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789-_"
        val random = SecureRandom()
        return buildString(16) {
            repeat(16) {
                append(alphabet[random.nextInt(alphabet.length)])
            }
        }
    }

    private fun fetchVideoFeed(
        browseId: String,
        cookieHeader: String,
        sapisid: String,
        config: SessionConfig,
        maxPages: Int
    ): List<VideoMock> {
        val results = LinkedHashMap<String, VideoMock>()
        var continuation: String? = null
        var page = 0

        while (page < maxPages) {
            val payload = JSONObject().apply {
                if (continuation == null) {
                    put("browseId", browseId)
                } else {
                    put("continuation", continuation)
                }
            }
            val json = postInnerTube(
                endpoint = "browse",
                cookieHeader = cookieHeader,
                sapisid = sapisid,
                config = config,
                payloadExtra = payload
            ) ?: break

            val (pageVideos, next) = parseVideoFeedJson(json, currentContinuation = continuation)
            pageVideos.forEach { video ->
                if (video.id.isNotBlank()) {
                    results.putIfAbsent(video.id, video)
                }
            }

            if (next.isNullOrBlank()) break
            continuation = next
            page++
        }

        return results.values.toList()
    }

    internal fun parseVideoFeedJson(
        json: JSONObject,
        currentContinuation: String? = null
    ): Pair<List<VideoMock>, String?> {
        val results = LinkedHashMap<String, VideoMock>()
        val feedContinuations = mutableListOf<String>()
        val fallbackContinuations = mutableListOf<String>()

        walkHomeFeedJson(json) { obj ->
            parseVideoFromNode(obj)?.let { video ->
                if (video.id.isNotBlank()) {
                    results.putIfAbsent(video.id, video)
                }
            }
            obj.optJSONObject("continuationItemRenderer")?.let { contItem ->
                val token = contItem.optJSONObject("continuationEndpoint")
                    ?.optJSONObject("continuationCommand")
                    ?.optString("token", "")
                    .orEmpty()
                    .ifBlank {
                        contItem.optJSONObject("button")
                            ?.optJSONObject("buttonRenderer")
                            ?.optJSONObject("command")
                            ?.optJSONObject("continuationCommand")
                            ?.optString("token", "")
                            .orEmpty()
                    }
                if (token.isNotBlank() && token != currentContinuation) {
                    feedContinuations.add(token)
                }
            }
            obj.optJSONObject("nextContinuationData")?.optString("continuation", "")
                ?.takeIf { it.isNotBlank() && it != currentContinuation }
                ?.let { fallbackContinuations.add(it) }
        }

        val next = feedContinuations.lastOrNull() ?: fallbackContinuations.firstOrNull()
        return results.values.toList() to next
    }

    private fun fetchPlaylistFeed(
        browseId: String,
        cookieHeader: String,
        sapisid: String,
        config: SessionConfig,
        maxPages: Int
    ): List<VideoMock> {
        val results = LinkedHashMap<String, VideoMock>()
        var continuation: String? = null
        var page = 0

        while (page < maxPages) {
            val payload = JSONObject().apply {
                if (continuation == null) {
                    put("browseId", browseId)
                } else {
                    put("continuation", continuation)
                }
            }
            val json = postInnerTube(
                endpoint = "browse",
                cookieHeader = cookieHeader,
                sapisid = sapisid,
                config = config,
                payloadExtra = payload
            ) ?: break

            val continuations = mutableListOf<String>()
            walkJson(json) { obj ->
                parsePlaylistFromNode(obj)?.let { pl ->
                    if (pl.id.isNotBlank()) {
                        results.putIfAbsent(pl.id, pl)
                    }
                }
                extractContinuation(obj)?.let { continuations.add(it) }
            }

            val next = continuations.firstOrNull { it != continuation }
            if (next.isNullOrBlank()) break
            continuation = next
            page++
        }

        return results.values.toList()
    }

    private fun postInnerTube(
        endpoint: String,
        cookieHeader: String,
        sapisid: String,
        config: SessionConfig,
        payloadExtra: JSONObject
    ): JSONObject? {
        val urlBuilder = StringBuilder("https://www.youtube.com/youtubei/v1/").append(endpoint)
        if (!config.apiKey.isNullOrBlank()) {
            urlBuilder.append("?key=").append(config.apiKey)
        }

        val bodyJson = JSONObject(payloadExtra.toString()).apply {
            put("context", JSONObject().apply {
                put("client", JSONObject().apply {
                    put("clientName", "WEB")
                    put("clientVersion", config.clientVersion)
                    put("hl", "it")
                    put("gl", "IT")
                    if (!config.visitorData.isNullOrBlank()) {
                        put("visitorData", config.visitorData)
                    }
                })
                put("user", JSONObject().apply {
                    put("lockedSafetyMode", false)
                })
            })
        }

        val authHeader = buildSapisidAuthHeader(cookieHeader, sapisid)
        val reqBuilder = Request.Builder()
            .url(urlBuilder.toString())
            .post(bodyJson.toString().toRequestBody(jsonMediaType))
            .header("Cookie", cookieHeader)
            .header("Authorization", authHeader)
            .header("Origin", ORIGIN)
            .header("Referer", "$ORIGIN/")
            .header("X-Origin", ORIGIN)
            .header("X-Goog-AuthUser", "0")
            .header("User-Agent", DESKTOP_USER_AGENT)
            .header("Accept-Language", "it-IT,it;q=0.9,en;q=0.8")
            .header("Content-Type", "application/json")

        if (!config.visitorData.isNullOrBlank()) {
            reqBuilder.header("X-Goog-Visitor-Id", config.visitorData)
        }
        if (!config.delegatedSessionId.isNullOrBlank()) {
            reqBuilder.header("X-Goog-PageId", config.delegatedSessionId)
        }

        client.newCall(reqBuilder.build()).execute().use { response ->
            if (response.code == 401 || response.code == 403) {
                throw YouTubeAuthExpiredException("Sessione YouTube scaduta (${response.code})")
            }
            if (!response.isSuccessful) return null
            val raw = response.body?.string() ?: return null
            return try {
                JSONObject(raw)
            } catch (_: Exception) {
                null
            }
        }
    }

    private fun buildSapisidAuthHeader(cookieHeader: String, primarySapisid: String): String {
        val ts = System.currentTimeMillis() / 1000L
        val cookies = parseCookiesMap(cookieHeader)
        val parts = mutableListOf<String>()
        val sapisid = cookies["SAPISID"]?.takeIf { it.isNotBlank() } ?: primarySapisid
        if (sapisid.isNotBlank()) {
            parts += "SAPISIDHASH ${ts}_${sha1Hex("$ts $sapisid $ORIGIN")}"
        }
        cookies["__Secure-1PAPISID"]?.takeIf { it.isNotBlank() }?.let { oneP ->
            parts += "SAPISID1PHASH ${ts}_${sha1Hex("$ts $oneP $ORIGIN")}"
        }
        cookies["__Secure-3PAPISID"]?.takeIf { it.isNotBlank() }?.let { threeP ->
            parts += "SAPISID3PHASH ${ts}_${sha1Hex("$ts $threeP $ORIGIN")}"
        }
        return parts.joinToString(" ")
    }

    internal fun parseCookiesMap(cookieHeader: String): Map<String, String> {
        val map = LinkedHashMap<String, String>()
        cookieHeader.split(';').forEach { segment ->
            val idx = segment.indexOf('=')
            if (idx > 0) {
                val key = segment.substring(0, idx).trim()
                val value = segment.substring(idx + 1).trim()
                if (key.isNotEmpty() && value.isNotEmpty()) {
                    map[key] = value
                }
            }
        }
        return map
    }

    private fun sha1Hex(input: String): String {
        val bytes = MessageDigest.getInstance("SHA-1").digest(input.toByteArray(Charsets.UTF_8))
        return bytes.joinToString("") { "%02x".format(it) }
    }

    private fun parseChannelFromNode(obj: JSONObject): SubscribedChannel? {
        val renderer = obj.optJSONObject("gridChannelRenderer")
            ?: obj.optJSONObject("channelRenderer")
            ?: obj.optJSONObject("compactChannelRenderer")
            ?: obj.optJSONObject("channelListItemRenderer")

        if (renderer != null) {
            val channelId = renderer.optString("channelId", "")
            val navUrl = renderer.optJSONObject("navigationEndpoint")
                ?.optJSONObject("commandMetadata")
                ?.optJSONObject("webCommandMetadata")
                ?.optString("url", "")
                .orEmpty()
            val browseId = renderer.optJSONObject("navigationEndpoint")
                ?.optJSONObject("browseEndpoint")
                ?.optString("browseId", "")
                .orEmpty()

            val canonicalUrl = canonicalChannelUrl(channelId, browseId, navUrl) ?: return null
            val name = extractText(renderer.optJSONObject("title"))
                .ifBlank { extractText(renderer.optJSONObject("displayName")) }
                .ifBlank { return null }
            val avatar = bestThumbnailUrl(renderer.optJSONObject("thumbnail"))
            val subsCount = parseSubscriberCount(
                extractText(renderer.optJSONObject("subscriberCountText"))
            )
            return SubscribedChannel(
                channelUrl = canonicalUrl,
                channelName = name,
                avatarUrl = avatar,
                subscriberCount = subsCount
            )
        }

        // Modern lockupViewModel fallback for channel cards
        val lockup = obj.optJSONObject("lockupViewModel") ?: return null
        val contentType = lockup.optString("contentType", "")
        if (!contentType.contains("CHANNEL", ignoreCase = true)) return null
        val contentId = lockup.optString("contentId", "")
        val url = canonicalChannelUrl(contentId, contentId, "") ?: return null
        val metadata = lockup.optJSONObject("metadata")?.optJSONObject("lockupMetadataViewModel")
        val title = metadata?.optJSONObject("title")?.optString("content", "").orEmpty().ifBlank { return null }
        val avatar = findFirstThumbnailUrl(lockup.optJSONObject("contentImage"))
        return SubscribedChannel(
            channelUrl = url,
            channelName = title,
            avatarUrl = avatar,
            subscriberCount = 0L
        )
    }

    private fun parseVideoFromNode(obj: JSONObject): VideoMock? {
        val pv = obj.optJSONObject("playlistVideoRenderer")
        if (pv != null) {
            val videoId = pv.optString("videoId", "").takeIf { it.isNotBlank() } ?: return null
            val navUrl = pv.optJSONObject("navigationEndpoint")
                ?.optJSONObject("commandMetadata")
                ?.optJSONObject("webCommandMetadata")
                ?.optString("url", "")
                .orEmpty()
            val isShort = navUrl.contains("/shorts/")
            val title = extractText(pv.optJSONObject("title")).ifBlank { "Video" }
            val byline = pv.optJSONObject("shortBylineText") ?: pv.optJSONObject("longBylineText")
            val author = extractText(byline)
            val channelUrl = extractChannelUrlFromRuns(byline)
            val thumb = bestThumbnailUrl(pv.optJSONObject("thumbnail"))
            val duration = extractText(pv.optJSONObject("lengthText"))
            val views = extractText(pv.optJSONObject("videoInfo"))
            val avatar = findFirstThumbnailUrl(pv.optJSONObject("channelThumbnail"))
                .ifBlank {
                    bestThumbnailUrl(
                        pv.optJSONObject("channelThumbnailSupportedRenderers")
                            ?.optJSONObject("channelThumbnailWithLinkRenderer")
                            ?.optJSONObject("thumbnail")
                    )
                }
            return VideoMock(
                id = if (isShort) "https://www.youtube.com/shorts/$videoId" else "https://www.youtube.com/watch?v=$videoId",
                title = title,
                author = author.ifBlank { "Canale" },
                views = views,
                duration = if (isShort) "" else duration,
                thumbnailUrl = thumb.ifBlank { "https://i.ytimg.com/vi/$videoId/hqdefault.jpg" },
                avatarUrl = avatar,
                isShort = isShort,
                channelUrl = channelUrl
            )
        }

        val vr = obj.optJSONObject("videoRenderer")
            ?: obj.optJSONObject("compactVideoRenderer")
            ?: obj.optJSONObject("gridVideoRenderer")
            ?: obj.optJSONObject("videoWithContextRenderer")
        if (vr != null) {
            val videoId = vr.optString("videoId", "").takeIf { it.isNotBlank() } ?: return null
            val navUrl = vr.optJSONObject("navigationEndpoint")
                ?.optJSONObject("commandMetadata")
                ?.optJSONObject("webCommandMetadata")
                ?.optString("url", "")
                .orEmpty()
            var isShort = navUrl.contains("/shorts/")
            var overlayDuration = ""
            val overlays = vr.optJSONArray("thumbnailOverlays")
            if (overlays != null) {
                for (i in 0 until overlays.length()) {
                    val timeOverlay = overlays.optJSONObject(i)?.optJSONObject("thumbnailOverlayTimeStatusRenderer")
                        ?: continue
                    val style = timeOverlay.optString("style", "")
                    if (style.equals("SHORTS", ignoreCase = true)) {
                        isShort = true
                    } else if (overlayDuration.isBlank()) {
                        val txt = extractText(timeOverlay.optJSONObject("text"))
                        if (Regex("^\\d+(?::\\d{2}){1,2}$").matches(txt)) {
                            overlayDuration = txt
                        }
                    }
                }
            }
            val title = extractText(vr.optJSONObject("title")).ifBlank { "Video" }
            val byline = vr.optJSONObject("ownerText") ?: vr.optJSONObject("shortBylineText")
                ?: vr.optJSONObject("longBylineText")
            val author = extractText(byline)
            val channelUrl = extractChannelUrlFromRuns(byline)
            val thumb = bestThumbnailUrl(vr.optJSONObject("thumbnail"))
            val duration = extractText(vr.optJSONObject("lengthText")).ifBlank { overlayDuration }
            val views = listOf(
                extractText(vr.optJSONObject("shortViewCountText")).ifBlank { extractText(vr.optJSONObject("viewCountText")) },
                extractText(vr.optJSONObject("publishedTimeText"))
            ).filter { it.isNotBlank() }.joinToString(" • ")
            val avatar = bestThumbnailUrl(
                vr.optJSONObject("channelThumbnailSupportedRenderers")
                    ?.optJSONObject("channelThumbnailWithLinkRenderer")
                    ?.optJSONObject("thumbnail")
            ).ifBlank {
                findFirstThumbnailUrl(vr.optJSONObject("channelThumbnail"))
            }.ifBlank {
                findFirstThumbnailUrl(vr.optJSONObject("avatar"))
            }
            val resolvedAuthor = author.ifBlank { "Canale" }
            return VideoMock(
                id = if (isShort) "https://www.youtube.com/shorts/$videoId" else "https://www.youtube.com/watch?v=$videoId",
                title = title,
                author = resolvedAuthor,
                views = views,
                duration = if (isShort) "" else duration,
                thumbnailUrl = thumb.ifBlank { "https://i.ytimg.com/vi/$videoId/hqdefault.jpg" },
                avatarUrl = avatar,
                isMusic = false,
                isShort = isShort,
                channelUrl = channelUrl
            )
        }

        val reel = obj.optJSONObject("reelItemRenderer")
        if (reel != null) {
            val videoId = reel.optString("videoId", "").takeIf { it.isNotBlank() } ?: return null
            val title = extractText(reel.optJSONObject("headline")).ifBlank { "Short" }
            val views = extractText(reel.optJSONObject("viewCountText"))
            val thumb = bestThumbnailUrl(reel.optJSONObject("thumbnail"))
            return VideoMock(
                id = "https://www.youtube.com/shorts/$videoId",
                title = title,
                author = "Shorts",
                views = views,
                duration = "",
                thumbnailUrl = thumb.ifBlank { "https://i.ytimg.com/vi/$videoId/hqdefault.jpg" },
                isShort = true
            )
        }

        val shortsVm = obj.optJSONObject("shortsLockupViewModel")
        if (shortsVm != null) {
            val url = shortsVm.optJSONObject("onTap")
                ?.optJSONObject("innertubeCommand")
                ?.optJSONObject("commandMetadata")
                ?.optJSONObject("webCommandMetadata")
                ?.optString("url", "")
                .orEmpty()
            val videoId = shortsVm.optJSONObject("onTap")
                ?.optJSONObject("innertubeCommand")
                ?.optJSONObject("reelWatchEndpoint")
                ?.optString("videoId", "")
                ?.takeIf { it.isNotBlank() }
                ?: Regex("/shorts/([A-Za-z0-9_-]{6,})").find(url)?.groupValues?.get(1)
                ?: return null
            val title = shortsVm.optJSONObject("overlayMetadata")
                ?.optJSONObject("primaryText")
                ?.optString("content", "")
                ?.takeIf { it.isNotBlank() }
                ?: shortsVm.optString("accessibilityText", "Short")
            val views = shortsVm.optJSONObject("overlayMetadata")
                ?.optJSONObject("secondaryText")
                ?.optString("content", "")
                .orEmpty()
            val thumb = findFirstThumbnailUrl(shortsVm.optJSONObject("thumbnail"))
            return VideoMock(
                id = "https://www.youtube.com/shorts/$videoId",
                title = title,
                author = "Shorts",
                views = views,
                duration = "",
                thumbnailUrl = thumb.ifBlank { "https://i.ytimg.com/vi/$videoId/hqdefault.jpg" },
                isShort = true
            )
        }

        val lockup = obj.optJSONObject("lockupViewModel")
        if (lockup != null) {
            val contentType = lockup.optString("contentType", "")
            val onTapCmd = lockup.optJSONObject("rendererContext")
                ?.optJSONObject("commandContext")
                ?.optJSONObject("onTap")
                ?.optJSONObject("innertubeCommand")
            val isVideoOrShortLockup = contentType == "LOCKUP_CONTENT_TYPE_VIDEO" ||
                contentType == "LOCKUP_CONTENT_TYPE_SHORT" ||
                (contentType.isBlank() && (onTapCmd?.has("watchEndpoint") == true || onTapCmd?.has("reelWatchEndpoint") == true))
            if (isVideoOrShortLockup) {
                val videoId = lockup.optString("contentId", "").takeIf { it.isNotBlank() }
                    ?: onTapCmd?.optJSONObject("watchEndpoint")?.optString("videoId", "")?.takeIf { it.isNotBlank() }
                    ?: onTapCmd?.optJSONObject("reelWatchEndpoint")?.optString("videoId", "")?.takeIf { it.isNotBlank() }
                    ?: return null
                val onTapUrl = onTapCmd?.optJSONObject("commandMetadata")
                    ?.optJSONObject("webCommandMetadata")
                    ?.optString("url", "")
                    .orEmpty()
                val (badgeDuration, badgeIsShort) = extractLockupThumbnailMeta(lockup.optJSONObject("contentImage"))
                val isShort = contentType.contains("SHORT") ||
                    onTapCmd?.has("reelWatchEndpoint") == true ||
                    onTapUrl.contains("/shorts/") ||
                    badgeIsShort
                val meta = lockup.optJSONObject("metadata")?.optJSONObject("lockupMetadataViewModel")
                val title = meta?.optJSONObject("title")?.optString("content", "").orEmpty().ifBlank { "Video" }
                val metadataRows = meta?.optJSONObject("metadata")
                    ?.optJSONObject("contentMetadataViewModel")
                    ?.optJSONArray("metadataRows")
                val author = metadataRows?.optJSONObject(0)?.optJSONArray("metadataParts")
                    ?.optJSONObject(0)?.optJSONObject("text")?.optString("content", "").orEmpty()
                val views = metadataRows?.optJSONObject(1)?.optJSONArray("metadataParts")
                    ?.let { parts ->
                        buildList {
                            for (i in 0 until parts.length()) {
                                val text = parts.optJSONObject(i)?.optJSONObject("text")?.optString("content", "").orEmpty()
                                if (text.isNotBlank()) add(text)
                            }
                        }.joinToString(" • ")
                    }.orEmpty()
                val (avatar, channelUrl) = extractLockupAvatarAndChannelUrl(meta)
                val thumb = findFirstThumbnailUrl(lockup.optJSONObject("contentImage"))
                val resolvedAuthor = author.ifBlank { "Canale" }
                return VideoMock(
                    id = if (isShort) "https://www.youtube.com/shorts/$videoId" else "https://www.youtube.com/watch?v=$videoId",
                    title = title,
                    author = resolvedAuthor,
                    views = views,
                    duration = if (isShort) "" else badgeDuration,
                    thumbnailUrl = thumb.ifBlank { "https://i.ytimg.com/vi/$videoId/hqdefault.jpg" },
                    avatarUrl = avatar,
                    isMusic = false,
                    isShort = isShort,
                    channelUrl = channelUrl
                )
            }
        }

        return null
    }

    private fun parsePlaylistFromNode(obj: JSONObject): VideoMock? {
        val pl = obj.optJSONObject("playlistRenderer")
            ?: obj.optJSONObject("gridPlaylistRenderer")
        if (pl != null) {
            val playlistId = pl.optString("playlistId", "").takeIf { it.isNotBlank() } ?: return null
            if (playlistId == "WL" || playlistId == "LL" || playlistId == "LM") return null
            val title = extractText(pl.optJSONObject("title")).ifBlank { return null }
            val byline = pl.optJSONObject("shortBylineText") ?: pl.optJSONObject("longBylineText")
            val author = extractText(byline).ifBlank { "Playlist" }
            val channelUrl = extractChannelUrlFromRuns(byline)
            val avatar = findFirstThumbnailUrl(pl.optJSONObject("channelThumbnail"))
                .ifBlank {
                    bestThumbnailUrl(
                        pl.optJSONObject("channelThumbnailSupportedRenderers")
                            ?.optJSONObject("channelThumbnailWithLinkRenderer")
                            ?.optJSONObject("thumbnail")
                    )
                }
            val countText = extractText(pl.optJSONObject("videoCountText"))
                .ifBlank { pl.optString("videoCount", "") }
            val count = Regex("(\\d+)").find(countText.replace(".", "").replace(",", ""))
                ?.groupValues?.get(1)?.toLongOrNull() ?: 0L
            val thumb = findFirstThumbnailUrl(pl.optJSONObject("thumbnailRenderer"))
                .ifBlank { bestThumbnailUrl(pl.optJSONObject("thumbnail")) }
                .ifBlank {
                    val arr = pl.optJSONArray("thumbnails")
                    if (arr != null && arr.length() > 0) bestThumbnailUrl(arr.optJSONObject(0)) else ""
                }
            return VideoMock(
                id = "https://www.youtube.com/playlist?list=$playlistId",
                title = title,
                author = author,
                views = if (count > 0) "$count video" else "Playlist",
                duration = "",
                thumbnailUrl = thumb,
                avatarUrl = avatar,
                isPlaylist = true,
                videoCount = count,
                channelUrl = channelUrl
            )
        }

        val lockup = obj.optJSONObject("lockupViewModel")
        if (lockup != null && lockup.optString("contentType", "").contains("PLAYLIST", ignoreCase = true)) {
            val playlistId = lockup.optString("contentId", "").takeIf { it.isNotBlank() } ?: return null
            if (playlistId == "WL" || playlistId == "LL" || playlistId == "LM") return null
            val meta = lockup.optJSONObject("metadata")?.optJSONObject("lockupMetadataViewModel")
            val title = meta?.optJSONObject("title")?.optString("content", "").orEmpty().ifBlank { return null }
            val metadataRows = meta?.optJSONObject("metadata")
                ?.optJSONObject("contentMetadataViewModel")
                ?.optJSONArray("metadataRows")
            val author = metadataRows?.optJSONObject(0)?.optJSONArray("metadataParts")
                ?.optJSONObject(0)?.optJSONObject("text")?.optString("content", "").orEmpty()
                .ifBlank { "Playlist" }
            val (avatar, channelUrl) = extractLockupAvatarAndChannelUrl(meta)
            val thumb = findFirstThumbnailUrl(lockup.optJSONObject("contentImage"))
            return VideoMock(
                id = "https://www.youtube.com/playlist?list=$playlistId",
                title = title,
                author = author,
                views = "Playlist",
                duration = "",
                thumbnailUrl = thumb,
                avatarUrl = avatar,
                isPlaylist = true,
                channelUrl = channelUrl
            )
        }

        return null
    }

    private fun extractLockupAvatarAndChannelUrl(meta: JSONObject?): Pair<String, String> {
        if (meta == null) return "" to ""
        val imageObj = meta.optJSONObject("image")
        val decorated = imageObj?.optJSONObject("decoratedAvatarViewModel")
        val avatar = findFirstThumbnailUrl(decorated ?: imageObj)
        val onTapCmd = decorated?.optJSONObject("rendererContext")
            ?.optJSONObject("commandContext")
            ?.optJSONObject("onTap")
            ?.optJSONObject("innertubeCommand")
        var channelUrl = extractCanonicalUrlFromCommand(onTapCmd).orEmpty()

        if (channelUrl.isBlank()) {
            val rows = meta.optJSONObject("metadata")
                ?.optJSONObject("contentMetadataViewModel")
                ?.optJSONArray("metadataRows")
            if (rows != null) {
                for (r in 0 until rows.length()) {
                    val parts = rows.optJSONObject(r)?.optJSONArray("metadataParts") ?: continue
                    for (p in 0 until parts.length()) {
                        val cmdRuns = parts.optJSONObject(p)
                            ?.optJSONObject("text")
                            ?.optJSONArray("commandRuns")
                            ?: continue
                        for (c in 0 until cmdRuns.length()) {
                            val cmd = cmdRuns.optJSONObject(c)
                                ?.optJSONObject("onTap")
                                ?.optJSONObject("innertubeCommand")
                            val candidate = extractCanonicalUrlFromCommand(cmd)
                            if (!candidate.isNullOrBlank()) {
                                channelUrl = candidate
                                break
                            }
                        }
                        if (channelUrl.isNotBlank()) break
                    }
                    if (channelUrl.isNotBlank()) break
                }
            }
        }
        return avatar to channelUrl
    }

    private fun extractCanonicalUrlFromCommand(cmd: JSONObject?): String? {
        if (cmd == null) return null
        val browseId = cmd.optJSONObject("browseEndpoint")?.optString("browseId", "").orEmpty()
        val webUrl = cmd.optJSONObject("commandMetadata")
            ?.optJSONObject("webCommandMetadata")
            ?.optString("url", "")
            .orEmpty()
        return canonicalChannelUrl(browseId, browseId, webUrl)
    }

    private fun extractContinuation(obj: JSONObject): String? {
        val token = obj.optJSONObject("continuationCommand")?.optString("token", "")
        if (!token.isNullOrBlank()) return token
        val legacy = obj.optJSONObject("nextContinuationData")?.optString("continuation", "")
        return legacy?.takeIf { it.isNotBlank() }
    }

    private fun canonicalChannelUrl(channelId: String, browseId: String, navUrl: String): String? {
        val id = channelId.ifBlank { browseId }
        if (id.startsWith("UC") && id.length >= 10) {
            return "https://www.youtube.com/channel/$id"
        }
        if (navUrl.startsWith("/")) {
            return "https://www.youtube.com$navUrl"
        }
        if (navUrl.startsWith("http")) {
            return navUrl
        }
        return null
    }

    private fun extractChannelUrlFromRuns(obj: JSONObject?): String {
        val runs = obj?.optJSONArray("runs") ?: return ""
        for (i in 0 until runs.length()) {
            val run = runs.optJSONObject(i) ?: continue
            val nav = run.optJSONObject("navigationEndpoint") ?: continue
            val browseId = nav.optJSONObject("browseEndpoint")?.optString("browseId", "").orEmpty()
            val url = nav.optJSONObject("commandMetadata")?.optJSONObject("webCommandMetadata")
                ?.optString("url", "").orEmpty()
            canonicalChannelUrl(browseId, browseId, url)?.let { return it }
        }
        return ""
    }

    private fun parseSubscriberCount(text: String): Long {
        if (text.isBlank()) return 0L
        val lower = text.lowercase().replace("\u00a0", " ")
        val match = Regex("([0-9]+(?:[.,][0-9]+)?)\\s*(mln|m|k|mila)?").find(lower) ?: return 0L
        val rawNum = match.groupValues[1].replace(",", ".").toDoubleOrNull() ?: return 0L
        val unit = match.groupValues[2]
        val multiplier = when (unit) {
            "mln", "m" -> 1_000_000.0
            "k", "mila" -> 1_000.0
            else -> 1.0
        }
        return (rawNum * multiplier).toLong().coerceAtLeast(0L)
    }

    private fun extractText(obj: JSONObject?): String {
        if (obj == null) return ""
        val simple = obj.optString("simpleText", "")
        if (simple.isNotBlank()) return simple
        val content = obj.optString("content", "")
        if (content.isNotBlank()) return content
        val runs = obj.optJSONArray("runs") ?: return ""
        val sb = StringBuilder()
        for (i in 0 until runs.length()) {
            sb.append(runs.optJSONObject(i)?.optString("text", "") ?: "")
        }
        return sb.toString().trim()
    }

    private fun bestThumbnailUrl(thumbnailObj: JSONObject?): String {
        val arr = thumbnailObj?.optJSONArray("thumbnails") ?: return ""
        var bestUrl = ""
        var bestWidth = -1
        for (i in 0 until arr.length()) {
            val item = arr.optJSONObject(i) ?: continue
            val url = item.optString("url", "")
            val width = item.optInt("width", 0)
            if (url.isNotBlank() && width >= bestWidth) {
                bestWidth = width
                bestUrl = normalizeUrl(url)
            }
        }
        return bestUrl
    }

    private fun findFirstThumbnailUrl(root: JSONObject?): String {
        if (root == null) return ""
        var found = ""
        walkJson(root) { obj ->
            if (found.isBlank()) {
                val url = bestThumbnailUrl(obj)
                if (url.isNotBlank()) {
                    found = url
                } else if (obj.has("sources")) {
                    val sources = obj.optJSONArray("sources")
                    if (sources != null && sources.length() > 0) {
                        val candidate = sources.optJSONObject(sources.length() - 1)?.optString("url", "")
                            ?: sources.optJSONObject(0)?.optString("url", "")
                        if (!candidate.isNullOrBlank()) {
                            found = normalizeUrl(candidate)
                        }
                    }
                }
            }
        }
        return found
    }

    private fun normalizeUrl(url: String): String = when {
        url.startsWith("//") -> "https:$url"
        else -> url
    }

    private fun extractLockupThumbnailMeta(contentImage: JSONObject?): Pair<String, Boolean> {
        if (contentImage == null) return "" to false
        var duration = ""
        var isShort = false
        walkJson(contentImage) { obj ->
            val badge = obj.optJSONObject("thumbnailBadgeViewModel") ?: return@walkJson
            val style = badge.optString("badgeStyle", "")
            val text = badge.optString("text", "").trim()
            if (style.contains("SHORTS", ignoreCase = true) || text.equals("SHORTS", ignoreCase = true)) {
                isShort = true
            } else if (duration.isBlank() && Regex("^\\d+(?::\\d{2}){1,2}$").matches(text)) {
                duration = text
            }
        }
        return duration to isShort
    }

    private fun walkHomeFeedJson(node: Any?, visitor: (JSONObject) -> Unit) {
        when (node) {
            is JSONObject -> {
                visitor(node)
                val keys = node.keys()
                while (keys.hasNext()) {
                    val key = keys.next()
                    if (key in HOME_AD_RENDERER_KEYS) continue
                    walkHomeFeedJson(node.opt(key), visitor)
                }
            }
            is JSONArray -> {
                for (i in 0 until node.length()) {
                    walkHomeFeedJson(node.opt(i), visitor)
                }
            }
        }
    }

    private val HOME_AD_RENDERER_KEYS = setOf(
        "adSlotRenderer",
        "promotedSparklesWebRenderer",
        "promotedVideoRenderer",
        "compactPromotedVideoRenderer",
        "displayAdRenderer",
        "brandVideoSingletonRenderer",
        "statementBannerRenderer",
        "primetimePromoRenderer",
        "carouselAdRenderer"
    )

    private fun walkJson(node: Any?, visitor: (JSONObject) -> Unit) {
        when (node) {
            is JSONObject -> {
                visitor(node)
                val keys = node.keys()
                while (keys.hasNext()) {
                    val key = keys.next()
                    walkJson(node.opt(key), visitor)
                }
            }
            is JSONArray -> {
                for (i in 0 until node.length()) {
                    walkJson(node.opt(i), visitor)
                }
            }
        }
    }
}

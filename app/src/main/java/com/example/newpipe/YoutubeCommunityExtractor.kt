package com.example.newpipe

import com.example.VideoMock
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

data class CommunityPollOption(
    val text: String,
    val votePercentage: String = ""
)

data class CommunityPost(
    val id: String,
    val authorName: String,
    val authorAvatarUrl: String,
    val publishedTime: String,
    val contentText: String,
    val likeCount: String = "",
    val commentCount: String = "",
    val imageUrls: List<String> = emptyList(),
    val pollOptions: List<CommunityPollOption> = emptyList(),
    val pollTotalVotes: String = "",
    val attachedVideo: VideoMock? = null,
    val isSharedPost: Boolean = false,
    val sharedAuthorName: String = ""
)

data class CommunityPostsPage(
    val posts: List<CommunityPost>,
    val continuationToken: String? = null,
    val apiKey: String? = null,
    val clientVersion: String? = null
)

object YoutubeCommunityExtractor {
    private const val DESKTOP_USER_AGENT =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/128.0.0.0 Safari/537.36"

    private val client: OkHttpClient = OkHttpClient.Builder()
        .readTimeout(25, TimeUnit.SECONDS)
        .connectTimeout(20, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    fun fetchPosts(
        channelUrl: String,
        fallbackAuthorName: String,
        fallbackAvatarUrl: String
    ): CommunityPostsPage {
        val baseUrl = channelUrl.trim().trimEnd('/')
        if (baseUrl.isBlank()) return CommunityPostsPage(emptyList())

        val candidateUrls = listOf("$baseUrl/posts", "$baseUrl/community")
        for (targetUrl in candidateUrls) {
            val html = fetchHtml(targetUrl) ?: continue
            val apiKey = extractPattern(html, "\"INNERTUBE_API_KEY\":\"([^\"]+)\"")
            val clientVersion = extractPattern(html, "\"INNERTUBE_CONTEXT_CLIENT_VERSION\":\"([^\"]+)\"")
                ?: "2.20240918.00.00"

            val initialDataStr = extractInitialDataJson(html) ?: continue
            val initialData = try {
                JSONObject(initialDataStr)
            } catch (_: Exception) {
                continue
            }

            val tabs = initialData
                .optJSONObject("contents")
                ?.optJSONObject("twoColumnBrowseResultsRenderer")
                ?.optJSONArray("tabs")

            var postsTabContent: JSONObject? = null
            var browseIdToFetch: String? = null
            var paramsToFetch: String? = null

            if (tabs != null) {
                for (i in 0 until tabs.length()) {
                    val tabRenderer = tabs.optJSONObject(i)?.optJSONObject("tabRenderer") ?: continue
                    val tabUrl = tabRenderer
                        .optJSONObject("endpoint")
                        ?.optJSONObject("commandMetadata")
                        ?.optJSONObject("webCommandMetadata")
                        ?.optString("url", "")
                        ?.lowercase() ?: ""
                    val tabTitle = tabRenderer.optString("title", "").lowercase()
                    val isSelected = tabRenderer.optBoolean("selected", false)
                    val isPostsTab = tabUrl.endsWith("/posts") ||
                        tabUrl.endsWith("/community") ||
                        tabTitle == "posts" ||
                        tabTitle == "post" ||
                        tabTitle == "community" ||
                        tabTitle == "comunità"

                    if (isPostsTab || (isSelected && containsPostRenderer(tabRenderer.optJSONObject("content")))) {
                        val content = tabRenderer.optJSONObject("content")
                        if (content != null && containsPostRenderer(content)) {
                            postsTabContent = content
                            break
                        } else {
                            val browseEndpoint = tabRenderer.optJSONObject("endpoint")?.optJSONObject("browseEndpoint")
                            val bId = browseEndpoint?.optString("browseId", "")
                            val params = browseEndpoint?.optString("params", "")
                            if (!bId.isNullOrBlank()) {
                                browseIdToFetch = bId
                                paramsToFetch = params
                            }
                        }
                    }
                }
            }

            if (postsTabContent != null) {
                val posts = mutableListOf<CommunityPost>()
                val continuations = mutableListOf<String>()
                collectPostsAndContinuations(
                    node = postsTabContent,
                    channelUrl = baseUrl,
                    fallbackAuthorName = fallbackAuthorName,
                    fallbackAvatarUrl = fallbackAvatarUrl,
                    outPosts = posts,
                    outContinuations = continuations
                )
                if (posts.isNotEmpty() || continuations.isNotEmpty()) {
                    return CommunityPostsPage(
                        posts = posts.distinctBy { it.id },
                        continuationToken = continuations.lastOrNull(),
                        apiKey = apiKey,
                        clientVersion = clientVersion
                    )
                }
            }

            if (!apiKey.isNullOrBlank() && !browseIdToFetch.isNullOrBlank()) {
                val browseJson = executeBrowse(
                    apiKey = apiKey,
                    clientVersion = clientVersion,
                    browseId = browseIdToFetch,
                    params = paramsToFetch,
                    continuation = null
                )
                if (browseJson != null) {
                    val posts = mutableListOf<CommunityPost>()
                    val continuations = mutableListOf<String>()
                    collectPostsAndContinuations(
                        node = browseJson,
                        channelUrl = baseUrl,
                        fallbackAuthorName = fallbackAuthorName,
                        fallbackAvatarUrl = fallbackAvatarUrl,
                        outPosts = posts,
                        outContinuations = continuations
                    )
                    if (posts.isNotEmpty() || continuations.isNotEmpty()) {
                        return CommunityPostsPage(
                            posts = posts.distinctBy { it.id },
                            continuationToken = continuations.lastOrNull(),
                            apiKey = apiKey,
                            clientVersion = clientVersion
                        )
                    }
                }
            }
        }

        return CommunityPostsPage(emptyList())
    }

    fun loadMorePosts(
        channelUrl: String,
        continuationToken: String,
        apiKey: String,
        clientVersion: String,
        fallbackAuthorName: String,
        fallbackAvatarUrl: String
    ): CommunityPostsPage {
        if (continuationToken.isBlank() || apiKey.isBlank()) {
            return CommunityPostsPage(emptyList())
        }
        val browseJson = executeBrowse(
            apiKey = apiKey,
            clientVersion = clientVersion,
            browseId = null,
            params = null,
            continuation = continuationToken
        ) ?: return CommunityPostsPage(emptyList())

        val posts = mutableListOf<CommunityPost>()
        val continuations = mutableListOf<String>()
        collectPostsAndContinuations(
            node = browseJson,
            channelUrl = channelUrl,
            fallbackAuthorName = fallbackAuthorName,
            fallbackAvatarUrl = fallbackAvatarUrl,
            outPosts = posts,
            outContinuations = continuations
        )
        return CommunityPostsPage(
            posts = posts.distinctBy { it.id },
            continuationToken = continuations.lastOrNull(),
            apiKey = apiKey,
            clientVersion = clientVersion
        )
    }

    private fun fetchHtml(url: String): String? {
        return try {
            val request = Request.Builder()
                .url(url)
                .header("User-Agent", DESKTOP_USER_AGENT)
                .header("Accept-Language", "it-IT,it;q=0.9,en-US;q=0.8,en;q=0.7")
                .header("Cookie", "CONSENT=YES+cb; SOCS=CAI")
                .get()
                .build()
            client.newCall(request).execute().use { response ->
                if (response.isSuccessful) response.body?.string() else null
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun executeBrowse(
        apiKey: String,
        clientVersion: String,
        browseId: String?,
        params: String?,
        continuation: String?
    ): JSONObject? {
        return try {
            val payload = JSONObject().apply {
                put(
                    "context",
                    JSONObject().put(
                        "client",
                        JSONObject().apply {
                            put("clientName", "WEB")
                            put("clientVersion", clientVersion)
                            put("hl", "it")
                            put("gl", "IT")
                        }
                    )
                )
                if (!browseId.isNullOrBlank()) {
                    put("browseId", browseId)
                }
                if (!params.isNullOrBlank()) {
                    put("params", params)
                }
                if (!continuation.isNullOrBlank()) {
                    put("continuation", continuation)
                }
            }
            val request = Request.Builder()
                .url("https://www.youtube.com/youtubei/v1/browse?key=$apiKey")
                .header("User-Agent", DESKTOP_USER_AGENT)
                .header("Accept-Language", "it-IT,it;q=0.9,en-US;q=0.8,en;q=0.7")
                .header("Content-Type", "application/json")
                .post(payload.toString().toRequestBody("application/json; charset=utf-8".toMediaType()))
                .build()
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return null
                val body = response.body?.string() ?: return null
                JSONObject(body)
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun extractPattern(text: String, pattern: String): String? {
        return Regex(pattern).find(text)?.groupValues?.getOrNull(1)
    }

    private fun extractInitialDataJson(html: String): String? {
        val markers = listOf(
            "var ytInitialData = ",
            "window[\"ytInitialData\"] = ",
            "ytInitialData = "
        )
        for (marker in markers) {
            val idx = html.indexOf(marker)
            if (idx >= 0) {
                val start = html.indexOf('{', idx + marker.length)
                if (start >= 0) {
                    var depth = 0
                    var inString = false
                    var escaped = false
                    for (pos in start until html.length) {
                        val c = html[pos]
                        if (escaped) {
                            escaped = false
                            continue
                        }
                        if (c == '\\' && inString) {
                            escaped = true
                            continue
                        }
                        if (c == '"') {
                            inString = !inString
                            continue
                        }
                        if (!inString) {
                            if (c == '{') depth++
                            else if (c == '}') {
                                depth--
                                if (depth == 0) {
                                    return html.substring(start, pos + 1)
                                }
                            }
                        }
                    }
                }
            }
        }
        return null
    }

    private fun containsPostRenderer(node: JSONObject?): Boolean {
        if (node == null) return false
        val str = node.toString()
        return str.contains("backstagePostRenderer") || str.contains("sharedPostRenderer")
    }

    private fun collectPostsAndContinuations(
        node: Any?,
        channelUrl: String,
        fallbackAuthorName: String,
        fallbackAvatarUrl: String,
        outPosts: MutableList<CommunityPost>,
        outContinuations: MutableList<String>
    ) {
        when (node) {
            is JSONObject -> {
                if (node.has("backstagePostRenderer")) {
                    parseBackstagePost(
                        renderer = node.getJSONObject("backstagePostRenderer"),
                        channelUrl = channelUrl,
                        fallbackAuthorName = fallbackAuthorName,
                        fallbackAvatarUrl = fallbackAvatarUrl,
                        isShared = false,
                        sharedBy = ""
                    )?.let { outPosts.add(it) }
                    return
                }
                if (node.has("sharedPostRenderer")) {
                    val shared = node.getJSONObject("sharedPostRenderer")
                    val sharedBy = readText(shared.optJSONObject("displayName"))
                        .ifBlank { fallbackAuthorName }
                    val originalPost = shared.optJSONObject("originalPost")
                        ?.optJSONObject("backstagePostRenderer")
                    if (originalPost != null) {
                        parseBackstagePost(
                            renderer = originalPost,
                            channelUrl = channelUrl,
                            fallbackAuthorName = fallbackAuthorName,
                            fallbackAvatarUrl = fallbackAvatarUrl,
                            isShared = true,
                            sharedBy = sharedBy
                        )?.let { outPosts.add(it) }
                    }
                    return
                }
                if (node.has("continuationItemRenderer")) {
                    val token = node.getJSONObject("continuationItemRenderer")
                        .optJSONObject("continuationEndpoint")
                        ?.optJSONObject("continuationCommand")
                        ?.optString("token", "")
                    if (!token.isNullOrBlank()) {
                        outContinuations.add(token)
                    }
                }
                val keys = node.keys()
                while (keys.hasNext()) {
                    val key = keys.next()
                    collectPostsAndContinuations(
                        node = node.opt(key),
                        channelUrl = channelUrl,
                        fallbackAuthorName = fallbackAuthorName,
                        fallbackAvatarUrl = fallbackAvatarUrl,
                        outPosts = outPosts,
                        outContinuations = outContinuations
                    )
                }
            }
            is JSONArray -> {
                for (i in 0 until node.length()) {
                    collectPostsAndContinuations(
                        node = node.opt(i),
                        channelUrl = channelUrl,
                        fallbackAuthorName = fallbackAuthorName,
                        fallbackAvatarUrl = fallbackAvatarUrl,
                        outPosts = outPosts,
                        outContinuations = outContinuations
                    )
                }
            }
        }
    }

    private fun parseBackstagePost(
        renderer: JSONObject,
        channelUrl: String,
        fallbackAuthorName: String,
        fallbackAvatarUrl: String,
        isShared: Boolean,
        sharedBy: String
    ): CommunityPost? {
        val postId = renderer.optString("postId", "").ifBlank {
            "post_${renderer.toString().hashCode()}"
        }
        val authorName = readText(renderer.optJSONObject("authorText")).ifBlank { fallbackAuthorName }
        val authorAvatarUrl = pickBestThumbnailUrl(
            renderer.optJSONObject("authorThumbnail")?.optJSONArray("thumbnails")
        ).ifBlank { fallbackAvatarUrl }
        val publishedTime = readText(renderer.optJSONObject("publishedTimeText"))
        val contentText = readText(renderer.optJSONObject("contentText")).trim()
        val likeCount = readText(renderer.optJSONObject("voteCount")).trim()

        val commentCount = readText(
            renderer.optJSONObject("actionButtons")
                ?.optJSONObject("commentActionButtonsRenderer")
                ?.optJSONObject("replyButton")
                ?.optJSONObject("buttonRenderer")
                ?.optJSONObject("text")
        ).trim()

        val attachment = renderer.optJSONObject("backstageAttachment")
        val imageUrls = mutableListOf<String>()
        val pollOptions = mutableListOf<CommunityPollOption>()
        var pollTotalVotes = ""
        var attachedVideo: VideoMock? = null

        if (attachment != null) {
            // Single image
            attachment.optJSONObject("backstageImageRenderer")
                ?.optJSONObject("image")
                ?.optJSONArray("thumbnails")
                ?.let { thumbs ->
                    val url = pickBestThumbnailUrl(thumbs)
                    if (url.isNotBlank()) imageUrls.add(url)
                }

            // Multi-image post
            attachment.optJSONObject("postMultiImageRenderer")
                ?.optJSONArray("images")
                ?.let { imagesArr ->
                    for (i in 0 until imagesArr.length()) {
                        val url = pickBestThumbnailUrl(
                            imagesArr.optJSONObject(i)
                                ?.optJSONObject("backstageImageRenderer")
                                ?.optJSONObject("image")
                                ?.optJSONArray("thumbnails")
                        )
                        if (url.isNotBlank()) imageUrls.add(url)
                    }
                }

            // Poll attachment
            attachment.optJSONObject("pollRenderer")?.let { poll ->
                pollTotalVotes = readText(poll.optJSONObject("totalVotes")).trim()
                val choices = poll.optJSONArray("choices")
                if (choices != null) {
                    for (i in 0 until choices.length()) {
                        val choice = choices.optJSONObject(i) ?: continue
                        val label = readText(choice.optJSONObject("text")).trim()
                        val pct = readText(choice.optJSONObject("votePercentageIfSelected")).trim()
                            .ifBlank { choice.optString("votePercentageIfSelected", "").trim() }
                        if (label.isNotBlank()) {
                            pollOptions.add(CommunityPollOption(text = label, votePercentage = pct))
                        }
                    }
                }
            }

            // Quiz attachment
            attachment.optJSONObject("quizRenderer")?.let { quiz ->
                pollTotalVotes = readText(quiz.optJSONObject("totalVotes")).trim()
                val choices = quiz.optJSONArray("choices")
                if (choices != null) {
                    for (i in 0 until choices.length()) {
                        val choice = choices.optJSONObject(i) ?: continue
                        val label = readText(choice.optJSONObject("text")).trim()
                        if (label.isNotBlank()) {
                            pollOptions.add(CommunityPollOption(text = label))
                        }
                    }
                }
            }

            // Attached video
            attachment.optJSONObject("videoRenderer")?.let { vid ->
                val videoId = vid.optString("videoId", "")
                if (videoId.isNotBlank()) {
                    val title = readText(vid.optJSONObject("title")).ifBlank { "Video" }
                    val thumb = pickBestThumbnailUrl(
                        vid.optJSONObject("thumbnail")?.optJSONArray("thumbnails")
                    )
                    val duration = readText(vid.optJSONObject("lengthText")).trim()
                    val views = listOf(
                        readText(vid.optJSONObject("shortViewCountText")).ifBlank {
                            readText(vid.optJSONObject("viewCountText"))
                        }.trim(),
                        readText(vid.optJSONObject("publishedTimeText")).trim()
                    ).filter { it.isNotBlank() }.joinToString(" • ")

                    val isShort = vid.optJSONObject("navigationEndpoint")
                        ?.optJSONObject("reelWatchEndpoint") != null

                    attachedVideo = VideoMock(
                        id = if (isShort) {
                            "https://www.youtube.com/shorts/$videoId"
                        } else {
                            "https://www.youtube.com/watch?v=$videoId"
                        },
                        title = title,
                        author = authorName,
                        views = views,
                        duration = duration,
                        thumbnailUrl = thumb,
                        avatarUrl = authorAvatarUrl,
                        isShort = isShort,
                        channelUrl = channelUrl
                    )
                }
            }
        }

        if (contentText.isBlank() && imageUrls.isEmpty() && pollOptions.isEmpty() && attachedVideo == null) {
            return null
        }

        return CommunityPost(
            id = postId,
            authorName = authorName,
            authorAvatarUrl = authorAvatarUrl,
            publishedTime = publishedTime,
            contentText = contentText,
            likeCount = likeCount,
            commentCount = commentCount,
            imageUrls = imageUrls,
            pollOptions = pollOptions,
            pollTotalVotes = pollTotalVotes,
            attachedVideo = attachedVideo,
            isSharedPost = isShared,
            sharedAuthorName = sharedBy
        )
    }

    private fun readText(obj: JSONObject?): String {
        if (obj == null) return ""
        val simple = obj.optString("simpleText", "")
        if (simple.isNotBlank()) return simple
        val runs = obj.optJSONArray("runs") ?: return ""
        return buildString {
            for (i in 0 until runs.length()) {
                val runObj = runs.optJSONObject(i) ?: continue
                append(runObj.optString("text", ""))
            }
        }
    }

    private fun pickBestThumbnailUrl(thumbnails: JSONArray?): String {
        if (thumbnails == null || thumbnails.length() == 0) return ""
        var bestUrl = ""
        var bestWidth = -1
        for (i in 0 until thumbnails.length()) {
            val item = thumbnails.optJSONObject(i) ?: continue
            val rawUrl = item.optString("url", "")
            val w = item.optInt("width", 0)
            if (rawUrl.isNotBlank() && w >= bestWidth) {
                bestWidth = w
                bestUrl = normalizeUrl(rawUrl)
            }
        }
        return bestUrl
    }

    private fun normalizeUrl(url: String): String {
        return when {
            url.startsWith("//") -> "https:$url"
            else -> url
        }
    }
}

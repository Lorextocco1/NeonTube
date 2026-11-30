package com.example.ytaccount

import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.net.Uri
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.R
import com.example.ui.NeonLaserDivider
import com.example.ui.diffusedNeonBoxGlow
import com.example.ui.diffusedNeonCircleGlow
import com.example.ui.neonRimBrush
import com.example.ui.neonSurfaceSheen

private const val YOUTUBE_SIGNIN_URL =
    "https://accounts.google.com/ServiceLogin?service=youtube&uilel=3&passive=true&continue=https%3A%2F%2Fm.youtube.com%2Fsignin%3Faction_handle_signin%3Dtrue%26app%3Dm&hl=it"

private val ALLOWED_AUTH_HOST_SUFFIXES = listOf(
    "youtube.com",
    "google.com",
    "google.it",
    "gstatic.com",
    "googleusercontent.com",
    "googleapis.com",
    "youtu.be"
)

private fun isTrustedAuthUrl(url: String?): Boolean {
    if (url.isNullOrBlank()) return false
    val uri = try {
        Uri.parse(url)
    } catch (_: Exception) {
        return false
    }
    if (!uri.scheme.equals("https", ignoreCase = true)) return false
    val host = uri.host?.lowercase() ?: return false
    return ALLOWED_AUTH_HOST_SUFFIXES.any { suffix ->
        host == suffix || host.endsWith(".$suffix")
    }
}

private fun extractAuthenticatedSession(): Pair<String, String>? {
    val cookieManager = CookieManager.getInstance()
    val wwwCookies = cookieManager.getCookie("https://www.youtube.com").orEmpty()
    val mobileCookies = cookieManager.getCookie("https://m.youtube.com").orEmpty()
    val mergedMap = LinkedHashMap<String, String>()
    YouTubeInnerTubeClient.parseCookiesMap(mobileCookies).forEach { (k, v) -> mergedMap[k] = v }
    YouTubeInnerTubeClient.parseCookiesMap(wwwCookies).forEach { (k, v) -> mergedMap[k] = v }

    if (mergedMap.isEmpty()) return null

    val sapisid = mergedMap["SAPISID"]
        ?: mergedMap["__Secure-3PAPISID"]
        ?: mergedMap["__Secure-1PAPISID"]
        ?: return null

    val hasLoginSession = !mergedMap["SID"].isNullOrBlank() ||
        !mergedMap["__Secure-3PSID"].isNullOrBlank() ||
        !mergedMap["__Secure-1PSID"].isNullOrBlank()

    if (!hasLoginSession) return null

    val header = mergedMap.entries.joinToString("; ") { "${it.key}=${it.value}" }
    return header to sapisid
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun YouTubeSignInDialog(
    onDismiss: () -> Unit,
    onCookiesCaptured: (cookieHeader: String, sapisid: String) -> Unit
) {
    val primary = MaterialTheme.colorScheme.primary
    val secondary = MaterialTheme.colorScheme.secondary
    var loadProgress by remember { mutableFloatStateOf(0f) }
    var hasDelivered by remember { mutableStateOf(false) }
    var statusHint by remember { mutableStateOf<String?>(null) }
    var webViewRef by remember { mutableStateOf<WebView?>(null) }

    fun tryCaptureAndFinish(requireYouTubeHost: Boolean, currentUrl: String?): Boolean {
        if (hasDelivered) return true
        val uri = currentUrl?.let { runCatching { Uri.parse(it) }.getOrNull() }
        val host = uri?.host?.lowercase().orEmpty()
        val path = uri?.path?.lowercase().orEmpty()
        if (requireYouTubeHost &&
            (!host.endsWith("youtube.com") || path.startsWith("/signin"))
        ) {
            return false
        }

        CookieManager.getInstance().flush()
        val captured = extractAuthenticatedSession() ?: return false
        hasDelivered = true
        onCookiesCaptured(captured.first, captured.second)
        return true
    }

    DisposableEffect(Unit) {
        onDispose {
            webViewRef?.apply {
                stopLoading()
                destroy()
            }
            webViewRef = null
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            dismissOnBackPress = true,
            dismissOnClickOutside = false
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .statusBarsPadding()
                .testTag("youtube_signin_dialog")
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .size(48.dp)
                        .diffusedNeonCircleGlow(
                            glowColor = primary,
                            glowRadius = 9.dp,
                            glowAlpha = 0.26f,
                            shadowAlpha = 0.4f
                        )
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.surface)
                        .border(
                            width = 1.dp,
                            brush = neonRimBrush(primary, secondary, topAlpha = 0.7f, bottomAlpha = 0.3f),
                            shape = CircleShape
                        )
                        .testTag("youtube_signin_close_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = stringResource(R.string.yt_account_dialog_close),
                        tint = primary
                    )
                }

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.yt_account_dialog_title),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onBackground,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = statusHint ?: stringResource(R.string.yt_account_dialog_hint),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.7f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                val verifyShape = RoundedCornerShape(20.dp)
                Row(
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .diffusedNeonBoxGlow(
                            startColor = primary,
                            endColor = secondary,
                            cornerRadius = 20.dp,
                            glowRadius = 9.dp,
                            glowAlpha = 0.24f,
                            shadowAlpha = 0.38f,
                            shadowOffsetY = 2.dp
                        )
                        .clip(verifyShape)
                        .background(primary.copy(alpha = 0.16f), verifyShape)
                        .neonSurfaceSheen(primary, secondary, sheenAlpha = 0.05f, accentAlpha = 0.07f)
                        .border(
                            width = 1.dp,
                            brush = neonRimBrush(primary, secondary, topAlpha = 0.78f, bottomAlpha = 0.38f),
                            shape = verifyShape
                        )
                        .clickable {
                            if (!tryCaptureAndFinish(requireYouTubeHost = false, currentUrl = webViewRef?.url)) {
                                statusHint = "Completa prima il login su Google/YouTube"
                            }
                        }
                        .padding(horizontal = 12.dp, vertical = 8.dp)
                        .testTag("youtube_signin_verify_button"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Check,
                        contentDescription = stringResource(R.string.yt_account_dialog_verify),
                        tint = primary,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = stringResource(R.string.yt_account_dialog_verify),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = primary
                    )
                }
            }

            if (loadProgress in 0.01f..0.99f) {
                LinearProgressIndicator(
                    progress = { loadProgress },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(2.dp),
                    color = primary,
                    trackColor = MaterialTheme.colorScheme.surface
                )
            } else {
                NeonLaserDivider()
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
            ) {
                AndroidView(
                    modifier = Modifier.fillMaxSize(),
                    factory = { ctx ->
                        WebView(ctx).apply {
                            layoutParams = ViewGroup.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT,
                                ViewGroup.LayoutParams.MATCH_PARENT
                            )
                            val cookieManager = CookieManager.getInstance()
                            cookieManager.setAcceptCookie(true)
                            cookieManager.setAcceptThirdPartyCookies(this, true)

                            settings.javaScriptEnabled = true
                            settings.domStorageEnabled = true
                            settings.databaseEnabled = true
                            settings.allowFileAccess = false
                            settings.allowContentAccess = false
                            settings.useWideViewPort = true
                            settings.loadWithOverviewMode = true
                            settings.userAgentString = settings.userAgentString
                                ?.replace("; wv", "")
                                ?.replace("Version/4.0 ", "")
                                ?: settings.userAgentString

                            webChromeClient = object : WebChromeClient() {
                                override fun onProgressChanged(view: WebView?, newProgress: Int) {
                                    loadProgress = newProgress / 100f
                                }
                            }

                            webViewClient = object : WebViewClient() {
                                override fun shouldOverrideUrlLoading(
                                    view: WebView?,
                                    request: WebResourceRequest?
                                ): Boolean {
                                    val target = request?.url?.toString()
                                    return !isTrustedAuthUrl(target)
                                }

                                override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                                    tryCaptureAndFinish(requireYouTubeHost = true, currentUrl = url)
                                }

                                override fun onPageFinished(view: WebView?, url: String?) {
                                    tryCaptureAndFinish(requireYouTubeHost = true, currentUrl = url)
                                }

                                override fun doUpdateVisitedHistory(
                                    view: WebView?,
                                    url: String?,
                                    isReload: Boolean
                                ) {
                                    tryCaptureAndFinish(requireYouTubeHost = true, currentUrl = url)
                                }
                            }

                            webViewRef = this
                            loadUrl(YOUTUBE_SIGNIN_URL)
                        }
                    }
                )
            }
        }
    }
}

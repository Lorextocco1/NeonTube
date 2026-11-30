package com.example.player

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.ForwardingPlayer
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.datasource.TransferListener
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.drm.DrmSessionManagerProvider
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.source.MediaSource
import androidx.media3.exoplayer.source.MergingMediaSource
import androidx.media3.exoplayer.upstream.LoadErrorHandlingPolicy
import androidx.media3.session.DefaultMediaNotificationProvider
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import com.example.MainActivity
import com.example.R

@OptIn(UnstableApi::class)
class NeonMediaService : MediaSessionService() {

    companion object {
        const val MEDIA_CHANNEL_ID = "neontube_media_playback"
        private const val MEDIA_NOTIFICATION_ID = 4001
        const val EXTRA_OFFLINE_AUDIO_URI = "com.example.player.EXTRA_OFFLINE_AUDIO_URI"
        const val EXTRA_AUDIO_STREAM_URI = "com.example.player.EXTRA_AUDIO_STREAM_URI"

        private const val WEB_CHROME_UA =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Safari/537.36"

        fun resolveUserAgentForUrl(url: String): String {
            return when {
                url.contains("c=ANDROID", ignoreCase = true) ->
                    "com.google.android.youtube/19.29.37 (Linux; U; Android 14) gzip"
                url.contains("c=IOS", ignoreCase = true) ->
                    "com.google.ios.youtube/19.29.1 (iPhone16,2; U; CPU iOS 17_5_1 like Mac OS X)"
                url.contains("c=TVHTML5", ignoreCase = true) ->
                    "Mozilla/5.0 (ChromiumStylePlatform) Cobalt/Version"
                else -> WEB_CHROME_UA
            }
        }
    }

    private class StreamRoutingDataSource(
        private val context: Context
    ) : DataSource {
        private val listeners = mutableListOf<TransferListener>()
        private var delegate: DataSource? = null

        override fun addTransferListener(transferListener: TransferListener) {
            if (!listeners.contains(transferListener)) {
                listeners.add(transferListener)
            }
            delegate?.addTransferListener(transferListener)
        }

        override fun open(dataSpec: DataSpec): Long {
            val uriStr = dataSpec.uri.toString()
            val scheme = dataSpec.uri.scheme?.lowercase()
            val target = if (scheme == "http" || scheme == "https") {
                DefaultHttpDataSource.Factory()
                    .setUserAgent(resolveUserAgentForUrl(uriStr))
                    .setAllowCrossProtocolRedirects(true)
                    .setConnectTimeoutMs(15_000)
                    .setReadTimeoutMs(15_000)
                    .createDataSource()
            } else {
                DefaultDataSource.Factory(context).createDataSource()
            }
            listeners.forEach { target.addTransferListener(it) }
            delegate = target
            return target.open(dataSpec)
        }

        override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
            return delegate?.read(buffer, offset, length) ?: C.RESULT_END_OF_INPUT
        }

        override fun getUri(): Uri? = delegate?.uri

        override fun getResponseHeaders(): MutableMap<String, MutableList<String>> {
            return delegate?.responseHeaders ?: mutableMapOf()
        }

        override fun close() {
            try {
                delegate?.close()
            } finally {
                delegate = null
            }
        }
    }

    private var exoPlayer: ExoPlayer? = null
    private var mediaSession: MediaSession? = null

    override fun onCreate() {
        super.onCreate()
        ensureMediaNotificationChannel()

        val notificationProvider = DefaultMediaNotificationProvider.Builder(this)
            .setChannelId(MEDIA_CHANNEL_ID)
            .setChannelName(R.string.media_notification_channel_name)
            .setNotificationId(MEDIA_NOTIFICATION_ID)
            .build()
            .apply {
                setSmallIcon(R.drawable.ic_notification_neon)
            }
        setMediaNotificationProvider(notificationProvider)

        val audioAttributes = AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
            .build()

        val routingDataSourceFactory = DataSource.Factory { StreamRoutingDataSource(this) }
        val baseMediaSourceFactory = DefaultMediaSourceFactory(routingDataSourceFactory)
        val dualTrackMediaSourceFactory = object : MediaSource.Factory {
            override fun setDrmSessionManagerProvider(drmSessionManagerProvider: DrmSessionManagerProvider): MediaSource.Factory {
                baseMediaSourceFactory.setDrmSessionManagerProvider(drmSessionManagerProvider)
                return this
            }

            override fun setLoadErrorHandlingPolicy(loadErrorHandlingPolicy: LoadErrorHandlingPolicy): MediaSource.Factory {
                baseMediaSourceFactory.setLoadErrorHandlingPolicy(loadErrorHandlingPolicy)
                return this
            }

            override fun getSupportedTypes(): IntArray = baseMediaSourceFactory.supportedTypes

            override fun createMediaSource(mediaItem: MediaItem): MediaSource {
                val extras = mediaItem.mediaMetadata.extras
                val extraAudioUri = extras?.getString(EXTRA_AUDIO_STREAM_URI)
                    ?: extras?.getString(EXTRA_OFFLINE_AUDIO_URI)
                val primarySource = baseMediaSourceFactory.createMediaSource(mediaItem)
                if (!extraAudioUri.isNullOrBlank()) {
                    val audioItem = MediaItem.fromUri(Uri.parse(extraAudioUri))
                    val audioSource = baseMediaSourceFactory.createMediaSource(audioItem)
                    return MergingMediaSource(true, primarySource, audioSource)
                }
                return primarySource
            }
        }

        val player = ExoPlayer.Builder(this)
            .setMediaSourceFactory(dualTrackMediaSourceFactory)
            .setAudioAttributes(audioAttributes, true)
            .setHandleAudioBecomingNoisy(true)
            .build()
        exoPlayer = player

        val forwardingPlayer = object : ForwardingPlayer(player) {
            override fun isCommandAvailable(command: Int): Boolean {
                return when (command) {
                    COMMAND_SEEK_TO_NEXT, COMMAND_SEEK_TO_NEXT_MEDIA_ITEM ->
                        PlaybackNotificationBridge.hasNextProvider() || super.isCommandAvailable(command)
                    COMMAND_SEEK_TO_PREVIOUS, COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM ->
                        PlaybackNotificationBridge.hasPreviousProvider() ||
                            wrappedPlayer.currentPosition > 3000L ||
                            super.isCommandAvailable(command)
                    else -> super.isCommandAvailable(command)
                }
            }

            override fun getAvailableCommands(): Player.Commands {
                return super.getAvailableCommands().buildUpon()
                    .addAll(
                        COMMAND_SEEK_TO_NEXT,
                        COMMAND_SEEK_TO_NEXT_MEDIA_ITEM,
                        COMMAND_SEEK_TO_PREVIOUS,
                        COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM
                    )
                    .build()
            }

            override fun hasNextMediaItem(): Boolean {
                return PlaybackNotificationBridge.hasNextProvider() || super.hasNextMediaItem()
            }

            override fun hasPreviousMediaItem(): Boolean {
                return PlaybackNotificationBridge.hasPreviousProvider() || super.hasPreviousMediaItem()
            }

            override fun seekToNext() {
                if (PlaybackNotificationBridge.hasNextProvider()) {
                    PlaybackNotificationBridge.requestNext()
                } else {
                    super.seekToNext()
                }
            }

            override fun seekToNextMediaItem() {
                seekToNext()
            }

            override fun seekToPrevious() {
                if (PlaybackNotificationBridge.hasPreviousProvider()) {
                    PlaybackNotificationBridge.requestPrevious()
                } else if (wrappedPlayer.currentPosition > 3000L) {
                    wrappedPlayer.seekTo(0L)
                } else {
                    super.seekToPrevious()
                }
            }

            override fun seekToPreviousMediaItem() {
                seekToPrevious()
            }
        }

        val sessionActivityIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val sessionActivityPendingIntent = PendingIntent.getActivity(
            this,
            MEDIA_NOTIFICATION_ID,
            sessionActivityIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        mediaSession = MediaSession.Builder(this, forwardingPlayer)
            .setSessionActivity(sessionActivityPendingIntent)
            .build()
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? {
        return mediaSession
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        val player = mediaSession?.player
        if (player == null || !player.playWhenReady || player.mediaItemCount == 0 || player.playbackState == Player.STATE_ENDED) {
            stopSelf()
        }
    }

    override fun onDestroy() {
        mediaSession?.run {
            player.release()
            release()
        }
        mediaSession = null
        exoPlayer = null
        super.onDestroy()
    }

    private fun ensureMediaNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
            if (manager.getNotificationChannel(MEDIA_CHANNEL_ID) == null) {
                val channel = NotificationChannel(
                    MEDIA_CHANNEL_ID,
                    getString(R.string.media_notification_channel_name),
                    NotificationManager.IMPORTANCE_LOW
                ).apply {
                    description = getString(R.string.media_notification_channel_desc)
                    setShowBadge(false)
                }
                manager.createNotificationChannel(channel)
            }
        }
    }
}

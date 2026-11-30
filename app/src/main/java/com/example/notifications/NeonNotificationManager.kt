package com.example.notifications

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.Rect
import android.graphics.RectF
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.os.Build
import android.provider.Settings
import android.view.View
import android.widget.RemoteViews
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.Person
import androidx.core.content.ContextCompat
import androidx.core.graphics.drawable.IconCompat
import androidx.core.graphics.drawable.toBitmap
import coil.imageLoader
import coil.request.ImageRequest
import coil.request.SuccessResult
import coil.size.Scale
import com.example.MainActivity
import com.example.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.atomic.AtomicInteger

sealed interface NotificationDispatchResult {
    data object Success : NotificationDispatchResult
    data object PermissionMissing : NotificationDispatchResult
    data object SystemNotificationsDisabled : NotificationDispatchResult
    data object ChannelMuted : NotificationDispatchResult
    data class Failed(val reason: String) : NotificationDispatchResult
}

object NeonNotificationManager {
    private const val LEGACY_CHANNEL_ID = "neontube_new_uploads_high"
    const val CHANNEL_ID = "neontube_alerts_headsup_v2"
    const val ACTION_OPEN_FROM_NOTIFICATION = "com.example.ACTION_OPEN_CHANNEL_NOTIFICATION"

    const val EXTRA_VIDEO_URL = "extra_notif_video_url"
    const val EXTRA_IS_SHORT = "extra_notif_is_short"
    const val EXTRA_VIDEO_TITLE = "extra_notif_video_title"
    const val EXTRA_CHANNEL_NAME = "extra_notif_channel_name"
    const val EXTRA_CHANNEL_URL = "extra_notif_channel_url"
    const val EXTRA_THUMBNAIL_URL = "extra_notif_thumbnail_url"
    const val EXTRA_AVATAR_URL = "extra_notif_avatar_url"

    private const val NEON_CYAN = 0xFF00E5FF.toInt()
    private const val NEON_PINK = 0xFFFF007F.toInt()

    private val testNotificationCounter = AtomicInteger(1000)

    fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            // Remove older channel that may have been cached without sound/heads-up config
            if (manager.getNotificationChannel(LEGACY_CHANNEL_ID) != null) {
                manager.deleteNotificationChannel(LEGACY_CHANNEL_ID)
            }
            val existing = manager.getNotificationChannel(CHANNEL_ID)
            if (existing == null) {
                val soundUri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
                val audioAttributes = AudioAttributes.Builder()
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .setUsage(AudioAttributes.USAGE_NOTIFICATION)
                    .build()
                val channel = NotificationChannel(
                    CHANNEL_ID,
                    context.getString(R.string.notification_channel_name),
                    NotificationManager.IMPORTANCE_HIGH
                ).apply {
                    description = context.getString(R.string.notification_channel_desc)
                    enableLights(true)
                    lightColor = NEON_CYAN
                    enableVibration(true)
                    vibrationPattern = longArrayOf(0, 160, 80, 180)
                    setSound(soundUri, audioAttributes)
                    lockscreenVisibility = Notification.VISIBILITY_PUBLIC
                    setShowBadge(true)
                    setBypassDnd(false)
                }
                manager.createNotificationChannel(channel)
            }
        }
    }

    fun hasNotificationPermission(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    fun isChannelMuted(context: Context): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val channel = manager.getNotificationChannel(CHANNEL_ID) ?: return false
            return channel.importance < NotificationManager.IMPORTANCE_HIGH
        }
        return false
    }

    fun openNotificationSettings(context: Context) {
        val intent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Intent(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS).apply {
                putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                putExtra(Settings.EXTRA_CHANNEL_ID, CHANNEL_ID)
            }
        } else {
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                data = android.net.Uri.fromParts("package", context.packageName, null)
            }
        }
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        try {
            context.startActivity(intent)
        } catch (_: Exception) {
        }
    }

    suspend fun showNewContentNotification(
        context: Context,
        channelName: String,
        channelUrl: String,
        avatarUrl: String,
        contentTitle: String,
        contentUrl: String,
        thumbnailUrl: String,
        isShort: Boolean,
        isTest: Boolean = false
    ): NotificationDispatchResult {
        if (!hasNotificationPermission(context)) {
            return NotificationDispatchResult.PermissionMissing
        }
        ensureChannel(context)

        val compatManager = NotificationManagerCompat.from(context)
        if (!compatManager.areNotificationsEnabled()) {
            return NotificationDispatchResult.SystemNotificationsDisabled
        }
        if (isChannelMuted(context)) {
            return NotificationDispatchResult.ChannelMuted
        }

        // Strict Binder-safe bitmap sizes (< 340 KB total across all RemoteViews)
        val rawAvatar = loadBitmap(context, avatarUrl, targetWidth = 84, targetHeight = 84)
        val avatarBitmap = rawAvatar?.let { toCircularBitmap(it, targetPx = 72) }

        val rawThumb = loadBitmap(context, thumbnailUrl, targetWidth = 320, targetHeight = 180)
        val collapsedThumbBitmap = rawThumb?.let { toRoundedBitmap(it, maxW = 144, maxH = 81, cornerRadiusPx = 12f) }
        val expandedThumbBitmap = rawThumb?.let { toRoundedBitmap(it, maxW = 288, maxH = 162, cornerRadiusPx = 18f) }

        val badgeLabel = buildString {
            append(
                context.getString(
                    if (isShort) R.string.notification_badge_short else R.string.notification_badge_video
                )
            )
            if (isTest) append(" • TEST")
        }
        val badgeBgRes = if (isShort) R.drawable.bg_neon_badge_pink else R.drawable.bg_neon_badge_cyan
        val accentColor = if (isShort) NEON_PINK else NEON_CYAN
        val safeChannelName = channelName.ifBlank { context.getString(R.string.app_name) }
        val safeTitle = contentTitle.ifBlank { safeChannelName }

        val launchIntent = Intent(context, MainActivity::class.java).apply {
            action = ACTION_OPEN_FROM_NOTIFICATION
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_VIDEO_URL, contentUrl)
            putExtra(EXTRA_IS_SHORT, isShort)
            putExtra(EXTRA_VIDEO_TITLE, safeTitle)
            putExtra(EXTRA_CHANNEL_NAME, safeChannelName)
            putExtra(EXTRA_CHANNEL_URL, channelUrl)
            putExtra(EXTRA_THUMBNAIL_URL, thumbnailUrl)
            putExtra(EXTRA_AVATAR_URL, avatarUrl)
        }

        val notificationId = if (isTest) {
            testNotificationCounter.incrementAndGet()
        } else {
            ((contentUrl.hashCode() and 0x0FFFFFFF) % 90000) + 10000
        }

        val pendingIntent = PendingIntent.getActivity(
            context,
            notificationId,
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        fun populateCompactViews(layoutId: Int): RemoteViews {
            return RemoteViews(context.packageName, layoutId).apply {
                setTextViewText(R.id.notif_channel_name, safeChannelName)
                setTextViewText(R.id.notif_title, safeTitle)
                setTextViewText(R.id.notif_type_badge, badgeLabel)
                setInt(R.id.notif_type_badge, "setBackgroundResource", badgeBgRes)
                setTextColor(R.id.notif_type_badge, accentColor)
                if (avatarBitmap != null) {
                    setImageViewBitmap(R.id.notif_avatar, avatarBitmap)
                } else {
                    setImageViewResource(R.id.notif_avatar, R.drawable.ic_notification_neon)
                }
                if (collapsedThumbBitmap != null) {
                    setViewVisibility(R.id.notif_thumb_container, View.VISIBLE)
                    setImageViewBitmap(R.id.notif_thumbnail, collapsedThumbBitmap)
                } else {
                    setViewVisibility(R.id.notif_thumb_container, View.GONE)
                }
            }
        }

        val collapsedViews = populateCompactViews(R.layout.notification_neon_collapsed)
        val headsUpViews = populateCompactViews(R.layout.notification_neon_headsup)

        val expandedViews = RemoteViews(context.packageName, R.layout.notification_neon_expanded).apply {
            setTextViewText(R.id.notif_channel_name, safeChannelName)
            setTextViewText(R.id.notif_title, safeTitle)
            setTextViewText(R.id.notif_type_badge, badgeLabel)
            setInt(R.id.notif_type_badge, "setBackgroundResource", badgeBgRes)
            setTextColor(R.id.notif_type_badge, accentColor)
            setTextViewText(
                R.id.notif_app_tag,
                if (isTest) "${context.getString(R.string.app_name)} • Test avviso"
                else context.getString(R.string.app_name)
            )
            if (avatarBitmap != null) {
                setImageViewBitmap(R.id.notif_avatar, avatarBitmap)
            } else {
                setImageViewResource(R.id.notif_avatar, R.drawable.ic_notification_neon)
            }
            if (expandedThumbBitmap != null) {
                setViewVisibility(R.id.notif_thumb_container, View.VISIBLE)
                setImageViewBitmap(R.id.notif_thumbnail, expandedThumbBitmap)
            } else {
                setViewVisibility(R.id.notif_thumb_container, View.GONE)
            }
        }

        val nowMs = System.currentTimeMillis()
        val customNotification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification_neon)
            .setColor(accentColor)
            .setContentTitle("$safeChannelName • $badgeLabel")
            .setContentText(safeTitle)
            .setSubText(context.getString(R.string.app_name))
            .setTicker("$safeChannelName: $safeTitle")
            .setWhen(nowMs)
            .setShowWhen(true)
            .setSortKey("0")
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setCategory(NotificationCompat.CATEGORY_MESSAGE)
            .setDefaults(NotificationCompat.DEFAULT_ALL)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setCustomContentView(collapsedViews)
            .setCustomBigContentView(expandedViews)
            .setCustomHeadsUpContentView(headsUpViews)
            .setContentIntent(pendingIntent)
            .setAutoCancel(true)
            .build()

        return try {
            compatManager.notify(notificationId, customNotification)
            NotificationDispatchResult.Success
        } catch (_: SecurityException) {
            NotificationDispatchResult.PermissionMissing
        } catch (t: Throwable) {
            // Fallback to message-style heads-up notification if custom RemoteViews is rejected
            try {
                val senderBuilder = Person.Builder().setName(safeChannelName)
                if (avatarBitmap != null) {
                    senderBuilder.setIcon(IconCompat.createWithBitmap(avatarBitmap))
                }
                val sender = senderBuilder.build()
                val messagingStyle = NotificationCompat.MessagingStyle(sender)
                    .setConversationTitle("$badgeLabel • NeonTube")
                    .addMessage(safeTitle, nowMs, sender)

                val fallbackBuilder = NotificationCompat.Builder(context, CHANNEL_ID)
                    .setSmallIcon(R.drawable.ic_notification_neon)
                    .setColor(accentColor)
                    .setColorized(true)
                    .setStyle(messagingStyle)
                    .setWhen(nowMs)
                    .setShowWhen(true)
                    .setSortKey("0")
                    .setPriority(NotificationCompat.PRIORITY_MAX)
                    .setCategory(NotificationCompat.CATEGORY_MESSAGE)
                    .setDefaults(NotificationCompat.DEFAULT_ALL)
                    .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
                    .setContentIntent(pendingIntent)
                    .setAutoCancel(true)

                if (avatarBitmap != null) {
                    fallbackBuilder.setLargeIcon(avatarBitmap)
                }
                compatManager.notify(notificationId, fallbackBuilder.build())
                NotificationDispatchResult.Success
            } catch (fallbackErr: Throwable) {
                NotificationDispatchResult.Failed(
                    fallbackErr.message ?: t.message ?: "Errore invio notifica"
                )
            }
        }
    }

    private suspend fun loadBitmap(
        context: Context,
        url: String,
        targetWidth: Int,
        targetHeight: Int
    ): Bitmap? {
        if (url.isBlank()) return null
        return withContext(Dispatchers.IO) {
            withTimeoutOrNull(4500L) {
                try {
                    val loader = context.applicationContext.imageLoader
                    val request = ImageRequest.Builder(context)
                        .data(url)
                        .size(targetWidth, targetHeight)
                        .scale(Scale.FILL)
                        .allowHardware(false)
                        .build()
                    val result = loader.execute(request)
                    if (result is SuccessResult) {
                        result.drawable.toBitmap()
                    } else {
                        null
                    }
                } catch (_: Exception) {
                    null
                }
            }
        }
    }

    private fun toCircularBitmap(source: Bitmap, targetPx: Int): Bitmap {
        val size = minOf(source.width, source.height).coerceAtLeast(1)
        val x = (source.width - size) / 2
        val y = (source.height - size) / 2
        val squared = Bitmap.createBitmap(source, x, y, size, size)
        val scaled = if (size > targetPx) {
            Bitmap.createScaledBitmap(squared, targetPx, targetPx, true)
        } else {
            squared
        }
        val outSize = scaled.width.coerceAtLeast(1)
        val output = Bitmap.createBitmap(outSize, outSize, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(output)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        val rect = Rect(0, 0, outSize, outSize)
        canvas.drawARGB(0, 0, 0, 0)
        canvas.drawCircle(outSize / 2f, outSize / 2f, outSize / 2f, paint)
        paint.xfermode = PorterDuffXfermode(PorterDuff.Mode.SRC_IN)
        canvas.drawBitmap(scaled, rect, rect, paint)
        return output
    }

    private fun toRoundedBitmap(
        source: Bitmap,
        maxW: Int,
        maxH: Int,
        cornerRadiusPx: Float
    ): Bitmap {
        val srcW = source.width.coerceAtLeast(1)
        val srcH = source.height.coerceAtLeast(1)
        val ratio = minOf(maxW.toFloat() / srcW, maxH.toFloat() / srcH, 1f)
        val w = (srcW * ratio).toInt().coerceAtLeast(1)
        val h = (srcH * ratio).toInt().coerceAtLeast(1)
        val scaled = if (w != srcW || h != srcH) {
            Bitmap.createScaledBitmap(source, w, h, true)
        } else {
            source
        }
        val output = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(output)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        val path = Path().apply {
            addRoundRect(RectF(0f, 0f, w.toFloat(), h.toFloat()), cornerRadiusPx, cornerRadiusPx, Path.Direction.CW)
        }
        canvas.clipPath(path)
        canvas.drawBitmap(scaled, 0f, 0f, paint)
        return output
    }
}

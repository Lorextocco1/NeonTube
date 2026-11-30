package com.example.player

import android.content.ComponentName
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow

object PlaybackNotificationBridge {
    private val _nextEvents = MutableSharedFlow<Unit>(extraBufferCapacity = 4)
    val nextEvents: SharedFlow<Unit> = _nextEvents.asSharedFlow()

    private val _previousEvents = MutableSharedFlow<Unit>(extraBufferCapacity = 4)
    val previousEvents: SharedFlow<Unit> = _previousEvents.asSharedFlow()

    @Volatile
    var hasNextProvider: () -> Boolean = { false }

    @Volatile
    var hasPreviousProvider: () -> Boolean = { false }

    fun requestNext() {
        _nextEvents.tryEmit(Unit)
    }

    fun requestPrevious() {
        _previousEvents.tryEmit(Unit)
    }

    fun clearProviders() {
        hasNextProvider = { false }
        hasPreviousProvider = { false }
    }
}

@Composable
fun rememberManagedMediaController(): MediaController? {
    val appContext = LocalContext.current.applicationContext
    var controller by remember { mutableStateOf<MediaController?>(null) }

    DisposableEffect(appContext) {
        val sessionToken = SessionToken(
            appContext,
            ComponentName(appContext, NeonMediaService::class.java)
        )
        val controllerFuture = MediaController.Builder(appContext, sessionToken).buildAsync()
        var isDisposed = false

        controllerFuture.addListener(
            {
                if (!isDisposed) {
                    try {
                        controller = controllerFuture.get()
                    } catch (_: Exception) {
                    }
                }
            },
            ContextCompat.getMainExecutor(appContext)
        )

        onDispose {
            isDisposed = true
            PlaybackNotificationBridge.clearProviders()
            controller?.let { active ->
                active.stop()
                active.clearMediaItems()
                active.repeatMode = Player.REPEAT_MODE_OFF
            }
            controller = null
            MediaController.releaseFuture(controllerFuture)
        }
    }

    return controller
}

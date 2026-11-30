package com.example

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

object PlaybackManager {
    var playlist by mutableStateOf<List<VideoMock>>(emptyList())
        private set
    var currentIndex by mutableIntStateOf(-1)
        private set
    var playlistTitle by mutableStateOf("")
        private set
    var playlistUrl by mutableStateOf("")
        private set
    var isPlaylistSession by mutableStateOf(false)
        private set

    fun clear() {
        playlist = emptyList()
        currentIndex = -1
        playlistTitle = ""
        playlistUrl = ""
        isPlaylistSession = false
    }

    fun setPlaylist(
        newPlaylist: List<VideoMock>,
        initialIndex: Int = 0,
        playlistTitle: String = "",
        isPlaylistSession: Boolean = false,
        playlistUrl: String = ""
    ) {
        playlist = newPlaylist
        currentIndex = if (newPlaylist.isEmpty()) -1 else initialIndex.coerceIn(0, newPlaylist.lastIndex)
        this.playlistTitle = playlistTitle
        this.playlistUrl = if (isPlaylistSession) playlistUrl else ""
        this.isPlaylistSession = isPlaylistSession && newPlaylist.isNotEmpty()
    }

    fun selectIndex(index: Int): VideoMock? {
        if (index in playlist.indices) {
            currentIndex = index
            return playlist[index]
        }
        return null
    }

    fun hasNext(): Boolean {
        return playlist.isNotEmpty() && currentIndex < playlist.size - 1
    }

    fun hasPrevious(): Boolean {
        return playlist.isNotEmpty() && currentIndex > 0
    }

    fun getNext(): VideoMock? {
        if (hasNext()) {
            currentIndex++
            return playlist[currentIndex]
        }
        return null
    }

    fun getPrevious(): VideoMock? {
        if (hasPrevious()) {
            currentIndex--
            return playlist[currentIndex]
        }
        return null
    }
}

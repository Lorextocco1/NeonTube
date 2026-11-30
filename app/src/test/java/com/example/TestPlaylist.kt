package com.example
import org.junit.Test
import org.schabi.newpipe.extractor.playlist.PlaylistInfoItem

class TestPlaylist {
    @Test
    fun testExtraction() {
        println(PlaylistInfoItem::class.java.methods.joinToString { it.name })
    }
}

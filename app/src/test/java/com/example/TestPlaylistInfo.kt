package com.example
import org.junit.Test
import org.schabi.newpipe.extractor.NewPipe
import org.schabi.newpipe.extractor.ServiceList
import org.schabi.newpipe.extractor.playlist.PlaylistInfo
import com.example.newpipe.OkHttpDownloader

class TestPlaylistInfo {
    @Test
    fun testExtraction() {
        NewPipe.init(OkHttpDownloader())
        val url = "https://www.youtube.com/playlist?list=PLw-VjHDlEOgs658kAHR_LAaILBXb-sIL5" // Some playlist URL
        val info = PlaylistInfo.getInfo(ServiceList.YouTube, url)
        println("Playlist name: " + info.name)
        println("Uploader name: " + info.uploaderName)
        println("Uploader avatar: " + info.uploaderAvatars.firstOrNull()?.url)
        println("Stream count: " + info.streamCount)
        println("Related items count: " + info.relatedItems.size)
        val firstItem = info.relatedItems.firstOrNull()
        println("First item title: " + firstItem?.name)
    }
}

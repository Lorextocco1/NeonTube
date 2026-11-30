package com.example
import org.junit.Test
import org.schabi.newpipe.extractor.NewPipe
import org.schabi.newpipe.extractor.ServiceList
import org.schabi.newpipe.extractor.stream.StreamInfo
import com.example.newpipe.OkHttpDownloader

class TestMusicFlag {
    @Test
    fun testExtraction() {
        NewPipe.init(OkHttpDownloader())
        // Try another famous music video, e.g. Luis Fonsi - Despacito or Rick Astley - Never gonna give you up
        val url = "https://www.youtube.com/watch?v=dQw4w9WgXcQ" 
        val info = StreamInfo.getInfo(ServiceList.YouTube, url)
        println("Category: " + info.category)
        println("Tags: " + info.tags)
    }
}

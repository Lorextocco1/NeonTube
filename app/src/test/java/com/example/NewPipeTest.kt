package com.example

import org.junit.Test
import org.schabi.newpipe.extractor.NewPipe
import org.schabi.newpipe.extractor.ServiceList
import org.schabi.newpipe.extractor.kiosk.KioskInfo
import com.example.newpipe.OkHttpDownloader

class NewPipeTest {
    @Test
    fun testExtraction() {
        NewPipe.init(OkHttpDownloader())
        try {
            val id = ServiceList.YouTube.kioskList.defaultKioskId
            println("Default Kiosk ID: $id")
            val kiosk = KioskInfo.getInfo(ServiceList.YouTube, "https://www.youtube.com/feed/trending")
            println("Trending Items: ${kiosk.relatedItems.size}")
        } catch(e: Exception) {
            e.printStackTrace()
        }
    }
}

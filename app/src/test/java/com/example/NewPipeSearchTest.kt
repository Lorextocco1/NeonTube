package com.example
import org.junit.Test
import org.schabi.newpipe.extractor.NewPipe
import org.schabi.newpipe.extractor.ServiceList
import org.schabi.newpipe.extractor.search.SearchInfo
import com.example.newpipe.OkHttpDownloader

class NewPipeSearchTest {
    @Test
    fun testExtraction() {
        NewPipe.init(OkHttpDownloader())
        try {
            val qh = ServiceList.YouTube.searchQHFactory.fromQuery("test")
            val search = SearchInfo.getInfo(ServiceList.YouTube, qh)
            println("Search Items: ${search.relatedItems.size}")
        } catch(e: Exception) {
            e.printStackTrace()
        }
    }
}

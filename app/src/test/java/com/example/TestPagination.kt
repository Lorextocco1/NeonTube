package com.example
import org.junit.Test
import org.schabi.newpipe.extractor.NewPipe
import org.schabi.newpipe.extractor.ServiceList
import org.schabi.newpipe.extractor.search.SearchInfo
import com.example.newpipe.OkHttpDownloader

class TestPagination {
    @Test
    fun testPagination() {
        NewPipe.init(OkHttpDownloader())
        val qh = ServiceList.YouTube.searchQHFactory.fromQuery("test")
        val search = SearchInfo.getInfo(ServiceList.YouTube, qh)
        println("Initial items: " + search.relatedItems.size)
        if (search.hasNextPage()) {
            val nextPage = SearchInfo.getMoreItems(ServiceList.YouTube, qh, search.nextPage)
            println("Next page items: " + nextPage.items.size)
        }
    }
}

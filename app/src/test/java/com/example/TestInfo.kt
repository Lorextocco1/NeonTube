package com.example
import org.junit.Test
import org.schabi.newpipe.extractor.stream.StreamInfoItem

class TestInfo {
    @Test
    fun testExtraction() {
        println(StreamInfoItem::class.java.methods.joinToString { it.name })
    }
}

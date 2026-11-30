package com.example

import android.text.Spannable
import android.text.SpannableStringBuilder
import android.text.style.URLSpan
import android.text.style.ClickableSpan
import android.view.View

fun interceptTimestampLinks(spannable: Spannable, onSeekTo: (Long) -> Unit) {
    val urlSpans = spannable.getSpans(0, spannable.length, URLSpan::class.java)
    for (span in urlSpans) {
        val url = span.url
        if (url.contains("youtube.com") && (url.contains("&t=") || url.contains("?t="))) {
            val start = spannable.getSpanStart(span)
            val end = spannable.getSpanEnd(span)
            val flags = spannable.getSpanFlags(span)
            
            spannable.removeSpan(span)
            spannable.setSpan(object : ClickableSpan() {
                override fun onClick(widget: View) {
                    // parse t=123s
                    val tMatch = Regex("[?&]t=(\\d+)").find(url)
                    val seconds = tMatch?.groupValues?.get(1)?.toLongOrNull()
                    if (seconds != null) {
                        onSeekTo(seconds * 1000)
                    } else {
                        // parse t=1m23s maybe
                        // For simplicity, handle it later
                    }
                }
            }, start, end, flags)
        }
    }
}

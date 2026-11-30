package com.example

import android.text.Spannable
import android.text.SpannableStringBuilder
import android.text.style.ClickableSpan
import android.text.style.URLSpan
import android.view.View

fun handleDescriptionTimestamps(text: CharSequence, onSeekTo: (Long) -> Unit): Spannable {
    val spannable = SpannableStringBuilder(text)
    
    // 1. Intercept existing URLSpans with timestamps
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
                    val timeStr = Regex("[?&]t=([\\dmhs]+)").find(url)?.groupValues?.get(1)
                    if (timeStr != null) {
                        onSeekTo(parseYoutubeTime(timeStr))
                    }
                }
            }, start, end, flags)
        }
    }
    
    // 2. Find plain text timestamps that aren't already linked
    val pattern = java.util.regex.Pattern.compile("\\b(?:\\d{1,2}:)?[0-5]?[0-9]:[0-5][0-9]\\b")
    val matcher = pattern.matcher(spannable)
    while (matcher.find()) {
        val start = matcher.start()
        val end = matcher.end()
        
        // Check if there's already a ClickableSpan here
        val existingSpans = spannable.getSpans(start, end, ClickableSpan::class.java)
        if (existingSpans.isEmpty()) {
            val timeString = matcher.group()
            spannable.setSpan(object : ClickableSpan() {
                override fun onClick(widget: View) {
                    onSeekTo(parseTimeString(timeString))
                }
            }, start, end, Spannable.SPAN_EXCLUSIVE_EXCLUSIVE)
        }
    }
    
    return spannable
}

private fun parseYoutubeTime(timeStr: String): Long {
    // timeStr could be "123", "123s", "1m23s", "1h2m3s"
    var totalSeconds = 0L
    if (timeStr.matches(Regex("\\d+"))) {
        return timeStr.toLong() * 1000L
    }
    
    val hMatch = Regex("(\\d+)h").find(timeStr)
    val mMatch = Regex("(\\d+)m").find(timeStr)
    val sMatch = Regex("(\\d+)s").find(timeStr)
    
    totalSeconds += (hMatch?.groupValues?.get(1)?.toLong() ?: 0L) * 3600
    totalSeconds += (mMatch?.groupValues?.get(1)?.toLong() ?: 0L) * 60
    totalSeconds += (sMatch?.groupValues?.get(1)?.toLong() ?: 0L)
    
    return totalSeconds * 1000L
}

private fun parseTimeString(timeStr: String): Long {
    val parts = timeStr.split(":").map { it.toLongOrNull() ?: 0L }
    return when (parts.size) {
        2 -> (parts[0] * 60 + parts[1]) * 1000L
        3 -> (parts[0] * 3600 + parts[1] * 60 + parts[2]) * 1000L
        else -> 0L
    }
}

package com.example.utils

import android.text.Spannable
import android.text.SpannableString
import android.text.Spanned
import android.text.TextPaint
import android.text.style.ClickableSpan
import android.view.View
import java.util.regex.Pattern

object TextUtils {
    fun handleDescriptionTimestamps(text: Spanned, onSeekTo: (Long) -> Unit): Spannable {
        val spannable = SpannableString(text)
        val pattern = Pattern.compile("(\\d{1,2}:)?(\\d{1,2}):(\\d{2})")
        val matcher = pattern.matcher(spannable)

        while (matcher.find()) {
            val start = matcher.start()
            val end = matcher.end()
            val timeString = matcher.group()

            val span = object : ClickableSpan() {
                override fun onClick(widget: View) {
                    val parts = timeString.split(":").map { it.toLongOrNull() ?: 0L }
                    val timeMs = when (parts.size) {
                        3 -> (parts[0] * 3600 + parts[1] * 60 + parts[2]) * 1000
                        2 -> (parts[0] * 60 + parts[1]) * 1000
                        else -> 0L
                    }
                    onSeekTo(timeMs)
                }

                override fun updateDrawState(ds: TextPaint) {
                    super.updateDrawState(ds)
                    ds.color = 0xFF3EA6FF.toInt() // YouTube link blue
                    ds.isUnderlineText = false
                }
            }
            spannable.setSpan(span, start, end, Spannable.SPAN_EXCLUSIVE_EXCLUSIVE)
        }
        return spannable
    }
}

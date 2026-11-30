package com.example.utils

import android.content.Context
import android.content.Intent
import com.example.R

object ShareUtils {
    fun shareContent(
        context: Context,
        url: String,
        title: String = ""
    ) {
        val trimmedUrl = url.trim()
        if (trimmedUrl.isBlank() || trimmedUrl.startsWith("offline://")) return

        val shareText = if (title.isNotBlank()) {
            "$title\n$trimmedUrl"
        } else {
            trimmedUrl
        }

        val sendIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, shareText)
            if (title.isNotBlank()) {
                putExtra(Intent.EXTRA_SUBJECT, title)
            }
        }

        val chooserTitle = context.getString(R.string.share_chooser_title)
        val chooser = Intent.createChooser(sendIntent, chooserTitle).apply {
            if (ContextUtils.findActivity(context) == null) {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        }
        runCatching { context.startActivity(chooser) }
    }
}

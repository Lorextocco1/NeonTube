package com.example

import org.schabi.newpipe.extractor.stream.StreamInfoItem
import org.schabi.newpipe.extractor.playlist.PlaylistInfoItem
import org.schabi.newpipe.extractor.comments.CommentsInfoItem

fun checkFields(stream: StreamInfoItem, playlist: PlaylistInfoItem, comment: CommentsInfoItem) {
    val a = stream.thumbnailUrl
    val b = playlist.thumbnailUrl
    val c = comment.uploaderAvatarUrl
}

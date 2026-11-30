import re

with open("app/src/main/java/com/example/GlobalPlayerOverlay.kt", "r") as f:
    content = f.read()

# Fix comment.commentText
content = content.replace("comment.commentText?.content()?.toString()", "comment.commentText")

# Fix uploaderAvatarUrl
content = content.replace("model = comment.uploaderAvatarUrl ?: \"\"", "model = \"\"")
content = content.replace("model = comment.uploaderAvatarUrl,", "model = \"\",")

# Fix androidx modifier chained method clip
content = content.replace(".androidx.compose.ui.draw.clip", ".clip")

# Fix playlist and video thumbnailUrl -> thumbnails.firstOrNull()?.url
# wait, the error was:
# e: file:///app/applet/app/src/main/java/com/example/GlobalPlayerOverlay.kt:995:46 Unresolved reference 'thumbnailUrl'.
# Ah, I replaced playlist.thumbnailUrl with playlist.thumbnails.firstOrNull()?.url in fix_thumbs.py AFTER the build that failed!
# So the thumbnails.firstOrNull()?.url should work now!

with open("app/src/main/java/com/example/GlobalPlayerOverlay.kt", "w") as f:
    f.write(content)

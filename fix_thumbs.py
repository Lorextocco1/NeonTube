with open("app/src/main/java/com/example/GlobalPlayerOverlay.kt", "r") as f:
    content = f.read()

content = content.replace('comment.uploaderAvatarUrl', 'comment.uploaderAvatarUrl ?: ""') # Wait, comments might have a different prop
content = content.replace('playlist.thumbnailUrl', 'playlist.thumbnails.firstOrNull()?.url ?: ""')
content = content.replace('video.thumbnailUrl', 'video.thumbnails.firstOrNull()?.url ?: ""')

with open("app/src/main/java/com/example/GlobalPlayerOverlay.kt", "w") as f:
    f.write(content)

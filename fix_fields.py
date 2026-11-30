with open("app/src/main/java/com/example/GlobalPlayerOverlay.kt", "r") as f:
    content = f.read()

# Fix modifier chaining
content = content.replace('.androidx.compose.ui.draw.clip(androidx.compose.foundation.shape.RoundedCornerShape(16.dp))', '.clip(androidx.compose.foundation.shape.RoundedCornerShape(16.dp))')
content = content.replace('.androidx.compose.ui.draw.clip(androidx.compose.foundation.shape.CircleShape)', '.clip(androidx.compose.foundation.shape.CircleShape)')
if "import androidx.compose.ui.draw.clip" not in content:
    content = "import androidx.compose.ui.draw.clip\n" + content

# Fix comment properties
content = content.replace('comment.uploaderAvatarUrl', 'comment.uploaderAvatarUrl') # Need to check this one
content = content.replace('comment.commentText?.content()?.toString()', 'comment.commentText')

# Fix playlist properties
content = content.replace('playlist.thumbnailUrl', 'playlist.thumbnailUrl') # Need to check this one

with open("app/src/main/java/com/example/GlobalPlayerOverlay.kt", "w") as f:
    f.write(content)

with open("app/src/main/java/com/example/GlobalPlayerOverlay.kt", "r") as f:
    content = f.read()

content = content.replace("androidx.compose.material.icons.filled.MoreVert", "androidx.compose.material.icons.Icons.Default.MoreVert")

with open("app/src/main/java/com/example/GlobalPlayerOverlay.kt", "w") as f:
    f.write(content)

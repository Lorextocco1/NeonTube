with open("app/src/main/java/com/example/GlobalPlayerOverlay.kt", "r") as f:
    content = f.read()

# Fix MoreVert and ExperimentalMaterial3Api
content = content.replace("fun VideoDetailsSection(", "@androidx.compose.material3.ExperimentalMaterial3Api\nfun VideoDetailsSection(")
content = content.replace("androidx.compose.material.icons.Icons.Default.MoreVert", "androidx.compose.material.icons.filled.MoreVert")

with open("app/src/main/java/com/example/GlobalPlayerOverlay.kt", "w") as f:
    f.write(content)

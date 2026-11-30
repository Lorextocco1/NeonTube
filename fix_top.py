with open("app/src/main/java/com/example/GlobalPlayerOverlay.kt", "r") as f:
    content = f.read()

# Remove the bad import at the top
content = content.replace("import androidx.compose.foundation.layout.PaddingValues\npackage com.example", "package com.example\nimport androidx.compose.foundation.layout.PaddingValues")

with open("app/src/main/java/com/example/GlobalPlayerOverlay.kt", "w") as f:
    f.write(content)

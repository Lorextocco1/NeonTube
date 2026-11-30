import re
with open("app/src/main/java/com/example/GlobalPlayerOverlay.kt", "r") as f:
    content = f.read()

# Add bottomPadding to GlobalPlayerOverlay
sig = """fun GlobalPlayerOverlay(
    videoUrl: String,
    onClose: () -> Unit,
    onVideoClick: (String) -> Unit = {},
    onPlaylistClick: (String) -> Unit = {},
    viewModel: PlayerViewModel = viewModel()
)"""
new_sig = """import androidx.compose.foundation.layout.PaddingValues\nfun GlobalPlayerOverlay(
    videoUrl: String,
    bottomPadding: androidx.compose.ui.unit.Dp = 0.dp,
    onClose: () -> Unit,
    onVideoClick: (String) -> Unit = {},
    onPlaylistClick: (String) -> Unit = {},
    viewModel: PlayerViewModel = viewModel()
)"""
content = content.replace(sig, new_sig)

# Modify maxOffsetY
offset_line = "val maxOffsetY = with(density) { (screenHeight - miniPlayerHeight).toPx() }"
new_offset_line = "val maxOffsetY = with(density) { (screenHeight - miniPlayerHeight - bottomPadding).toPx() }"
content = content.replace(offset_line, new_offset_line)

with open("app/src/main/java/com/example/GlobalPlayerOverlay.kt", "w") as f:
    f.write(content)

with open("app/src/main/java/com/example/MainActivity.kt", "r") as f:
    main_content = f.read()

main_content = main_content.replace("videoUrl = globalVideoUrl!!,", "videoUrl = globalVideoUrl!!,\n                bottomPadding = innerPadding.calculateBottomPadding(),")
with open("app/src/main/java/com/example/MainActivity.kt", "w") as f:
    f.write(main_content)

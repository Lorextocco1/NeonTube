import re

with open("app/src/main/java/com/example/GlobalPlayerOverlay.kt", "r") as f:
    content = f.read()

# Replace PlayerScreen with GlobalPlayerOverlay
content = content.replace("fun PlayerScreen(", "fun GlobalPlayerOverlay(")
content = content.replace("onBack: () -> Unit,", "onClose: () -> Unit,")

imports = """
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import kotlin.math.roundToInt
import androidx.compose.ui.draw.alpha
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Pause
"""
content = content.replace("import androidx.compose.material.icons.filled.PlaylistPlay", "import androidx.compose.material.icons.filled.PlaylistPlay\n" + imports)

# We will inject the logic right before Scaffold
anim_logic = """
    val density = LocalDensity.current
    val screenHeight = configuration.screenHeightDp.dp
    val screenWidth = configuration.screenWidthDp.dp
    
    val miniPlayerHeight = 64.dp
    val miniPlayerWidth = 120.dp
    
    val maxOffsetY = with(density) { (screenHeight - miniPlayerHeight).toPx() }
    val offsetYAnimatable = remember { Animatable(0f) }
    var fraction by remember { mutableStateOf(0f) }
    
    LaunchedEffect(offsetYAnimatable.value) {
        fraction = (offsetYAnimatable.value / maxOffsetY).coerceIn(0f, 1f)
    }

    val coroutineScope = rememberCoroutineScope()
    
    val pointerInputModifier = Modifier.pointerInput(Unit) {
        detectVerticalDragGestures(
            onDragEnd = {
                val target = if (offsetYAnimatable.value > maxOffsetY / 2) maxOffsetY else 0f
                coroutineScope.launch { offsetYAnimatable.animateTo(target, spring()) }
            },
            onDragCancel = {
                val target = if (offsetYAnimatable.value > maxOffsetY / 2) maxOffsetY else 0f
                coroutineScope.launch { offsetYAnimatable.animateTo(target, spring()) }
            }
        ) { change, dragAmount ->
            change.consume()
            coroutineScope.launch {
                offsetYAnimatable.snapTo((offsetYAnimatable.value + dragAmount).coerceIn(0f, maxOffsetY))
            }
        }
    }
    
    val videoWidthExpanded = with(density) { screenWidth.toPx() }
    val videoHeightExpanded = videoWidthExpanded * 9f / 16f
    val videoWidthMinimized = with(density) { miniPlayerWidth.toPx() }
    val videoHeightMinimized = with(density) { miniPlayerHeight.toPx() }
    
    val currentVideoWidth = videoWidthExpanded + (videoWidthMinimized - videoWidthExpanded) * fraction
    val currentVideoHeight = videoHeightExpanded + (videoHeightMinimized - videoHeightExpanded) * fraction
    val currentVideoX = (videoWidthExpanded - videoWidthMinimized) * fraction
    
    val mainContentAlpha = (1f - fraction * 2f).coerceAtLeast(0f)
    val miniPlayerAlpha = (fraction - 0.8f).coerceAtLeast(0f) / 0.2f
"""

content = content.replace("    Scaffold(\n        containerColor = MaterialTheme.colorScheme.background\n    ) { innerPadding ->\n        Box(\n            modifier = Modifier\n                .fillMaxSize()\n                .padding(if (isLandscape) PaddingValues(0.dp) else innerPadding)\n        ) {", anim_logic + """
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background.copy(alpha = mainContentAlpha))
    ) {
""")

# Replace Column(modifier = Modifier.fillMaxSize()) with Box logic
column_start = """                Column(modifier = Modifier.fillMaxSize()) {"""
new_column = """
                Box(modifier = Modifier.fillMaxSize()) {
"""
content = content.replace(column_start, new_column)

# Now find the Video Player Box
# Box(
#     modifier = Modifier
#         .fillMaxWidth()
#         .then(if (isLandscape) Modifier.fillMaxSize() else Modifier.aspectRatio(16f / 9f))
#         .background(MaterialTheme.colorScheme.background)
#         .clickable { showControls = !showControls }
# ) {
video_box = """                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .then(if (isLandscape) Modifier.fillMaxSize() else Modifier.aspectRatio(16f / 9f))
                            .background(MaterialTheme.colorScheme.background)
                            .clickable { showControls = !showControls }
                    ) {"""
new_video_box = """
                    // Main Content (Details, Comments, Related)
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .offset { IntOffset(0, (currentVideoHeight + offsetYAnimatable.value).roundToInt()) }
                            .alpha(mainContentAlpha)
                    ) {
                        if (!isLandscape) {
                            VideoDetailsSection(
                                uiState = uiState,
                                onSeekTo = { positionMs ->
                                    exoPlayer.seekTo(positionMs)
                                    currentPosition = positionMs
                                },
                                onVideoClick = onVideoClick,
                                onPlaylistClick = onPlaylistClick
                            )
                        }
                    }

                    // Mini Player UI (Text, Buttons)
                    if (fraction > 0.8f) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(miniPlayerHeight)
                                .offset { IntOffset(0, offsetYAnimatable.value.roundToInt()) }
                                .padding(end = miniPlayerWidth + 8.dp)
                                .padding(horizontal = 16.dp)
                                .alpha(miniPlayerAlpha)
                                .clickable {
                                    coroutineScope.launch {
                                        offsetYAnimatable.animateTo(0f, spring())
                                    }
                                },
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = uiState.title,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = uiState.uploaderName,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            IconButton(onClick = { 
                                if (isPlaying) exoPlayer.pause() else exoPlayer.play() 
                                isPlaying = !isPlaying
                            }) {
                                Icon(
                                    imageVector = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                                    contentDescription = "Play/Pause",
                                    tint = MaterialTheme.colorScheme.onSurface
                                )
                            }
                            IconButton(onClick = onClose) {
                                Icon(
                                    imageVector = Icons.Default.Close,
                                    contentDescription = "Chiudi",
                                    tint = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }

                    // Video Player
                    Box(
                        modifier = Modifier
                            .offset { IntOffset(currentVideoX.roundToInt(), offsetYAnimatable.value.roundToInt()) }
                            .size(
                                with(density) { currentVideoWidth.toDp() },
                                with(density) { currentVideoHeight.toDp() }
                            )
                            .background(Color.Black)
                            .then(pointerInputModifier)
                            .clickable {
                                if (fraction > 0.5f) {
                                    coroutineScope.launch {
                                        offsetYAnimatable.animateTo(0f, spring())
                                    }
                                } else {
                                    showControls = !showControls
                                }
                            }
                    ) {"""
content = content.replace(video_box, new_video_box)

# Now we need to remove the old VideoDetailsSection call
old_details_section = """                    
                    if (!isLandscape) {
                        VideoDetailsSection(
                            uiState = uiState,
                            onSeekTo = { positionMs ->
                                exoPlayer.seekTo(positionMs)
                                currentPosition = positionMs
                            },
                            onVideoClick = onVideoClick,
                            onPlaylistClick = onPlaylistClick
                        )
                    }"""
content = content.replace(old_details_section, "")

with open("app/src/main/java/com/example/GlobalPlayerOverlay.kt", "w") as f:
    f.write(content)

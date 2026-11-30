import re

with open("app/src/main/java/com/example/GlobalPlayerOverlay.kt", "r") as f:
    content = f.read()

# 1. Rename PlayerScreen to GlobalPlayerOverlay and adjust signature
content = content.replace("fun PlayerScreen(", "fun GlobalPlayerOverlay(")
content = content.replace("onBack: () -> Unit,", "onClose: () -> Unit,")

# 2. Add imports if needed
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
"""
content = content.replace("import androidx.compose.material.icons.filled.PlaylistPlay", "import androidx.compose.material.icons.filled.PlaylistPlay\n" + imports)

# 3. Locate the Scaffold and replace it
# We need to find the start of the Scaffold and replace the layout.
# The Scaffold starts around line 128:
#    Scaffold(
#        containerColor = MaterialTheme.colorScheme.background
#    ) { innerPadding ->
#        Box( ...

# We will inject the animation logic right before Scaffold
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
"""

content = content.replace("    Scaffold(", anim_logic + "\n    Scaffold(")

# Now we need to modify the layout
# We will replace Scaffold with a Box
# The best way is to use regex or string matching to replace the Scaffold block.

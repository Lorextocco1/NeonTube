with open("app/src/main/java/com/example/GlobalPlayerOverlay.kt", "r") as f:
    content = f.read()

# 1. Add offsetXAnimatable and detectDragGestures import
if "import androidx.compose.foundation.gestures.detectDragGestures" not in content:
    content = content.replace("import androidx.compose.foundation.gestures.detectVerticalDragGestures",
                              "import androidx.compose.foundation.gestures.detectVerticalDragGestures\nimport androidx.compose.foundation.gestures.detectDragGestures")

# 2. Add offsetXAnimatable definition
if "val offsetXAnimatable = remember { Animatable(0f) }" not in content:
    content = content.replace("val offsetYAnimatable = remember { Animatable(0f) }",
                              "val offsetYAnimatable = remember { Animatable(0f) }\n    val offsetXAnimatable = remember { Animatable(0f) }")

# 3. Replace pointerInputModifier
old_pointer_input = """    val pointerInputModifier = Modifier.pointerInput(Unit) {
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
    }"""

new_pointer_input = """    val pointerInputModifier = Modifier.pointerInput(Unit) {
        detectDragGestures(
            onDragEnd = {
                if (fraction > 0.9f && kotlin.math.abs(offsetXAnimatable.value) > screenWidth.toPx() / 3f) {
                    val targetX = if (offsetXAnimatable.value > 0) screenWidth.toPx() else -screenWidth.toPx()
                    coroutineScope.launch { 
                        offsetXAnimatable.animateTo(targetX, spring())
                        onClose()
                    }
                } else {
                    coroutineScope.launch { offsetXAnimatable.animateTo(0f, spring()) }
                    val targetY = if (offsetYAnimatable.value > maxOffsetY / 2) maxOffsetY else 0f
                    coroutineScope.launch { offsetYAnimatable.animateTo(targetY, spring()) }
                }
            },
            onDragCancel = {
                coroutineScope.launch { offsetXAnimatable.animateTo(0f, spring()) }
                val targetY = if (offsetYAnimatable.value > maxOffsetY / 2) maxOffsetY else 0f
                coroutineScope.launch { offsetYAnimatable.animateTo(targetY, spring()) }
            }
        ) { change, dragAmount ->
            change.consume()
            
            val isMinimized = fraction > 0.9f
            // If dragging mostly horizontally and minimized
            if (isMinimized && kotlin.math.abs(dragAmount.x) > kotlin.math.abs(dragAmount.y)) {
                coroutineScope.launch {
                    offsetXAnimatable.snapTo(offsetXAnimatable.value + dragAmount.x)
                }
            } else {
                coroutineScope.launch {
                    offsetYAnimatable.snapTo((offsetYAnimatable.value + dragAmount.y).coerceIn(0f, maxOffsetY))
                }
            }
        }
    }"""

content = content.replace(old_pointer_input, new_pointer_input)

# 4. Remove Close button from mini-player
close_btn = """                            IconButton(onClick = onClose) {
                                Icon(
                                    imageVector = Icons.Default.Close,
                                    contentDescription = "Chiudi",
                                    tint = MaterialTheme.colorScheme.onSurface
                                )
                            }"""
content = content.replace(close_btn, "")

# 5. Apply offsetXAnimatable to Mini Player Row
old_row = """                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(miniPlayerHeight)
                                .offset { IntOffset(0, offsetYAnimatable.value.roundToInt()) }
                                .clickable {"""
new_row = """                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(miniPlayerHeight)
                                .offset { IntOffset(offsetXAnimatable.value.roundToInt(), offsetYAnimatable.value.roundToInt()) }
                                .clickable {"""
content = content.replace(old_row, new_row)

# Apply offsetXAnimatable to Box background of Mini Player
old_box = """                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(miniPlayerHeight)
                                .offset { IntOffset(0, offsetYAnimatable.value.roundToInt()) }
                                .alpha((fraction - 0.5f) * 2f)
                                .background(MaterialTheme.colorScheme.surface)
                        )"""
new_box = """                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(miniPlayerHeight)
                                .offset { IntOffset(offsetXAnimatable.value.roundToInt(), offsetYAnimatable.value.roundToInt()) }
                                .alpha((fraction - 0.5f) * 2f)
                                .background(MaterialTheme.colorScheme.surface)
                        )"""
content = content.replace(old_box, new_box)

# 6. Apply offsetXAnimatable to Video Player
old_video = """                            .offset { IntOffset(currentVideoX.roundToInt(), offsetYAnimatable.value.roundToInt()) }
                            .size("""
new_video = """                            .offset { IntOffset(currentVideoX.roundToInt() + offsetXAnimatable.value.roundToInt(), offsetYAnimatable.value.roundToInt()) }
                            .size("""
content = content.replace(old_video, new_video)

with open("app/src/main/java/com/example/GlobalPlayerOverlay.kt", "w") as f:
    f.write(content)

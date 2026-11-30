with open("app/src/main/java/com/example/GlobalPlayerOverlay.kt", "r") as f:
    content = f.read()

# 1. Fix the Row syntax error near line 271
broken_row = """                                .padding(horizontal = 16.dp)
                                .alpha(miniPlayerAlpha),
                                    coroutineScope.launch {
                                        offsetYAnimatable.animateTo(0f, spring())
                                    }
                                },
                            verticalAlignment = Alignment.CenterVertically
                        ) {"""
fixed_row = """                                .padding(horizontal = 16.dp)
                                .alpha(miniPlayerAlpha),
                            verticalAlignment = Alignment.CenterVertically
                        ) {"""
content = content.replace(broken_row, fixed_row)

# 2. Add back showControls, currentPosition, duration at line 195
state_vars = """
    var showControls by remember { mutableStateOf(false) }
    var currentPosition by remember { mutableStateOf(0L) }
    var duration by remember { mutableStateOf(0L) }

    LaunchedEffect(showControls, isPlaying) {
        while (showControls) {
            currentPosition = exoPlayer.currentPosition
            duration = exoPlayer.duration.coerceAtLeast(0L)
            delay(500L)
        }
    }
"""
content = content.replace("    Box(\n        modifier = Modifier\n            .fillMaxSize()\n            .background(MaterialTheme.colorScheme.background.copy(alpha = mainContentAlpha))\n    ) {", "    Box(\n        modifier = Modifier\n            .fillMaxSize()\n            .background(MaterialTheme.colorScheme.background.copy(alpha = mainContentAlpha))\n    ) {\n" + state_vars)


with open("app/src/main/java/com/example/GlobalPlayerOverlay.kt", "w") as f:
    f.write(content)

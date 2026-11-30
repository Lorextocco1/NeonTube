with open("app/src/main/java/com/example/GlobalPlayerOverlay.kt", "r") as f:
    content = f.read()

# Find the Row that forms the Mini Player UI
mini_player_ui = """                    if (fraction > 0.8f) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(miniPlayerHeight)
                                .offset { IntOffset(0, offsetYAnimatable.value.roundToInt()) }
                                .padding(end = miniPlayerWidth + 8.dp)
                                .padding(horizontal = 16.dp)
                                .alpha(miniPlayerAlpha)
                                .clickable {"""

new_mini_player_ui = """                    // Solid background for the mini player area
                    if (fraction > 0.5f) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(miniPlayerHeight)
                                .offset { IntOffset(0, offsetYAnimatable.value.roundToInt()) }
                                .alpha((fraction - 0.5f) * 2f)
                                .background(MaterialTheme.colorScheme.surface)
                        )
                    }

                    if (fraction > 0.8f) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(miniPlayerHeight)
                                .offset { IntOffset(0, offsetYAnimatable.value.roundToInt()) }
                                .clickable {
                                    coroutineScope.launch {
                                        offsetYAnimatable.animateTo(0f, spring())
                                    }
                                }
                                .padding(end = miniPlayerWidth)
                                .padding(horizontal = 16.dp)
                                .alpha(miniPlayerAlpha),"""

content = content.replace(mini_player_ui, new_mini_player_ui)

with open("app/src/main/java/com/example/GlobalPlayerOverlay.kt", "w") as f:
    f.write(content)

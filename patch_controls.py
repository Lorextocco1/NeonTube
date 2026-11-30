with open("app/src/main/java/com/example/GlobalPlayerOverlay.kt", "r") as f:
    content = f.read()

old_controls = """                        // Custom Neon Controls Overlay
                        if (showControls) {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(Color.Black.copy(alpha = 0.5f))
                            ) {"""

new_controls = """                        // Custom Neon Controls Overlay
                        if (showControls && fraction < 0.1f) {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(Color.Black.copy(alpha = 0.5f * mainContentAlpha))
                                    .alpha(mainContentAlpha)
                            ) {"""

content = content.replace(old_controls, new_controls)

with open("app/src/main/java/com/example/GlobalPlayerOverlay.kt", "w") as f:
    f.write(content)

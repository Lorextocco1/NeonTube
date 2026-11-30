with open("app/src/main/java/com/example/GlobalPlayerOverlay.kt", "r") as f:
    content = f.read()

# Lift showPlayerMenu
content = content.replace("    var showControls by remember { mutableStateOf(false) }", "    var showControls by remember { mutableStateOf(false) }\n    var showPlayerMenu by remember { mutableStateOf(false) }")
content = content.replace("                                var showPlayerMenu by remember { mutableStateOf(false) }\n                                ", "")

# Remove DropdownMenu
dropdown = """                                    androidx.compose.material3.DropdownMenu(
                                        expanded = showPlayerMenu,
                                        onDismissRequest = { showPlayerMenu = false },
                                        modifier = Modifier.background(MaterialTheme.colorScheme.surface)
                                    ) {
                                        // Le opzioni del menu andranno qui
                                    }"""
content = content.replace(dropdown, "")

# Add imports
if "import androidx.compose.animation.AnimatedVisibility" not in content:
    content = "import androidx.compose.animation.AnimatedVisibility\nimport androidx.compose.animation.slideInVertically\nimport androidx.compose.animation.slideOutVertically\nimport androidx.compose.animation.fadeIn\nimport androidx.compose.animation.fadeOut\nimport androidx.compose.ui.zIndex\nimport androidx.compose.ui.graphics.Brush\n" + content

# Inject Bottom Menu before the closing brace of the root Box
end_of_box = """    }
}"""

custom_menu = """
        // Custom Themed Bottom Menu
        if (showPlayerMenu) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.5f))
                    .zIndex(10f)
                    .clickable(
                        interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() },
                        indication = null
                    ) { showPlayerMenu = false }
            )
        }
        
        AnimatedVisibility(
            visible = showPlayerMenu,
            enter = slideInVertically(initialOffsetY = { it }, animationSpec = spring()) + fadeIn(),
            exit = slideOutVertically(targetOffsetY = { it }) + fadeOut(),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 32.dp, start = 16.dp, end = 16.dp)
                .zIndex(11f)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .shadow(
                        elevation = 20.dp,
                        shape = androidx.compose.foundation.shape.RoundedCornerShape(24.dp),
                        spotColor = MaterialTheme.colorScheme.primary,
                        ambientColor = MaterialTheme.colorScheme.primary
                    )
                    .background(
                        brush = Brush.verticalGradient(
                            colors = listOf(
                                MaterialTheme.colorScheme.surface.copy(alpha = 0.95f),
                                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.95f)
                            )
                        ),
                        shape = androidx.compose.foundation.shape.RoundedCornerShape(24.dp)
                    )
                    .border(
                        width = 1.dp,
                        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.5f),
                        shape = androidx.compose.foundation.shape.RoundedCornerShape(24.dp)
                    )
                    .padding(24.dp)
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Box(
                        modifier = Modifier
                            .width(40.dp)
                            .height(4.dp)
                            .background(
                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f),
                                shape = androidx.compose.foundation.shape.CircleShape
                            )
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    Text(
                        text = "Opzioni",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        fontWeight = androidx.compose.ui.text.font.FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(24.dp))
                    // Opzioni future andranno qui
                }
            }
        }
    }
}"""

content = content.replace(end_of_box, custom_menu)

with open("app/src/main/java/com/example/GlobalPlayerOverlay.kt", "w") as f:
    f.write(content)


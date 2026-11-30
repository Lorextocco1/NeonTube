with open("app/src/main/java/com/example/GlobalPlayerOverlay.kt", "r") as f:
    content = f.read()

# Remove the one inside the inner Box
content = content.replace("                    // Video Player with Overlaid Controls\n                    var showControls by remember { mutableStateOf(false) }\n    var showPlayerMenu by remember { mutableStateOf(false) }", "                    // Video Player with Overlaid Controls\n                    var showControls by remember { mutableStateOf(false) }")
# If it's a bit different:
content = content.replace("var showPlayerMenu by remember { mutableStateOf(false) }\n                    var currentPosition", "var currentPosition")

with open("app/src/main/java/com/example/GlobalPlayerOverlay.kt", "w") as f:
    f.write(content)

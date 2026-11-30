with open("app/src/main/java/com/example/GlobalPlayerOverlay.kt", "r") as f:
    content = f.read()

content = content.replace("${Utils.formatViewCount(uiState.subscriberCount)}", "${uiState.subscriberCount}")

with open("app/src/main/java/com/example/GlobalPlayerOverlay.kt", "w") as f:
    f.write(content)

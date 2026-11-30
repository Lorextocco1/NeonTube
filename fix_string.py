with open("app/src/main/java/com/example/GlobalPlayerOverlay.kt", "r") as f:
    content = f.read()

content = content.replace("text = comment.commentText ?: \"\",", "text = comment.commentText?.toString() ?: \"\",")

with open("app/src/main/java/com/example/GlobalPlayerOverlay.kt", "w") as f:
    f.write(content)

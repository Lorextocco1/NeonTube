with open("app/src/main/java/com/example/GlobalPlayerOverlay.kt", "r") as f:
    text = f.read()
    
# Find the end of GlobalPlayerOverlay function
# We can do this by counting braces from the start
start_idx = text.find("fun GlobalPlayerOverlay(")
if start_idx != -1:
    brace_start = text.find("{", start_idx)
    count = 1
    i = brace_start + 1
    while count > 0 and i < len(text):
        if text[i] == '{': count += 1
        elif text[i] == '}': count -= 1
        i += 1
    
    print(f"GlobalPlayerOverlay ends at line: {text[:i].count(chr(10)) + 1}")
    print(f"Total lines: {text.count(chr(10)) + 1}")

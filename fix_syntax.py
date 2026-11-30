with open("app/src/main/java/com/example/GlobalPlayerOverlay.kt", "r") as f:
    lines = f.readlines()

# 1. Add import kotlinx.coroutines.launch
imports = "import kotlinx.coroutines.launch\n"

lines.insert(20, imports) # inject near other imports

# 2. Fix the extra brace around line 478
# Find the line before @Composable fun VideoDetailsSection
idx = 0
for i, line in enumerate(lines):
    if "fun VideoDetailsSection(" in line:
        idx = i - 1
        break

# Go backwards and remove one '}'
while idx > 0:
    if "}" in lines[idx]:
        lines[idx] = lines[idx].replace("}", "", 1)
        break
    idx -= 1

with open("app/src/main/java/com/example/GlobalPlayerOverlay.kt", "w") as f:
    f.writelines(lines)

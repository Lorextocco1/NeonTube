with open("app/src/main/java/com/example/GlobalPlayerOverlay.kt", "r") as f:
    content = f.read()

lines = content.split('\n')
import_lines = []
other_lines = []

for line in lines:
    if line.startswith("import org.schabi.newpipe"):
        import_lines.append(line)
    else:
        other_lines.append(line)

# find where to insert imports
insert_idx = 0
for i, line in enumerate(other_lines):
    if line.startswith("import "):
        insert_idx = i
        break

for i, imp in enumerate(import_lines):
    other_lines.insert(insert_idx + i, imp)

with open("app/src/main/java/com/example/GlobalPlayerOverlay.kt", "w") as f:
    f.write('\n'.join(other_lines))

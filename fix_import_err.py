with open("app/src/main/java/com/example/GlobalPlayerOverlay.kt", "r") as f:
    content = f.read()

# Fix the broken signature
broken_sig = """@Composable
import androidx.compose.foundation.layout.PaddingValues
fun GlobalPlayerOverlay("""

fixed_sig = """@Composable
fun GlobalPlayerOverlay("""

content = content.replace(broken_sig, fixed_sig)
content = "import androidx.compose.foundation.layout.PaddingValues\n" + content

with open("app/src/main/java/com/example/GlobalPlayerOverlay.kt", "w") as f:
    f.write(content)

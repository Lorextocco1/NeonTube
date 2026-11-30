import androidx.compose.ui.viewinterop.AndroidView
import android.widget.TextView
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

@Composable
fun TestText(desc: String, modifier: Modifier) {
    AndroidView(
        factory = { context ->
            TextView(context).apply {
                movementMethod = android.text.method.LinkMovementMethod.getInstance()
                textSize = 14f
            }
        },
        update = { textView ->
            textView.text = androidx.core.text.HtmlCompat.fromHtml(
                desc.replace("\n", "<br>"), 
                androidx.core.text.HtmlCompat.FROM_HTML_MODE_COMPACT
            )
        },
        modifier = modifier
    )
}

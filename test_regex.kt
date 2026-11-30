import java.util.regex.Pattern

fun main() {
    val text = "This is a video. 01:23 intro, 1:05:22 outro, 4:55 something."
    val pattern = Pattern.compile("\\b(?:\\d{1,2}:)?\\d{1,2}:\\d{2}\\b")
    val matcher = pattern.matcher(text)
    while (matcher.find()) {
        println("Found: ${matcher.group()}")
    }
}

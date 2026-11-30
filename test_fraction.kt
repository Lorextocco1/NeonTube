import kotlin.math.roundToInt

fun main() {
    val fraction = 0.5f
    val videoWidthExpanded = 360f
    val videoWidthMinimized = 120f
    val currentWidth = videoWidthExpanded + (videoWidthMinimized - videoWidthExpanded) * fraction
    println(currentWidth)
}

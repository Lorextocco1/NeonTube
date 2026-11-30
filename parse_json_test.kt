import java.util.regex.Pattern

fun main() {
    val json = """{"events": [{"tStartMs": 1000, "dDurationMs": 2000, "segs": [{"utf8": "Hello "}, {"utf8": "world!"}]}]}"""
    
    val pattern = Pattern.compile("\"tStartMs\"\\s*:\\s*(\\d+).*?\"dDurationMs\"\\s*:\\s*(\\d+).*?\"segs\"\\s*:\\s*\\[(.*?)\\]", Pattern.DOTALL)
    val matcher = pattern.matcher(json)
    while (matcher.find()) {
        println(matcher.group(1))
        println(matcher.group(2))
        
        val segs = matcher.group(3)
        val segPattern = Pattern.compile("\"utf8\"\\s*:\\s*\"(.*?)\"")
        val segMatcher = segPattern.matcher(segs)
        var text = ""
        while(segMatcher.find()) {
            text += segMatcher.group(1)
        }
        println(text)
    }
}

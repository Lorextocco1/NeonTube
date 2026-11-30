import org.schabi.newpipe.extractor.ServiceList
import org.schabi.newpipe.extractor.comments.CommentsInfo
import org.schabi.newpipe.extractor.NewPipe

fun main() {
    NewPipe.init(org.schabi.newpipe.extractor.downloader.Downloader { request, _ -> 
        val connection = java.net.URL(request.url).openConnection() as java.net.HttpURLConnection
        connection.requestMethod = request.httpMethod
        request.headers.forEach { (k, v) -> connection.setRequestProperty(k, v.firstOrNull() ?: "") }
        
        val code = connection.responseCode
        val responseBody = connection.inputStream.bufferedReader().use { it.readText() }
        org.schabi.newpipe.extractor.downloader.Response(
            code, connection.responseMessage, connection.headerFields, responseBody, request.url
        )
    })
    
    val videoUrl = "https://www.youtube.com/watch?v=aqz-KE-bpKQ"
    try {
        val commentsInfo = CommentsInfo.getInfo(ServiceList.YouTube, videoUrl)
        val related = commentsInfo.relatedItems
        val sorted = related.sortedByDescending { it.uploadDate?.offsetDateTime()?.toEpochSecond() ?: 0L }
        println("Got ${related.size} comments")
        if (related.isNotEmpty()) {
            println("First (Popular): ${related.first().uploadDate?.offsetDateTime()} - ${related.first().textualUploadDate}")
            println("First (Recent): ${sorted.first().uploadDate?.offsetDateTime()} - ${sorted.first().textualUploadDate}")
        }
    } catch (e: Exception) {
        e.printStackTrace()
    }
}

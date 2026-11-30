import org.schabi.newpipe.extractor.ServiceList
import org.schabi.newpipe.extractor.stream.StreamInfo
import org.schabi.newpipe.extractor.NewPipe
import java.time.format.DateTimeFormatter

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
        val info = StreamInfo.getInfo(ServiceList.YouTube, videoUrl)
        val dateWrapper = info.uploadDate
        
        if (dateWrapper != null) {
            val odt = dateWrapper.offsetDateTime()
            println("Date: " + odt.format(DateTimeFormatter.ofPattern("dd MMM yyyy")))
            println("Time: " + odt.format(DateTimeFormatter.ofPattern("HH:mm")))
        }
        println("Textual: ${info.textualUploadDate}")
    } catch (e: Exception) {
        e.printStackTrace()
    }
}

import org.schabi.newpipe.extractor.ServiceList
import org.schabi.newpipe.extractor.services.youtube.YoutubeService
import org.schabi.newpipe.extractor.playlist.PlaylistInfoItem
import org.schabi.newpipe.extractor.stream.StreamInfoItem
import org.schabi.newpipe.extractor.NewPipe
import org.schabi.newpipe.extractor.search.SearchInfo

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
    
    val qh = ServiceList.YouTube.searchQHFactory.fromQuery("playlist")
    val nextInfo = SearchInfo.getInfo(ServiceList.YouTube, qh)
    
    nextInfo.relatedItems.filterIsInstance<PlaylistInfoItem>().take(3).forEach {
        println("Playlist: ${it.name}, Thumbnails: ${it.thumbnails.size}")
        if (it.thumbnails.isNotEmpty()) {
            println("Url 0: ${it.thumbnails[0].url}")
        }
    }
}

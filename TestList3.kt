import org.schabi.newpipe.extractor.ServiceList
import org.schabi.newpipe.extractor.services.youtube.YoutubeService
import org.schabi.newpipe.extractor.playlist.PlaylistInfoItem
import org.schabi.newpipe.extractor.playlist.PlaylistInfo
import org.schabi.newpipe.extractor.NewPipe
import org.schabi.newpipe.extractor.search.SearchInfo
import org.schabi.newpipe.extractor.channel.ChannelInfo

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
    
    val playlistItem = nextInfo.relatedItems.filterIsInstance<PlaylistInfoItem>().firstOrNull()
    if (playlistItem != null) {
        println("Playlist name: ${playlistItem.name}")
        println("Playlist url: ${playlistItem.url}")
        println("Playlist uploader: ${playlistItem.uploaderName}")
        
        val pInfo = PlaylistInfo.getInfo(ServiceList.YouTube, playlistItem.url)
        println("pInfo uploader Avatars: ${pInfo.uploaderAvatars?.size ?: 0}")
        if (!pInfo.uploaderAvatars.isNullOrEmpty()) {
            println("Avatar 0: ${pInfo.uploaderAvatars[0].url}")
        }
        println("pInfo uploader Url: ${pInfo.uploaderUrl}")
        
        if (!pInfo.uploaderUrl.isNullOrEmpty()) {
            val cInfo = ChannelInfo.getInfo(ServiceList.YouTube, pInfo.uploaderUrl)
            println("cInfo avatars: ${cInfo.avatars?.size ?: 0}")
            if (!cInfo.avatars.isNullOrEmpty()) {
                println("cInfo Avatar 0: ${cInfo.avatars[0].url}")
            }
        }
    }
}

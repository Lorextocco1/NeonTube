import org.schabi.newpipe.extractor.ServiceList
import org.schabi.newpipe.extractor.stream.StreamInfo
import org.schabi.newpipe.extractor.NewPipe

fun main() {
    NewPipe.init(org.schabi.newpipe.extractor.downloader.Downloader.getInstance())
    val info = StreamInfo.getInfo(ServiceList.YouTube, "https://www.youtube.com/watch?v=dQw4w9WgXcQ")
    val subs = info.subtitles
    println("Subtitles count: ${subs?.size}")
    if (subs != null && subs.isNotEmpty()) {
        println("Sub 0 URL: ${subs[0].url}")
    }
}

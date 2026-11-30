import org.schabi.newpipe.extractor.ServiceList
import org.schabi.newpipe.extractor.services.youtube.YoutubeService
import org.schabi.newpipe.extractor.playlist.PlaylistInfoItem
import org.schabi.newpipe.extractor.stream.StreamInfoItem
import org.schabi.newpipe.extractor.NewPipe

fun main() {
    NewPipe.init(org.schabi.newpipe.extractor.downloader.Downloader { _, _ -> null })
}

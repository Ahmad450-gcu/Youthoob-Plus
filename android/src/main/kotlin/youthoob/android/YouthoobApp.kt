package youthoob.android

import android.app.Application
import android.util.Log
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
import coil3.network.okhttp.OkHttpNetworkFetcherFactory
import coil3.request.crossfade
import okhttp3.OkHttpClient
import youthoob.android.player.PhoneTracks
import youthoob.core.FallbackVideoSource
import youthoob.core.KidsLoader
import youthoob.core.ReturnYouTubeDislike
import youthoob.core.SponsorBlock
import youthoob.core.StreamResolver
import youthoob.core.VideoLoader
import youthoob.core.net.Web
import youthoob.core.newpipe.NewPipeVideoSource
import youthoob.core.tv.GoogleAccount
import youthoob.core.tv.TvAccountActions
import youthoob.core.tv.TvClient
import youthoob.core.tv.TvFeeds
import youthoob.core.tv.TvWatchReporter
import youthoob.core.web.AccountFeeds
import youthoob.core.web.WebsiteAccount
import youthoob.core.web.WebsiteActions
import java.io.File
import java.util.concurrent.TimeUnit

class YouthoobApp : Application(), SingletonImageLoader.Factory {
    val http: OkHttpClient by lazy { OkHttpClient.Builder().connectTimeout(10, TimeUnit.SECONDS).readTimeout(20, TimeUnit.SECONDS).build() }
    val state: AppState by lazy { AppState(this) }

    override fun onCreate() {
        super.onCreate()
        Web.create = { followRedirects -> OkHttpWebClient(http, followRedirects) }
    }

    override fun newImageLoader(context: PlatformContext) =
        ImageLoader.Builder(context).components { add(OkHttpNetworkFetcherFactory(callFactory = { http })) }.crossfade(150).build()
}

/** The shared code, put together for this phone. */
class Sources(context: android.content.Context) {
    private val filesDir: File = context.filesDir
    val log: (String) -> Unit = { Log.i("Youthoob", it) }
    val videos = FallbackVideoSource(NewPipeVideoSource(File(filesDir, "visitor.json")), listOf(KidsLoader()), log = log)

    /** Only offers what the phone can play well. */
    val loader = object : VideoLoader {
        override fun load(videoId: String) = PhoneTracks.playable(videos.load(videoId))
        override fun startAfresh() = videos.startAfresh()
    }
    val resolver = StreamResolver(loader)
    private val tv = TvClient(File(filesDir, "player-version.txt"))
    private val google = GoogleAccount(tv, KeystoreFile(File(filesDir, "account.bin")))
    val account: youthoob.core.Account = google
    val website = PhoneWebsite(context, log)
    val onWebsite = WebsiteAccount(website)
    val feeds = AccountFeeds(TvFeeds(tv, google, log), onWebsite, log)
    val actions = WebsiteActions(TvAccountActions(tv, google), onWebsite)
    val reporter = TvWatchReporter(tv, google)
    val sponsors = SponsorBlock()
    val dislikes = ReturnYouTubeDislike()
}

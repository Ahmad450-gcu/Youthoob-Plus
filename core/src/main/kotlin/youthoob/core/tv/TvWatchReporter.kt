package youthoob.core.tv

import kotlinx.serialization.json.JsonObject
import youthoob.core.WatchReport
import youthoob.core.WatchReporter
import java.io.IOException
import java.util.Locale

/** Adds videos to the account's YouTube history, using the links YouTube gives its own TV app for this. */
class TvWatchReporter(private val client: TvClient, private val account: GoogleAccount) : WatchReporter {

    override fun begin(videoId: String): WatchReport? {
        if (!account.signedIn) return null
        val reply = account.withToken { client.player(it, videoId) }
        val links = reply.json["playbackTracking"] as? JsonObject
        val started = links.link("videostatsPlaybackUrl")
        val watched = links.link("videostatsWatchtimeUrl")
        if (started == null || watched == null) {
            val status = reply.json["playabilityStatus"] as? JsonObject
            throw IOException("YouTube gave no links for reporting (${reply.status}, ${status?.text("status")}, ${status?.text("reason")})")
        }
        // Ties the reports about one viewing together.
        val viewing = "&ver=2&cpn=" + (1..16).map { VIEWING_ID.random() }.joinToString("")
        return object : WatchReport {
            override fun started(at: Double) = send("$started$viewing&cmt=${seconds(at)}")
            override fun watched(from: Double, to: Double) =
                send("$watched$viewing&state=playing&st=${seconds(from)}&et=${seconds(to)}&cmt=${seconds(to)}")
        }
    }

    private fun send(link: String) {
        val status = account.withToken { client.ping(it, link) }.status
        if (status !in 200..299) throw IOException("YouTube refused a watch report (error $status)")
    }

    private fun JsonObject?.link(name: String) = (this?.get(name) as? JsonObject)?.text("baseUrl")

    private fun seconds(value: Double) = "%.3f".format(Locale.ROOT, value)

    private companion object {
        val VIEWING_ID = ('a'..'z') + ('A'..'Z') + ('0'..'9') + '-' + '_'
    }
}

package youthoob.prototype

import youthoob.core.FallbackVideoSource
import youthoob.core.Feed
import youthoob.core.KidsLoader
import youthoob.core.SearchKind
import youthoob.core.SecretStore
import youthoob.core.StreamResolver
import youthoob.core.tv.GoogleAccount
import youthoob.core.tv.TvClient
import youthoob.core.tv.TvFeeds
import youthoob.core.VideoSource
import youthoob.core.newpipe.NewPipeVideoSource
import youthoob.windows.MpvPlayer
import youthoob.windows.YtDlpLoader
import java.io.File
import kotlin.system.exitProcess

fun main(args: Array<String>) {
    val primary = NewPipeVideoSource()
    val source: VideoSource = System.getenv("YOUTHOOB_YTDLP")
        ?.let { FallbackVideoSource(primary, listOf(KidsLoader(), YtDlpLoader { it.split(';') })) }
        ?: primary
    when (args.firstOrNull()) {
        "search" -> args.drop(1).forEach { query ->
            println("## $query")
            source.search(query).videos.take(4).forEach {
                println("${it.id} | ${it.durationSeconds}s | live=${it.isLive} short=${it.isShort} | ${it.channel} | ${it.title}")
            }
        }
        "links" -> {
            // How long each part of opening a video takes. YOUTHOOB_TRACE=1 also lists the requests.
            Thread.sleep(1500)
            val resolver = StreamResolver(primary)
            for (id in args.drop(1)) {
                val started = System.nanoTime()
                fun millis() = (System.nanoTime() - started) / 1_000_000
                runCatching {
                    val details = primary.load(id)
                    val loaded = millis()
                    val stream = resolver.select(details, 1080)
                    println("$id loaded $loaded ms, checked ${millis() - loaded} ms, ${stream::class.simpleName} ${stream.quality}p live=${details.isLive} hls=${details.hlsUrl != null} " +
                        details.video.take(6).joinToString { "${it.quality}/${it.codec.take(4)}" })
                    if (stream is youthoob.core.PlayableStream.Direct && System.getenv("LINKS_FILE") != null) {
                        File(System.getenv("LINKS_FILE")).writeText(stream.videoUrl + "\n" + stream.audioUrl.orEmpty())
                    }
                }.onFailure { println("$id failed after ${millis()} ms: $it") }
            }
        }
        "said" -> {
            // Saves what is said in videos, to try the search for sponsors with: said <folder> <file with ids>
            for (id in File(args[2]).readLines()) if (!File(args[1], "$id.txt").exists()) runCatching {
                val details = primary.load(id)
                val language = details.audio.firstOrNull { it.isOriginal }?.language?.substringBefore('-')
                val automatic = details.subtitles.filter { it.automatic }
                val spoken = automatic.firstOrNull { it.language.substringBefore('-') == language } ?: automatic.firstOrNull()
                val track = spoken?.let { auto -> details.subtitles.firstOrNull { !it.automatic && it.language.substringBefore('-') == auto.language.substringBefore('-') } ?: auto } ?: details.subtitles.firstOrNull()
                if (track != null) File(args[1], "$id.${track.language}.vtt").writeText(primary.subtitleText(track))
                File(args[1], "$id.txt").writeText(details.loadPage().description)
                println("$id ${details.subtitles.joinToString { it.language + if (it.automatic) "*" else "" }}")
            }.onFailure { println("$id failed: $it") }
        }
        "save" -> {
            val target = java.io.File(args[3])
            var shown = -1
            val quality = youthoob.core.VideoDownloader(source).download(args[1], args[2].toInt(), target) { p ->
                if ((p * 4).toInt() != shown) { shown = (p * 4).toInt(); println("${(p * 100).toInt()}%") }
                true
            }
            println("Saved ${quality}p, ${target.length() / 1_000_000} MB")
        }
        "pages" -> {
            fun <T> timed(name: String, action: () -> T): T? {
                val started = System.nanoTime()
                val result = runCatching(action).onFailure { println("$name FAILED: $it") }.getOrNull()
                println("== $name (${(System.nanoTime() - started) / 1_000_000} ms)")
                return result
            }
            val videoId = args[1]
            val found = timed("search all") { source.search("coke studio") }
            println("videos=${found?.videos?.size} channels=${found?.channels} playlists=${found?.playlists?.size}")
            for (kind in SearchKind.entries.drop(2)) {
                timed("search $kind") { source.search("coke studio", kind) }?.let { println("channels=${it.channels.size} playlists=${it.playlists.firstOrNull()}") }
            }
            val details = timed("video") { source.load(videoId) }
            println("channel=${details?.channelId} related with channel=${details?.loadPage?.invoke()?.related?.count { it.channelId != null }}")
            println(details?.subtitles?.map { "${it.name}${if (it.automatic) " (auto)" else ""}" })
            details?.subtitles?.firstOrNull()?.let { track -> timed("subtitles") { source.subtitleText(track) }?.let { println(it.take(200)) } }
            val comments = timed("comments") { source.comments(videoId) }
            println("total=${comments?.total} disabled=${comments?.disabled} loaded=${comments?.comments?.size}")
            comments?.comments?.take(3)?.forEach { println("${it.author} | ${it.published} | ${it.likes} likes | ${it.replyCount} replies | pinned=${it.pinned} | id=${it.authorId != null} | ${it.text.take(60)}") }
            timed("more comments") { comments?.next?.invoke() }?.let { println(it.comments.size) }
            timed("replies") { comments?.comments?.firstNotNullOfOrNull { it.replies }?.invoke() }?.let { println("${it.comments.size} ${it.comments.firstOrNull()?.text?.take(60)}") }
            val channel = timed("channel") { source.channel(details?.channelId ?: "UC4JCksJF76g_MdzPVBJoC3Q") }
            println("${channel?.summary?.copy(description = "")} banner=${channel?.bannerUrl != null} verified=${channel?.verified}")
            channel?.tabs?.forEach { (tab, load) ->
                val page = timed("tab $tab", load) ?: return@forEach
                println("videos=${page.videos.size} playlists=${page.playlists.size} more=${page.next?.invoke()?.let { it.videos.size + it.playlists.size }} first=${page.videos.firstOrNull()?.let { "${it.title.take(40)} ${it.viewCount} ${it.published} ${it.durationSeconds}s short=${it.isShort}" }}")
                page.playlists.firstOrNull()?.let { list -> timed("playlist") { source.playlist(list.id) }?.let { println("${list.title}: ${list.videoCount} videos, loaded ${it.videos.size}") } }
            }
        }
        "feeds" -> {
            val client = TvClient(File("build/player-version.txt"))
            val signedOut = object : SecretStore {
                override fun read(): String? = null
                override fun write(secret: String?) = Unit
            }
            val feeds = TvFeeds(client, GoogleAccount(client, signedOut), ::println)
            Feed.entries.filter { !it.needsAccount }.forEach { feed ->
                val started = System.nanoTime()
                val videos = feeds.load(feed).videos
                println("## ${feed.title}: ${videos.size} videos in ${(System.nanoTime() - started) / 1_000_000} ms")
                videos.take(3).forEach {
                    println("${it.id} | ${it.durationSeconds}s | live=${it.isLive} | ${it.viewCount} | ${it.published} | ${it.channel} | ${it.title}")
                }
            }
        }
        "load" -> args.drop(1).forEach { id ->
            val started = System.nanoTime()
            val v = source.load(id)
            val linksMs = (System.nanoTime() - started) / 1_000_000
            val page = v.loadPage()
            val pageMs = (System.nanoTime() - started) / 1_000_000
            println("${v.id} | ${v.channel} | ${v.title} | links $linksMs ms, page $pageMs ms")
            println("  views=${page.viewCount} published=${page.published} description=${page.description.length} chars")
            println("  live=${v.isLive} hls=${v.hlsUrl != null} subtitles=${v.subtitles.size} related=${page.related.size}")
            println("  video=${v.video.map { "${it.quality}p/${it.codec}/${if (it.hasAudio) "av" else "v"}" }}")
            println("  audio=${v.audio.map { "${it.bitrateKbps}k/${it.codec}/${it.language}" }}")
        }
        "probe" -> {
            val wanted = args.drop(1)
            val videos = testVideos().filter { wanted.isEmpty() || it.id in wanted }
            val results = StreamProbe(source).runAll(videos) {
                val mark = if (it.ok) "PASS" else "FAIL"
                println("$mark | ${it.video.id} | ${it.video.reason} | ${it.quality} | load ${it.loadMillis} ms | ${it.detail}")
            }
            println("${results.count { it.ok }}/${results.size} passed")
            if (results.any { !it.ok }) exitProcess(1)
        }
        "play" -> {
            val wanted = args.drop(1)
            val videos = testVideos().filter { wanted.isEmpty() || it.id in wanted }
            val outDir = File("build/playback").apply { mkdirs() }
            val mpv = System.getenv("YOUTHOOB_MPV") ?: "mpv"
            val passed = MpvPlayer(
                mpv,
                File(outDir, "mpv.log"),
                listOf(
                    "--volume=25", "--geometry=960x540", "--title=Youthoob+ playback test",
                    "--af=@level:lavfi=[astats=metadata=1:reset=1]",
                ),
            ).use {
                PlaybackTest(StreamResolver(source), it, outDir).runAll(videos)
            }
            if (!passed) exitProcess(1)
        }
        "refusals" -> RefusalStudy(primary).run(args.drop(1))
        "urls" -> args.drop(1).forEach { id ->
            val v = source.load(id)
            v.video.forEach { println("$id ${it.quality}p-${it.codec} ${it.url}") }
            v.audio.forEach { println("$id audio-${it.bitrateKbps}k-${it.codec} ${it.url}") }
            v.hlsUrl?.let { println("$id hls $it") }
        }
        else -> {
            System.err.println("Usage: play [<videoId>...] | probe [<videoId>...] | search <query>... | load <videoId>... | urls <videoId>...")
            exitProcess(2)
        }
    }
}

private fun testVideos(): List<TestVideo> =
    checkNotNull(StreamProbe::class.java.getResource("/test-videos.txt")).readText().lines()
        .filter { it.isNotBlank() && !it.startsWith("#") }
        .map { line -> line.split(" | ", limit = 2).let { TestVideo(it[0].trim(), it[1].trim()) } }

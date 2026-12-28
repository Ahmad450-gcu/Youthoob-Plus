package youthoob.shared

import youthoob.core.VideoSummary

/** Puts [video] last, or right behind the one with the ID [playing]. A video is only ever once in a queue. */
fun List<VideoSummary>.lineUp(video: VideoSummary, playing: String, next: Boolean): List<VideoSummary> {
    if (video.id == playing) return this
    val others = filter { it.id != video.id }
    val place = if (next) others.indexOfFirst { it.id == playing } + 1 else others.size
    return others.take(place) + video + others.drop(place)
}

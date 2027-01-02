package youthoob.android.player

import androidx.annotation.OptIn
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.mediacodec.MediaCodecUtil
import youthoob.core.VideoDetails
import youthoob.core.VideoTrack

/** Leaves out the kinds of video that the phone could only show with its processor, which is slow and drains the battery. */
object PhoneTracks {
    private val fast = HashMap<Triple<String, Int, Int>, Boolean>()

    fun playable(details: VideoDetails): VideoDetails {
        val good = details.video.filter { isFast(it) }
        if (good.isEmpty()) return details
        return details.copy(video = good.sortedWith(compareByDescending<VideoTrack> { it.quality }.thenBy { !it.codec.startsWith("avc1") }))
    }

    @OptIn(UnstableApi::class)
    @Synchronized
    private fun isFast(track: VideoTrack) = fast.getOrPut(Triple(track.codec.substringBefore('.'), track.quality, track.fps)) {
        val mime = MimeTypes.getVideoMediaMimeType(track.codec) ?: return@getOrPut false
        val width = track.quality * 16 / 9
        runCatching {
            MediaCodecUtil.getDecoderInfos(mime, false, false).any {
                it.hardwareAccelerated && it.isVideoSizeAndRateSupportedV21(width, track.quality, track.fps.coerceAtLeast(30).toDouble())
            }
        }.getOrDefault(false)
    }
}

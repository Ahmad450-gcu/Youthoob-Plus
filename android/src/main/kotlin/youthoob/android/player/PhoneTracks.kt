package youthoob.android.player

import androidx.annotation.OptIn
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.mediacodec.MediaCodecInfo
import androidx.media3.exoplayer.mediacodec.MediaCodecUtil
import youthoob.core.VideoDetails
import youthoob.core.VideoTrack

/** Leaves out the kinds of video that the phone could only show with its processor, which is slow and drains the battery. */
object PhoneTracks {
    /** MediaTek says of its "OMX.MTK.VIDEO.DECODER.SW.VP9" that it is hardware, but it runs on the processor. */
    @get:OptIn(UnstableApi::class)
    private val MediaCodecInfo.isChip get() = hardwareAccelerated && !name.contains(".SW.", ignoreCase = true)

    private val fast = HashMap<Triple<String, Int, Int>, Boolean>()

    fun playable(details: VideoDetails): VideoDetails {
        val good = details.video.filter { isFast(it) }
        if (good.isEmpty()) return details
        return details.copy(video = good.sortedWith(compareByDescending<VideoTrack> { it.quality }.thenBy { !it.codec.startsWith("avc1") }))
    }

    /** An HLS stream has every kind in it. Phones without a chip for VP9 should then play H.264, which all of them have one for. */
    @get:OptIn(UnstableApi::class)
    val onlyH264: Boolean by lazy {
        runCatching { MediaCodecUtil.getDecoderInfos(MimeTypes.VIDEO_VP9, false, false).none { it.isChip } }.getOrDefault(false)
    }

    @OptIn(UnstableApi::class)
    @Synchronized
    private fun isFast(track: VideoTrack) = fast.getOrPut(Triple(track.codec.substringBefore('.'), track.quality, track.fps)) {
        val mime = MimeTypes.getVideoMediaMimeType(track.codec) ?: return@getOrPut false
        val width = track.quality * 16 / 9
        runCatching {
            MediaCodecUtil.getDecoderInfos(mime, false, false).any {
                it.isChip && it.isVideoSizeAndRateSupportedV21(width, track.quality, track.fps.coerceAtLeast(30).toDouble())
            }
        }.getOrDefault(false)
    }
}

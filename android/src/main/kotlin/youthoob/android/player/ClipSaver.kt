package youthoob.android.player

import android.content.Context
import android.net.Uri
import android.util.Base64
import androidx.annotation.OptIn
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.Clock
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.effect.FrameDropEffect
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.transformer.Composition
import androidx.media3.transformer.DefaultDecoderFactory
import androidx.media3.transformer.DefaultEncoderFactory
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.EditedMediaItemSequence
import androidx.media3.transformer.Effects
import androidx.media3.transformer.ExoPlayerAssetLoader
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.ProgressHolder
import androidx.media3.transformer.Transformer
import androidx.media3.transformer.VideoEncoderSettings
import java.io.File
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import youthoob.core.PlayableStream
import youthoob.shared.Section
import youthoob.shared.clipBitrate

/** Saves a part of a video as an ordinary MP4 file that every phone and WhatsApp can play. */
@OptIn(UnstableApi::class)
class ClipSaver(private val context: Context, http: OkHttpClient) {
    private val sources = DefaultDataSource.Factory(context, PiecesDataSource.Factory(OkHttpDataSource.Factory(http)))

    /** Writes to [work] first, because a half-written file must not appear in the Gallery. Saves only the sound when [stream] has no picture. [fps] is for fewer pictures a second than the video has. */
    suspend fun save(stream: PlayableStream, section: Section, fps: Int?, work: File, target: File, onProgress: (Float) -> Unit) {
        try {
            withContext(Dispatchers.IO) { work.parentFile?.mkdirs() }
            withContext(Dispatchers.Main) { export(stream, section, fps, work, onProgress) }
            withContext(Dispatchers.IO) {
                target.parentFile?.mkdirs()
                try {
                    work.copyTo(target)
                } catch (e: Exception) {
                    target.delete()
                    throw e
                }
            }
        } finally {
            work.delete()
        }
    }

    private suspend fun export(stream: PlayableStream, section: Section, fps: Int?, work: File, onProgress: (Float) -> Unit) = coroutineScope {
        val transformer = Transformer.Builder(context)
            .setVideoMimeType(MimeTypes.VIDEO_H264).setAudioMimeType(MimeTypes.AUDIO_AAC)
            .setAssetLoaderFactory(ExoPlayerAssetLoader.Factory(context, DefaultDecoderFactory.Builder(context).build(), Clock.DEFAULT, DefaultMediaSourceFactory(sources)))
            .setEncoderFactory(DefaultEncoderFactory.Builder(context).setRequestedVideoEncoderSettings(VideoEncoderSettings.Builder().setBitrate(clipBitrate(stream.quality)).build()).build())
            // A slow phone on a slow connection may need long for the first picture.
            .setMaxDelayBetweenMuxerSamplesMs(60_000)
            .build()
        val watching = launch {
            val holder = ProgressHolder()
            while (true) {
                if (transformer.getProgress(holder) == Transformer.PROGRESS_STATE_AVAILABLE) onProgress(holder.progress / 100f)
                delay(300)
            }
        }
        try {
            suspendCancellableCoroutine { waiting ->
                transformer.addListener(object : Transformer.Listener {
                    override fun onCompleted(composition: Composition, exportResult: ExportResult) = waiting.resume(Unit)
                    override fun onError(composition: Composition, exportResult: ExportResult, exportException: ExportException) = waiting.resumeWithException(exportException)
                })
                transformer.start(composition(stream, section, fps), work.absolutePath)
            }
        } finally {
            watching.cancel()
            // Does nothing when it is done.
            transformer.cancel()
        }
    }

    private fun composition(stream: PlayableStream, section: Section, fps: Int?): Composition {
        fun part(address: String, picture: Boolean, sound: Boolean, mime: String? = null): EditedMediaItem {
            val item = MediaItem.Builder().setUri(if (address.startsWith("/")) Uri.fromFile(File(address)) else Uri.parse(address)).setMimeType(mime).setClippingConfiguration(
                MediaItem.ClippingConfiguration.Builder().setStartPositionMs((section.from * 1000).toLong()).setEndPositionMs((section.to * 1000).toLong()).build(),
            ).build()
            val fewer = if (picture && fps != null) listOf(FrameDropEffect.createDefaultFrameDropEffect(fps.toFloat())) else emptyList()
            return EditedMediaItem.Builder(item).setRemoveVideo(!picture).setRemoveAudio(!sound).setEffects(Effects(emptyList(), fewer)).build()
        }
        val sequences = when (stream) {
            is PlayableStream.Direct -> {
                val sound = stream.audioUrl
                if (stream.quality == 0) listOf(EditedMediaItemSequence.withAudioFrom(listOf(part(stream.videoUrl, picture = false, sound = true))))
                else if (sound == null) listOf(EditedMediaItemSequence.withAudioAndVideoFrom(listOf(part(stream.videoUrl, picture = true, sound = true))))
                else listOf(
                    EditedMediaItemSequence.withVideoFrom(listOf(part(stream.videoUrl, picture = true, sound = false))),
                    EditedMediaItemSequence.withAudioFrom(listOf(part(sound, picture = false, sound = true))),
                )
            }
            // The list with only the chosen quality, handed over as text.
            is PlayableStream.Hls -> listOf(EditedMediaItemSequence.withAudioAndVideoFrom(listOf(
                part("data:application/x-mpegURL;base64," + Base64.encodeToString(stream.playlist.toByteArray(), Base64.NO_WRAP), picture = true, sound = true, MimeTypes.APPLICATION_M3U8),
            )))
        }
        return Composition.Builder(sequences).build()
    }
}

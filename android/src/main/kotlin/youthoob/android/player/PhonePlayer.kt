package youthoob.android.player

import android.view.Surface
import android.os.Looper
import android.os.Handler
import android.graphics.SurfaceTexture
import androidx.media3.common.MimeTypes
import androidx.media3.datasource.DefaultDataSource
import java.io.File
import android.content.ComponentName
import android.content.Context
import android.media.audiofx.LoudnessEnhancer
import android.net.Uri
import android.view.SurfaceView
import android.view.TextureView
import androidx.annotation.OptIn
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.VideoSize
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.analytics.AnalyticsListener
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import androidx.media3.exoplayer.hls.HlsMediaSource
import androidx.media3.exoplayer.source.MediaSource
import androidx.media3.exoplayer.source.MergingMediaSource
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import okhttp3.OkHttpClient
import youthoob.core.PlayableStream
import youthoob.core.VideoSummary
import youthoob.shared.QualityKeeper

/**
 * Plays one video. Its values can be read by the screens, which then follow them.
 * With [preview] it plays in a list: silent at first, without controls outside the app, and without loading far ahead.
 */
@OptIn(UnstableApi::class)
class PhonePlayer(private val context: Context, http: OkHttpClient, private val preview: Boolean = false) {
    private val pieces = PiecesDataSource.Factory(OkHttpDataSource.Factory(http))

    private val equalizer = EqualizerProcessor()
    /** How much each band of the sound goes up or down, in decibels. */
    var bands: List<Int> by equalizer::bands

    /** Starts as soon as half a second is there, and stays two minutes ahead at most. */
    val engine: ExoPlayer = ExoPlayer.Builder(context, if (preview) DefaultRenderersFactory(context) else object : DefaultRenderersFactory(context) {
        override fun buildAudioSink(context: Context, enableFloatOutput: Boolean, enableAudioOutputPlaybackParams: Boolean): AudioSink =
            DefaultAudioSink.Builder(context).setAudioProcessors(arrayOf(equalizer)).setEnableAudioOutputPlaybackParameters(enableAudioOutputPlaybackParams).build()
    })
        .setLoadControl(DefaultLoadControl.Builder().setBufferDurationsMs(if (preview) 8_000 else 20_000, if (preview) 12_000 else 60_000, 500, 1_500).setPrioritizeTimeOverSizeThresholds(true).build())
        .setAudioAttributes(VIDEO_SOUND, !preview)
        .setHandleAudioBecomingNoisy(true)
        .setWakeMode(if (preview) C.WAKE_MODE_NONE else C.WAKE_MODE_NETWORK)
        .setSeekBackIncrementMs(10_000).setSeekForwardIncrementMs(10_000)
        .build()

    var playing by mutableStateOf(false)
        private set
    var waiting by mutableStateOf(false)
        private set
    var ended by mutableStateOf(false)
        private set
    var hasPicture by mutableStateOf(false)
        private set
    /** Width divided by height. */
    var shape by mutableFloatStateOf(16f / 9)
        private set
    var speed by mutableFloatStateOf(1f)
        private set
    var position by mutableLongStateOf(0)
        private set
    var duration by mutableLongStateOf(0)
        private set
    var buffered by mutableLongStateOf(0)
        private set
    var skipsSilence by mutableStateOf(false)
        private set
    /** Extra loudness in percent. */
    var boost by mutableStateOf(0)
        private set

    var onStarted: () -> Unit = {}
    var onEnded: () -> Unit = {}
    var onFailed: (PlaybackException) -> Unit = {}
    /** The video goes badly enough that a lower quality would help. */
    var onStruggling: (String) -> Unit = {}
    val keeper = QualityKeeper()

    private var louder: LoudnessEnhancer? = null
    private var controller: Any? = null

    init {
        engine.addListener(object : Player.Listener {
            override fun onEvents(player: Player, events: Player.Events) {
                playing = player.playWhenReady && player.playbackState != Player.STATE_ENDED
                waiting = player.playbackState == Player.STATE_BUFFERING
                speed = player.playbackParameters.speed
                refresh()
                val over = player.playbackState == Player.STATE_ENDED
                if (over && !ended) {
                    ended = true
                    onEnded()
                } else {
                    ended = over
                }
            }

            override fun onRenderedFirstFrame() {
                if (!hasPicture) onStarted()
                hasPicture = true
            }

            override fun onVideoSizeChanged(videoSize: VideoSize) {
                if (videoSize.height > 0) shape = videoSize.width * videoSize.pixelWidthHeightRatio / videoSize.height
            }

            override fun onPlayerError(error: PlaybackException) = onFailed(error)

            private var wasReady = false

            override fun onPlaybackStateChanged(playbackState: Int) {
                val stopped = wasReady && playbackState == Player.STATE_BUFFERING && engine.playWhenReady
                wasReady = playbackState == Player.STATE_READY
                if (stopped && keeper.stalled()) onStruggling("the video had to wait")
            }

            override fun onPositionDiscontinuity(from: Player.PositionInfo, to: Player.PositionInfo, reason: Int) {
                if (reason == Player.DISCONTINUITY_REASON_SEEK) keeper.settle()
            }

            override fun onAudioSessionIdChanged(audioSessionId: Int) {
                louder?.release()
                louder = null
                applyBoost()
            }
        })
        if (!preview) engine.addAnalyticsListener(object : AnalyticsListener {
            override fun onDroppedVideoFrames(eventTime: AnalyticsListener.EventTime, droppedFrames: Int, elapsedMs: Long) {
                if (keeper.lost(droppedFrames, elapsedMs)) onStruggling("$droppedFrames pictures lost in $elapsedMs ms")
            }
        })
    }

    /** Reads the time. Called often while it is on screen. */
    fun refresh() {
        position = engine.currentPosition.coerceAtLeast(0)
        duration = engine.duration.takeIf { it != C.TIME_UNSET } ?: 0
        buffered = engine.bufferedPosition
    }

    fun play(stream: PlayableStream, video: VideoSummary, from: Long = C.TIME_UNSET) {
        ended = false
        keeper.startedVideo()
        engine.setMediaSource(sourceOf(stream, video), from)
        engine.prepare()
        engine.play()
        if (!preview) startService()
    }

    /** Clears the last video at once, so that it cannot be seen or heard while the next one is found. */
    fun clear() {
        engine.stop()
        engine.clearMediaItems()
        hasPicture = false
        position = 0
        duration = 0
        buffered = 0
    }

    private fun sourceOf(stream: PlayableStream, video: VideoSummary): MediaSource {
        val about = MediaMetadata.Builder().setTitle(video.title.ifEmpty { stream.details.title }).setArtist(video.channel.ifEmpty { stream.details.channel })
            .setArtworkUri(Uri.parse("https://i.ytimg.com/vi/${stream.details.id}/hqdefault.jpg")).build()
        fun item(url: String) = MediaItem.Builder().setUri(url).setMediaId(stream.details.id).setMediaMetadata(about).build()
        return when (stream) {
            is PlayableStream.Direct -> if (stream.videoUrl.startsWith("/")) {
                ProgressiveMediaSource.Factory(DefaultDataSource.Factory(context)).createMediaSource(item(Uri.fromFile(File(stream.videoUrl)).toString()))
            } else {
                val picture = ProgressiveMediaSource.Factory(pieces).createMediaSource(item(stream.videoUrl))
                val sound = stream.audioUrl?.let { ProgressiveMediaSource.Factory(pieces).createMediaSource(item(it)) }
                if (sound == null) picture else MergingMediaSource(picture, sound)
            }
            is PlayableStream.Hls -> {
                engine.trackSelectionParameters = engine.trackSelectionParameters.buildUpon().setMaxVideoSize(Int.MAX_VALUE, stream.quality.coerceAtLeast(144))
                    .setPreferredAudioLanguage(stream.language).apply { if (PhoneTracks.onlyH264) setPreferredVideoMimeType(MimeTypes.VIDEO_H264) }.build()
                HlsMediaSource.Factory(pieces).setAllowChunklessPreparation(true).createMediaSource(item(stream.details.hlsUrl!!))
            }
        }
    }

    /** The system then keeps the app alive, and shows the controls. */
    private fun startService() {
        if (controller == null) controller = MediaController.Builder(context, SessionToken(context, ComponentName(context, PlaybackService::class.java))).buildAsync()
    }

    fun toggle() = if (ended) replay() else if (engine.playWhenReady) engine.pause() else engine.play()

    fun replay() {
        engine.seekTo(0)
        engine.play()
    }

    fun seekTo(millis: Long) {
        engine.seekTo(millis.coerceIn(0, duration.takeIf { it > 0 } ?: Long.MAX_VALUE))
        refresh()
    }

    fun changeSpeed(value: Float) = engine.setPlaybackSpeed(value)

    fun repeats(on: Boolean) {
        engine.repeatMode = if (on) Player.REPEAT_MODE_ONE else Player.REPEAT_MODE_OFF
    }

    fun skipSilence(on: Boolean) {
        skipsSilence = on
        engine.skipSilenceEnabled = on
    }

    fun boost(percent: Int) {
        boost = percent
        applyBoost()
    }

    private fun applyBoost() {
        val id = engine.audioSessionId
        if (id == C.AUDIO_SESSION_ID_UNSET || boost == 0 && louder == null) return
        runCatching {
            val tool = louder ?: LoudnessEnhancer(id).also { louder = it }
            // Twice as loud is about 6 decibels.
            tool.setTargetGain((2000 * kotlin.math.log10(1 + boost / 100f)).toInt())
            tool.enabled = boost > 0
        }
    }

    /** A silent video must not stop the music of another app, so it only asks for the speaker when it is heard. */
    fun hear(on: Boolean) {
        engine.volume = if (on) 1f else 0f
        engine.setAudioAttributes(VIDEO_SOUND, on)
    }

    fun showOn(view: SurfaceView) = engine.setVideoSurfaceView(view)
    fun hideFrom(view: SurfaceView) = engine.clearVideoSurfaceView(view)
    /**
     * The player itself would make the app wait until the decoder has let go of the picture, which froze the screen for
     * 0.14 s whenever a preview ended. So the picture outlives its view for a moment, until the decoder is done with it.
     */
    fun showOn(view: TextureView) {
        view.surfaceTextureListener = object : TextureView.SurfaceTextureListener {
            private var surface: Surface? = null

            override fun onSurfaceTextureAvailable(texture: SurfaceTexture, width: Int, height: Int) {
                surface = Surface(texture).also(engine::setVideoSurface)
            }

            override fun onSurfaceTextureDestroyed(texture: SurfaceTexture): Boolean {
                val old = surface
                surface = null
                Handler(Looper.getMainLooper()).postDelayed({
                    old?.let(engine::clearVideoSurface)
                    old?.release()
                    texture.release()
                }, 600)
                return false
            }

            override fun onSurfaceTextureSizeChanged(texture: SurfaceTexture, width: Int, height: Int) = Unit
            override fun onSurfaceTextureUpdated(texture: SurfaceTexture) = Unit
        }
    }

    /** Without a screen to show it on, downloading the picture would waste mobile data. */
    fun wantPicture(on: Boolean) {
        engine.trackSelectionParameters = engine.trackSelectionParameters.buildUpon().setTrackTypeDisabled(C.TRACK_TYPE_VIDEO, !on).build()
    }

    private companion object {
        val VIDEO_SOUND: AudioAttributes = AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MOVIE).build()
    }
}

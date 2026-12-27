package youthoob.android.player

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import java.nio.ByteBuffer
import java.nio.ByteOrder
import youthoob.shared.Equalizer
import youthoob.shared.SoundPreset

/** Puts the [Equalizer] between the decoder and the speaker. While it is flat, the sound passes through unchanged. */
@UnstableApi
class EqualizerProcessor : BaseAudioProcessor() {
    /** Set by the screen, used by the thread that plays. */
    @Volatile var bands: List<Int> = SoundPreset.FLAT.bands
    private var used: List<Int>? = null
    private var equalizer: Equalizer? = null
    private var samples = ShortArray(0)

    // Always takes part, so that a change is heard without starting the video again.
    override fun onConfigure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat =
        if (inputAudioFormat.encoding == C.ENCODING_PCM_16BIT) inputAudioFormat else throw AudioProcessor.UnhandledAudioFormatException(inputAudioFormat)

    override fun queueInput(inputBuffer: ByteBuffer) {
        val size = inputBuffer.remaining()
        if (size == 0) return
        val output = replaceOutputBuffer(size)
        val wanted = bands
        if (wanted !== used) {
            used = wanted
            equalizer = if (wanted.all { it == 0 }) null else Equalizer(inputAudioFormat.sampleRate, inputAudioFormat.channelCount, wanted)
        }
        val change = equalizer
        if (change == null) {
            output.put(inputBuffer)
        } else {
            val count = size / 2
            if (samples.size < count) samples = ShortArray(count)
            inputBuffer.order(ByteOrder.nativeOrder()).asShortBuffer().get(samples, 0, count)
            for (at in 0 until count step inputAudioFormat.channelCount) change.apply(samples, at)
            output.asShortBuffer().put(samples, 0, count)
            inputBuffer.position(inputBuffer.limit())
            output.position(size)
        }
        output.flip()
    }

    /** After a jump or with another format, what was heard before must not ring on. */
    override fun onFlush(streamMetadata: AudioProcessor.StreamMetadata) {
        used = null
    }

    override fun onReset() {
        used = null
        equalizer = null
        samples = ShortArray(0)
    }
}

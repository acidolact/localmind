package dev.ustno.mind.asr

import kotlin.math.min
import kotlin.math.sqrt

/** The model files are missing or have the wrong size; loading them into native code would be unsafe. */
class ModelNotReadyException(message: String) : IllegalStateException(message)

/** Pure helpers for the audio and recognition classes. No Android or sherpa-onnx classes here. */
object AsrChecks {
    /** Samples per frame passed to the voice activity model (Silero, 16 kHz). */
    const val FRAME = 512

    private const val LEVEL_GAIN = 6f

    /** Recognizer threads: 2..4 by the number of cores. */
    fun threadsFor(cores: Int): Int = cores.coerceIn(2, 4)

    /** Throws [ModelNotReadyException] unless every model file has the exact size. Sizes only, no hashing. */
    fun requireReady(files: ModelFiles) {
        if (!files.isReady()) throw ModelNotReadyException("model files are missing or have the wrong size")
    }

    /** Throws [ModelNotReadyException] if the one file [name] is absent or has the wrong size. */
    fun requireFile(files: ModelFiles, name: String) {
        if (files.missing().any { it.name == name }) {
            throw ModelNotReadyException("model file is missing or has the wrong size")
        }
    }

    /** Throws [IllegalArgumentException] unless the frame has exactly [FRAME] samples. */
    fun requireFrame(frame: FloatArray) {
        require(frame.size == FRAME) { "frame must have $FRAME samples" }
    }

    /** Loudness of a frame for the level meter, 0..1 (RMS times a fixed gain, clipped). */
    fun levelOf(frame: FloatArray): Float {
        if (frame.isEmpty()) return 0f
        var sum = 0.0
        for (v in frame) sum += (v * v).toDouble()
        val rms = sqrt(sum / frame.size).toFloat()
        return min(1f, rms * LEVEL_GAIN)
    }
}

/**
 * Cuts 16-bit samples into float frames of [frameSize] (value / 32768). Each frame goes to [onFrame] as a
 * fresh array the receiver may keep.
 */
class FrameSlicer(
    private val frameSize: Int = AsrChecks.FRAME,
    private val onFrame: (FloatArray) -> Unit,
) {
    private val pending = FloatArray(frameSize)
    private var filled = 0

    /** Takes the first [count] values of [samples]. */
    fun push(samples: ShortArray, count: Int) {
        val n = min(count, samples.size)
        for (i in 0 until n) {
            pending[filled] = samples[i] / 32768f
            filled++
            if (filled == frameSize) {
                onFrame(pending.copyOf())
                filled = 0
            }
        }
    }

    /** Drops a partly filled frame. */
    fun reset() {
        filled = 0
    }
}

package dev.ustno.mind.asr

import com.k2fsa.sherpa.onnx.SileroVadModelConfig
import com.k2fsa.sherpa.onnx.Vad
import com.k2fsa.sherpa.onnx.VadModelConfig

/** Speech probability per frame. The chunk planner only needs these numbers, not sherpa-onnx classes. */
interface SpeechScorer {
    /** Probability 0..1 that [frame] (exactly [AsrChecks.FRAME] samples) is speech. Keeps state between calls. */
    fun score(frame: FloatArray): Float

    /** Forgets the model state; call before a new recording. */
    fun reset()

    fun close()
}

/**
 * Silero VAD from sherpa-onnx, used only through `compute` (probability), not for its own segmenting.
 * Created from a file. Throws [ModelNotReadyException] if the VAD file is absent or has the wrong size.
 */
class VadScorer(files: ModelFiles) : SpeechScorer {
    private var vad: Vad?

    init {
        AsrChecks.requireFile(files, ModelCatalog.VAD)
        val spec = ModelCatalog.byName(ModelCatalog.VAD) ?: throw ModelNotReadyException("unknown model file")
        vad = Vad(
            assetManager = null,
            config = VadModelConfig(
                sileroVadModelConfig = SileroVadModelConfig(
                    model = files.fileFor(spec).absolutePath,
                    threshold = 0.5f,
                    minSilenceDuration = 0.25f,
                    minSpeechDuration = 0.25f,
                    windowSize = AsrChecks.FRAME,
                    maxSpeechDuration = 30f,
                ),
                sampleRate = ModelCatalog.SAMPLE_RATE,
                numThreads = 1,
                provider = ModelCatalog.PROVIDER,
            ),
        )
    }

    @Synchronized
    override fun score(frame: FloatArray): Float {
        AsrChecks.requireFrame(frame)
        val v = vad ?: throw IllegalStateException("scorer is closed")
        return v.compute(frame)
    }

    @Synchronized
    override fun reset() {
        vad?.reset()
    }

    @Synchronized
    override fun close() {
        vad?.release()
        vad = null
    }
}

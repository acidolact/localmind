package dev.ustno.mind.asr

import com.k2fsa.sherpa.onnx.FeatureConfig
import com.k2fsa.sherpa.onnx.OfflineModelConfig
import com.k2fsa.sherpa.onnx.OfflineRecognizer
import com.k2fsa.sherpa.onnx.OfflineRecognizerConfig
import com.k2fsa.sherpa.onnx.OfflineTransducerModelConfig

/** Turns one chunk of 16 kHz mono audio (floats -1..1) into text. Chunks are decoded one at a time. */
interface Transcriber {
    fun transcribe(samples: FloatArray): String
    fun close()
}

/**
 * GigaAM v4 through sherpa-onnx, loaded from files (no asset manager). Before loading, the file sizes are
 * checked: a broken file kills the process in native code. Audio and text are never logged.
 */
class SherpaTranscriber(
    private val files: ModelFiles,
    private val cores: Int = Runtime.getRuntime().availableProcessors(),
) : Transcriber {
    private var recognizer: OfflineRecognizer? = null

    val isLoaded: Boolean
        @Synchronized get() = recognizer != null

    /** Loads the model if it is not loaded yet. Throws [ModelNotReadyException] when files are not ready. */
    @Synchronized
    fun load() {
        if (recognizer != null) return
        AsrChecks.requireReady(files)
        val config = OfflineRecognizerConfig(
            featConfig = FeatureConfig(
                sampleRate = ModelCatalog.SAMPLE_RATE,
                featureDim = ModelCatalog.FEATURE_DIM,
            ),
            modelConfig = OfflineModelConfig(
                transducer = OfflineTransducerModelConfig(
                    encoder = pathOf(ModelCatalog.ENCODER),
                    decoder = pathOf(ModelCatalog.DECODER),
                    joiner = pathOf(ModelCatalog.JOINER),
                ),
                tokens = pathOf(ModelCatalog.TOKENS),
                numThreads = AsrChecks.threadsFor(cores),
                debug = false,
                provider = ModelCatalog.PROVIDER,
                modelType = ModelCatalog.MODEL_TYPE,
            ),
            decodingMethod = ModelCatalog.DECODING_METHOD,
        )
        recognizer = OfflineRecognizer(config = config)
    }

    @Synchronized
    override fun transcribe(samples: FloatArray): String {
        if (samples.isEmpty()) return ""
        load()
        val rec = recognizer ?: throw ModelNotReadyException("recognizer is not loaded")
        val stream = rec.createStream()
        try {
            stream.acceptWaveform(samples, ModelCatalog.SAMPLE_RATE)
            rec.decode(stream)
            return rec.getResult(stream).text.trim()
        } finally {
            stream.release()
        }
    }

    /** Frees the native model. A later [transcribe] or [load] loads it again. */
    @Synchronized
    override fun close() {
        recognizer?.release()
        recognizer = null
    }

    private fun pathOf(name: String): String {
        val spec = ModelCatalog.byName(name) ?: throw ModelNotReadyException("unknown model file")
        return files.fileFor(spec).absolutePath
    }
}

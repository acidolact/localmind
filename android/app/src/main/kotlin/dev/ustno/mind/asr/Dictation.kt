package dev.ustno.mind.asr

/** Dictation for the panel: records, cuts into chunks, recognizes, reports the text so far. */
interface Dictation {
    interface Listener {
        /** Full text recognized so far (all finished chunks joined). */
        fun onText(fullSoFar: String)

        /** Input level 0..1 for the indicator. */
        fun onLevel(level: Float)

        /** One of [DictationError] codes. */
        fun onError(code: String)
    }

    fun start(listener: Listener)

    /** Stops recording, waits for the queue, returns the final text. */
    fun stop(onDone: (String) -> Unit)

    /** Stops and drops everything. */
    fun cancel()
}

object DictationError {
    const val MODEL_MISSING = "model_missing"
    const val MODEL_LOAD_FAILED = "model_load_failed"
    const val MIC_UNAVAILABLE = "mic_unavailable"
    const val RECOGNITION_FAILED = "recognition_failed"

    /** Not a failure: the 3 minute limit was reached, recording stopped, the text so far is kept. */
    const val LIMIT_REACHED = "limit_reached"
}

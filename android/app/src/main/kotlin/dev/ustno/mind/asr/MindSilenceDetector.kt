package dev.ustno.mind.asr

/**
 * Detects a microphone that delivers only zero samples right after the start (muted by the system).
 * Pure logic: no Android classes, no audio is kept. Once the first non-zero sample arrives, or once
 * the detector has fired, it is finished and [feed] always returns false.
 *
 * [limitSamples]: this many leading zero samples mean "silenced" (default 1.5 s at 16 kHz).
 * [checkFromSamples]: from this many leading zero samples on, [feed] also asks the system flag
 * (default 0.5 s), so the flag is not read on every read call.
 */
class MindSilenceDetector(
    private val limitSamples: Int = DEFAULT_LIMIT_SAMPLES,
    private val checkFromSamples: Int = DEFAULT_CHECK_FROM_SAMPLES,
) {
    var zeroSamples: Int = 0
        private set
    var finished: Boolean = false
        private set

    /**
     * Takes the first [count] values of [samples]. [clientSilenced] returns the system flag
     * (AudioRecordingConfiguration.isClientSilenced) or null when unknown. Returns true exactly once:
     * when the leading zeros reached [limitSamples], or when the flag is true after [checkFromSamples] zeros.
     */
    fun feed(samples: ShortArray, count: Int, clientSilenced: () -> Boolean?): Boolean {
        if (finished) return false
        val n = minOf(count, samples.size)
        if (n <= 0) return false
        for (i in 0 until n) {
            if (samples[i].toInt() != 0) {
                finished = true
                return false
            }
        }
        zeroSamples += n
        if (zeroSamples >= limitSamples || (zeroSamples >= checkFromSamples && clientSilenced() == true)) {
            finished = true
            return true
        }
        return false
    }

    companion object {
        const val DEFAULT_LIMIT_SAMPLES = ModelCatalog.SAMPLE_RATE * 3 / 2
        const val DEFAULT_CHECK_FROM_SAMPLES = ModelCatalog.SAMPLE_RATE / 2
    }
}

package dev.ustno.mind.asr

/** Pause before the single repeated attempt to open the microphone. */
const val MIC_RETRY_DELAY_MS = 300L

/**
 * Whether a failed start with [code] on attempt number [attempt] (0 is the first) is tried once more:
 * only mic_init and mic_busy, only after the first attempt.
 */
fun micShouldRetry(code: String, attempt: Int): Boolean =
    attempt == 0 && (code == AudioCapture.ERROR_MIC_INIT || code == AudioCapture.ERROR_MIC_BUSY)

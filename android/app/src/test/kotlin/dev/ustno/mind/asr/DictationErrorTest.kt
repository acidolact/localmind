package dev.ustno.mind.asr

import org.junit.Assert.assertEquals
import org.junit.Test

class DictationErrorTest {
    @Test fun busyAndSilencedPassThrough() {
        assertEquals("mic_busy", DictationError.fromCapture("mic_busy"))
        assertEquals("mic_silenced", DictationError.fromCapture("mic_silenced"))
        assertEquals(DictationError.MIC_BUSY, DictationError.fromCapture(AudioCapture.ERROR_MIC_BUSY))
        assertEquals(DictationError.MIC_SILENCED, DictationError.fromCapture(AudioCapture.ERROR_MIC_SILENCED))
    }

    @Test fun otherCodesAreUnavailable() {
        assertEquals(DictationError.MIC_UNAVAILABLE, DictationError.fromCapture("mic_denied"))
        assertEquals(DictationError.MIC_UNAVAILABLE, DictationError.fromCapture("mic_init"))
        assertEquals(DictationError.MIC_UNAVAILABLE, DictationError.fromCapture("mic_read"))
        assertEquals(DictationError.MIC_UNAVAILABLE, DictationError.fromCapture("whatever"))
    }
}

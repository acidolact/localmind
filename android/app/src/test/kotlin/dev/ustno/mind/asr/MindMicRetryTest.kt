package dev.ustno.mind.asr

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MindMicRetryTest {
    @Test
    fun initAndBusyRetryOnFirstAttempt() {
        assertTrue(micShouldRetry("mic_init", 0))
        assertTrue(micShouldRetry("mic_busy", 0))
    }

    @Test
    fun secondAttemptDoesNotRetry() {
        assertFalse(micShouldRetry("mic_init", 1))
        assertFalse(micShouldRetry("mic_busy", 1))
        assertFalse(micShouldRetry("mic_init", 2))
    }

    @Test
    fun otherCodesNeverRetry() {
        assertFalse(micShouldRetry("mic_denied", 0))
        assertFalse(micShouldRetry("mic_silenced", 0))
        assertFalse(micShouldRetry("mic_read", 0))
        assertFalse(micShouldRetry("unknown", 0))
    }

    @Test
    fun delayIsAbout300Ms() {
        assertEquals(300L, MIC_RETRY_DELAY_MS)
    }

    @Test
    fun retryLineHasCodeAndAttempt() {
        val facts = MicFacts(null, null, null, 2, 0, false, true)
        val line = micJournalLine("retry", "mic_busy", "ok", "attempt=1", facts)
        assertEquals(
            "mic journal: event=retry code=mic_busy create=ok state=n/a recordingState=n/a " +
                "clientSilenced=n/a activeRecordings=2 audioMode=0(NORMAL) micMuted=false " +
                "recordPermission=true detail=attempt=1",
            line,
        )
    }
}

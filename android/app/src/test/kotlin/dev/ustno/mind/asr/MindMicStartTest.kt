package dev.ustno.mind.asr

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MindMicStartTest {
    @Test
    fun recordingStateIsOk() {
        assertNull(micStartErrorCode(3))
    }

    @Test
    fun stoppedIsBusy() {
        assertEquals("mic_busy", micStartErrorCode(1))
    }

    @Test
    fun unknownStateIsBusy() {
        assertEquals("mic_busy", micStartErrorCode(null))
        assertEquals("mic_busy", micStartErrorCode(0))
    }

    @Test
    fun busyCodeIsDistinct() {
        assertEquals("mic_busy", AudioCapture.ERROR_MIC_BUSY)
        assertEquals(false, AudioCapture.ERROR_MIC_BUSY == AudioCapture.ERROR_MIC_INIT)
        assertEquals(false, AudioCapture.ERROR_MIC_BUSY == AudioCapture.ERROR_MIC_READ)
    }

    @Test
    fun busyLineHasCode() {
        val facts = MicFacts(1, 1, null, 1, 0, false, true)
        val line = micJournalLine("fail", "mic_busy", "ok", "recordingState", facts)
        assertEquals(
            "mic journal: event=fail code=mic_busy create=ok state=1(INITIALIZED) recordingState=1(STOPPED) " +
                "clientSilenced=n/a activeRecordings=1 audioMode=0(NORMAL) micMuted=false " +
                "recordPermission=true detail=recordingState",
            line,
        )
    }
}

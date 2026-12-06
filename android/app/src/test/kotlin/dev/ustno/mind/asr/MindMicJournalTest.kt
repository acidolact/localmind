package dev.ustno.mind.asr

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class MindMicJournalTest {
    private val full = MicFacts(
        state = 1,
        recordingState = 3,
        clientSilenced = false,
        activeRecordings = 2,
        audioMode = 0,
        micMuted = false,
        permissionGranted = true,
    )

    private val unknown = MicFacts(null, null, null, null, null, null, null)

    @Test
    fun startLineHasAllFacts() {
        assertEquals(
            "mic journal: event=start code=none create=ok state=1(INITIALIZED) recordingState=3(RECORDING) " +
                "clientSilenced=false activeRecordings=2 audioMode=0(NORMAL) micMuted=false " +
                "recordPermission=true detail=-",
            micJournalLine("start", "none", "ok", "-", full),
        )
    }

    @Test
    fun failLineWithUnreadFactsShowsNotAvailable() {
        assertEquals(
            "mic journal: event=fail code=mic_denied create=SecurityException state=n/a recordingState=n/a " +
                "clientSilenced=n/a activeRecordings=n/a audioMode=n/a micMuted=n/a " +
                "recordPermission=n/a detail=-",
            micJournalLine("fail", "mic_denied", "SecurityException", "-", unknown),
        )
    }

    @Test
    fun stateNames() {
        assertEquals("0(UNINITIALIZED)", micStateName(0))
        assertEquals("7(OTHER)", micStateName(7))
        assertEquals("1(STOPPED)", micRecordingStateName(1))
        assertEquals("2(OTHER)", micRecordingStateName(2))
        assertEquals("n/a", micRecordingStateName(null))
    }

    @Test
    fun audioModeNames() {
        assertEquals("3(IN_COMMUNICATION)", micAudioModeName(3))
        assertEquals("2(IN_CALL)", micAudioModeName(2))
        assertEquals("9(OTHER)", micAudioModeName(9))
        assertEquals("n/a", micAudioModeName(null))
    }

    @Test
    fun lineHasNoNewline() {
        assertFalse(micJournalLine("fail", "mic_read", "ok", "read=-3", full).contains('\n'))
    }
}

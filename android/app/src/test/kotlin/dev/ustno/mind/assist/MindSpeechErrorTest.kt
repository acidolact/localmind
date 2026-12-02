package dev.ustno.mind.assist

import org.junit.Assert.assertEquals
import org.junit.Test

class MindSpeechErrorTest {
    @Test
    fun knownErrorCodesHaveNames() {
        assertEquals("NETWORK_TIMEOUT", mindSpeechErrorName(1))
        assertEquals("CLIENT", mindSpeechErrorName(5))
        assertEquals("NO_MATCH", mindSpeechErrorName(7))
        assertEquals("INSUFFICIENT_PERMISSIONS", mindSpeechErrorName(9))
        assertEquals("CANNOT_LISTEN_TO_DOWNLOAD_EVENTS", mindSpeechErrorName(15))
    }

    @Test
    fun unknownErrorCodeIsNamedUnknown() {
        assertEquals("UNKNOWN", mindSpeechErrorName(0))
        assertEquals("UNKNOWN", mindSpeechErrorName(99))
    }
}

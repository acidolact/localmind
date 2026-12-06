package dev.ustno.mind.asr

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MindSilenceDetectorTest {
    private val zeros = ShortArray(100)
    private val noFlag: () -> Boolean? = { null }

    @Test
    fun defaultsAreOneAndHalfSecondAndHalfSecond() {
        assertEquals(24_000, MindSilenceDetector.DEFAULT_LIMIT_SAMPLES)
        assertEquals(8_000, MindSilenceDetector.DEFAULT_CHECK_FROM_SAMPLES)
    }

    @Test
    fun firesWhenZerosReachLimit() {
        val d = MindSilenceDetector(300, 200)
        assertFalse(d.feed(zeros, 100, noFlag))
        assertFalse(d.feed(zeros, 100, noFlag))
        assertTrue(d.feed(zeros, 100, noFlag))
        assertTrue(d.finished)
        assertEquals(300, d.zeroSamples)
    }

    @Test
    fun firesOnlyOnce() {
        val d = MindSilenceDetector(100, 50)
        assertTrue(d.feed(zeros, 100, noFlag))
        assertFalse(d.feed(zeros, 100, noFlag))
    }

    @Test
    fun quietButNonZeroSoundNeverFires() {
        val d = MindSilenceDetector(200, 100)
        val quiet = ShortArray(100)
        quiet[50] = 1
        assertFalse(d.feed(quiet, 100, noFlag))
        assertTrue(d.finished)
        assertFalse(d.feed(zeros, 100, noFlag))
        assertFalse(d.feed(zeros, 100, noFlag))
    }

    @Test
    fun nonZeroAfterSomeZerosDisablesDetector() {
        val d = MindSilenceDetector(300, 200)
        assertFalse(d.feed(zeros, 100, noFlag))
        val sound = ShortArray(100)
        sound[0] = -1
        assertFalse(d.feed(sound, 100, noFlag))
        assertTrue(d.finished)
        assertFalse(d.feed(zeros, 100, noFlag))
        assertFalse(d.feed(zeros, 100, noFlag))
        assertFalse(d.feed(zeros, 100, noFlag))
    }

    @Test
    fun onlyFirstCountSamplesAreLooked() {
        val d = MindSilenceDetector(300, 200)
        val buf = ShortArray(100)
        buf[99] = 5
        assertFalse(d.feed(buf, 50, noFlag))
        assertFalse(d.finished)
        assertEquals(50, d.zeroSamples)
    }

    @Test
    fun emptyReadDoesNothing() {
        val d = MindSilenceDetector(100, 50)
        var asked = 0
        assertFalse(d.feed(zeros, 0, { asked++; true }))
        assertEquals(0, d.zeroSamples)
        assertEquals(0, asked)
    }

    @Test
    fun flagTrueFiresAfterCheckFrom() {
        val d = MindSilenceDetector(1000, 200)
        assertFalse(d.feed(zeros, 100, { true }))
        assertTrue(d.feed(zeros, 100, { true }))
    }

    @Test
    fun flagNotAskedBeforeCheckFrom() {
        val d = MindSilenceDetector(1000, 200)
        var asked = 0
        assertFalse(d.feed(zeros, 100, { asked++; true }))
        assertEquals(0, asked)
    }

    @Test
    fun flagFalseOrUnknownDoesNotFire() {
        val d = MindSilenceDetector(1000, 100)
        assertFalse(d.feed(zeros, 100, { false }))
        assertFalse(d.feed(zeros, 100, { null }))
        assertFalse(d.finished)
    }

    @Test
    fun silencedCodeIsDistinct() {
        assertEquals("mic_silenced", AudioCapture.ERROR_MIC_SILENCED)
        assertFalse(AudioCapture.ERROR_MIC_SILENCED == AudioCapture.ERROR_MIC_BUSY)
        assertFalse(AudioCapture.ERROR_MIC_SILENCED == AudioCapture.ERROR_MIC_READ)
        assertFalse(AudioCapture.ERROR_MIC_SILENCED == AudioCapture.ERROR_MIC_INIT)
    }
}

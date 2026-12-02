package dev.ustno.mind.assist

import org.junit.Assert.assertEquals
import org.junit.Test

class MindMicProbeTest {
    @Test
    fun peakIsTheLoudestSampleOfTheFirstCount() {
        val samples = shortArrayOf(10, -300, 200, 5000)
        assertEquals(300, mindPeakLevel(samples, 3))
        assertEquals(5000, mindPeakLevel(samples, 4))
    }

    @Test
    fun peakOfNothingIsZero() {
        assertEquals(0, mindPeakLevel(shortArrayOf(7, 8), 0))
        assertEquals(0, mindPeakLevel(shortArrayOf(7, 8), -1))
        assertEquals(0, mindPeakLevel(ShortArray(0), 5))
    }

    @Test
    fun peakOfMostNegativeSampleDoesNotOverflow() {
        assertEquals(32768, mindPeakLevel(shortArrayOf(Short.MIN_VALUE), 1))
    }

    @Test
    fun lineHasNumbersAndWordsOnly() {
        assertEquals(
            "source=MIC result=ok samples=48000 peak=16384 peakPercent=50 clientSilenced=false",
            mindMicLine("MIC", 48000, 16384, "false", "ok")
        )
    }
}

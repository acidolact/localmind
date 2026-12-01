package dev.ustno.mind.asr

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class AsrChecksTest {
    @get:Rule
    val tmp = TemporaryFolder()

    private val specA = ModelFile("a.bin", 3L, "00", "https://example.invalid/a.bin")
    private val specB = ModelFile("b.bin", 2L, "00", "https://example.invalid/b.bin")

    private fun files() = ModelFiles(File(tmp.root, "mind-asr"), listOf(specA, specB))

    private fun put(spec: ModelFile, size: Int) {
        val dir = File(tmp.root, "mind-asr")
        dir.mkdirs()
        File(dir, spec.name).writeBytes(ByteArray(size))
    }

    @Test
    fun threadsAreBetweenTwoAndFour() {
        assertEquals(2, AsrChecks.threadsFor(1))
        assertEquals(3, AsrChecks.threadsFor(3))
        assertEquals(4, AsrChecks.threadsFor(8))
    }

    @Test
    fun requireReadyFailsWhenEmpty() {
        try {
            AsrChecks.requireReady(files())
            fail("expected ModelNotReadyException")
        } catch (e: ModelNotReadyException) {
            assertTrue(e.message!!.isNotEmpty())
        }
    }

    @Test
    fun requireReadyFailsOnWrongSize() {
        put(specA, 3)
        put(specB, 1)
        try {
            AsrChecks.requireReady(files())
            fail("expected ModelNotReadyException")
        } catch (e: ModelNotReadyException) {
            assertFalse(files().isReady())
        }
    }

    @Test
    fun requireReadyPassesWithExactSizes() {
        put(specA, 3)
        put(specB, 2)
        AsrChecks.requireReady(files())
    }

    @Test
    fun requireFileChecksOnlyThatFile() {
        put(specA, 3)
        AsrChecks.requireFile(files(), "a.bin")
        try {
            AsrChecks.requireFile(files(), "b.bin")
            fail("expected ModelNotReadyException")
        } catch (e: ModelNotReadyException) {
            assertTrue(true)
        }
    }

    @Test
    fun requireFrameAcceptsOnly512() {
        AsrChecks.requireFrame(FloatArray(512))
        try {
            AsrChecks.requireFrame(FloatArray(511))
            fail("expected IllegalArgumentException")
        } catch (e: IllegalArgumentException) {
            assertTrue(true)
        }
    }

    @Test
    fun levelOfSilenceIsZeroAndLoudIsClipped() {
        assertEquals(0f, AsrChecks.levelOf(FloatArray(512)), 0f)
        assertEquals(0f, AsrChecks.levelOf(FloatArray(0)), 0f)
        assertEquals(1f, AsrChecks.levelOf(FloatArray(512) { 0.9f }), 0f)
        assertEquals(0.3f, AsrChecks.levelOf(FloatArray(512) { 0.05f }), 0.001f)
    }

    @Test
    fun slicerEmitsFullFramesAndKeepsRemainder() {
        val frames = mutableListOf<FloatArray>()
        val slicer = FrameSlicer(4) { frames.add(it) }
        slicer.push(shortArrayOf(1, 2, 3), 3)
        assertEquals(0, frames.size)
        slicer.push(shortArrayOf(4, 5, 6, 7, 8, 9), 6)
        assertEquals(2, frames.size)
        assertEquals(4, frames[0].size)
        assertEquals(1 / 32768f, frames[0][0], 0f)
        assertEquals(4 / 32768f, frames[0][3], 0f)
        assertEquals(5 / 32768f, frames[1][0], 0f)
        assertEquals(8 / 32768f, frames[1][3], 0f)
    }

    @Test
    fun slicerUsesOnlyCountValuesAndResetDropsRemainder() {
        val frames = mutableListOf<FloatArray>()
        val slicer = FrameSlicer(2) { frames.add(it) }
        slicer.push(shortArrayOf(1, 2, 3, 4), 3)
        assertEquals(1, frames.size)
        slicer.reset()
        slicer.push(shortArrayOf(10, 20), 2)
        assertEquals(2, frames.size)
        assertEquals(10 / 32768f, frames[1][0], 0f)
    }

    @Test
    fun slicerFramesAreIndependentCopies() {
        val frames = mutableListOf<FloatArray>()
        val slicer = FrameSlicer(2) { frames.add(it) }
        slicer.push(shortArrayOf(1, 2, 3, 4), 4)
        assertEquals(2, frames.size)
        assertEquals(1 / 32768f, frames[0][0], 0f)
        assertEquals(3 / 32768f, frames[1][0], 0f)
    }
}

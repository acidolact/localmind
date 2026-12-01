package dev.ustno.mind.asr

import java.util.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ChunkPlannerTest {
    private fun speech(n: Int) = List(n) { 0.9f }

    private fun silence(n: Int) = List(n) { 0.05f }

    private fun feed(planner: ChunkPlanner, probs: List<Float>): List<AudioChunk> {
        val out = ArrayList<AudioChunk>()
        for (p in probs) {
            val chunk = planner.push(p)
            if (chunk != null) out.add(chunk)
        }
        return out
    }

    @Test fun configDefaultsInFrames() {
        val config = ChunkConfig()
        assertEquals(32, config.frameMs)
        assertEquals(12, config.frames(400))
        assertEquals(1536, config.sampleOf(3))
    }

    @Test(expected = IllegalArgumentException::class)
    fun configRejectsSoftCutAfterWindowCut() {
        ChunkConfig(softCutAfterMs = 24000)
    }

    @Test fun continuousSpeechIsCutByQuietestWindow() {
        val planner = ChunkPlanner()
        val chunks = feed(planner, speech(800)).toMutableList()
        chunks.add(planner.finish()!!)
        assertEquals(
            listOf(
                AudioChunk(0, 567, true, CutReason.WINDOW),
                AudioChunk(567, 800, true, CutReason.END),
            ),
            chunks,
        )
    }

    @Test fun windowCutPicksTheDip() {
        val probs = List(720) { i -> if (i in 600..609) 0.3f else 0.9f }
        val chunks = feed(ChunkPlanner(), probs.subList(0, 718))
        assertEquals(listOf(AudioChunk(0, 605, true, CutReason.WINDOW)), chunks)
    }

    @Test fun pauseAfterFifteenSecondsIsCutInTheMiddle() {
        val planner = ChunkPlanner()
        val chunks = feed(planner, speech(500) + silence(12) + speech(10)).toMutableList()
        chunks.add(planner.finish()!!)
        assertEquals(
            listOf(
                AudioChunk(0, 506, true, CutReason.PAUSE),
                AudioChunk(506, 522, true, CutReason.END),
            ),
            chunks,
        )
    }

    @Test fun shortPauseBeforeFifteenSecondsIsNotCut() {
        val planner = ChunkPlanner()
        val chunks = feed(planner, speech(100) + silence(12) + speech(100))
        assertTrue(chunks.isEmpty())
        assertEquals(AudioChunk(0, 212, true, CutReason.END), planner.finish())
    }

    @Test fun livePauseAfterThreeSecondsOfSpeechIsCut() {
        val planner = ChunkPlanner()
        val chunks = feed(planner, speech(100) + silence(25) + speech(20)).toMutableList()
        chunks.add(planner.finish()!!)
        assertEquals(
            listOf(
                AudioChunk(0, 112, true, CutReason.LIVE_PAUSE),
                AudioChunk(112, 145, true, CutReason.END),
            ),
            chunks,
        )
    }

    @Test fun livePauseAfterShortSpeechIsNotCut() {
        val planner = ChunkPlanner()
        val chunks = feed(planner, speech(50) + silence(40))
        assertTrue(chunks.isEmpty())
        assertEquals(AudioChunk(0, 90, true, CutReason.END), planner.finish())
    }

    @Test fun longSilenceGivesChunksWithoutSpeech() {
        val planner = ChunkPlanner()
        val chunks = feed(planner, silence(500)).toMutableList()
        chunks.add(planner.finish()!!)
        assertEquals(
            listOf(
                AudioChunk(0, 468, false, CutReason.SILENCE),
                AudioChunk(468, 500, false, CutReason.END),
            ),
            chunks,
        )
        assertFalse(chunks.any { it.hasSpeech })
    }

    @Test fun finishWithNothingLeftReturnsNull() {
        assertNull(ChunkPlanner().finish())
    }

    @Test fun limitReachedAtThreeMinutes() {
        val planner = ChunkPlanner()
        feed(planner, silence(5624))
        assertFalse(planner.limitReached)
        planner.push(0.05f)
        assertTrue(planner.limitReached)
        assertEquals(5625, planner.totalFrames)
    }

    @Test fun chunksCoverTheRecordingWithoutGapsAndStayUnderHardLimit() {
        val random = Random(42)
        val probs = ArrayList<Float>()
        while (probs.size < 5000) {
            probs.addAll(speech(5 + random.nextInt(900)))
            probs.addAll(silence(3 + random.nextInt(40)))
        }
        val planner = ChunkPlanner()
        val chunks = feed(planner, probs).toMutableList()
        val last = planner.finish()
        assertNotNull(last)
        chunks.add(last!!)
        val hardFrames = ChunkConfig().frames(25000)
        var expectedStart = 0
        for (chunk in chunks) {
            assertEquals(expectedStart, chunk.startFrame)
            assertTrue(chunk.endFrame > chunk.startFrame)
            assertTrue(chunk.endFrame - chunk.startFrame <= hardFrames)
            expectedStart = chunk.endFrame
        }
        assertEquals(probs.size, expectedStart)
        assertEquals(probs.size, planner.totalFrames)
    }
}

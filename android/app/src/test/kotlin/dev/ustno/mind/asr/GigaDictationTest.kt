package dev.ustno.mind.asr

import java.util.concurrent.Executor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GigaDictationTest {
    private class QueueExecutor : Executor {
        private val queue = ArrayDeque<Runnable>()

        override fun execute(command: Runnable) {
            queue.addLast(command)
        }

        fun runAll() {
            while (queue.isNotEmpty()) queue.removeFirst().run()
        }
    }

    private class FakeScorer(private val prob: (Int) -> Float) : SpeechScorer {
        var calls = 0
        var closed = false

        override fun score(frame: FloatArray): Float = prob(calls++)

        override fun reset() {}

        override fun close() {
            closed = true
        }
    }

    private class FakeSource(
        val onFrame: (FloatArray) -> Unit,
        val onLevel: (Float) -> Unit,
        val onError: (String) -> Unit,
    ) : FrameSource {
        var started = false
        var stopped = false

        override fun start() {
            started = true
        }

        override fun stop() {
            stopped = true
        }

        fun feed(count: Int) {
            repeat(count) { onFrame(FloatArray(AsrChecks.FRAME)) }
        }
    }

    private class FakeTranscriber(private val reply: (Int) -> String) : Transcriber {
        val sizes = ArrayList<Int>()
        var closes = 0
        var fail = false

        override fun transcribe(samples: FloatArray): String {
            if (fail) throw IllegalStateException("boom")
            sizes.add(samples.size)
            return reply(sizes.size)
        }

        override fun close() {
            closes++
        }
    }

    private class RecordingListener : Dictation.Listener {
        val texts = ArrayList<String>()
        val errors = ArrayList<String>()
        val levels = ArrayList<Float>()

        override fun onText(fullSoFar: String) {
            texts.add(fullSoFar)
        }

        override fun onLevel(level: Float) {
            levels.add(level)
        }

        override fun onError(code: String) {
            errors.add(code)
        }
    }

    /** Frames 0..99 of each round are speech, the next 25 are silence (one live cut per round). */
    private class Rig(
        ready: Boolean = true,
        warmFails: Boolean = false,
        probOf: (Int) -> Float = { 0.9f },
        reply: (Int) -> String = { "t$it" },
    ) {
        val worker = QueueExecutor()
        val transcriber = FakeTranscriber(reply)
        val scorer = FakeScorer(probOf)
        val listener = RecordingListener()
        var source: FakeSource? = null
        var opened = 0
        var warmCalls = 0
        val dictation = GigaDictation(
            modelReady = { ready },
            openScorer = { scorer },
            openCapture = { onFrame, onLevel, onError ->
                opened++
                FakeSource(onFrame, onLevel, onError).also { source = it }
            },
            transcriber = transcriber,
            warmUp = {
                warmCalls++
                if (warmFails) throw IllegalStateException("load failed")
            },
            worker = worker,
        )

        fun stopAndGet(): String {
            var result: String? = null
            dictation.stop { result = it }
            worker.runAll()
            return result!!
        }
    }

    /** Speech for the first 100 frames of each 125, then 25 frames of silence. */
    private val roundProb: (Int) -> Float = { i -> if (i % 125 < 100) 0.9f else 0.05f }

    @Test fun shortSpeechIsRecognizedOnStop() {
        val rig = Rig(reply = { "one" })
        rig.dictation.start(rig.listener)
        rig.source!!.feed(100)
        assertTrue(rig.source!!.started)
        assertEquals("one", rig.stopAndGet())
        assertEquals(1, rig.warmCalls)
        assertEquals(listOf(100 * AsrChecks.FRAME), rig.transcriber.sizes)
        assertTrue(rig.source!!.stopped)
        assertTrue(rig.scorer.closed)
        assertEquals(listOf("one"), rig.listener.texts)
    }

    @Test fun silenceIsSkipped() {
        val rig = Rig(probOf = { 0.0f })
        rig.dictation.start(rig.listener)
        rig.source!!.feed(50)
        assertEquals("", rig.stopAndGet())
        assertTrue(rig.transcriber.sizes.isEmpty())
    }

    @Test fun livePauseGivesTextBeforeStop() {
        val rig = Rig(probOf = roundProb, reply = { "one" })
        rig.dictation.start(rig.listener)
        rig.source!!.feed(125)
        rig.worker.runAll()
        assertEquals(listOf("one"), rig.listener.texts)
        assertFalse(rig.source!!.stopped)
        assertEquals("one", rig.stopAndGet())
    }

    @Test fun textsAreJoinedInOrder() {
        val rig = Rig(probOf = roundProb, reply = { if (it == 1) "a" else "b" })
        rig.dictation.start(rig.listener)
        rig.source!!.feed(125)
        rig.source!!.feed(125)
        assertEquals("a b", rig.stopAndGet())
        assertEquals(listOf("a", "a b"), rig.listener.texts)
    }

    @Test fun limitStopsRecordingAndKeepsText() {
        val rig = Rig(reply = { "x$it" })
        rig.dictation.start(rig.listener)
        rig.source!!.feed(5700)
        assertTrue(rig.source!!.stopped)
        assertEquals(listOf(DictationError.LIMIT_REACHED), rig.listener.errors)
        val result = rig.stopAndGet()
        assertTrue(result.startsWith("x1 x2"))
        assertEquals(5625 * AsrChecks.FRAME, rig.transcriber.sizes.sum())
    }

    @Test fun missingModelReportsErrorAndDoesNotRecord() {
        val rig = Rig(ready = false)
        rig.dictation.start(rig.listener)
        assertEquals(listOf(DictationError.MODEL_MISSING), rig.listener.errors)
        assertEquals(0, rig.opened)
        assertEquals("", rig.stopAndGet())
    }

    @Test fun microphoneErrorEndsSession() {
        val rig = Rig()
        rig.dictation.start(rig.listener)
        rig.source!!.onError("mic_read")
        assertEquals(listOf(DictationError.MIC_UNAVAILABLE), rig.listener.errors)
        assertEquals("", rig.stopAndGet())
    }

    @Test fun busyAndSilencedCodesReachTheListener() {
        val busy = Rig()
        busy.dictation.start(busy.listener)
        busy.source!!.onError("mic_busy")
        assertEquals(listOf(DictationError.MIC_BUSY), busy.listener.errors)
        assertEquals("", busy.stopAndGet())

        val silenced = Rig()
        silenced.dictation.start(silenced.listener)
        silenced.source!!.onError("mic_silenced")
        assertEquals(listOf(DictationError.MIC_SILENCED), silenced.listener.errors)
        assertEquals("", silenced.stopAndGet())
    }

    @Test fun cancelDropsEverything() {
        val rig = Rig(probOf = roundProb, reply = { "one" })
        rig.dictation.start(rig.listener)
        rig.source!!.feed(125)
        rig.dictation.cancel()
        rig.worker.runAll()
        assertTrue(rig.source!!.stopped)
        assertTrue(rig.scorer.closed)
        assertTrue(rig.transcriber.sizes.isEmpty())
        assertTrue(rig.listener.texts.isEmpty())
    }

    @Test fun levelsReachTheListener() {
        val rig = Rig()
        rig.dictation.start(rig.listener)
        rig.source!!.onLevel(0.5f)
        assertEquals(listOf(0.5f), rig.listener.levels)
    }

    @Test fun modelLoadFailureIsReportedAndNothingIsRecognized() {
        val rig = Rig(warmFails = true)
        rig.dictation.start(rig.listener)
        rig.source!!.feed(100)
        assertEquals("", rig.stopAndGet())
        assertEquals(listOf(DictationError.MODEL_LOAD_FAILED), rig.listener.errors)
        assertTrue(rig.transcriber.sizes.isEmpty())
    }

    @Test fun recognitionFailureIsReported() {
        val rig = Rig()
        rig.transcriber.fail = true
        rig.dictation.start(rig.listener)
        rig.source!!.feed(100)
        assertEquals("", rig.stopAndGet())
        assertEquals(listOf(DictationError.RECOGNITION_FAILED), rig.listener.errors)
    }
}

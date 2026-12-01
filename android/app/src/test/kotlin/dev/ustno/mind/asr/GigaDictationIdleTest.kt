package dev.ustno.mind.asr

import java.util.concurrent.Executor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GigaDictationIdleTest {
    private class QueueExecutor : Executor {
        private val queue = ArrayDeque<Runnable>()

        override fun execute(command: Runnable) {
            queue.addLast(command)
        }

        fun runAll() {
            while (queue.isNotEmpty()) queue.removeFirst().run()
        }
    }

    private class FakeScheduler : Scheduler {
        class Task(val delayMs: Long, val body: () -> Unit) : ScheduledTask {
            var cancelled = false

            override fun cancel() {
                cancelled = true
            }
        }

        val tasks = ArrayList<Task>()

        override fun schedule(delayMs: Long, task: () -> Unit): ScheduledTask {
            val made = Task(delayMs, task)
            tasks.add(made)
            return made
        }

        fun live(): List<Task> = tasks.filter { !it.cancelled }

        /** Runs the bodies of live tasks only, as a real timer would. */
        fun fireLive() {
            live().forEach { it.body() }
        }

        /** Runs every body, also cancelled ones: a stale firing must do nothing. */
        fun fireAll() {
            tasks.toList().forEach { it.body() }
        }
    }

    private class FakeScorer : SpeechScorer {
        override fun score(frame: FloatArray): Float = 0.9f

        override fun reset() {}

        override fun close() {}
    }

    private class FakeSource(
        val onFrame: (FloatArray) -> Unit,
        val onError: (String) -> Unit,
    ) : FrameSource {
        var onStop: (() -> Unit)? = null

        override fun start() {}

        override fun stop() {
            onStop?.invoke()
        }

        fun feed(count: Int) {
            repeat(count) { onFrame(FloatArray(AsrChecks.FRAME)) }
        }
    }

    private class FakeTranscriber : Transcriber {
        var closes = 0
        var count = 0

        override fun transcribe(samples: FloatArray): String {
            count++
            return "x$count"
        }

        override fun close() {
            closes++
        }
    }

    private class Listener : Dictation.Listener {
        val errors = ArrayList<String>()

        override fun onText(fullSoFar: String) {}

        override fun onLevel(level: Float) {}

        override fun onError(code: String) {
            errors.add(code)
        }
    }

    private class Rig(probOf: (Int) -> Float = { 0.9f }) {
        val worker = QueueExecutor()
        val scheduler = FakeScheduler()
        val transcriber = FakeTranscriber()
        val listener = Listener()
        var source: FakeSource? = null
        private var scored = 0
        val dictation = GigaDictation(
            modelReady = { true },
            openScorer = {
                object : SpeechScorer {
                    override fun score(frame: FloatArray): Float = probOf(scored++)

                    override fun reset() {}

                    override fun close() {}
                }
            },
            openCapture = { onFrame, _, onError ->
                FakeSource(onFrame, onError).also { source = it }
            },
            transcriber = transcriber,
            warmUp = {},
            worker = worker,
            scheduler = scheduler,
            idleUnloadMs = 180_000L,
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

    @Test fun idleTimerUnloadsModelAfterSession() {
        val rig = Rig()
        rig.dictation.start(rig.listener)
        rig.source!!.feed(100)
        rig.stopAndGet()
        assertEquals(1, rig.scheduler.live().size)
        assertEquals(180_000L, rig.scheduler.live()[0].delayMs)
        assertEquals(0, rig.transcriber.closes)
        rig.scheduler.fireLive()
        rig.worker.runAll()
        assertEquals(1, rig.transcriber.closes)
    }

    @Test fun newSessionCancelsPendingUnload() {
        val rig = Rig()
        rig.dictation.start(rig.listener)
        rig.source!!.feed(100)
        rig.stopAndGet()
        rig.dictation.start(rig.listener)
        assertEquals(0, rig.scheduler.live().size)
        rig.scheduler.fireAll()
        rig.worker.runAll()
        assertEquals(0, rig.transcriber.closes)
    }

    @Test fun unloadModelWhileIdleClosesTranscriber() {
        val rig = Rig()
        rig.dictation.unloadModel()
        rig.worker.runAll()
        assertEquals(1, rig.transcriber.closes)
    }

    @Test fun unloadModelIsIgnoredWhileRecording() {
        val rig = Rig()
        rig.dictation.start(rig.listener)
        rig.dictation.unloadModel()
        rig.worker.runAll()
        assertEquals(0, rig.transcriber.closes)
    }

    @Test fun limitWithoutStopStillArmsUnloadAndKeepsText() {
        val rig = Rig()
        rig.dictation.start(rig.listener)
        rig.source!!.feed(5700)
        rig.worker.runAll()
        assertEquals(1, rig.scheduler.live().size)
        rig.scheduler.fireLive()
        rig.worker.runAll()
        assertEquals(1, rig.transcriber.closes)
        assertTrue(rig.stopAndGet().startsWith("x1 x2"))
    }

    @Test fun startWhileDrainingDeliversOldDone() {
        val rig = Rig(probOf = roundProb)
        rig.dictation.start(rig.listener)
        rig.source!!.feed(125)
        rig.worker.runAll()
        rig.source!!.feed(10)
        var first: String? = null
        rig.dictation.stop { first = it }
        rig.dictation.start(rig.listener)
        assertNotNull(first)
        assertEquals("x1", first)
        rig.worker.runAll()
        assertEquals("", rig.stopAndGet())
    }

    @Test fun microphoneErrorDuringStopStillDeliversDone() {
        val rig = Rig()
        rig.dictation.start(rig.listener)
        rig.source!!.feed(10)
        val source = rig.source!!
        source.onStop = { source.onError("mic_read") }
        var got: String? = null
        rig.dictation.stop { got = it }
        rig.worker.runAll()
        assertEquals("", got)
        assertEquals(listOf(DictationError.MIC_UNAVAILABLE), rig.listener.errors)
    }
}

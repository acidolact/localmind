package dev.ustno.mind.panel

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class QuickAskSpeechTest {
    private class FakeLink : QuickAskLink {
        var listener: QuickAskLink.Listener? = null
        val methods = ArrayList<String>()

        override fun start(listener: QuickAskLink.Listener): Boolean {
            this.listener = listener
            return true
        }

        override fun invoke(method: String, args: Map<String, Any?>?, onReply: ((Any?) -> Unit)?) {
            methods.add(method)
        }

        override fun openChat() {}
    }

    private class Sink : AnswerSink {
        val speaking = ArrayList<Boolean>()
        var done = 0

        override fun onPart(fullSoFar: String) {}

        override fun onDone(text: String) {
            done++
        }

        override fun onFailed(code: String) {}

        override fun onSpeaking(on: Boolean) {
            speaking.add(on)
        }
    }

    private val link = FakeLink()
    private val timer = object : QuickAskTimer {
        override fun after(delayMs: Long, block: () -> Unit): () -> Unit = {}
    }
    private val backend = QuickAskBackend(link, timer)

    private fun frame(phase: String, speaking: Boolean): Map<String, Any?> =
        mapOf("requestId" to "1", "phase" to phase, "text" to "t", "speaking" to speaking)

    private fun answered(sink: Sink) {
        backend.prewarm()
        link.listener!!.onReady()
        backend.ask(Question(1, "q", emptyList(), emptyList()), sink)
        link.listener!!.onState(frame("done", false))
    }

    @Test fun framesAfterDoneReachTheSink() {
        val sink = Sink()
        answered(sink)
        assertEquals(1, sink.done)
        link.listener!!.onState(frame("done", true))
        link.listener!!.onState(frame("done", false))
        assertEquals(listOf(true, false), sink.speaking)
    }

    @Test fun framesOfAnotherQuestionAreIgnored() {
        val sink = Sink()
        answered(sink)
        link.listener!!.onState(mapOf("requestId" to "7", "phase" to "done", "text" to "", "speaking" to true))
        assertTrue(sink.speaking.isEmpty())
    }

    @Test fun speakCallsGoToDart() {
        answered(Sink())
        backend.speak()
        backend.stopSpeaking()
        assertTrue(link.methods.containsAll(listOf("speak", "stopSpeaking")))
    }

    @Test fun parserReadsSpeaking() {
        val parsed = parseQuickAskFrame(frame("done", true))!!
        assertTrue(parsed.speaking)
        assertFalse(parseQuickAskFrame(mapOf("requestId" to "1", "phase" to "done"))!!.speaking)
    }
}

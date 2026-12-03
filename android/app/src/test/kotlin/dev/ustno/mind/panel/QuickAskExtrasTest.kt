package dev.ustno.mind.panel

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class QuickAskExtrasTest {
    private class Link : QuickAskLink {
        var listener: QuickAskLink.Listener? = null

        override fun start(listener: QuickAskLink.Listener): Boolean {
            this.listener = listener
            return true
        }

        override fun invoke(method: String, args: Map<String, Any?>?, onReply: ((Any?) -> Unit)?) {}

        override fun openChat() {}
    }

    private class NoTimer : QuickAskTimer {
        override fun after(delayMs: Long, block: () -> Unit): () -> Unit = {}
    }

    private class Sink : AnswerSink {
        val frames = ArrayList<QuickAskFrame>()
        val parts = ArrayList<String>()
        val done = ArrayList<String>()
        var elsewhere = 0
        val stopped = ArrayList<String>()

        override fun onPart(fullSoFar: String) {
            parts.add(fullSoFar)
        }

        override fun onDone(text: String) {
            done.add(text)
        }

        override fun onFailed(code: String) {}

        override fun onFrame(frame: QuickAskFrame) {
            frames.add(frame)
        }

        override fun onElsewhere() {
            elsewhere++
        }

        override fun onStopped(text: String) {
            stopped.add(text)
        }
    }

    private val link = Link()
    private val backend = QuickAskBackend(link, NoTimer())
    private val sink = Sink()

    private fun start() {
        backend.prewarm()
        link.listener!!.onReady()
        backend.ask(Question(1, "q", emptyList(), emptyList()), sink)
    }

    private fun frame(phase: String, text: String = "", more: Map<String, Any?> = emptyMap()): Map<String, Any?> =
        mapOf<String, Any?>("requestId" to "1", "phase" to phase, "text" to text) + more

    @Test fun toolAndSourcesReachTheSink() {
        start()
        link.listener!!.onState(
            frame(
                "streaming",
                "x",
                mapOf(
                    "tool" to mapOf("name" to "web.search", "query" to "q", "status" to "running"),
                    "sources" to listOf(mapOf("title" to "T", "url" to "https://a.b")),
                ),
            ),
        )
        assertEquals(QuickAskCall("web.search", "q", null, "running"), sink.frames[0].tool)
        assertEquals(listOf(QuickAskSource("T", "https://a.b")), sink.frames[0].sources)
        assertEquals(listOf("x"), sink.parts)
    }

    @Test fun approvalFrameReachesTheSinkAndIsNotAnAnswer() {
        start()
        link.listener!!.onState(
            frame("approval", "", mapOf("approval" to mapOf("name" to "web.fetch", "url" to "https://a.b"))),
        )
        assertEquals(QuickAskCall("web.fetch", null, "https://a.b", null), sink.frames[0].approval)
        assertEquals(emptyList<String>(), sink.parts)
        assertEquals(emptyList<String>(), sink.done)
    }

    @Test fun elsewhereEndsTheQuestion() {
        start()
        link.listener!!.onState(frame("elsewhere"))
        link.listener!!.onState(frame("streaming", "late"))
        assertEquals(1, sink.elsewhere)
        assertEquals(emptyList<String>(), sink.parts)
    }

    @Test fun stoppedEndsTheQuestionWithItsText() {
        start()
        link.listener!!.onState(frame("stopped", "часть"))
        link.listener!!.onState(frame("done", "позже"))
        assertEquals(listOf("часть"), sink.stopped)
        assertEquals(emptyList<String>(), sink.done)
        assertNull(backend.lastFrame?.approval)
    }
}

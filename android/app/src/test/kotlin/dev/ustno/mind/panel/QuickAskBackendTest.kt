package dev.ustno.mind.panel

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class QuickAskBackendTest {
    private class Call(val method: String, val args: Map<String, Any?>?, val onReply: ((Any?) -> Unit)?)

    private class FakeLink : QuickAskLink {
        var canStart = true
        var starts = 0
        var chats = 0
        var listener: QuickAskLink.Listener? = null
        val calls = ArrayList<Call>()

        override fun start(listener: QuickAskLink.Listener): Boolean {
            starts++
            this.listener = listener
            return canStart
        }

        override fun invoke(method: String, args: Map<String, Any?>?, onReply: ((Any?) -> Unit)?) {
            calls.add(Call(method, args, onReply))
        }

        override fun openChat() {
            chats++
        }

        fun methods(): List<String> = calls.map { it.method }
    }

    private class FakeTimer : QuickAskTimer {
        class Task(val at: Long, val block: () -> Unit, var cancelled: Boolean = false)

        var now = 0L
        val tasks = ArrayList<Task>()

        override fun after(delayMs: Long, block: () -> Unit): () -> Unit {
            val task = Task(now + delayMs, block)
            tasks.add(task)
            return { task.cancelled = true }
        }

        /** Moves the clock and runs the tasks that are due, in order. */
        fun advance(ms: Long) {
            val end = now + ms
            while (true) {
                val next = tasks.filter { !it.cancelled && it.at <= end }.minByOrNull { it.at } ?: break
                tasks.remove(next)
                now = next.at
                next.block()
            }
            now = end
        }
    }

    private class FakeSink : AnswerSink {
        val parts = ArrayList<String>()
        val done = ArrayList<String>()
        val failed = ArrayList<String>()

        override fun onPart(fullSoFar: String) {
            parts.add(fullSoFar)
        }

        override fun onDone(text: String) {
            done.add(text)
        }

        override fun onFailed(code: String) {
            failed.add(code)
        }
    }

    private val link = FakeLink()
    private val timer = FakeTimer()
    private val backend = QuickAskBackend(link, timer)

    private fun question(id: Int, text: String = "q$id") = Question(id, text, emptyList(), emptyList())

    private fun frame(id: Int, phase: String, text: String = ""): Map<String, Any?> =
        mapOf("requestId" to id.toString(), "phase" to phase, "text" to text)

    @Test fun questionBeforeReadyWaitsThenGoesOutOnReady() {
        val sink = FakeSink()
        backend.prewarm()
        backend.ask(question(1, "hello"), sink)
        assertEquals(1, link.starts)
        assertFalse(link.methods().contains("ask"))
        link.listener!!.onReady()
        val ask = link.calls.last { it.method == "ask" }
        assertEquals("1", ask.args!!["requestId"])
        assertEquals("hello", ask.args!!["text"])
        assertEquals(emptyList<String>(), ask.args!!["files"])
        assertEquals(true, ask.args!!["search"])
        assertEquals(true, ask.args!!["confirmSearch"])
        assertEquals(true, ask.args!!["newConversation"])
        assertEquals(emptyList<String>(), sink.failed)
    }

    @Test fun pingReplyReadyAlsoReleasesTheQuestion() {
        backend.prewarm()
        backend.ask(question(1), FakeSink())
        link.calls.first { it.method == "ping" }.onReply!!.invoke(mapOf("ready" to true))
        assertTrue(link.methods().contains("ask"))
    }

    @Test fun pingRepeatsUntilReady() {
        backend.prewarm()
        timer.advance(1_000)
        assertEquals(3, link.methods().count { it == "ping" })
        link.listener!!.onReady()
        timer.advance(5_000)
        assertEquals(3, link.methods().count { it == "ping" })
    }

    @Test fun noReadyInThirtySecondsFailsWithEngine() {
        val sink = FakeSink()
        backend.ask(question(1), sink)
        timer.advance(29_999)
        assertEquals(emptyList<String>(), sink.failed)
        timer.advance(1)
        assertEquals(listOf("engine"), sink.failed)
        assertFalse(link.methods().contains("ask"))
    }

    @Test fun engineThatCannotStartFailsAtOnce() {
        link.canStart = false
        val sink = FakeSink()
        backend.ask(question(1), sink)
        assertEquals(listOf("engine"), sink.failed)
    }

    @Test fun newConversationOnlyForTheFirstQuestionOfAnOpenPanel() {
        backend.prewarm()
        link.listener!!.onReady()
        backend.ask(question(1), FakeSink())
        backend.ask(question(2), FakeSink())
        val asks = link.calls.filter { it.method == "ask" }
        assertEquals(true, asks[0].args!!["newConversation"])
        assertEquals(false, asks[1].args!!["newConversation"])
        backend.panelClosed()
        backend.ask(question(3), FakeSink())
        assertEquals(true, link.calls.last { it.method == "ask" }.args!!["newConversation"])
        assertTrue(link.methods().contains("panelClosed"))
    }

    @Test fun stateFramesReachTheSink() {
        backend.prewarm()
        link.listener!!.onReady()
        val sink = FakeSink()
        backend.ask(question(1), sink)
        link.listener!!.onState(frame(1, "waiting"))
        link.listener!!.onState(frame(1, "streaming", "от"))
        link.listener!!.onState(frame(1, "streaming", "ответ"))
        link.listener!!.onState(frame(1, "done", "ответ."))
        assertEquals(listOf("от", "ответ"), sink.parts)
        assertEquals(listOf("ответ."), sink.done)
        assertEquals("done", backend.lastFrame!!.phase)
    }

    @Test fun errorFrameFailsWithItsCode() {
        backend.prewarm()
        link.listener!!.onReady()
        val sink = FakeSink()
        backend.ask(question(1), sink)
        link.listener!!.onState(
            mapOf("requestId" to "1", "phase" to "error", "error" to mapOf("code" to "chat", "message" to "m")),
        )
        assertEquals(listOf("chat"), sink.failed)
    }

    @Test fun staleRequestIdIsIgnored() {
        backend.prewarm()
        link.listener!!.onReady()
        val first = FakeSink()
        val second = FakeSink()
        backend.ask(question(1), first)
        backend.ask(question(2), second)
        link.listener!!.onState(frame(1, "streaming", "old"))
        link.listener!!.onState(frame(1, "done", "old"))
        assertEquals(emptyList<String>(), first.parts)
        assertEquals(emptyList<String>(), second.parts)
        assertEquals(emptyList<String>(), second.done)
        link.listener!!.onState(frame(2, "done", "new"))
        assertEquals(listOf("new"), second.done)
    }

    @Test fun framesAfterDoneAreIgnored() {
        backend.prewarm()
        link.listener!!.onReady()
        val sink = FakeSink()
        backend.ask(question(1), sink)
        link.listener!!.onState(frame(1, "done", "a"))
        link.listener!!.onState(frame(1, "streaming", "b"))
        assertEquals(emptyList<String>(), sink.parts)
        assertEquals(listOf("a"), sink.done)
    }

    @Test fun acceptedFalseFailsTheQuestion() {
        backend.prewarm()
        link.listener!!.onReady()
        val sink = FakeSink()
        backend.ask(question(1), sink)
        link.calls.last { it.method == "ask" }.onReply!!.invoke(mapOf("accepted" to false))
        assertEquals(listOf("internal"), sink.failed)
    }

    @Test fun stopApproveAndPanelClosedGoToDart() {
        backend.prewarm()
        link.listener!!.onReady()
        backend.stop()
        backend.approve(true)
        backend.panelClosed()
        assertEquals(listOf("stop", "approve", "panelClosed"), link.methods().filter { it != "ping" })
        assertEquals(mapOf("ok" to true), link.calls.first { it.method == "approve" }.args)
    }

    @Test fun approveEditedSendsTheTextOverTheApproveChannel() {
        backend.prewarm()
        link.listener!!.onReady()
        backend.approveEdited("my words")
        val call = link.calls.first { it.method == "approve" }
        assertEquals(mapOf("ok" to true, "text" to "my words"), call.args)
    }

    @Test fun approveEditedBeforeReadyGoesNowhere() {
        backend.approveEdited("my words")
        assertFalse(link.methods().contains("approve"))
    }

    @Test fun stopBeforeReadyDropsTheQuestion() {
        val sink = FakeSink()
        backend.ask(question(1), sink)
        backend.stop()
        link.listener!!.onReady()
        assertFalse(link.methods().contains("ask"))
        assertFalse(link.methods().contains("stop"))
    }

    @Test fun openInChatAsksDartThenOpensTheApp() {
        backend.prewarm()
        link.listener!!.onReady()
        backend.openInChat()
        assertEquals(0, link.chats)
        link.calls.last { it.method == "openInChat" }.onReply!!.invoke(true)
        assertEquals(1, link.chats)
    }
}

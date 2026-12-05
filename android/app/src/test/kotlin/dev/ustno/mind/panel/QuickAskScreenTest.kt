package dev.ustno.mind.panel

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test

class QuickAskScreenTest {
    private class Call(val method: String, val args: Map<String, Any?>?)

    private class FakeLink : QuickAskLink {
        var listener: QuickAskLink.Listener? = null
        val calls = ArrayList<Call>()

        override fun start(listener: QuickAskLink.Listener): Boolean {
            this.listener = listener
            return true
        }

        override fun invoke(method: String, args: Map<String, Any?>?, onReply: ((Any?) -> Unit)?) {
            calls.add(Call(method, args))
        }

        override fun openChat() {}
    }

    private class FakeScreens(var next: ScreenAttachment?) : ScreenSource {
        var taken = 0

        override fun take(): ScreenAttachment? {
            taken++
            val now = next
            next = null
            return now
        }
    }

    private class FakeSink : AnswerSink {
        override fun onPart(fullSoFar: String) {}

        override fun onDone(text: String) {}

        override fun onFailed(code: String) {}
    }

    private val noop: () -> Unit = {}
    private val timer = QuickAskTimer { _, _ -> noop }
    private val link = FakeLink()
    private val screens = FakeScreens(ScreenAttachment("screen of the app Notes", "PAGE TEXT"))
    private val backend = QuickAskBackend(link, timer, screens = screens)

    private fun ready() {
        backend.prewarm()
        link.listener!!.onReady()
    }

    private fun question(id: Int, vararg chips: String) = Question(id, "q", chips.toList(), emptyList())

    private fun askCalls(): List<Call> = link.calls.filter { it.method == "ask" }

    @Test fun touchedLabelSendsTheTextOnceInTheAskArguments() {
        ready()
        backend.ask(question(1, Chip.SCREEN), FakeSink())
        assertEquals(1, screens.taken)
        assertEquals(
            mapOf("note" to "screen of the app Notes", "text" to "PAGE TEXT"),
            askCalls().single().args!!["screen"],
        )
    }

    @Test fun withoutTheLabelNothingIsTakenAndNothingIsSent() {
        ready()
        backend.ask(question(1, Chip.SEARCH), FakeSink())
        assertEquals(0, screens.taken)
        assertFalse(askCalls().single().args!!.containsKey("screen"))
    }

    @Test fun theNextQuestionDoesNotRepeatTheText() {
        ready()
        backend.ask(question(1, Chip.SCREEN), FakeSink())
        backend.ask(question(2), FakeSink())
        assertEquals(2, askCalls().size)
        assertFalse(askCalls()[1].args!!.containsKey("screen"))
    }

    @Test fun aQuestionWaitingForTheEngineKeepsTheTextUntilItIsSent() {
        backend.ask(question(1, Chip.SCREEN), FakeSink())
        assertEquals(1, screens.taken)
        assertEquals(0, askCalls().size)
        link.listener!!.onReady()
        assertEquals("PAGE TEXT", (askCalls().single().args!!["screen"] as Map<*, *>)["text"])
    }

    @Test fun stoppingAWaitingQuestionDropsTheText() {
        backend.ask(question(1, Chip.SCREEN), FakeSink())
        backend.stop()
        link.listener!!.onReady()
        assertEquals(0, askCalls().size)
    }

    @Test fun missingTextSendsNoKey() {
        screens.next = null
        ready()
        backend.ask(question(1, Chip.SCREEN), FakeSink())
        assertNull(askCalls().single().args!!["screen"])
    }
}

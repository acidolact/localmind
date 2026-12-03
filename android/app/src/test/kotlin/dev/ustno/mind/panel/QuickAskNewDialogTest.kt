package dev.ustno.mind.panel

import org.junit.Assert.assertEquals
import org.junit.Test

class QuickAskNewDialogTest {
    private class Call(val method: String, val args: Map<String, Any?>?)

    private class Link : QuickAskLink {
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

    private class Sink : AnswerSink {
        override fun onPart(fullSoFar: String) {}

        override fun onDone(text: String) {}

        override fun onFailed(code: String) {}
    }

    private val link = Link()
    private val backend = QuickAskBackend(link, QuickAskTimer { _, _ -> { } })

    @Test fun aQuestionMarkedNewConversationSendsTheFlagAfterTheFirstQuestion() {
        backend.prewarm()
        link.listener!!.onReady()
        backend.ask(Question(1, "a", emptyList(), emptyList()), Sink())
        backend.ask(Question(2, "b", emptyList(), emptyList(), newConversation = true), Sink())
        backend.ask(Question(3, "c", emptyList(), emptyList()), Sink())
        val asks = link.calls.filter { it.method == "ask" }
        assertEquals(true, asks[0].args!!["newConversation"])
        assertEquals(true, asks[1].args!!["newConversation"])
        assertEquals(false, asks[2].args!!["newConversation"])
    }
}

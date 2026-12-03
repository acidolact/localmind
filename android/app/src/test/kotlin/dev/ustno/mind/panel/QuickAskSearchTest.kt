package dev.ustno.mind.panel

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class QuickAskSearchTest {
    private class Call(val method: String, val args: Map<String, Any?>?, val onReply: ((Any?) -> Unit)?)

    private class FakeLink : QuickAskLink {
        var listener: QuickAskLink.Listener? = null
        val calls = ArrayList<Call>()

        override fun start(listener: QuickAskLink.Listener): Boolean {
            this.listener = listener
            return true
        }

        override fun invoke(method: String, args: Map<String, Any?>?, onReply: ((Any?) -> Unit)?) {
            calls.add(Call(method, args, onReply))
        }

        override fun openChat() {}
    }

    private class FakeStore(var value: Boolean? = null) : SearchStore {
        override fun get(): Boolean? = value

        override fun set(on: Boolean) {
            value = on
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
    private val store = FakeStore()
    private val backend = QuickAskBackend(link, timer, store = store)

    private fun ready() {
        backend.prewarm()
        link.listener!!.onReady()
    }

    private fun lastInfoCall(): Call = link.calls.last { it.method == "searchInfo" }

    @Test fun infoWaitsForTheEngineThenAsksDart() {
        val got = ArrayList<SearchInfo>()
        backend.prewarm()
        backend.searchInfo { got.add(it) }
        assertEquals(0, link.calls.count { it.method == "searchInfo" })
        link.listener!!.onReady()
        lastInfoCall().onReply!!.invoke(mapOf("ready" to true, "byTools" to true))
        assertEquals(listOf(SearchInfo(ready = true, on = true)), got)
    }

    @Test fun firstValueIsByToolsAndSavedValueWins() {
        ready()
        val got = ArrayList<SearchInfo>()
        backend.searchInfo { got.add(it) }
        lastInfoCall().onReply!!.invoke(mapOf("ready" to true, "byTools" to false))
        backend.setSearch(true)
        backend.searchInfo { got.add(it) }
        lastInfoCall().onReply!!.invoke(mapOf("ready" to true, "byTools" to false))
        assertEquals(listOf(SearchInfo(true, false), SearchInfo(true, true)), got)
    }

    @Test fun notReadyOrNoReplyIsOffAndDisabled() {
        ready()
        val got = ArrayList<SearchInfo>()
        backend.searchInfo { got.add(it) }
        lastInfoCall().onReply!!.invoke(mapOf("ready" to false, "byTools" to true))
        backend.searchInfo { got.add(it) }
        lastInfoCall().onReply!!.invoke(null)
        assertEquals(listOf(SearchInfo(false, false), SearchInfo(false, false)), got)
    }

    @Test fun setSearchSavesTheValue() {
        backend.setSearch(false)
        assertEquals(false, store.value)
    }

    @Test fun askUsesTheLabelAfterDartAnswered() {
        ready()
        backend.searchInfo {}
        lastInfoCall().onReply!!.invoke(mapOf("ready" to true, "byTools" to true))
        backend.ask(Question(1, "q", emptyList(), emptyList()), FakeSink())
        assertEquals(false, link.calls.last { it.method == "ask" }.args!!["search"])
        backend.ask(Question(2, "q", listOf("search"), emptyList()), FakeSink())
        assertEquals(true, link.calls.last { it.method == "ask" }.args!!["search"])
        assertEquals(true, link.calls.last { it.method == "ask" }.args!!["confirmSearch"])
    }

    @Test fun askBeforeInfoUsesTheSavedValueOrTrue() {
        store.value = false
        ready()
        backend.ask(Question(1, "q", emptyList(), emptyList()), FakeSink())
        assertEquals(false, link.calls.last { it.method == "ask" }.args!!["search"])
        store.value = null
        backend.ask(Question(2, "q", emptyList(), emptyList()), FakeSink())
        assertEquals(true, link.calls.last { it.method == "ask" }.args!!["search"])
        assertNull(store.value)
    }
}

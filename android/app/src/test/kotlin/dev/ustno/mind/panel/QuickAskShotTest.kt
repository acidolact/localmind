package dev.ustno.mind.panel

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class QuickAskShotTest {
    @get:Rule val folder = TemporaryFolder()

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

    private class FakeShots(var next: File?) : ShotSource {
        var taken = 0

        override fun take(): String? {
            taken++
            val now = next
            next = null
            return now?.absolutePath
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
    private lateinit var file: File
    private lateinit var shots: FakeShots
    private lateinit var backend: QuickAskBackend

    @org.junit.Before fun setUp() {
        file = folder.newFile("shot-test.jpg")
        shots = FakeShots(file)
        backend = QuickAskBackend(link, timer, shots = shots)
    }

    private fun ready() {
        backend.prewarm()
        link.listener!!.onReady()
    }

    private fun question(id: Int, vararg chips: String) = Question(id, "q", chips.toList(), emptyList())

    private fun askCalls(): List<Call> = link.calls.filter { it.method == "ask" }

    @Test fun touchedLabelSendsThePathInFiles() {
        ready()
        backend.ask(question(1, Chip.SHOT), FakeSink())
        assertEquals(1, shots.taken)
        assertEquals(listOf(mapOf("path" to file.absolutePath)), askCalls().single().args!!["files"])
    }

    @Test fun withoutTheLabelNothingIsTakenAndFilesStayEmpty() {
        ready()
        backend.ask(question(1, Chip.SEARCH), FakeSink())
        assertEquals(0, shots.taken)
        assertEquals(emptyList<Any>(), askCalls().single().args!!["files"])
    }

    @Test fun theNextQuestionDoesNotRepeatTheShot() {
        ready()
        backend.ask(question(1, Chip.SHOT), FakeSink())
        backend.ask(question(2), FakeSink())
        assertEquals(2, askCalls().size)
        assertEquals(emptyList<Any>(), askCalls()[1].args!!["files"])
        assertTrue(file.exists())
    }

    @Test fun aQuestionWaitingForTheEngineKeepsTheShotUntilItIsSent() {
        backend.ask(question(1, Chip.SHOT), FakeSink())
        assertEquals(1, shots.taken)
        assertEquals(0, askCalls().size)
        link.listener!!.onReady()
        assertEquals(listOf(mapOf("path" to file.absolutePath)), askCalls().single().args!!["files"])
    }

    @Test fun stoppingAWaitingQuestionDeletesTheFile() {
        backend.ask(question(1, Chip.SHOT), FakeSink())
        backend.stop()
        link.listener!!.onReady()
        assertEquals(0, askCalls().size)
        assertFalse(file.exists())
    }

    @Test fun closingThePanelWhileWaitingDeletesTheFile() {
        backend.ask(question(1, Chip.SHOT), FakeSink())
        backend.panelClosed()
        assertFalse(file.exists())
    }

    @Test fun missingShotSendsNoFiles() {
        shots.next = null
        ready()
        backend.ask(question(1, Chip.SHOT), FakeSink())
        assertEquals(emptyList<Any>(), askCalls().single().args!!["files"])
        assertNull(shots.next)
    }
}

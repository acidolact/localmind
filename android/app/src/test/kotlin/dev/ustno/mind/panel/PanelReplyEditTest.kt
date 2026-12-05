package dev.ustno.mind.panel

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PanelReplyEditTest {
    private val ready = Env(locked = false, micGranted = true, modelReady = true)
    private val reply = QuickAskCall("reply_message", null, null, null, mapOf("chat" to "Anna", "text" to "Hi"))
    private val search = QuickAskCall("web_search", "q", null, null)

    private fun waiting(call: QuickAskCall = reply) =
        PanelController(PanelState(phase = Phase.Sending, text = "question", questionId = 1, approval = call), ready)

    private fun editing(): PanelController {
        val c = waiting()
        c.handle(PanelEvent.EditReply)
        return c
    }

    @Test fun editPutsTheDraftInTheField() {
        val c = waiting()
        val effects = c.handle(PanelEvent.EditReply)
        assertEquals(listOf<PanelEffect>(PanelEffect.ShowKeyboard), effects)
        assertEquals(Phase.Editing, c.state.phase)
        assertEquals("Hi", c.state.text)
        assertEquals("question", c.state.replyOf)
    }

    @Test fun editIsIgnoredForOtherTools() {
        val c = waiting(search)
        assertTrue(c.handle(PanelEvent.EditReply).isEmpty())
        assertEquals(Phase.Sending, c.state.phase)
        assertNull(c.state.replyOf)
    }

    @Test fun sendApprovesTheEditedText() {
        val c = editing()
        c.handle(PanelEvent.TextEdited("  Hi, on my way "))
        val effects = c.handle(PanelEvent.Send)
        assertEquals(listOf(PanelEffect.HideKeyboard, PanelEffect.ApproveEdited("Hi, on my way")), effects)
        assertEquals(Phase.Sending, c.state.phase)
        assertEquals("question", c.state.text)
        assertNull(c.state.approval)
        assertNull(c.state.replyOf)
    }

    @Test fun blankDraftIsNotSent() {
        val c = editing()
        c.handle(PanelEvent.TextEdited("   "))
        assertTrue(c.handle(PanelEvent.Send).isEmpty())
        assertEquals(Phase.Editing, c.state.phase)
    }

    @Test fun answerWhileEditingRestoresTheQuestion() {
        val c = editing()
        val effects = c.handle(PanelEvent.AnswerDone(1, "answer"))
        assertEquals(listOf<PanelEffect>(PanelEffect.HideKeyboard), effects)
        assertEquals(Phase.Answer, c.state.phase)
        assertEquals("question", c.state.text)
        assertEquals("answer", c.state.answer)
        assertNull(c.state.replyOf)
    }

    @Test fun frameWithoutRequestEndsTheEdit() {
        val c = editing()
        val effects = c.handle(PanelEvent.AnswerFrame(1, null, emptyList(), null))
        assertEquals(listOf<PanelEffect>(PanelEffect.HideKeyboard), effects)
        assertEquals(Phase.Sending, c.state.phase)
        assertEquals("question", c.state.text)
    }

    @Test fun frameWithTheRequestKeepsTheEdit() {
        val c = editing()
        assertTrue(c.handle(PanelEvent.AnswerFrame(1, null, emptyList(), reply)).isEmpty())
        assertEquals(Phase.Editing, c.state.phase)
        assertEquals("Hi", c.state.text)
    }

    @Test fun crossStopsTheBackendAndWipes() {
        val c = editing()
        val effects = c.handle(PanelEvent.Cancel)
        assertTrue(effects.contains(PanelEffect.StopBackend))
        assertTrue(effects.contains(PanelEffect.Hide))
        assertEquals(Phase.Idle, c.state.phase)
        assertNull(c.state.replyOf)
    }

    @Test fun dictationNeverSendsTheReplyByItself() {
        val c = editing()
        c.handle(PanelEvent.MainDown)
        val up = c.handle(PanelEvent.MainUp(500))
        assertEquals(listOf<PanelEffect>(PanelEffect.StopRecording), up)
        val done = c.handle(PanelEvent.RecordingFinished("more"))
        assertEquals(listOf<PanelEffect>(PanelEffect.ShowKeyboard), done)
        assertEquals(Phase.Editing, c.state.phase)
        assertTrue(c.state.text.contains("more"))
    }
}

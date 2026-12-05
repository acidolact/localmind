package dev.ustno.mind.panel

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PanelAnswerExtrasTest {
    private val ready = Env(locked = false, micGranted = true, modelReady = true)
    private val search = QuickAskCall("web.search", "погода", null, "running")
    private val source = QuickAskSource("Сайт", "https://example.org")

    private fun sending(): PanelController {
        val c = PanelController()
        c.handle(PanelEvent.Show(wasVisible = false, env = ready, fromCamera = false))
        c.handle(PanelEvent.EditText)
        c.handle(PanelEvent.RecordingFinished("вопрос"))
        c.handle(PanelEvent.Send)
        return c
    }

    @Test fun frameFillsToolSourcesAndApproval() {
        val c = sending()
        c.handle(PanelEvent.AnswerFrame(1, search, listOf(source), search))
        assertEquals(search, c.state.tool)
        assertEquals(listOf(source), c.state.sources)
        assertEquals(search, c.state.approval)
    }

    @Test fun staleFrameIsIgnored() {
        val c = sending()
        c.handle(PanelEvent.AnswerFrame(7, search, listOf(source), search))
        assertNull(c.state.tool)
        assertTrue(c.state.sources.isEmpty())
        assertNull(c.state.approval)
    }

    @Test fun approveGivesEffectAndClosesTheCard() {
        val c = sending()
        c.handle(PanelEvent.AnswerFrame(1, null, emptyList(), search))
        assertEquals(listOf<PanelEffect>(PanelEffect.Approve(true)), c.handle(PanelEvent.Approve(true)))
        assertNull(c.state.approval)
        assertTrue(c.handle(PanelEvent.Approve(false)).isEmpty())
    }

    @Test fun approveWithoutRequestDoesNothing() {
        val c = sending()
        assertTrue(c.handle(PanelEvent.Approve(true)).isEmpty())
    }

    @Test fun elsewhereEndsTheAnswerInTheChat() {
        val c = sending()
        c.handle(PanelEvent.AnswerPart(1, "часть"))
        c.handle(PanelEvent.AnswerElsewhere(1))
        assertEquals(Phase.Answer, c.state.phase)
        assertTrue(c.state.inChat)
        assertEquals("часть", c.state.answer)
    }

    @Test fun stoppedFrameEndsTheAnswerWithItsText() {
        val c = sending()
        c.handle(PanelEvent.AnswerStopped(1, "до остановки"))
        assertEquals(Phase.Answer, c.state.phase)
        assertEquals("до остановки", c.state.answer)
        assertFalse(c.state.inChat)
    }

    @Test fun stoppedAfterTheButtonIsIgnored() {
        val c = sending()
        c.handle(PanelEvent.AnswerPart(1, "часть"))
        c.handle(PanelEvent.MainUp(10))
        c.handle(PanelEvent.AnswerStopped(1, "другой текст"))
        assertEquals("часть", c.state.answer)
    }

    // T43a: while a request waits, the main button is "Yes"; without a request it stops the answer.
    @Test fun mainButtonApprovesAWaitingRequest() {
        val c = sending()
        c.handle(PanelEvent.AnswerFrame(1, null, emptyList(), search))
        c.handle(PanelEvent.MainUp(10))
        assertEquals(Phase.Sending, c.state.phase)
        assertNull(c.state.approval)
    }

    @Test fun stopButtonStopsTheAnswer() {
        val c = sending()
        c.handle(PanelEvent.MainUp(10))
        assertEquals(Phase.Answer, c.state.phase)
        assertNull(c.state.approval)
    }

    @Test fun doneAndFailDropTheRequest() {
        val done = sending()
        done.handle(PanelEvent.AnswerFrame(1, null, emptyList(), search))
        done.handle(PanelEvent.AnswerDone(1, "ответ"))
        assertNull(done.state.approval)
        val failed = sending()
        failed.handle(PanelEvent.AnswerFrame(1, null, emptyList(), search))
        failed.handle(PanelEvent.AnswerFailed(1, "chat"))
        assertNull(failed.state.approval)
    }

    @Test fun newQuestionClearsTheExtras() {
        val c = sending()
        c.handle(PanelEvent.AnswerFrame(1, search, listOf(source), null))
        c.handle(PanelEvent.AnswerElsewhere(1))
        c.handle(PanelEvent.MainUp(10))
        c.handle(PanelEvent.RecordingText("еще"))
        c.handle(PanelEvent.Send)
        c.handle(PanelEvent.RecordingFinished("еще"))
        assertEquals(Phase.Sending, c.state.phase)
        assertNull(c.state.tool)
        assertTrue(c.state.sources.isEmpty())
        assertFalse(c.state.inChat)
    }
}

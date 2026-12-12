package dev.ustno.mind.panel

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Mind (T64a): the summary line after a command with no text answer. */
class PanelSummaryTest {
    private val env = Env(locked = false, micGranted = true, modelReady = true)
    private val action = UndoAction { done -> done(true) }

    private fun sending(): PanelController =
        PanelController(PanelState(phase = Phase.Sending, text = "q", questionId = 1), env)

    private fun answered(state: PanelState = PanelState()): PanelController = PanelController(
        state.copy(phase = Phase.Answer, text = "q", questionId = 1, summary = SummaryLine("Alarm set", action)),
        env,
    )

    @Test fun summaryIsKeptWhileSending() {
        val c = sending()
        assertEquals(emptyList<PanelEffect>(), c.handle(SummaryShown(1, " Alarm set ", action)))
        assertEquals(SummaryLine("Alarm set", action), c.state.summary)
    }

    @Test fun summaryOfAnotherQuestionBlankTextOrWrongPhaseIsIgnored() {
        val c = sending()
        c.handle(SummaryShown(2, "Alarm set", action))
        c.handle(SummaryShown(1, "   ", action))
        assertNull(c.state.summary)
        val editing = PanelController(PanelState(phase = Phase.Editing, text = "q", questionId = 1), env)
        editing.handle(SummaryShown(1, "Alarm set", action))
        assertNull(editing.state.summary)
    }

    @Test fun summarySurvivesTheAnswerButNotANewQuestion() {
        val c = sending()
        c.handle(SummaryShown(1, "Alarm set", action))
        c.handle(PanelEvent.AnswerDone(1, ""))
        assertEquals(Phase.Answer, c.state.phase)
        assertEquals("Alarm set", c.state.summary?.text)
        val editing = PanelController(
            PanelState(phase = Phase.Editing, text = "q", questionId = 1, summary = SummaryLine("Old", action)),
            env,
        )
        editing.handle(PanelEvent.Send)
        assertEquals(Phase.Sending, editing.state.phase)
        assertNull(editing.state.summary)
    }

    @Test fun closingThePanelWipesTheSummary() {
        val c = answered()
        c.handle(PanelEvent.Cancel)
        assertNull(c.state.summary)
    }

    @Test fun undoRunsTheActionOnlyOnce() {
        val c = answered()
        assertEquals(listOf<PanelEffect>(RunUndo(1, action)), c.handle(UndoPressed))
        assertEquals(UndoStep.Running, c.state.summary?.step)
        assertTrue(c.state.summary?.held == true)
        assertEquals(emptyList<PanelEffect>(), c.handle(UndoPressed))
    }

    @Test fun undoWithoutActionDoesNothing() {
        val c = PanelController(
            PanelState(phase = Phase.Answer, questionId = 1, summary = SummaryLine("Opened", null)),
            env,
        )
        assertEquals(emptyList<PanelEffect>(), c.handle(UndoPressed))
        assertEquals(UndoStep.Ready, c.state.summary?.step)
    }

    @Test fun undoResultIsKept() {
        val ok = answered()
        ok.handle(UndoPressed)
        ok.handle(UndoFinished(1, true))
        assertEquals(UndoStep.Done, ok.state.summary?.step)
        val bad = answered()
        bad.handle(UndoPressed)
        bad.handle(UndoFinished(1, false))
        assertEquals(UndoStep.Failed, bad.state.summary?.step)
    }

    @Test fun undoResultOfAnotherQuestionOrWithoutPressIsIgnored() {
        val c = answered()
        c.handle(UndoFinished(1, true))
        assertEquals(UndoStep.Ready, c.state.summary?.step)
        c.handle(UndoPressed)
        c.handle(UndoFinished(2, true))
        assertEquals(UndoStep.Running, c.state.summary?.step)
    }

    @Test fun touchHoldsThePanel() {
        val c = answered()
        c.handle(SummaryTouched)
        assertTrue(c.state.summary?.held == true)
        assertEquals(emptyList<PanelEffect>(), c.handle(SummaryExpired(1)))
        assertEquals(Phase.Answer, c.state.phase)
    }

    @Test fun expiredSummaryClosesThePanel() {
        val c = answered()
        assertEquals(listOf<PanelEffect>(PanelEffect.Hide), c.handle(SummaryExpired(1)))
        assertEquals(Phase.Idle, c.state.phase)
        assertNull(c.state.summary)
    }

    @Test fun expiredSummaryNeverClosesAnAnswerWithText() {
        val c = answered(PanelState(answer = "It is 7 o'clock"))
        assertEquals(emptyList<PanelEffect>(), c.handle(SummaryExpired(1)))
        assertEquals(Phase.Answer, c.state.phase)
    }

    @Test fun expiredSummaryDoesNotCloseWhileSpeakingInChatWrongIdOrSending() {
        val speaking = answered(PanelState(speaking = true))
        assertEquals(emptyList<PanelEffect>(), speaking.handle(SummaryExpired(1)))
        val inChat = answered(PanelState(inChat = true))
        assertEquals(emptyList<PanelEffect>(), inChat.handle(SummaryExpired(1)))
        val wrongId = answered()
        assertEquals(emptyList<PanelEffect>(), wrongId.handle(SummaryExpired(2)))
        val sending = sending()
        sending.handle(SummaryShown(1, "Alarm set", action))
        assertEquals(emptyList<PanelEffect>(), sending.handle(SummaryExpired(1)))
        assertEquals(Phase.Sending, sending.state.phase)
    }

    @Test fun logicDecidesWhatIsDrawn() {
        val ready = SummaryLine("Alarm set", action)
        assertTrue(PanelSummaryLogic.undoShown(ready))
        assertTrue(PanelSummaryLogic.undoEnabled(ready))
        assertTrue(PanelSummaryLogic.undoShown(ready.copy(step = UndoStep.Running)))
        assertFalse(PanelSummaryLogic.undoEnabled(ready.copy(step = UndoStep.Running)))
        assertFalse(PanelSummaryLogic.undoShown(ready.copy(step = UndoStep.Done)))
        assertFalse(PanelSummaryLogic.undoShown(ready.copy(step = UndoStep.Failed)))
        assertFalse(PanelSummaryLogic.undoShown(SummaryLine("Opened", null)))
        assertFalse(PanelSummaryLogic.undoEnabled(SummaryLine("Opened", null)))
        assertTrue(PanelSummaryLogic.visible(PanelState(phase = Phase.Sending, summary = ready)))
        assertTrue(PanelSummaryLogic.visible(PanelState(phase = Phase.Answer, summary = ready)))
        assertFalse(PanelSummaryLogic.visible(PanelState(phase = Phase.Editing, summary = ready)))
        assertFalse(PanelSummaryLogic.visible(PanelState(phase = Phase.Answer)))
    }

    @Test fun closeIsDueOnlyInAnAnswerWithoutText() {
        val ready = SummaryLine("Alarm set", action)
        assertTrue(PanelSummaryLogic.closeDue(PanelState(phase = Phase.Answer, summary = ready)))
        assertFalse(PanelSummaryLogic.closeDue(PanelState(phase = Phase.Sending, summary = ready)))
        assertFalse(PanelSummaryLogic.closeDue(PanelState(phase = Phase.Answer, answer = "Text", summary = ready)))
        assertFalse(PanelSummaryLogic.closeDue(PanelState(phase = Phase.Answer, summary = ready.copy(held = true))))
        assertFalse(PanelSummaryLogic.closeDue(PanelState(phase = Phase.Answer)))
    }
}

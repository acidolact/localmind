package dev.ustno.mind.panel

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PanelCopyTest {
    private val ready = Env(locked = false, micGranted = true, modelReady = true)

    private fun editing(): PanelController {
        val c = PanelController()
        c.handle(PanelEvent.Show(wasVisible = false, env = ready, fromCamera = false))
        c.handle(PanelEvent.EditText)
        c.handle(PanelEvent.RecordingFinished("вопрос"))
        return c
    }

    private fun answered(text: String = "ответ"): PanelController {
        val c = editing()
        c.handle(PanelEvent.Send)
        c.handle(PanelEvent.AnswerDone(1, text))
        return c
    }

    @Test fun copyInAnswerGivesTheAnswerAndMarksIt() {
        val c = answered()
        val effects = c.handle(PanelEvent.CopyAnswer)
        assertEquals(listOf<PanelEffect>(PanelEffect.CopyAnswer("ответ")), effects)
        assertTrue(c.state.copied)
        assertEquals(Phase.Answer, c.state.phase)
    }

    @Test fun copyOutsideAnswerDoesNothing() {
        val c = editing()
        assertTrue(c.handle(PanelEvent.CopyAnswer).isEmpty())
        assertFalse(c.state.copied)
    }

    @Test fun copyOfBlankAnswerDoesNothing() {
        val c = answered("  ")
        assertTrue(c.handle(PanelEvent.CopyAnswer).isEmpty())
        assertFalse(c.state.copied)
    }

    @Test fun copyOfStoppedPartialAnswerWorks() {
        val c = editing()
        c.handle(PanelEvent.Send)
        c.handle(PanelEvent.AnswerPart(1, "часть"))
        c.handle(PanelEvent.MainUp(10))
        assertEquals(Phase.Answer, c.state.phase)
        assertEquals(listOf<PanelEffect>(PanelEffect.CopyAnswer("часть")), c.handle(PanelEvent.CopyAnswer))
    }

    @Test fun newQuestionClearsTheCopiedMark() {
        val c = answered()
        c.handle(PanelEvent.CopyAnswer)
        c.handle(PanelEvent.MainUp(10))
        assertEquals(Phase.Recording, c.state.phase)
        assertFalse(c.state.copied)
    }

    @Test fun onlyTheFinishedAnswerHasTheCopyButton() {
        assertTrue(PanelBodyLogic.planFor(Phase.Answer, "", true).copyAnswer)
        assertFalse(PanelBodyLogic.planFor(Phase.Answer, "", false).copyAnswer)
        assertFalse(PanelBodyLogic.planFor(Phase.Sending, "", true).copyAnswer)
        assertFalse(PanelBodyLogic.planFor(Phase.Error, "", false).copyAnswer)
    }
}

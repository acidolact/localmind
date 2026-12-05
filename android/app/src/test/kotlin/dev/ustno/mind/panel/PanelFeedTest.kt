package dev.ustno.mind.panel

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PanelFeedTest {
    private val ready = Env(locked = false, micGranted = true, modelReady = true)

    /** A panel just shown: it records. */
    private fun shown(): PanelController {
        val c = PanelController()
        c.handle(PanelEvent.Show(wasVisible = false, env = ready, fromCamera = false))
        return c
    }

    /** From the recording phase: the person says [text] and sends. Returns the question that went out. */
    private fun send(c: PanelController, text: String): Question {
        c.handle(PanelEvent.EditText)
        c.handle(PanelEvent.RecordingFinished(text))
        val effects = c.handle(PanelEvent.Send)
        return (effects.single() as PanelEffect.Ask).question
    }

    private fun answer(c: PanelController, text: String, reply: String): Question {
        val question = send(c, text)
        c.handle(PanelEvent.AnswerDone(question.id, reply))
        return question
    }

    @Test fun followUpKeepsTheEarlierQuestionAndAnswerInTheFeed() {
        val c = shown()
        answer(c, "q1", "a1")
        assertEquals(emptyList<Turn>(), c.state.history)
        c.handle(PanelEvent.MainDown)
        assertEquals(Phase.Recording, c.state.phase)
        assertEquals(listOf(Turn("q1", "a1", emptyList())), c.state.history)
        assertEquals("", c.state.answer)
        val second = answer(c, "q2", "a2")
        assertEquals(2, second.id)
        assertFalse(second.newConversation)
        assertEquals(listOf(Turn("q1", "a1", emptyList())), c.state.history)
        assertEquals("q2", c.state.text)
        assertEquals("a2", c.state.answer)
    }

    @Test fun feedKeepsTurnsInOrder() {
        val c = shown()
        answer(c, "q1", "a1")
        c.handle(PanelEvent.MainDown)
        answer(c, "q2", "a2")
        c.handle(PanelEvent.MainDown)
        answer(c, "q3", "a3")
        assertEquals(
            listOf(Turn("q1", "a1", emptyList()), Turn("q2", "a2", emptyList())),
            c.state.history,
        )
    }

    @Test fun sourcesOfAnAnswerStayWithItsTurn() {
        val c = shown()
        val q = send(c, "q1")
        val source = QuickAskSource("Title", "https://a.example/page")
        c.handle(PanelEvent.AnswerFrame(q.id, null, listOf(source), null))
        c.handle(PanelEvent.AnswerDone(q.id, "a1"))
        c.handle(PanelEvent.MainDown)
        assertEquals(listOf(Turn("q1", "a1", listOf(source))), c.state.history)
        assertEquals(emptyList<QuickAskSource>(), c.state.sources)
    }

    @Test fun textButtonAfterAnswerKeepsTheFeed() {
        val c = shown()
        answer(c, "q1", "a1")
        assertEquals(listOf(PanelEffect.ShowKeyboard), c.handle(PanelEvent.EditText))
        assertEquals(Phase.Editing, c.state.phase)
        assertEquals(listOf(Turn("q1", "a1", emptyList())), c.state.history)
        c.handle(PanelEvent.TextEdited("q2"))
        val question = (c.handle(PanelEvent.Send).single() as PanelEffect.Ask).question
        assertFalse(question.newConversation)
    }

    @Test fun stoppedAnswerGoesIntoTheFeedWithWhatWasWritten() {
        val c = shown()
        val q = send(c, "q1")
        c.handle(PanelEvent.AnswerPart(q.id, "par"))
        assertEquals(listOf(PanelEffect.StopBackend), c.handle(PanelEvent.MainUp(0)))
        c.handle(PanelEvent.MainDown)
        assertEquals(listOf(Turn("q1", "par", emptyList())), c.state.history)
    }

    @Test fun newDialogFromAnswerWipesTheFeedAndRecords() {
        val c = shown()
        answer(c, "q1", "a1")
        c.handle(PanelEvent.MainDown)
        answer(c, "q2", "a2")
        val effects = c.handle(PanelEvent.NewDialog)
        assertEquals(listOf(PanelEffect.StartRecording, PanelEffect.Prewarm), effects)
        assertEquals(Phase.Recording, c.state.phase)
        assertEquals(emptyList<Turn>(), c.state.history)
        assertEquals("", c.state.text)
        assertEquals("", c.state.answer)
        val third = answer(c, "q3", "a3")
        assertTrue(third.newConversation)
        assertFalse(c.state.newDialog)
        c.handle(PanelEvent.MainDown)
        val fourth = answer(c, "q4", "a4")
        assertFalse(fourth.newConversation)
        assertEquals(listOf(Turn("q3", "a3", emptyList())), c.state.history)
    }

    @Test fun newDialogFlagSurvivesAFailedFirstQuestion() {
        val c = shown()
        answer(c, "q1", "a1")
        c.handle(PanelEvent.NewDialog)
        val failed = send(c, "q2")
        assertTrue(failed.newConversation)
        c.handle(PanelEvent.AnswerFailed(failed.id, "network"))
        assertEquals(Phase.Error, c.state.phase)
        assertTrue(c.state.newDialog)
        val retry = c.handle(PanelEvent.MainUp(0))
        assertEquals(Phase.Sending, c.state.phase)
        val again = (retry.single() as PanelEffect.Ask).question
        assertEquals("q2", again.text)
        assertEquals(failed.id + 1, again.id)
        assertTrue(again.newConversation)
    }

    @Test fun newDialogFromErrorWipesTheFeed() {
        val c = shown()
        answer(c, "q1", "a1")
        c.handle(PanelEvent.MainDown)
        val failed = send(c, "q2")
        c.handle(PanelEvent.AnswerFailed(failed.id, "network"))
        assertEquals(listOf(Turn("q1", "a1", emptyList())), c.state.history)
        c.handle(PanelEvent.NewDialog)
        assertEquals(Phase.Recording, c.state.phase)
        assertEquals(emptyList<Turn>(), c.state.history)
        assertTrue(c.state.newDialog)
    }

    @Test fun newDialogIsIgnoredOutsideAnswerAndError() {
        val c = shown()
        assertEquals(emptyList<PanelEffect>(), c.handle(PanelEvent.NewDialog))
        assertEquals(Phase.Recording, c.state.phase)
        assertFalse(c.state.newDialog)
        send(c, "q1")
        assertEquals(Phase.Sending, c.state.phase)
        assertEquals(emptyList<PanelEffect>(), c.handle(PanelEvent.NewDialog))
        assertEquals(Phase.Sending, c.state.phase)
    }

    @Test fun crossWipesTheFeed() {
        val c = shown()
        answer(c, "q1", "a1")
        c.handle(PanelEvent.MainDown)
        c.handle(PanelEvent.Cancel)
        assertEquals(Phase.Idle, c.state.phase)
        assertEquals(emptyList<Turn>(), c.state.history)
        c.handle(PanelEvent.Show(wasVisible = false, env = ready, fromCamera = false))
        assertEquals(emptyList<Turn>(), c.state.history)
    }

    @Test fun hideWipesTheFeedAndTheNewDialogFlag() {
        val c = shown()
        answer(c, "q1", "a1")
        c.handle(PanelEvent.NewDialog)
        c.handle(PanelEvent.Hide(forCamera = false))
        assertEquals(emptyList<Turn>(), c.state.history)
        assertFalse(c.state.newDialog)
    }

    @Test fun hideForTheCameraKeepsTheFeed() {
        val c = shown()
        answer(c, "q1", "a1")
        c.handle(PanelEvent.MainDown)
        c.handle(PanelEvent.Hide(forCamera = true))
        assertEquals(listOf(Turn("q1", "a1", emptyList())), c.state.history)
    }

    @Test fun answerInTheChatDropsTheFeed() {
        val c = shown()
        answer(c, "q1", "a1")
        c.handle(PanelEvent.MainDown)
        val q = send(c, "q2")
        c.handle(PanelEvent.AnswerElsewhere(q.id))
        assertTrue(c.state.inChat)
        c.handle(PanelEvent.MainDown)
        assertEquals(emptyList<Turn>(), c.state.history)
    }
}

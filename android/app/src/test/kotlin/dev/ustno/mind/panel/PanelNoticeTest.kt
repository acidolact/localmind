package dev.ustno.mind.panel

import dev.ustno.mind.asr.DictationError
import org.junit.Assert.assertEquals
import org.junit.Test

class PanelNoticeTest {
    private val ready = Env(locked = false, micGranted = true, modelReady = true)

    private fun recording(): PanelController {
        val c = PanelController()
        c.handle(PanelEvent.Show(wasVisible = false, env = ready, fromCamera = false))
        return c
    }

    private fun noticeOf(c: PanelController): BodyMessage =
        PanelBodyLogic.planFor(c.state.phase, c.state.errorCode, c.state.answer.isNotBlank()).message

    @Test fun limitShowsTheLimitLine() {
        val c = recording()
        c.handle(PanelEvent.RecordingText("длинно"))
        c.handle(PanelEvent.RecordingError(DictationError.LIMIT_REACHED))
        c.handle(PanelEvent.RecordingFinished("длинно"))
        assertEquals(Phase.Editing, c.state.phase)
        assertEquals(BodyMessage.NoticeLimit, noticeOf(c))
    }

    @Test fun emptyResultShowsNothingHeard() {
        val c = recording()
        c.handle(PanelEvent.EditText)
        c.handle(PanelEvent.RecordingFinished(""))
        assertEquals(BodyMessage.NoticeNothingHeard, noticeOf(c))
    }

    @Test fun heardTextShowsNoLine() {
        val c = recording()
        c.handle(PanelEvent.EditText)
        c.handle(PanelEvent.RecordingFinished("привет"))
        assertEquals(BodyMessage.None, noticeOf(c))
    }

    @Test fun typingRemovesTheLine() {
        val c = recording()
        c.handle(PanelEvent.EditText)
        c.handle(PanelEvent.RecordingFinished(""))
        c.handle(PanelEvent.TextEdited("а"))
        assertEquals(BodyMessage.None, noticeOf(c))
    }

    @Test fun appendMoreRemovesTheLine() {
        val c = recording()
        c.handle(PanelEvent.EditText)
        c.handle(PanelEvent.RecordingFinished(""))
        c.handle(PanelEvent.AppendMore)
        assertEquals("", c.state.errorCode)
    }

    @Test fun sendingClearsTheCode() {
        val c = recording()
        c.handle(PanelEvent.RecordingError(DictationError.LIMIT_REACHED))
        c.handle(PanelEvent.RecordingFinished("вопрос"))
        c.handle(PanelEvent.Send)
        assertEquals(Phase.Sending, c.state.phase)
        assertEquals("", c.state.errorCode)
    }

    @Test fun codesOutsideEditingGiveNoLine() {
        assertEquals(BodyMessage.None, PanelBodyLogic.planFor(Phase.Recording, DictationError.LIMIT_REACHED, false).message)
        assertEquals(BodyMessage.None, PanelBodyLogic.noticeMessage(""))
    }
}

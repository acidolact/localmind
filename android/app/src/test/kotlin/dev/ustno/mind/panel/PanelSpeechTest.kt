package dev.ustno.mind.panel

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PanelSpeechTest {
    private val ready = Env(locked = false, micGranted = true, modelReady = true)

    private fun answered(): PanelController {
        val c = PanelController()
        c.handle(PanelEvent.Show(wasVisible = false, env = ready, fromCamera = false))
        c.handle(PanelEvent.EditText)
        c.handle(PanelEvent.RecordingFinished("вопрос"))
        c.handle(PanelEvent.Send)
        c.handle(PanelEvent.AnswerDone(1, "ответ"))
        return c
    }

    @Test fun speakStartsAndSecondTapStops() {
        val c = answered()
        assertEquals(listOf(PanelEffect.SpeakAnswer), c.handle(PanelEvent.Speak))
        assertTrue(c.state.speaking)
        assertEquals(listOf(PanelEffect.StopSpeaking), c.handle(PanelEvent.Speak))
        assertFalse(c.state.speaking)
    }

    @Test fun speakIgnoredWithoutAnswer() {
        val c = PanelController()
        c.handle(PanelEvent.Show(wasVisible = false, env = ready, fromCamera = false))
        assertEquals(emptyList<PanelEffect>(), c.handle(PanelEvent.Speak))
        assertFalse(c.state.speaking)
    }

    @Test fun speechChangedFollowsTheBackend() {
        val c = answered()
        c.handle(PanelEvent.Speak)
        assertEquals(emptyList<PanelEffect>(), c.handle(PanelEvent.SpeechChanged(1, false)))
        assertFalse(c.state.speaking)
        c.handle(PanelEvent.SpeechChanged(1, true))
        assertTrue(c.state.speaking)
        c.handle(PanelEvent.SpeechChanged(2, false))
        assertTrue(c.state.speaking)
    }

    @Test fun leavingTheAnswerStopsTheSpeech() {
        val c = answered()
        c.handle(PanelEvent.Speak)
        val effects = c.handle(PanelEvent.Cancel)
        assertTrue(effects.contains(PanelEffect.StopSpeaking))
        assertFalse(c.state.speaking)
    }

    @Test fun newAnswerScreenStopsTheSpeech() {
        val c = answered()
        c.handle(PanelEvent.Speak)
        val effects = c.handle(PanelEvent.EditText)
        assertEquals(1, effects.count { it == PanelEffect.StopSpeaking })
    }
}

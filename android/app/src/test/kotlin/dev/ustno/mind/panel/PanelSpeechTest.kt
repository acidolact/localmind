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

    private fun askAgain(c: PanelController, id: Int, answer: String): List<PanelEffect> {
        c.handle(PanelEvent.EditText)
        c.handle(PanelEvent.TextEdited("еще вопрос"))
        c.handle(PanelEvent.Send)
        return c.handle(PanelEvent.AnswerDone(id, answer))
    }

    @Test fun modeReadsNextAnswerAtOnce() {
        val c = answered()
        c.handle(PanelEvent.Speak)
        assertTrue(c.state.speakMode)
        assertEquals(listOf(PanelEffect.SpeakAnswer), askAgain(c, 2, "второй ответ"))
        assertTrue(c.state.speaking)
        assertTrue(c.state.speakMode)
    }

    @Test fun modeSurvivesNewDialog() {
        val c = answered()
        c.handle(PanelEvent.Speak)
        c.handle(PanelEvent.NewDialog)
        assertTrue(c.state.speakMode)
        assertFalse(c.state.speaking)
    }

    @Test fun secondTapSwitchesModeOffAndNextAnswerIsSilent() {
        val c = answered()
        c.handle(PanelEvent.Speak)
        assertEquals(listOf(PanelEffect.StopSpeaking), c.handle(PanelEvent.Speak))
        assertFalse(c.state.speakMode)
        assertEquals(emptyList<PanelEffect>(), askAgain(c, 2, "второй ответ"))
        assertFalse(c.state.speaking)
    }

    @Test fun tapAfterSpeechEndedOnlySwitchesOff() {
        val c = answered()
        c.handle(PanelEvent.Speak)
        c.handle(PanelEvent.SpeechChanged(1, false))
        assertTrue(c.state.speakMode)
        assertEquals(emptyList<PanelEffect>(), c.handle(PanelEvent.Speak))
        assertFalse(c.state.speakMode)
    }

    @Test fun closingThePanelSwitchesModeOff() {
        val c = answered()
        c.handle(PanelEvent.Speak)
        c.handle(PanelEvent.Cancel)
        assertFalse(c.state.speakMode)
    }

    @Test fun lockedPhoneSwitchesModeOff() {
        val c = answered()
        c.handle(PanelEvent.Speak)
        val locked = Env(locked = true, micGranted = true, modelReady = true)
        c.handle(PanelEvent.Show(wasVisible = true, env = locked, fromCamera = false))
        assertEquals(Phase.Locked, c.state.phase)
        assertFalse(c.state.speakMode)
    }

    @Test fun headerSwitchTurnsTheModeOnBeforeAnAnswerAndTheAnswerIsRead() {
        val c = PanelController()
        c.handle(PanelEvent.Show(wasVisible = false, env = ready, fromCamera = false))
        assertEquals(emptyList<PanelEffect>(), c.handle(PanelEvent.Speak))
        assertTrue(c.state.speakMode)
        assertFalse(c.state.speaking)
        c.handle(PanelEvent.EditText)
        c.handle(PanelEvent.RecordingFinished("вопрос"))
        c.handle(PanelEvent.Send)
        assertEquals(listOf<PanelEffect>(PanelEffect.SpeakAnswer), c.handle(PanelEvent.AnswerDone(1, "ответ")))
    }

    @Test fun headerSwitchTurnsTheModeOffBeforeAnAnswer() {
        val c = PanelController()
        c.handle(PanelEvent.Show(wasVisible = false, env = ready, fromCamera = false))
        c.handle(PanelEvent.Speak)
        assertEquals(emptyList<PanelEffect>(), c.handle(PanelEvent.Speak))
        assertFalse(c.state.speakMode)
    }

    @Test fun headerSwitchIsIgnoredOnALockedPhone() {
        val c = PanelController()
        c.handle(PanelEvent.Show(wasVisible = false, env = ready, fromCamera = false))
        val locked = Env(locked = true, micGranted = true, modelReady = true)
        c.handle(PanelEvent.Show(wasVisible = true, env = locked, fromCamera = false))
        assertEquals(Phase.Locked, c.state.phase)
        assertEquals(emptyList<PanelEffect>(), c.handle(PanelEvent.Speak))
        assertFalse(c.state.speakMode)
    }
}

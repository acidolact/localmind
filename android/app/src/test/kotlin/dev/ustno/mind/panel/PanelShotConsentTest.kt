package dev.ustno.mind.panel

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Mind (T13c-b4): the screenshot label needs one consent, given by a second touch. */
class PanelShotConsentTest {
    private val env = Env(locked = false, micGranted = true, modelReady = true)
    private val withShot = ScreenInfo(ScreenLabel.None, shot = true)
    private val screenAndShot = ScreenInfo(ScreenLabel.Ready, 120, shot = true)

    private fun editing(): PanelController =
        PanelController(PanelState(phase = Phase.Editing, text = "q"), env)

    private fun shotChip(c: PanelController): Chip = c.state.chips.single { it.id == Chip.SHOT }

    @Test fun firstTouchAsksAndDoesNotSelect() {
        val c = editing()
        c.handle(ScreenInfoChanged(withShot))
        assertEquals(emptyList<PanelEffect>(), c.handle(PanelEvent.ToggleChip(Chip.SHOT)))
        assertTrue(c.state.shotAsk)
        assertFalse(c.state.shotConsent)
        assertFalse(shotChip(c).selected)
    }

    @Test fun secondTouchGivesConsentAndSelects() {
        val c = editing()
        c.handle(ScreenInfoChanged(withShot))
        c.handle(PanelEvent.ToggleChip(Chip.SHOT))
        assertEquals(
            listOf<PanelEffect>(PanelEffect.ChipChanged(Chip.SHOT, true)),
            c.handle(PanelEvent.ToggleChip(Chip.SHOT)),
        )
        assertTrue(c.state.shotConsent)
        assertFalse(c.state.shotAsk)
        assertTrue(shotChip(c).selected)
    }

    @Test fun withConsentOneTouchSelectsAndAnotherSwitchesOff() {
        val c = editing()
        c.handle(ScreenInfoChanged(withShot.copy(shotConsent = true)))
        assertTrue(c.state.shotConsent)
        assertEquals(
            listOf<PanelEffect>(PanelEffect.ChipChanged(Chip.SHOT, true)),
            c.handle(PanelEvent.ToggleChip(Chip.SHOT)),
        )
        assertFalse(c.state.shotAsk)
        assertEquals(
            listOf<PanelEffect>(PanelEffect.ChipChanged(Chip.SHOT, false)),
            c.handle(PanelEvent.ToggleChip(Chip.SHOT)),
        )
    }

    @Test fun anotherTouchEndsTheQuestionStep() {
        val c = editing()
        c.handle(ScreenInfoChanged(screenAndShot))
        c.handle(PanelEvent.ToggleChip(Chip.SHOT))
        assertTrue(c.state.shotAsk)
        c.handle(PanelEvent.ToggleChip(Chip.SCREEN))
        assertFalse(c.state.shotAsk)
        assertFalse(shotChip(c).selected)
        assertEquals(emptyList<PanelEffect>(), c.handle(PanelEvent.ToggleChip(Chip.SHOT)))
        assertTrue(c.state.shotAsk)
        assertFalse(shotChip(c).selected)
    }

    @Test fun closingTheQuestionStepKeepsNoAskAndNoConsent() {
        val c = editing()
        c.handle(ScreenInfoChanged(withShot))
        c.handle(PanelEvent.ToggleChip(Chip.SHOT))
        c.handle(PanelEvent.Cancel)
        assertFalse(c.state.shotAsk)
        assertFalse(c.state.shotConsent)
    }

    @Test fun goneShotEndsTheQuestionStep() {
        val c = editing()
        c.handle(ScreenInfoChanged(withShot))
        c.handle(PanelEvent.ToggleChip(Chip.SHOT))
        c.handle(ScreenInfoChanged(ScreenInfo(ScreenLabel.None)))
        assertFalse(c.state.shotAsk)
    }

    @Test fun consentSurvivesClosingThePanel() {
        val c = editing()
        c.handle(ScreenInfoChanged(withShot))
        c.handle(PanelEvent.ToggleChip(Chip.SHOT))
        c.handle(PanelEvent.ToggleChip(Chip.SHOT))
        c.handle(PanelEvent.Cancel)
        assertTrue(c.state.shotConsent)
    }

    @Test fun questionNamesTheShotOnlyAfterConsent() {
        val c = editing()
        c.handle(ScreenInfoChanged(withShot))
        c.handle(PanelEvent.ToggleChip(Chip.SHOT))
        c.handle(PanelEvent.ToggleChip(Chip.SHOT))
        assertEquals(
            listOf<PanelEffect>(PanelEffect.Ask(Question(1, "q", listOf(Chip.SHOT), emptyList())), PanelEffect.Buzz(BuzzKind.SEND)),
            c.handle(PanelEvent.Send),
        )
    }

    @Test fun aSelectedShotLabelWithoutConsentNeverGoesInTheQuestion() {
        val start = PanelState(
            phase = Phase.Editing,
            text = "q",
            chips = listOf(Chip(Chip.SHOT, "", selected = true, enabled = true)),
        )
        val c = PanelController(start, env)
        assertEquals(
            listOf<PanelEffect>(PanelEffect.Ask(Question(1, "q", emptyList(), emptyList())), PanelEffect.Buzz(BuzzKind.SEND)),
            c.handle(PanelEvent.Send),
        )
    }
}

package dev.ustno.mind.panel

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PanelScreenLabelTest {
    private val env = Env(locked = false, micGranted = true, modelReady = true)
    private val ready = ScreenInfo(ScreenLabel.Ready, 120)

    private fun editing(): PanelController =
        PanelController(PanelState(phase = Phase.Editing, text = "q"), env)

    private fun screenChip(c: PanelController): Chip = c.state.chips.single { it.id == Chip.SCREEN }

    @Test fun readyLabelIsOffAndEnabledAtFirst() {
        val c = editing()
        c.handle(ScreenInfoChanged(ready))
        val chip = screenChip(c)
        assertFalse(chip.selected)
        assertTrue(chip.enabled)
        assertEquals(ready, chip.screen)
        assertEquals(
            listOf<PanelEffect>(PanelEffect.Ask(Question(1, "q", emptyList(), emptyList())), PanelEffect.Buzz(BuzzKind.SEND)),
            c.handle(PanelEvent.Send),
        )
    }

    @Test fun touchSelectsTheLabelAndTheQuestionNamesIt() {
        val c = editing()
        c.handle(ScreenInfoChanged(ready))
        assertEquals(
            listOf<PanelEffect>(PanelEffect.ChipChanged(Chip.SCREEN, true)),
            c.handle(PanelEvent.ToggleChip(Chip.SCREEN)),
        )
        assertEquals(
            listOf<PanelEffect>(PanelEffect.Ask(Question(1, "q", listOf(Chip.SCREEN), emptyList())), PanelEffect.Buzz(BuzzKind.SEND)),
            c.handle(PanelEvent.Send),
        )
    }

    @Test fun noDataIsDisabledAndIgnoresTouch() {
        val c = editing()
        c.handle(ScreenInfoChanged(ScreenInfo(ScreenLabel.None)))
        assertFalse(screenChip(c).enabled)
        assertEquals(emptyList<PanelEffect>(), c.handle(PanelEvent.ToggleChip(Chip.SCREEN)))
        assertFalse(screenChip(c).selected)
    }

    @Test fun dataGoneSwitchesTheLabelOff() {
        val c = editing()
        c.handle(ScreenInfoChanged(ready))
        c.handle(PanelEvent.ToggleChip(Chip.SCREEN))
        c.handle(ScreenInfoChanged(ScreenInfo(ScreenLabel.Blocked)))
        assertFalse(screenChip(c).selected)
        assertFalse(screenChip(c).enabled)
    }

    @Test fun newDataKeepsATouchedLabelOn() {
        val c = editing()
        c.handle(ScreenInfoChanged(ready))
        c.handle(PanelEvent.ToggleChip(Chip.SCREEN))
        c.handle(ScreenInfoChanged(ScreenInfo(ScreenLabel.Ready, 300)))
        assertTrue(screenChip(c).selected)
        assertEquals(300, screenChip(c).screen?.chars)
    }

    @Test fun hiddenPanelIgnoresTheEvent() {
        val c = PanelController(initialEnv = env)
        c.handle(ScreenInfoChanged(ready))
        assertEquals(emptyList<Chip>(), c.state.chips)
    }

    @Test fun newQuestionSwitchesTheLabelOffButKeepsIt() {
        val start = PanelState(
            phase = Phase.Answer,
            chips = listOf(Chip(Chip.SCREEN, "", selected = true, enabled = true, screen = ready)),
        )
        val c = PanelController(start, env)
        c.handle(PanelEvent.Show(wasVisible = true, env = env, fromCamera = false))
        assertFalse(screenChip(c).selected)
    }

    @Test fun closingKeepsOnlyTheSearchLabel() {
        val start = PanelState(
            phase = Phase.Editing,
            text = "q",
            chips = listOf(
                Chip(Chip.SEARCH, "", selected = true, enabled = true),
                Chip(Chip.SCREEN, "", selected = true, enabled = true, screen = ready),
            ),
        )
        val c = PanelController(start, env)
        c.handle(PanelEvent.Cancel)
        assertEquals(listOf(Chip.SEARCH), c.state.chips.map { it.id })
    }

    private val withShot = ScreenInfo(ScreenLabel.None, shot = true)

    private fun shotChips(c: PanelController): List<Chip> = c.state.chips.filter { it.id == Chip.SHOT }

    @Test fun shotLabelAppearsLastAndIsOffAndEnabled() {
        val c = editing()
        c.handle(ScreenInfoChanged(withShot))
        assertEquals(listOf(Chip.SCREEN, Chip.SHOT), c.state.chips.map { it.id })
        val chip = shotChips(c).single()
        assertFalse(chip.selected)
        assertTrue(chip.enabled)
    }

    @Test fun noShotMeansNoShotLabel() {
        val c = editing()
        c.handle(ScreenInfoChanged(ScreenInfo(ScreenLabel.None)))
        assertEquals(emptyList<Chip>(), shotChips(c))
    }

    @Test fun touchSelectsTheShotLabelAndTheQuestionNamesIt() {
        val c = editing()
        c.handle(ScreenInfoChanged(withShot.copy(shotConsent = true)))
        assertEquals(
            listOf<PanelEffect>(PanelEffect.ChipChanged(Chip.SHOT, true)),
            c.handle(PanelEvent.ToggleChip(Chip.SHOT)),
        )
        assertEquals(
            listOf<PanelEffect>(PanelEffect.Ask(Question(1, "q", listOf(Chip.SHOT), emptyList())), PanelEffect.Buzz(BuzzKind.SEND)),
            c.handle(PanelEvent.Send),
        )
    }

    @Test fun newInfoKeepsATouchedShotLabelOn() {
        val c = editing()
        c.handle(ScreenInfoChanged(withShot.copy(shotConsent = true)))
        c.handle(PanelEvent.ToggleChip(Chip.SHOT))
        c.handle(ScreenInfoChanged(ScreenInfo(ScreenLabel.Ready, 50, shot = true)))
        assertTrue(shotChips(c).single().selected)
    }

    @Test fun shotGoneRemovesTheLabelAndATouchDoesNothing() {
        val c = editing()
        c.handle(ScreenInfoChanged(withShot))
        c.handle(PanelEvent.ToggleChip(Chip.SHOT))
        c.handle(ScreenInfoChanged(ScreenInfo(ScreenLabel.None)))
        assertEquals(emptyList<Chip>(), shotChips(c))
        assertEquals(emptyList<PanelEffect>(), c.handle(PanelEvent.ToggleChip(Chip.SHOT)))
    }

    @Test fun newQuestionSwitchesTheShotLabelOffButKeepsIt() {
        val start = PanelState(
            phase = Phase.Answer,
            chips = listOf(Chip(Chip.SHOT, "", selected = true, enabled = true)),
        )
        val c = PanelController(start, env)
        c.handle(PanelEvent.Show(wasVisible = true, env = env, fromCamera = false))
        assertFalse(shotChips(c).single().selected)
    }

    @Test fun closingWipesTheShotLabel() {
        val start = PanelState(
            phase = Phase.Editing,
            text = "q",
            chips = listOf(
                Chip(Chip.SEARCH, "", selected = true, enabled = true),
                Chip(Chip.SHOT, "", selected = true, enabled = true),
            ),
        )
        val c = PanelController(start, env)
        c.handle(PanelEvent.Cancel)
        assertEquals(listOf(Chip.SEARCH), c.state.chips.map { it.id })
    }

    @Test fun searchInfoKeepsTheScreenLabelAfterIt() {
        val c = editing()
        c.handle(ScreenInfoChanged(ready))
        c.handle(PanelEvent.SearchInfoChanged(ready = true, on = false))
        assertEquals(listOf(Chip.SEARCH, Chip.SCREEN), c.state.chips.map { it.id })
    }
}

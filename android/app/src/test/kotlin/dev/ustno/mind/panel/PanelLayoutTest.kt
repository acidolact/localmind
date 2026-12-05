package dev.ustno.mind.panel

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PanelLayoutTest {
    @Test fun narrowScreenGetsFullWidth() {
        assertEquals(PanelLayout.MATCH, PanelLayout.cardWidthPx(1080, 3f))
        assertEquals(PanelLayout.MATCH, PanelLayout.cardWidthPx(1199, 2f))
    }

    @Test fun wideScreenGets560dpCard() {
        assertEquals(1120, PanelLayout.cardWidthPx(1200, 2f))
        assertEquals(560, PanelLayout.cardWidthPx(1100, 1f))
    }

    @Test fun maxHeightIs82Percent() {
        assertEquals(1640, PanelLayout.maxCardHeightPx(2000))
    }

    @Test fun heldTimeIsDifferenceAndNeverNegative() {
        assertEquals(350L, PanelLayout.heldMs(1000L, 1350L))
        assertEquals(0L, PanelLayout.heldMs(1000L, 900L))
    }

    @Test fun errorButtonOpensMindOnlyWithoutModel() {
        assertEquals(MainLabel.TryAgain, PanelLayout.bottomFor(Phase.Error).main)
        assertEquals(MainLabel.TryAgain, PanelLayout.bottomFor(Phase.Error, AskError.CHAT).main)
        assertEquals(MainLabel.OpenMind, PanelLayout.bottomFor(Phase.Error, AskError.NO_MODEL).main)
        assertTrue(PanelLayout.bottomFor(Phase.Error, AskError.NO_MODEL).mainEnabled)
    }

    @Test fun everyPhaseHasButtons() {
        Phase.values().forEach { PanelLayout.bottomFor(it) }
    }

    @Test fun recordingShowsRedSendAndText() {
        val bottom = PanelLayout.bottomFor(Phase.Recording)
        assertEquals(MainLabel.Send, bottom.main)
        assertTrue(bottom.mainEnabled)
        assertTrue(bottom.recording)
        assertEquals(SideButton.Text, bottom.side)
    }

    @Test fun editingOffersAddMore() {
        val bottom = PanelLayout.bottomFor(Phase.Editing)
        assertEquals(MainLabel.Send, bottom.main)
        assertFalse(bottom.recording)
        assertEquals(SideButton.AddMore, bottom.side)
    }

    @Test fun answerAsksAgainAndSendingCanBeStopped() {
        assertEquals(MainLabel.AskAgain, PanelLayout.bottomFor(Phase.Answer).main)
        assertEquals(MainLabel.Stop, PanelLayout.bottomFor(Phase.Sending).main)
    }

    @Test fun lockedAndFinishingAreDisabled() {
        assertFalse(PanelLayout.bottomFor(Phase.Locked).mainEnabled)
        assertFalse(PanelLayout.bottomFor(Phase.Finishing).mainEnabled)
        assertFalse(PanelLayout.bottomFor(Phase.Idle).mainEnabled)
    }

    @Test fun micAndModelPhasesOfferTheirAction() {
        assertEquals(MainLabel.AllowMic, PanelLayout.bottomFor(Phase.NeedsMic).main)
        assertEquals(MainLabel.DownloadModel, PanelLayout.bottomFor(Phase.NeedsModel).main)
    }
}

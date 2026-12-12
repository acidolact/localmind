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

    @Test fun speakToggleIsHiddenOnlyWhenIdleOrLocked() {
        assertFalse(PanelLayout.speakToggleShown(Phase.Idle))
        assertFalse(PanelLayout.speakToggleShown(Phase.Locked))
        assertTrue(PanelLayout.speakToggleShown(Phase.Recording))
        assertTrue(PanelLayout.speakToggleShown(Phase.Answer))
        assertTrue(PanelLayout.speakToggleShown(Phase.Error))
    }

    @Test fun searchToggleFollowsTheSpeakToggle() {
        for (phase in Phase.values()) {
            assertEquals(PanelLayout.speakToggleShown(phase), PanelLayout.searchToggleShown(phase))
        }
        assertFalse(PanelLayout.searchToggleShown(Phase.Idle))
        assertTrue(PanelLayout.searchToggleShown(Phase.Answer))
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

    @Test fun serverDownErrorOffersRetryAndSettings() {
        val down = PanelLayout.bottomFor(Phase.Error, AskError.SERVER_UNREACHABLE)
        assertEquals(MainLabel.TryAgain, down.main)
        assertTrue(down.mainEnabled)
        assertEquals(SideButton.Settings, down.side)
        assertEquals(SideButton.Text, PanelLayout.bottomFor(Phase.Error, AskError.CHAT).side)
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

    @Test fun sendingWithRequestAsksYesOnTheRightAndNoOnTheLeft() {
        val yes = PanelLayout.bottomFor(Phase.Sending, "", ApprovalKind.Yes)
        assertEquals(MainLabel.Yes, yes.main)
        assertTrue(yes.mainEnabled)
        assertEquals(SideButton.No, yes.side)
        val reply = PanelLayout.bottomFor(Phase.Sending, "", ApprovalKind.Reply)
        assertEquals(MainLabel.Send, reply.main)
        assertEquals(SideButton.CancelReply, reply.side)
        assertEquals(SideButton.Hidden, PanelLayout.bottomFor(Phase.Sending).side)
    }

    @Test fun approvalKindDependsOnPhaseAndCall() {
        val alarm = QuickAskCall("set_alarm", null, null, null)
        val reply = QuickAskCall("reply_message", null, null, null)
        assertEquals(ApprovalKind.None, PanelLayout.approvalKind(Phase.Sending, null))
        assertEquals(ApprovalKind.None, PanelLayout.approvalKind(Phase.Answer, alarm))
        assertEquals(ApprovalKind.Yes, PanelLayout.approvalKind(Phase.Sending, alarm))
        assertEquals(ApprovalKind.Reply, PanelLayout.approvalKind(Phase.Sending, reply))
    }

    @Test fun releaseIsDroppedWhenItCouldAnswerARequestByAccident() {
        assertFalse(PanelLayout.suppressRelease(cancelled = false, requestAtDown = true, requestNow = true))
        assertTrue(PanelLayout.suppressRelease(cancelled = true, requestAtDown = true, requestNow = true))
        assertTrue(PanelLayout.suppressRelease(cancelled = false, requestAtDown = false, requestNow = true))
        assertTrue(PanelLayout.suppressRelease(cancelled = false, requestAtDown = true, requestNow = false))
        assertFalse(PanelLayout.suppressRelease(cancelled = false, requestAtDown = false, requestNow = false))
        assertFalse(PanelLayout.suppressRelease(cancelled = true, requestAtDown = false, requestNow = false))
    }

    @Test fun lockedAndFinishingAreDisabled() {
        assertFalse(PanelLayout.bottomFor(Phase.Locked).mainEnabled)
        assertFalse(PanelLayout.bottomFor(Phase.Finishing).mainEnabled)
        assertFalse(PanelLayout.bottomFor(Phase.Idle).mainEnabled)
    }

    @Test fun mainButtonIsHiddenOnlyWhileLocked() {
        assertFalse(PanelLayout.mainShown(Phase.Locked))
        assertTrue(PanelLayout.mainShown(Phase.Idle))
        assertTrue(PanelLayout.mainShown(Phase.Answer))
    }

    @Test fun handleClosesOnTapOrLongPullAndReturnsOnShortPull() {
        assertTrue(PanelLayout.handleCloses(0f, 800, 8))
        assertTrue(PanelLayout.handleCloses(8f, 800, 8))
        assertFalse(PanelLayout.handleCloses(100f, 800, 8))
        assertTrue(PanelLayout.handleCloses(200f, 800, 8))
        assertTrue(PanelLayout.handleCloses(500f, 800, 8))
        assertTrue(PanelLayout.handleCloses(-8f, 800, 8))
        assertFalse(PanelLayout.handleCloses(-9f, 800, 8))
        assertFalse(PanelLayout.handleCloses(-100f, 800, 8))
        assertFalse(PanelLayout.handleCloses(-500f, 800, 8))
    }

    @Test fun micAndModelPhasesOfferTheirAction() {
        assertEquals(MainLabel.AllowMic, PanelLayout.bottomFor(Phase.NeedsMic).main)
        assertEquals(MainLabel.DownloadModel, PanelLayout.bottomFor(Phase.NeedsModel).main)
    }
}

package dev.ustno.mind.panel

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PanelDownloadViewTest {
    @Test fun noDownloadKeepsTheOldMessage() {
        val plan = PanelBodyLogic.planFor(Phase.NeedsModel, "", false)
        assertEquals(BodyMessage.NeedsModel, plan.message)
        assertFalse(plan.progress)
        assertFalse(plan.cancel)
    }

    @Test fun runningAndWaitingShowBarAndCancel() {
        val running = PanelBodyLogic.planFor(Phase.NeedsModel, "", false, DownloadUi.Running)
        assertEquals(BodyMessage.DownloadRunning, running.message)
        assertTrue(running.progress)
        assertTrue(running.cancel)
        val waiting = PanelBodyLogic.planFor(Phase.NeedsModel, "", false, DownloadUi.WaitingNetwork)
        assertEquals(BodyMessage.DownloadWaiting, waiting.message)
        assertTrue(waiting.progress)
        assertTrue(waiting.cancel)
    }

    @Test fun installingHasNoBarAndNoCancel() {
        val plan = PanelBodyLogic.planFor(Phase.NeedsModel, "", false, DownloadUi.Installing)
        assertEquals(BodyMessage.DownloadInstalling, plan.message)
        assertFalse(plan.progress)
        assertFalse(plan.cancel)
    }

    @Test fun failedAndNoStorageShowTheirMessages() {
        assertEquals(
            BodyMessage.DownloadFailed,
            PanelBodyLogic.planFor(Phase.NeedsModel, "", false, DownloadUi.Failed).message,
        )
        assertEquals(
            BodyMessage.DownloadNoStorage,
            PanelBodyLogic.planFor(Phase.NeedsModel, "", false, DownloadUi.NoStorage).message,
        )
    }

    @Test fun downloadIsIgnoredOutsideNeedsModel() {
        val plan = PanelBodyLogic.planFor(Phase.Recording, "", false, DownloadUi.Running)
        assertEquals(BodyMessage.None, plan.message)
        assertFalse(plan.progress)
        assertFalse(plan.cancel)
    }

    @Test fun everyPhaseAndDownloadHasAPlan() {
        for (phase in Phase.values()) {
            for (download in DownloadUi.values()) PanelBodyLogic.planFor(phase, "", false, download)
        }
    }

    @Test fun mainButtonIsBusyOnlyWhileDownloadingOrInstalling() {
        assertTrue(PanelBodyLogic.downloadBusy(Phase.NeedsModel, DownloadUi.Running))
        assertTrue(PanelBodyLogic.downloadBusy(Phase.NeedsModel, DownloadUi.WaitingNetwork))
        assertTrue(PanelBodyLogic.downloadBusy(Phase.NeedsModel, DownloadUi.Installing))
        assertFalse(PanelBodyLogic.downloadBusy(Phase.NeedsModel, DownloadUi.None))
        assertFalse(PanelBodyLogic.downloadBusy(Phase.NeedsModel, DownloadUi.Failed))
        assertFalse(PanelBodyLogic.downloadBusy(Phase.NeedsModel, DownloadUi.NoStorage))
        assertFalse(PanelBodyLogic.downloadBusy(Phase.Recording, DownloadUi.Running))
    }

    @Test fun onlyRunningMessagesCarryAPercent() {
        assertTrue(PanelBodyLogic.hasPercent(BodyMessage.DownloadRunning))
        assertTrue(PanelBodyLogic.hasPercent(BodyMessage.DownloadWaiting))
        assertFalse(PanelBodyLogic.hasPercent(BodyMessage.DownloadInstalling))
        assertFalse(PanelBodyLogic.hasPercent(BodyMessage.NeedsModel))
    }

    @Test fun shownPercentGoesInStepsOfFive() {
        assertEquals(0, PanelBodyLogic.shownPercent(0))
        assertEquals(0, PanelBodyLogic.shownPercent(4))
        assertEquals(5, PanelBodyLogic.shownPercent(5))
        assertEquals(40, PanelBodyLogic.shownPercent(43))
        assertEquals(100, PanelBodyLogic.shownPercent(100))
        assertEquals(100, PanelBodyLogic.shownPercent(250))
        assertEquals(0, PanelBodyLogic.shownPercent(-7))
    }

    @Test fun failedMessagesAreErrors() {
        assertTrue(PanelBodyLogic.isError(BodyMessage.DownloadFailed))
        assertTrue(PanelBodyLogic.isError(BodyMessage.DownloadNoStorage))
        assertTrue(PanelBodyLogic.isError(BodyMessage.ErrorGeneric))
        assertFalse(PanelBodyLogic.isError(BodyMessage.DownloadRunning))
        assertFalse(PanelBodyLogic.isError(BodyMessage.NeedsModel))
    }
}

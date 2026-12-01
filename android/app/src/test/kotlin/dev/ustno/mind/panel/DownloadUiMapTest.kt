package dev.ustno.mind.panel

import dev.ustno.mind.asr.DownloadPhase
import dev.ustno.mind.asr.InstallOutcome
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DownloadUiMapTest {
    @Test fun runningAndWaitingGiveProgress() {
        assertEquals(
            PanelEvent.DownloadChanged(DownloadUi.Running, 30),
            DownloadUiMap.progress(DownloadPhase.RUNNING, 30),
        )
        assertEquals(
            PanelEvent.DownloadChanged(DownloadUi.WaitingNetwork, 30),
            DownloadUiMap.progress(DownloadPhase.WAITING_NETWORK, 30),
        )
    }

    @Test fun otherPhasesGiveNoProgress() {
        assertNull(DownloadUiMap.progress(DownloadPhase.IDLE, 0))
        assertNull(DownloadUiMap.progress(DownloadPhase.FAILED, 50))
        assertNull(DownloadUiMap.progress(DownloadPhase.SUCCESS, 100))
    }

    @Test fun installOutcomesMapToSteps() {
        assertEquals(InstallStep.READY, DownloadUiMap.step(InstallOutcome.READY))
        assertEquals(InstallStep.KEEP_POLLING, DownloadUiMap.step(InstallOutcome.NOT_FINISHED))
        assertEquals(InstallStep.FAILED, DownloadUiMap.step(InstallOutcome.FAILED))
        assertEquals(InstallStep.FAILED, DownloadUiMap.step(InstallOutcome.NOT_STARTED))
    }
}

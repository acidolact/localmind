package dev.ustno.mind.panel

import org.junit.Assert.assertEquals
import org.junit.Test

class PanelDownloadStateTest {
    private val ready = Env(locked = false, micGranted = true, modelReady = true)
    private val noModel = Env(locked = false, micGranted = true, modelReady = false)

    private fun needsModel(): PanelController {
        val c = PanelController()
        c.handle(PanelEvent.Show(wasVisible = false, env = noModel, fromCamera = false))
        return c
    }

    @Test fun newStateHasNoDownload() {
        assertEquals(DownloadUi.None, PanelState().download)
        assertEquals(0, PanelState().downloadPercent)
    }

    @Test fun progressIsKeptInNeedsModel() {
        val c = needsModel()
        assertEquals(emptyList<PanelEffect>(), c.handle(PanelEvent.DownloadChanged(DownloadUi.Running, 40)))
        assertEquals(Phase.NeedsModel, c.state.phase)
        assertEquals(DownloadUi.Running, c.state.download)
        assertEquals(40, c.state.downloadPercent)
    }

    @Test fun percentIsClamped() {
        val c = needsModel()
        c.handle(PanelEvent.DownloadChanged(DownloadUi.Running, 150))
        assertEquals(100, c.state.downloadPercent)
        c.handle(PanelEvent.DownloadChanged(DownloadUi.Running, -5))
        assertEquals(0, c.state.downloadPercent)
    }

    @Test fun progressOutsideNeedsModelIsIgnored() {
        val c = PanelController()
        c.handle(PanelEvent.Show(wasVisible = false, env = ready, fromCamera = false))
        assertEquals(Phase.Recording, c.state.phase)
        c.handle(PanelEvent.DownloadChanged(DownloadUi.Running, 40))
        assertEquals(DownloadUi.None, c.state.download)
    }

    @Test fun readyModelStartsRecordingAndClearsTheDownload() {
        val c = needsModel()
        c.handle(PanelEvent.DownloadChanged(DownloadUi.Installing, 100))
        val effects = c.handle(PanelEvent.EnvChanged(ready))
        assertEquals(Phase.Recording, c.state.phase)
        assertEquals(DownloadUi.None, c.state.download)
        assertEquals(listOf(PanelEffect.StartRecording, PanelEffect.Prewarm), effects)
    }

    @Test fun failedKeepsThePhaseAndTapStartsAgain() {
        val c = needsModel()
        c.handle(PanelEvent.DownloadChanged(DownloadUi.Failed, 0))
        assertEquals(Phase.NeedsModel, c.state.phase)
        assertEquals(listOf(PanelEffect.StartDownload), c.handle(PanelEvent.MainUp(10)))
    }

    @Test fun hidingClearsTheDownload() {
        val c = needsModel()
        c.handle(PanelEvent.DownloadChanged(DownloadUi.Running, 40))
        c.handle(PanelEvent.Hide(forCamera = false))
        assertEquals(Phase.Idle, c.state.phase)
        assertEquals(DownloadUi.None, c.state.download)
        assertEquals(0, c.state.downloadPercent)
    }
}

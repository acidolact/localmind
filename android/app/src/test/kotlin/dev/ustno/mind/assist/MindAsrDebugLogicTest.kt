package dev.ustno.mind.assist

import dev.ustno.mind.asr.DictationError
import dev.ustno.mind.asr.DownloadPhase
import dev.ustno.mind.asr.InstallOutcome
import dev.ustno.mind.asr.StartResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MindAsrDebugLogicTest {
    @Test
    fun stepFollowsPhase() {
        assertEquals(AsrDebugStep.POLL_AGAIN, AsrDebugLogic.stepFor(DownloadPhase.RUNNING))
        assertEquals(AsrDebugStep.POLL_AGAIN, AsrDebugLogic.stepFor(DownloadPhase.WAITING_NETWORK))
        assertEquals(AsrDebugStep.INSTALL, AsrDebugLogic.stepFor(DownloadPhase.SUCCESS))
        assertEquals(AsrDebugStep.INSTALL, AsrDebugLogic.stepFor(DownloadPhase.FAILED))
        assertEquals(AsrDebugStep.IDLE, AsrDebugLogic.stepFor(DownloadPhase.IDLE))
    }

    @Test
    fun linesHoldFactsOnly() {
        assertEquals("model download: running 37%", AsrDebugLogic.progressLine(DownloadPhase.RUNNING, 37))
        assertEquals("model download: waiting_network 0%", AsrDebugLogic.progressLine(DownloadPhase.WAITING_NETWORK, 0))
        assertEquals("model download: start already_ready", AsrDebugLogic.startLine(StartResult.ALREADY_READY))
        assertEquals("model install: not_finished", AsrDebugLogic.installLine(InstallOutcome.NOT_FINISHED))
        assertEquals("dictation: error mic_unavailable", AsrDebugLogic.errorLine(DictationError.MIC_UNAVAILABLE))
    }

    @Test
    fun onlyTheLimitKeepsTheSession() {
        assertFalse(AsrDebugLogic.dropsSession(DictationError.LIMIT_REACHED))
        assertTrue(AsrDebugLogic.dropsSession(DictationError.MODEL_MISSING))
        assertTrue(AsrDebugLogic.dropsSession(DictationError.MODEL_LOAD_FAILED))
        assertTrue(AsrDebugLogic.dropsSession(DictationError.MIC_UNAVAILABLE))
        assertTrue(AsrDebugLogic.dropsSession(DictationError.RECOGNITION_FAILED))
    }
}

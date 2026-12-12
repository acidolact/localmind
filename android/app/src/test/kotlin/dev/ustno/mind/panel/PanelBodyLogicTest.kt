package dev.ustno.mind.panel

import dev.ustno.mind.asr.DictationError
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PanelBodyLogicTest {
    @Test fun recordingShowsTextWaveAndChips() {
        val plan = PanelBodyLogic.planFor(Phase.Recording, "", false)
        assertTrue(plan.heard)
        assertTrue(plan.wave)
        assertTrue(plan.chips)
        assertFalse(plan.edit)
        assertEquals(BodyMessage.None, plan.message)
    }

    @Test fun finishingHasNoBodyLine() {
        val plan = PanelBodyLogic.planFor(Phase.Finishing, "", false)
        assertTrue(plan.heard)
        assertFalse(plan.wave)
        assertEquals(BodyMessage.None, plan.message)
    }

    @Test fun editingShowsOnlyTheField() {
        val plan = PanelBodyLogic.planFor(Phase.Editing, "", false)
        assertTrue(plan.edit)
        assertFalse(plan.heard)
        assertFalse(plan.question)
    }

    @Test fun sendingWaitsUntilAnswerStarts() {
        val waiting = PanelBodyLogic.planFor(Phase.Sending, "", false)
        assertTrue(waiting.question)
        assertFalse(waiting.answer)
        assertEquals(BodyMessage.Waiting, waiting.message)
        val streaming = PanelBodyLogic.planFor(Phase.Sending, "", true)
        assertTrue(streaming.answer)
        assertEquals(BodyMessage.None, streaming.message)
    }

    @Test fun answerShowsQuestionAndAnswer() {
        val plan = PanelBodyLogic.planFor(Phase.Answer, "", true)
        assertTrue(plan.question)
        assertTrue(plan.answer)
        assertEquals(BodyMessage.None, plan.message)
    }

    @Test fun systemPhasesShowOneMessage() {
        assertEquals(BodyMessage.Locked, PanelBodyLogic.planFor(Phase.Locked, "", false).message)
        assertEquals(BodyMessage.NeedsMic, PanelBodyLogic.planFor(Phase.NeedsMic, "", false).message)
        assertEquals(BodyMessage.NeedsModel, PanelBodyLogic.planFor(Phase.NeedsModel, "", false).message)
        assertEquals(BodyMessage.None, PanelBodyLogic.planFor(Phase.Idle, "", false).message)
    }

    @Test fun errorCodesMapToMessages() {
        assertEquals(BodyMessage.ErrorLoad, PanelBodyLogic.errorMessage(DictationError.MODEL_LOAD_FAILED))
        assertEquals(BodyMessage.ErrorRecognition, PanelBodyLogic.errorMessage(DictationError.RECOGNITION_FAILED))
        assertEquals(BodyMessage.ErrorGeneric, PanelBodyLogic.errorMessage("anything_else"))
        assertEquals(BodyMessage.ErrorLoad, PanelBodyLogic.planFor(Phase.Error, DictationError.MODEL_LOAD_FAILED, false).message)
    }

    @Test fun answerFailureCodesHaveOwnMessages() {
        assertEquals(BodyMessage.ErrorNoModel, PanelBodyLogic.errorMessage(AskError.NO_MODEL))
        assertEquals(BodyMessage.ErrorNotReady, PanelBodyLogic.errorMessage(AskError.NOT_READY))
        assertEquals(BodyMessage.ErrorNotSent, PanelBodyLogic.errorMessage(AskError.NOT_SENT))
        assertEquals(BodyMessage.ErrorChat, PanelBodyLogic.errorMessage(AskError.CHAT))
        assertEquals(BodyMessage.ErrorInternal, PanelBodyLogic.errorMessage(AskError.INTERNAL))
        assertEquals(BodyMessage.ErrorGeneric, PanelBodyLogic.errorMessage("engine"))
        assertTrue(PanelBodyLogic.isError(BodyMessage.ErrorNoModel))
        assertTrue(PanelBodyLogic.isError(BodyMessage.ErrorNotReady))
        assertTrue(PanelBodyLogic.isError(BodyMessage.ErrorNotSent))
        assertTrue(PanelBodyLogic.isError(BodyMessage.ErrorChat))
        assertTrue(PanelBodyLogic.isError(BodyMessage.ErrorInternal))
    }

    @Test fun serverUnreachableHasOwnMessage() {
        assertEquals("server_unreachable", AskError.SERVER_UNREACHABLE)
        assertEquals(BodyMessage.ErrorServerDown, PanelBodyLogic.errorMessage(AskError.SERVER_UNREACHABLE))
        assertEquals(
            BodyMessage.ErrorServerDown,
            PanelBodyLogic.planFor(Phase.Error, AskError.SERVER_UNREACHABLE, false).message,
        )
        assertTrue(PanelBodyLogic.isError(BodyMessage.ErrorServerDown))
    }

    @Test fun micReasonCodesHaveOwnMessages() {
        assertEquals(BodyMessage.ErrorMicBusy, PanelBodyLogic.errorMessage(DictationError.MIC_BUSY))
        assertEquals(BodyMessage.ErrorMicSilenced, PanelBodyLogic.errorMessage(DictationError.MIC_SILENCED))
        assertEquals(BodyMessage.ErrorGeneric, PanelBodyLogic.errorMessage(DictationError.MIC_UNAVAILABLE))
        assertEquals(
            BodyMessage.ErrorMicBusy,
            PanelBodyLogic.planFor(Phase.Error, DictationError.MIC_BUSY, false).message,
        )
        assertEquals(
            BodyMessage.ErrorMicSilenced,
            PanelBodyLogic.planFor(Phase.Error, DictationError.MIC_SILENCED, false).message,
        )
        assertTrue(PanelBodyLogic.isError(BodyMessage.ErrorMicBusy))
        assertTrue(PanelBodyLogic.isError(BodyMessage.ErrorMicSilenced))
    }

    @Test fun everyPhaseHasAPlan() {
        Phase.values().forEach { PanelBodyLogic.planFor(it, "", false) }
    }

    @Test fun barScaleStaysInRange() {
        assertEquals(PanelBodyLogic.MIN_SCALE, PanelBodyLogic.barScale(0f), 0.0001f)
        assertEquals(1f, PanelBodyLogic.barScale(1f), 0.0001f)
        assertEquals(1f, PanelBodyLogic.barScale(5f), 0.0001f)
        assertEquals(PanelBodyLogic.MIN_SCALE, PanelBodyLogic.barScale(-1f), 0.0001f)
        assertEquals(PanelBodyLogic.MIN_SCALE, PanelBodyLogic.barScale(Float.NaN), 0.0001f)
    }

    @Test fun pushLevelShiftsLeft() {
        val levels = floatArrayOf(0.1f, 0.2f, 0.3f)
        PanelBodyLogic.pushLevel(levels, 0.9f)
        assertEquals(0.2f, levels[0], 0.0001f)
        assertEquals(0.3f, levels[1], 0.0001f)
        assertEquals(0.9f, levels[2], 0.0001f)
        PanelBodyLogic.pushLevel(levels, 7f)
        assertEquals(1f, levels[2], 0.0001f)
        PanelBodyLogic.pushLevel(FloatArray(0), 0.5f)
    }

    @Test fun clockFormatsMinutesAndSeconds() {
        assertEquals("0:00", PanelBodyLogic.clock(0))
        assertEquals("0:09", PanelBodyLogic.clock(9))
        assertEquals("1:05", PanelBodyLogic.clock(65))
        assertEquals("0:00", PanelBodyLogic.clock(-3))
    }

    @Test fun waitingBarOnlyWhileWaitingAndWithAnimations() {
        assertTrue(PanelBodyLogic.waitingBar(BodyMessage.Waiting, false))
        assertFalse(PanelBodyLogic.waitingBar(BodyMessage.Waiting, true))
        assertFalse(PanelBodyLogic.waitingBar(BodyMessage.None, false))
    }

    @Test fun bodyRowHasNoSearchChipAndHidesUnavailableScreenChip() {
        val search = Chip(Chip.SEARCH, "", selected = false, enabled = false)
        val screenOff = Chip(Chip.SCREEN, "", selected = false, enabled = false)
        val screenOn = Chip(Chip.SCREEN, "", selected = false, enabled = true)
        assertEquals(emptyList<Chip>(), PanelBodyLogic.visibleChips(listOf(search, screenOff)))
        assertEquals(listOf(screenOn), PanelBodyLogic.visibleChips(listOf(search, screenOn)))
    }

    @Test fun shotChipStaysVisible() {
        val shot = Chip(Chip.SHOT, "", selected = false, enabled = true)
        assertEquals(listOf(shot), PanelBodyLogic.visibleChips(listOf(shot)))
    }

    @Test fun searchChipIsFoundForTheHeader() {
        val search = Chip(Chip.SEARCH, "", selected = true, enabled = true)
        val other = Chip("a", "A", selected = false, enabled = true)
        assertEquals(search, PanelBodyLogic.searchChip(listOf(other, search)))
        assertEquals(null, PanelBodyLogic.searchChip(listOf(other)))
    }

    @Test fun elapsedSecondsIsWholeAndNeverNegative() {
        assertEquals(0, PanelBodyLogic.elapsedSeconds(1000L, 1999L))
        assertEquals(2, PanelBodyLogic.elapsedSeconds(1000L, 3000L))
        assertEquals(0, PanelBodyLogic.elapsedSeconds(5000L, 1000L))
    }
}

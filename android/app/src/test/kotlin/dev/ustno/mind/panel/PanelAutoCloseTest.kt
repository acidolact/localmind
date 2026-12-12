package dev.ustno.mind.panel

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Mind (T64e): the "Close the panel after an action" switch. */
class PanelAutoCloseTest {
    private val on = Env(locked = false, micGranted = true, modelReady = true)
    private val off = on.copy(autoClose = false)
    private val action = UndoAction { done -> done(true) }

    private fun answered(env: Env, line: SummaryLine = SummaryLine("Alarm set", action)): PanelController {
        val c = PanelController(PanelState(phase = Phase.Sending, text = "q", questionId = 1), env)
        c.handle(SummaryShown(1, line.text, line.undo))
        c.handle(PanelEvent.AnswerDone(1, ""))
        return c
    }

    @Test fun envIsOnByDefault() {
        assertTrue(on.autoClose)
        assertTrue(answered(on).state.summary?.autoClose == true)
    }

    @Test fun switchOffKeepsThePanelOpen() {
        val c = answered(off)
        assertFalse(c.state.summary?.autoClose == true)
        assertFalse(PanelSummaryLogic.closeDue(c.state))
        assertEquals(emptyList<PanelEffect>(), c.handle(SummaryExpired(1)))
        assertEquals(Phase.Answer, c.state.phase)
    }

    @Test fun switchOnClosesThePanelOnExpiry() {
        val c = answered(on)
        assertTrue(PanelSummaryLogic.closeDue(c.state))
        assertEquals(listOf<PanelEffect>(PanelEffect.Hide), c.handle(SummaryExpired(1)))
    }

    @Test fun afterAGoodUndoThePanelClosesAgainWhenSwitchIsOn() {
        val c = answered(on)
        c.handle(UndoPressed)
        c.handle(UndoFinished(1, true))
        assertEquals(UndoStep.Done, c.state.summary?.step)
        assertFalse(c.state.summary?.held == true)
        assertTrue(PanelSummaryLogic.closeDue(c.state))
        assertEquals(listOf<PanelEffect>(PanelEffect.Hide), c.handle(SummaryExpired(1)))
    }

    @Test fun afterAFailedUndoOrWithSwitchOffThePanelStays() {
        val failed = answered(on)
        failed.handle(UndoPressed)
        failed.handle(UndoFinished(1, false))
        assertTrue(failed.state.summary?.held == true)
        assertFalse(PanelSummaryLogic.closeDue(failed.state))
        val stays = answered(off)
        stays.handle(UndoPressed)
        stays.handle(UndoFinished(1, true))
        assertTrue(stays.state.summary?.held == true)
        assertFalse(PanelSummaryLogic.closeDue(stays.state))
    }

    @Test fun storeNamesMatchTheFlutterSide() {
        assertEquals("FlutterSharedPreferences", PanelSummaryLogic.AUTO_CLOSE_PREFS)
        assertEquals("flutter.mindPanelAutoClose", PanelSummaryLogic.AUTO_CLOSE_KEY)
    }
}

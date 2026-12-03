package dev.ustno.mind.panel

import org.junit.Assert.assertEquals
import org.junit.Test

class PanelNewDialogLayoutTest {
    @Test fun buttonIsShownAfterAnAnswerAlways() {
        assertEquals(true, PanelLayout.newDialogVisible(Phase.Answer, hasHistory = false))
        assertEquals(true, PanelLayout.newDialogVisible(Phase.Answer, hasHistory = true))
    }

    @Test fun buttonIsShownAfterAnErrorOnlyWithAFeed() {
        assertEquals(false, PanelLayout.newDialogVisible(Phase.Error, hasHistory = false))
        assertEquals(true, PanelLayout.newDialogVisible(Phase.Error, hasHistory = true))
    }

    @Test fun buttonIsHiddenInOtherPhases() {
        val others = Phase.values().filter { it != Phase.Answer && it != Phase.Error }
        for (phase in others) {
            assertEquals(phase.name, false, PanelLayout.newDialogVisible(phase, hasHistory = true))
        }
    }
}

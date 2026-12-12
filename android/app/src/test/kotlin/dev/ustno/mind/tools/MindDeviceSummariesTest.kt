package dev.ustno.mind.tools

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Mind (T64c): the undo of the flashlight and the volume. */
class MindDeviceSummariesTest {
    @Test fun undoOfTurningOnIsOff() {
        assertFalse(MindToolSummaries.torchUndoTarget(true))
    }

    @Test fun undoOfTurningOffIsOn() {
        assertTrue(MindToolSummaries.torchUndoTarget(false))
    }

    @Test fun volumeUndoKeepsTheOldIndex() {
        assertEquals(7, MindToolSummaries.volumeUndoIndex(7, 15))
    }

    @Test fun volumeUndoIsCutToTheRange() {
        assertEquals(15, MindToolSummaries.volumeUndoIndex(20, 15))
        assertEquals(0, MindToolSummaries.volumeUndoIndex(-3, 15))
    }

    @Test fun volumeUndoWithNoStepsIsZero() {
        assertEquals(0, MindToolSummaries.volumeUndoIndex(4, 0))
    }
}

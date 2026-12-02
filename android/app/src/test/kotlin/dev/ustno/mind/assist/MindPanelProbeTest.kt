package dev.ustno.mind.assist

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MindPanelProbeTest {
    @Test
    fun casesGoVisibleThenHiddenThenEnd() {
        assertEquals(MindProbeCase.PanelVisible, mindProbeNext(null))
        assertEquals(MindProbeCase.PanelHidden, mindProbeNext(MindProbeCase.PanelVisible))
        assertNull(mindProbeNext(MindProbeCase.PanelHidden))
    }

    @Test
    fun labelsNameTheSituation() {
        assertEquals("panel visible", MindProbeCase.PanelVisible.label)
        assertEquals("panel hidden", MindProbeCase.PanelHidden.label)
    }

    @Test
    fun deniedLineTellsWhatToDo() {
        assertTrue(mindProbeDeniedLine().startsWith("mic: case=panel permission missing"))
    }
}

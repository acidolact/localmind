package dev.ustno.mind.panel

import org.junit.Assert.assertEquals
import org.junit.Test

class PanelKeyboardTest {
    @Test
    fun visibleKeyboardLine() {
        val facts = PanelKeyboardFacts(true, 840, 840, 0x10, true, true, 2f)
        assertEquals(
            "keyboard ime=visible imeHeightDp=420 panelPaddingBottomDp=420 windowAdjust=resize " +
                "fieldFocused=true fieldShown=true",
            panelKeyboardLine(facts)
        )
    }

    @Test
    fun unknownKeyboardLine() {
        val facts = PanelKeyboardFacts(null, 0, 96, null, false, false, 3f)
        assertEquals(
            "keyboard ime=n/a imeHeightDp=0 panelPaddingBottomDp=32 windowAdjust=n/a " +
                "fieldFocused=false fieldShown=false",
            panelKeyboardLine(facts)
        )
    }

    @Test
    fun adjustNames() {
        assertEquals("unspecified", panelAdjustName(0x01))
        assertEquals("pan", panelAdjustName(0x20 or 0x04))
        assertEquals("nothing", panelAdjustName(0x30))
        assertEquals("other", panelAdjustName(0x40))
    }

    @Test
    fun requestLine() {
        assertEquals(
            "keyboard requested fieldFocused=true fieldShown=false accepted=false",
            panelKeyboardRequestLine(true, false, false)
        )
    }
}

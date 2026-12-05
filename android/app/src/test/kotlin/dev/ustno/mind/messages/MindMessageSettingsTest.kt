package dev.ustno.mind.messages

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MindMessageSettingsTest {
    @Test fun knownDaysAreKept() {
        for (days in listOf(1, 3, 7, 30)) assertEquals(days, MindMessageSettings.daysFrom(days))
    }

    @Test fun unknownDaysBecomeTheDefault() {
        assertEquals(7, MindMessageSettings.daysFrom(null))
        assertEquals(7, MindMessageSettings.daysFrom(0))
        assertEquals(7, MindMessageSettings.daysFrom(5))
        assertEquals(7, MindMessageSettings.daysFrom(365))
    }

    @Test fun restrictedHintStartsAtAndroid13() {
        assertFalse(MindMessageSettings.restrictedHint(32))
        assertTrue(MindMessageSettings.restrictedHint(33))
        assertTrue(MindMessageSettings.restrictedHint(35))
    }

    @Test fun journalFileIsStable() {
        assertEquals("mind_message_journal.json", MindMessageSettings.JOURNAL_FILE)
    }
}

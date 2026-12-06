package dev.ustno.mind.tools

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MindLocationPlansTest {
    private val full = AddressParts("Lenina", "5", "Center", "Kazan", "Tatarstan", "Russia")

    @Test fun handlesOnlyWhereAmI() {
        assertTrue(MindLocationPlans.handles("where_am_i"))
        assertTrue(!MindLocationPlans.handles("open_map"))
    }

    @Test fun newestTakesTheLatestTime() {
        val old = LocationFix(1.0, 2.0, 100L)
        val fresh = LocationFix(3.0, 4.0, 900L)
        assertEquals(fresh, MindLocationPlans.newest(listOf(old, fresh, LocationFix(5.0, 6.0, 500L))))
        assertNull(MindLocationPlans.newest(emptyList()))
    }

    @Test fun addressTextListsThePartsInOrder() {
        val text = MindLocationPlans.addressText(full, 0L)!!
        assertTrue(text.startsWith("The user is near: Lenina 5, Center, Kazan, Tatarstan, Russia."))
        assertTrue(text.contains("private"))
        assertTrue(!text.contains("minutes old"))
    }

    @Test fun emptyAndRepeatedPartsAreLeftOut() {
        val parts = AddressParts("", "7", " ", "Moscow", "Moscow", "Russia")
        val text = MindLocationPlans.addressText(parts, 0L)!!
        assertTrue(text.startsWith("The user is near: 7, Moscow, Russia."))
    }

    @Test fun noPartsGiveNull() {
        assertNull(MindLocationPlans.addressText(AddressParts("", "", "", " ", "", ""), 0L))
    }

    @Test fun anOldPositionIsSaid() {
        val text = MindLocationPlans.addressText(full, 30 * 60_000L)!!
        assertTrue(text.contains("The position is about 30 minutes old."))
        assertTrue(!MindLocationPlans.addressText(full, MindLocationPlans.OLD_AFTER_MILLIS)!!.contains("minutes old"))
    }

    @Test fun theTextHasNoCoordinates() {
        val text = MindLocationPlans.addressText(full, 0L)!!
        assertTrue(!Regex("\\d+\\.\\d{3,}").containsMatchIn(text))
    }
}

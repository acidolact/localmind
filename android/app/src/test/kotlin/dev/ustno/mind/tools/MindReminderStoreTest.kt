package dev.ustno.mind.tools

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class MindReminderStoreTest {
    @Test fun emptyInputGivesEmptyList() {
        assertEquals(emptyList<Reminder>(), MindReminderStore.decode(null))
        assertEquals(emptyList<Reminder>(), MindReminderStore.decode(""))
        assertEquals("", MindReminderStore.encode(emptyList()))
    }

    @Test fun encodeAndDecodeAreInverse() {
        val list = listOf(Reminder(1L, 1000L, "Call mom"), Reminder(5L, 2000L, "Tea"))
        assertEquals(list, MindReminderStore.decode(MindReminderStore.encode(list)))
    }

    @Test fun specialCharactersSurvive() {
        val text = "a\\b\tc\nd\re \\n end\\"
        val list = listOf(Reminder(1L, 1000L, text))
        assertEquals(list, MindReminderStore.decode(MindReminderStore.encode(list)))
    }

    @Test fun brokenLinesAreSkipped() {
        val raw = "1\t10\tgood\nnonsense\nx\t10\tbad id\n2\ty\tbad time\n0\t10\tzero id\n3\t30\tfine"
        assertEquals(
            listOf(Reminder(1L, 10L, "good"), Reminder(3L, 30L, "fine")),
            MindReminderStore.decode(raw),
        )
    }

    @Test fun addGivesTheNextId() {
        val first = MindReminderStore.add(emptyList(), 100L, "a")
        assertEquals(listOf(Reminder(1L, 100L, "a")), first)
        val second = MindReminderStore.add(listOf(Reminder(7L, 1L, "x")), 200L, "b")
        assertEquals(Reminder(8L, 200L, "b"), second!!.last())
    }

    @Test fun addToFullListIsNull() {
        val full = (1..MindReminderStore.MAX_REMINDERS).map { Reminder(it.toLong(), 1L, "t") }
        assertNull(MindReminderStore.add(full, 5L, "one more"))
        assertNotNull(MindReminderStore.add(full.drop(1), 5L, "fits"))
    }

    @Test fun removeDropsOnlyThatId() {
        val list = listOf(Reminder(1L, 1L, "a"), Reminder(2L, 2L, "b"))
        assertEquals(listOf(Reminder(2L, 2L, "b")), MindReminderStore.remove(list, 1L))
        assertNull(MindReminderStore.remove(list, 9L))
    }

    @Test fun pendingKeepsOnlyTheFuture() {
        val list = listOf(Reminder(1L, 50L, "past"), Reminder(2L, 100L, "now"), Reminder(3L, 101L, "ahead"))
        assertEquals(listOf(Reminder(3L, 101L, "ahead")), MindReminderStore.pending(list, 100L))
    }
}

package dev.ustno.mind.tools

import java.time.ZoneId
import java.time.ZonedDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Mind (T64b): the summary line of reminders and notes. */
class MindToolSummariesTest {
    private val zone: ZoneId = ZoneId.of("UTC")

    private fun millis(day: Int, hour: Int, minute: Int): Long =
        ZonedDateTime.of(2026, 12, day, hour, minute, 0, 0, zone).toInstant().toEpochMilli()

    @Test fun timeLabelOfTheSameDayIsTheTimeOnly() {
        assertEquals("18:00", MindToolSummaries.timeLabel(millis(7, 18, 0), millis(7, 9, 5), zone))
    }

    @Test fun timeLabelOfAnotherDayHasTheDate() {
        assertEquals("08.12 07:05", MindToolSummaries.timeLabel(millis(8, 7, 5), millis(7, 23, 59), zone))
    }

    @Test fun timeLabelUsesTheGivenZone() {
        val plus3 = ZoneId.of("+03:00")
        assertEquals("01:00", MindToolSummaries.timeLabel(millis(7, 22, 0), millis(7, 21, 0), plus3))
    }

    @Test fun withoutReminderRemovesTheEqualOneOnly() {
        val first = Reminder(1L, 100L, "Tea")
        val second = Reminder(2L, 200L, "Call")
        assertEquals(listOf(first), MindToolSummaries.withoutReminder(listOf(first, second), second))
    }

    @Test fun withoutReminderIgnoresAReusedId() {
        val list = listOf(Reminder(2L, 300L, "Other"))
        assertNull(MindToolSummaries.withoutReminder(list, Reminder(2L, 200L, "Call")))
    }

    @Test fun withoutReminderOfAnEmptyListIsNull() {
        assertNull(MindToolSummaries.withoutReminder(emptyList(), Reminder(1L, 100L, "Tea")))
    }

    @Test fun withoutNoteRemovesTheEqualOneOnly() {
        val first = Note(1L, 100L, "Milk")
        val second = Note(2L, 200L, "Bread")
        assertEquals(listOf(second), MindToolSummaries.withoutNote(listOf(first, second), first))
    }

    @Test fun withoutNoteIgnoresAChangedNote() {
        val list = listOf(Note(1L, 100L, "Milk and eggs"))
        assertNull(MindToolSummaries.withoutNote(list, Note(1L, 100L, "Milk")))
    }
}

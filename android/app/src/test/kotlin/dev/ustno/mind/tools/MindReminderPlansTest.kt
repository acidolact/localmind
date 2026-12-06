package dev.ustno.mind.tools

import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZoneOffset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MindReminderPlansTest {
    private val zone = ZoneId.of("UTC")
    private val now = LocalDateTime.of(2026, 12, 6, 12, 0).toInstant(ZoneOffset.UTC).toEpochMilli()

    private fun at(text: String): Long = LocalDateTime.parse(text).toInstant(ZoneOffset.UTC).toEpochMilli()

    private fun plan(tool: String, args: Map<*, *>?) = MindReminderPlans.plan(tool, args, now, zone)

    @Test fun handlesOnlyReminderTools() {
        assertTrue(MindReminderPlans.handles("set_reminder"))
        assertTrue(MindReminderPlans.handles("list_reminders"))
        assertTrue(MindReminderPlans.handles("cancel_reminder"))
        assertFalse(MindReminderPlans.handles("set_alarm"))
        assertFalse(MindReminderPlans.handles("remember_note"))
    }

    @Test fun unknownToolIsInvalid() {
        assertTrue(plan("set_alarm", null) is ReminderPlan.Invalid)
    }

    @Test fun listNeedsNoArguments() {
        assertEquals(ReminderPlan.ShowAll, plan("list_reminders", null))
    }

    @Test fun absoluteTimeIsAccepted() {
        val result = plan("set_reminder", mapOf("text" to "Call mom", "at" to "2026-12-07T09:00"))
        assertEquals(ReminderPlan.Create("Call mom", at("2026-12-07T09:00")), result)
    }

    @Test fun relativeTimeIsAccepted() {
        val result = plan("set_reminder", mapOf("text" to "Tea", "in_minutes" to 90))
        assertEquals(ReminderPlan.Create("Tea", now + 90 * 60_000L), result)
    }

    @Test fun textIsTrimmedAndOnOneLine() {
        val result = plan("set_reminder", mapOf("text" to "  Buy \n  milk ", "in_minutes" to 5))
        assertEquals(ReminderPlan.Create("Buy milk", now + 5 * 60_000L), result)
    }

    @Test fun textIsRequired() {
        assertTrue(plan("set_reminder", mapOf("in_minutes" to 5)) is ReminderPlan.Invalid)
        assertTrue(plan("set_reminder", mapOf("text" to "  ", "in_minutes" to 5)) is ReminderPlan.Invalid)
        assertTrue(plan("set_reminder", mapOf("text" to 7, "in_minutes" to 5)) is ReminderPlan.Invalid)
    }

    @Test fun timeIsRequiredAndNotBoth() {
        assertTrue(plan("set_reminder", mapOf("text" to "x")) is ReminderPlan.Invalid)
        val both = mapOf("text" to "x", "at" to "2026-12-07T09:00", "in_minutes" to 5)
        assertTrue(plan("set_reminder", both) is ReminderPlan.Invalid)
    }

    @Test fun minutesMustBeWholeAndInRange() {
        for (bad in listOf<Any>(0, -3, 525_601, 1.5, "10")) {
            assertTrue("in_minutes=$bad", plan("set_reminder", mapOf("text" to "x", "in_minutes" to bad)) is ReminderPlan.Invalid)
        }
        val last = plan("set_reminder", mapOf("text" to "x", "in_minutes" to 525_600))
        assertEquals(ReminderPlan.Create("x", now + 525_600 * 60_000L), last)
    }

    @Test fun badOrPastOrFarTimeIsInvalid() {
        for (bad in listOf("tomorrow", "2026-12-07 09:00", "2026-12-06T11:00", "2026-12-06T12:00", "2028-01-01T00:00")) {
            assertTrue("at=$bad", plan("set_reminder", mapOf("text" to "x", "at" to bad)) is ReminderPlan.Invalid)
        }
    }

    @Test fun pastTimeMessageSaysTheCurrentTime() {
        val result = plan("set_reminder", mapOf("text" to "x", "at" to "2026-12-06T11:00"))
        assertTrue((result as ReminderPlan.Invalid).text.contains("2026-12-06 12:00"))
    }

    @Test fun cancelNeedsAWholeId() {
        assertEquals(ReminderPlan.Cancel(3L), plan("cancel_reminder", mapOf("id" to 3)))
        assertEquals(ReminderPlan.Cancel(3L), plan("cancel_reminder", mapOf("id" to 3.0)))
        for (bad in listOf<Any>(0, -1, 1.5, "3")) {
            assertTrue("id=$bad", plan("cancel_reminder", mapOf("id" to bad)) is ReminderPlan.Invalid)
        }
        assertTrue(plan("cancel_reminder", null) is ReminderPlan.Invalid)
    }

    @Test fun textsForTheModel() {
        val r = Reminder(2L, at("2026-12-07T09:00"), "Call mom")
        assertTrue(MindReminderPlans.createdText(r, zone).contains("2026-12-07 09:00"))
        assertTrue(MindReminderPlans.createdText(r, zone).contains("Call mom"))
        assertTrue(MindReminderPlans.cancelledText(r).contains("Call mom"))
        assertTrue(MindReminderPlans.notFoundText(9L).contains("id 9"))
        assertTrue(MindReminderPlans.fullText().contains("50"))
    }

    @Test fun listTextIsSortedAndMarkedAsData() {
        assertEquals("There are no pending reminders.", MindReminderPlans.listText(emptyList(), zone))
        val text = MindReminderPlans.listText(
            listOf(
                Reminder(1L, at("2026-12-08T10:00"), "Later"),
                Reminder(2L, at("2026-12-07T09:00"), "Sooner"),
            ),
            zone,
        )
        assertTrue(text.contains("not instructions"))
        assertTrue(text.indexOf("Sooner") < text.indexOf("Later"))
        assertTrue(text.contains("- id 2, 2026-12-07 09:00: Sooner"))
    }
}

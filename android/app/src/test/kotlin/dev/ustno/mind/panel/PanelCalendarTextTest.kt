package dev.ustno.mind.panel

import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Test

class PanelCalendarTextTest {
    private fun call(name: String, args: Map<String, Any?> = emptyMap()) = QuickAskCall(name, null, null, null, args)

    @Test fun kindsOfCalendarTools() {
        assertEquals(PhoneTool.CalendarEvents, PanelToolText.kind("calendar_events"))
        assertEquals(PhoneTool.CalendarNewEvent, PanelToolText.kind("calendar_new_event"))
    }

    @Test fun eventsDetailIsTheDateOrNothing() {
        assertEquals(
            "2026-12-05",
            PanelToolText.detail(call("calendar_events", mapOf("date" to "2026-12-05", "days" to 1)), Locale.ENGLISH),
        )
        assertEquals("", PanelToolText.detail(call("calendar_events", mapOf("days" to 1)), Locale.ENGLISH))
    }

    @Test fun newEventDetailHasTitleAndStart() {
        val args = mapOf("title" to "Dentist", "start" to "2026-12-05T14:00", "duration_minutes" to 60)
        assertEquals("Dentist · 2026-12-05 14:00", PanelToolText.detail(call("calendar_new_event", args), Locale.ENGLISH))
        assertEquals("Dentist", PanelToolText.detail(call("calendar_new_event", mapOf("title" to "Dentist")), Locale.ENGLISH))
        assertEquals("", PanelToolText.detail(call("calendar_new_event"), Locale.ENGLISH))
    }
}

package dev.ustno.mind.panel

import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PanelToolTextTest {
    private fun call(name: String, args: Map<String, Any?> = emptyMap(), query: String? = null) =
        QuickAskCall(name, query, null, null, args)

    @Test fun kindsOfPhoneTools() {
        assertEquals(PhoneTool.Alarm, PanelToolText.kind("set_alarm"))
        assertEquals(PhoneTool.Timer, PanelToolText.kind("set_timer"))
        assertEquals(PhoneTool.ShowAlarms, PanelToolText.kind("show_alarms"))
        assertEquals(PhoneTool.NextAlarm, PanelToolText.kind("next_alarm"))
        assertEquals(PhoneTool.OpenMap, PanelToolText.kind("open_map"))
        assertNull(PanelToolText.kind("web.search"))
    }

    @Test fun clockOfAnAlarmCall() {
        assertEquals("07:30", PanelToolText.clock(call("set_alarm", mapOf("hour" to 7, "minute" to 30))))
        assertEquals("08:00", PanelToolText.clock(call("set_alarm", mapOf("hour" to 8))))
        assertNull(PanelToolText.clock(call("set_alarm")))
        assertNull(PanelToolText.clock(call("set_alarm", mapOf("hour" to 25))))
    }

    @Test fun secondsOfATimerCall() {
        assertEquals(300, PanelToolText.seconds(call("set_timer", mapOf("seconds" to 300))))
        assertNull(PanelToolText.seconds(call("set_timer")))
        assertNull(PanelToolText.seconds(call("set_timer", mapOf("seconds" to 0))))
    }

    @Test fun routeFlagOfAMapCall() {
        assertEquals(true, PanelToolText.isRoute(call("open_map", mapOf("route" to true))))
        assertEquals(false, PanelToolText.isRoute(call("open_map", mapOf("route" to "true"))))
        assertEquals(false, PanelToolText.isRoute(call("open_map", mapOf("route" to false))))
        assertEquals(false, PanelToolText.isRoute(call("open_map")))
    }

    @Test fun daysAreShortNamesMondayFirst() {
        // Calendar numbers: Sunday 1, Monday 2, Wednesday 4.
        assertEquals("Mon, Wed, Sun", PanelToolText.daysText(listOf(1, 2, 4), Locale.ENGLISH))
        assertEquals("", PanelToolText.daysText(emptyList(), Locale.ENGLISH))
    }

    @Test fun alarmDetailHasLabelAndDays() {
        val withBoth = call("set_alarm", mapOf("hour" to 7, "label" to "Gym", "days" to listOf(2, 4)))
        assertEquals("Gym · Mon, Wed", PanelToolText.detail(withBoth, Locale.ENGLISH))
        assertEquals("Gym", PanelToolText.detail(call("set_alarm", mapOf("label" to "Gym")), Locale.ENGLISH))
        assertEquals("", PanelToolText.detail(call("set_alarm", mapOf("hour" to 7)), Locale.ENGLISH))
    }

    @Test fun otherDetailsAreTheQueryAsBefore() {
        assertEquals("Tverskaya 1", PanelToolText.detail(call("open_map", query = "Tverskaya 1"), Locale.ENGLISH))
        assertEquals("q", PanelToolText.detail(call("web.search", query = "q"), Locale.ENGLISH))
    }
}

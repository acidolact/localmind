package dev.ustno.mind.panel

import dev.ustno.mind.tools.MindCalendarPlans
import dev.ustno.mind.tools.MindToolPlans
import java.time.DayOfWeek
import java.time.format.TextStyle
import java.util.Locale

/** The phone tools the panel words itself for (T28). */
enum class PhoneTool { Alarm, Timer, ShowAlarms, NextAlarm, OpenMap, CalendarEvents, CalendarNewEvent }

/** Pure helpers for the wording of phone tool steps and requests, no Android classes. */
object PanelToolText {
    fun kind(name: String): PhoneTool? = when (name) {
        MindToolPlans.SET_ALARM -> PhoneTool.Alarm
        MindToolPlans.SET_TIMER -> PhoneTool.Timer
        MindToolPlans.SHOW_ALARMS -> PhoneTool.ShowAlarms
        MindToolPlans.NEXT_ALARM -> PhoneTool.NextAlarm
        MindToolPlans.OPEN_MAP -> PhoneTool.OpenMap
        MindCalendarPlans.CALENDAR_EVENTS -> PhoneTool.CalendarEvents
        MindCalendarPlans.CALENDAR_NEW_EVENT -> PhoneTool.CalendarNewEvent
        else -> null
    }

    /** `07:30` from the arguments of an alarm call; null when they have no valid time. */
    fun clock(call: QuickAskCall): String? {
        val hour = whole(call.args["hour"]) ?: return null
        val minute = whole(call.args["minute"]) ?: 0
        if (hour !in 0..23 || minute !in 0..59) return null
        return MindToolPlans.clock(hour, minute)
    }

    /** The length of a timer call in seconds; null when it has none. */
    fun seconds(call: QuickAskCall): Int? = whole(call.args["seconds"])?.takeIf { it in 1..86_400 }

    /** True when a map call asks for a route (`route` is the Boolean true), not only a place. */
    fun isRoute(call: QuickAskCall): Boolean = call.args["route"] == true

    /** Days as Calendar numbers (Sunday is 1) written in short names of [locale], Monday first, `Mon, Wed`. */
    fun daysText(calendarDays: List<Int>, locale: Locale): String =
        calendarDays
            .filter { it in 1..7 }
            .map { if (it == 1) 7 else it - 1 }
            .distinct()
            .sorted()
            .joinToString(", ") { DayOfWeek.of(it).getDisplayName(TextStyle.SHORT, locale) }

    /**
     * The second line of a request: label and days of an alarm, label of a timer; for every other call the query or
     * the address, as before.
     */
    fun detail(call: QuickAskCall, locale: Locale): String {
        val kind = kind(call.name)
        if (kind == PhoneTool.CalendarEvents) return (call.args["date"] as? String)?.trim().orEmpty()
        if (kind == PhoneTool.CalendarNewEvent) return newEventDetail(call)
        if (kind != PhoneTool.Alarm && kind != PhoneTool.Timer) return PanelAnswerLogic.detail(call)
        val label = (call.args["label"] as? String)?.trim().orEmpty()
        val days = (call.args["days"] as? List<*>)?.mapNotNull { (it as? Number)?.toInt() }.orEmpty()
        val parts = listOf(label, if (days.isEmpty()) "" else daysText(days, locale))
        return parts.filter { it.isNotEmpty() }.joinToString(" · ")
    }

    /** `Dentist · 2026-12-05 14:00`: the title and the start of a new event; an empty part is left out. */
    fun newEventDetail(call: QuickAskCall): String {
        val title = (call.args["title"] as? String)?.trim().orEmpty()
        val start = (call.args["start"] as? String)?.trim().orEmpty().replace('T', ' ')
        return listOf(title, start).filter { it.isNotEmpty() }.joinToString(" · ")
    }

    private fun whole(value: Any?): Int? {
        val number = value as? Number ?: return null
        val whole = number.toInt()
        return if (number.toDouble() == whole.toDouble()) whole else null
    }
}

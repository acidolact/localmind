package dev.ustno.mind.tools

import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * Mind (T64b): pure logic of the summary line after a reminder or a note ("Reminder set for 18:00 · Undo"). No
 * Android classes, so unit tests run on the JVM. Texts of reminders and notes are private and never go into the line.
 */
object MindToolSummaries {
    private val TIME = DateTimeFormatter.ofPattern("HH:mm", Locale.ROOT)
    private val DAY_TIME = DateTimeFormatter.ofPattern("dd.MM HH:mm", Locale.ROOT)

    /** `18:00` when [atMillis] falls on the same day as [nowMillis] in [zone], otherwise `07.12 18:00`. */
    fun timeLabel(atMillis: Long, nowMillis: Long, zone: ZoneId): String {
        val at = Instant.ofEpochMilli(atMillis).atZone(zone)
        val now = Instant.ofEpochMilli(nowMillis).atZone(zone)
        return if (at.toLocalDate() == now.toLocalDate()) TIME.format(at) else DAY_TIME.format(at)
    }

    /**
     * The list without [expected]; null when the list has no reminder equal to it (same id, time and text). A
     * reminder that already went off, was cancelled, or whose id was given to a new one is never removed by mistake.
     */
    fun withoutReminder(list: List<Reminder>, expected: Reminder): List<Reminder>? =
        if (expected in list) list.filter { it != expected } else null

    /** Mind (T64c): the flashlight state that undoes a request to set it to [on]. */
    fun torchUndoTarget(on: Boolean): Boolean = !on

    /** Mind (T64c): the volume index to put back: [before] kept inside 0..[max]. */
    fun volumeUndoIndex(before: Int, max: Int): Int = before.coerceIn(0, maxOf(max, 0))

    /** Value of `AlarmClock.ACTION_DISMISS_ALARM`. */
    const val ACTION_DISMISS_ALARM = "android.intent.action.DISMISS_ALARM"

    /** Value of `AlarmClock.EXTRA_ALARM_SEARCH_MODE`. */
    const val EXTRA_ALARM_SEARCH_MODE = "android.intent.extra.alarm.SEARCH_MODE"

    /** Value of `AlarmClock.ALARM_SEARCH_MODE_TIME`. */
    const val ALARM_SEARCH_MODE_TIME = "android.time"

    /** Value of `AlarmClock.EXTRA_IS_PM`. */
    const val EXTRA_IS_PM = "android.intent.extra.alarm.IS_PM"

    /** Mind (T64d): `07:30` for the intent of `set_alarm` [spec]; null for any other intent. */
    fun alarmTime(spec: IntentSpec): String? {
        if (spec.action != MindToolPlans.ACTION_SET_ALARM) return null
        val hour = spec.extras[MindToolPlans.EXTRA_HOUR] as? Int ?: return null
        val minute = spec.extras[MindToolPlans.EXTRA_MINUTES] as? Int ?: return null
        return MindToolPlans.clock(hour, minute)
    }

    /** Mind (T64d): the length in seconds for the intent of `set_timer` [spec]; null for any other intent. */
    fun timerSeconds(spec: IntentSpec): Int? {
        if (spec.action != MindToolPlans.ACTION_SET_TIMER) return null
        return spec.extras[MindToolPlans.EXTRA_LENGTH] as? Int
    }

    /**
     * Mind (T64d): the intent that asks the clock app to dismiss the alarm of the `set_alarm` intent [spec], searched
     * by time. Null for any other intent and for a repeating alarm (the dismissal would only skip one ring).
     */
    fun dismissAlarmIntent(spec: IntentSpec): IntentSpec? {
        if (spec.action != MindToolPlans.ACTION_SET_ALARM || spec.extras.containsKey(MindToolPlans.EXTRA_DAYS)) {
            return null
        }
        val hour = spec.extras[MindToolPlans.EXTRA_HOUR] as? Int ?: return null
        val minute = spec.extras[MindToolPlans.EXTRA_MINUTES] as? Int ?: return null
        return IntentSpec(
            ACTION_DISMISS_ALARM,
            extras = linkedMapOf<String, Any>(
                EXTRA_ALARM_SEARCH_MODE to ALARM_SEARCH_MODE_TIME,
                MindToolPlans.EXTRA_HOUR to hour,
                MindToolPlans.EXTRA_MINUTES to minute,
                EXTRA_IS_PM to (hour >= 12),
            ),
        )
    }

    /** The list without [expected]; null when the list has no note equal to it (same id, time and text). */
    fun withoutNote(list: List<Note>, expected: Note): List<Note>? =
        if (expected in list) list.filter { it != expected } else null
}

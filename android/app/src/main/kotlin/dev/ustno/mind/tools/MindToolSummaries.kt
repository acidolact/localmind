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

    /** The list without [expected]; null when the list has no note equal to it (same id, time and text). */
    fun withoutNote(list: List<Note>, expected: Note): List<Note>? =
        if (expected in list) list.filter { it != expected } else null
}

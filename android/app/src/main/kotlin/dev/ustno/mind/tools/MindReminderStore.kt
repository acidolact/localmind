package dev.ustno.mind.tools

import android.content.Context

/** One pending reminder. [atMillis] is epoch milliseconds, [id] is unique in the list and at least 1. */
data class Reminder(val id: Long, val atMillis: Long, val text: String)

/**
 * The list of pending reminders (T53a, D19): pure list operations and the text format. No Android classes here, so
 * unit tests run on the JVM (`org.json` is not available there, so the format is lines, not JSON). One line is
 * `id TAB atMillis TAB text`; in the text a backslash, a tab, a line feed and a carriage return are written as
 * `\\`, `\t`, `\n` and `\r`. A broken line is skipped. Reminder texts never go to the log.
 */
object MindReminderStore {
    /** At most this many reminders are kept. */
    const val MAX_REMINDERS = 50

    fun encode(reminders: List<Reminder>): String =
        reminders.joinToString("\n") { "${it.id}\t${it.atMillis}\t${escape(it.text)}" }

    fun decode(raw: String?): List<Reminder> {
        if (raw.isNullOrEmpty()) return emptyList()
        val result = ArrayList<Reminder>()
        for (line in raw.split("\n")) {
            val parts = line.split("\t", limit = 3)
            if (parts.size != 3) continue
            val id = parts[0].toLongOrNull() ?: continue
            val at = parts[1].toLongOrNull() ?: continue
            if (id < 1L) continue
            result.add(Reminder(id, at, unescape(parts[2])))
        }
        return result
    }

    /** The list with a new reminder at the end (its id is the highest id plus one); null when the list is full. */
    fun add(reminders: List<Reminder>, atMillis: Long, text: String): List<Reminder>? {
        if (reminders.size >= MAX_REMINDERS) return null
        val id = (reminders.maxOfOrNull { it.id } ?: 0L) + 1L
        return reminders + Reminder(id, atMillis, text)
    }

    /** The list without the reminder [id]; null when there is no such reminder. */
    fun remove(reminders: List<Reminder>, id: Long): List<Reminder>? {
        if (reminders.none { it.id == id }) return null
        return reminders.filter { it.id != id }
    }

    /** The reminders that are still ahead of [nowMillis]. */
    fun pending(reminders: List<Reminder>, nowMillis: Long): List<Reminder> =
        reminders.filter { it.atMillis > nowMillis }

    private fun escape(text: String): String = buildString {
        for (ch in text) {
            when (ch) {
                '\\' -> append("\\\\")
                '\t' -> append("\\t")
                '\n' -> append("\\n")
                '\r' -> append("\\r")
                else -> append(ch)
            }
        }
    }

    private fun unescape(text: String): String = buildString {
        var i = 0
        while (i < text.length) {
            val ch = text[i]
            if (ch == '\\' && i + 1 < text.length) {
                when (val next = text[i + 1]) {
                    '\\' -> append('\\')
                    't' -> append('\t')
                    'n' -> append('\n')
                    'r' -> append('\r')
                    else -> append(ch).append(next)
                }
                i += 2
            } else {
                append(ch)
                i += 1
            }
        }
    }
}

/** Keeps the list of [MindReminderStore] in the private `SharedPreferences` `mind_reminders` (one string). */
object MindReminderPrefs {
    private const val PREFS = "mind_reminders"
    private const val KEY = "list"

    fun load(context: Context): List<Reminder> =
        MindReminderStore.decode(
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY, null),
        )

    fun save(context: Context, reminders: List<Reminder>) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY, MindReminderStore.encode(reminders))
            .apply()
    }
}

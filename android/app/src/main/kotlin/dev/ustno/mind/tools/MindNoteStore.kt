package dev.ustno.mind.tools

import android.content.Context

/** One saved note. [createdMillis] is epoch milliseconds, [id] is unique in the list and at least 1. */
data class Note(val id: Long, val createdMillis: Long, val text: String)

/**
 * The list of notes (T53c, D19): pure list operations and the text format. No Android classes here, so unit tests
 * run on the JVM (`org.json` is not available there, so the format is lines, not JSON). One line is
 * `id TAB createdMillis TAB text`; in the text a backslash, a tab, a line feed and a carriage return are written as
 * `\\`, `\t`, `\n` and `\r`. A broken line is skipped. Note texts never go to the log.
 */
object MindNoteStore {
    /** At most this many notes are kept. */
    const val MAX_NOTES = 200

    fun encode(notes: List<Note>): String =
        notes.joinToString("\n") { "${it.id}\t${it.createdMillis}\t${escape(it.text)}" }

    fun decode(raw: String?): List<Note> {
        if (raw.isNullOrEmpty()) return emptyList()
        val result = ArrayList<Note>()
        for (line in raw.split("\n")) {
            val parts = line.split("\t", limit = 3)
            if (parts.size != 3) continue
            val id = parts[0].toLongOrNull() ?: continue
            val created = parts[1].toLongOrNull() ?: continue
            if (id < 1L) continue
            result.add(Note(id, created, unescape(parts[2])))
        }
        return result
    }

    /** The list with a new note at the end (its id is the highest id plus one); null when the list is full. */
    fun add(notes: List<Note>, createdMillis: Long, text: String): List<Note>? {
        if (notes.size >= MAX_NOTES) return null
        val id = (notes.maxOfOrNull { it.id } ?: 0L) + 1L
        return notes + Note(id, createdMillis, text)
    }

    /** The list without the note [id]; null when there is no such note. */
    fun remove(notes: List<Note>, id: Long): List<Note>? {
        if (notes.none { it.id == id }) return null
        return notes.filter { it.id != id }
    }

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

/** Keeps the list of [MindNoteStore] in the private `SharedPreferences` `mind_notes` (one string). */
object MindNotePrefs {
    private const val PREFS = "mind_notes"
    private const val KEY = "list"

    fun load(context: Context): List<Note> =
        MindNoteStore.decode(
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY, null),
        )

    fun save(context: Context, notes: List<Note>) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY, MindNoteStore.encode(notes))
            .apply()
    }
}

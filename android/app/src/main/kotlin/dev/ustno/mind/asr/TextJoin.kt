package dev.ustno.mind.asr

/** Joins texts of recognized chunks with a single space. Chunks arrive in recording order. */
object TextJoin {
    /** Appends [part] to [current]. Blank [part] changes nothing. */
    fun append(current: String, part: String): String {
        val text = part.trim()
        if (text.isEmpty()) return current
        val base = current.trimEnd()
        if (base.isEmpty()) return text
        return "$base $text"
    }

    /** Joins all parts in the given order, skipping blank ones. */
    fun join(parts: List<String>): String {
        var result = ""
        for (part in parts) {
            result = append(result, part)
        }
        return result
    }
}

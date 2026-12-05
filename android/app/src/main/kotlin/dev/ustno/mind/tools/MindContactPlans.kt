package dev.ustno.mind.tools

import java.util.Locale

/** One phone number row of the contacts table, as read from the phone. */
data class ContactRow(val id: Long, val name: String, val number: String, val type: Int)

/** A cleaned number and its kind (`mobile`, `home`, `work`, `other`). */
data class ContactNumber(val number: String, val type: String)

/** One person with every number. */
data class ContactEntry(val name: String, val numbers: List<ContactNumber>)

/** What a contact tool call turns into. */
sealed interface ContactPlan {
    /** Open the dialer with this cleaned number. */
    data class DialNumber(val number: String) : ContactPlan

    /** Look [name] up in the contacts first; then dial ([thenDial]) or only tell what was found. */
    data class ByName(val name: String, val thenDial: Boolean) : ContactPlan

    /** The arguments are wrong; [text] tells the model what to fix. */
    data class Invalid(val text: String) : ContactPlan
}

/** The result of looking a name up. */
sealed interface ContactOutcome {
    /** One number is clear: open the dialer with it. */
    data class Dial(val number: String, val who: String) : ContactOutcome

    /** Nothing to open; [text] goes to the model. [ok] is false when the action was not done. */
    data class Say(val ok: Boolean, val text: String) : ContactOutcome
}

/**
 * Pure logic of the contact tools `dial` and `find_contact`: argument checks, name matching, texts for the model.
 * No Android classes. The texts go to the model, not to the person, so they are English. Names and numbers are
 * data of the person: they are never logged here.
 */
object MindContactPlans {
    const val DIAL = "dial"
    const val FIND_CONTACT = "find_contact"

    /** Value of `Intent.ACTION_DIAL`. */
    const val ACTION_DIAL = "android.intent.action.DIAL"

    private const val MAX_NAME = 80
    private const val MAX_SHOWN = 5
    private const val MAX_NUMBERS_SHOWN = 3
    private val WHITESPACE = Regex("\\s+")
    private val NOT_WORD = Regex("[^\\p{L}\\p{N}]+")

    fun handles(tool: String): Boolean = tool == DIAL || tool == FIND_CONTACT

    fun plan(tool: String, args: Map<*, *>?): ContactPlan = when (tool) {
        DIAL -> {
            val number = cleanNumber(args?.get("number"))
            val name = textArg(args, "name")
            if (number != null) {
                ContactPlan.DialNumber(number)
            } else if (name != null) {
                ContactPlan.ByName(name, thenDial = true)
            } else {
                ContactPlan.Invalid("name or number is required: who to call. Ask the user who.")
            }
        }
        FIND_CONTACT -> {
            val name = textArg(args, "name")
            if (name == null) {
                ContactPlan.Invalid("name is required: whom to look for. Ask the user whom.")
            } else {
                ContactPlan.ByName(name, thenDial = false)
            }
        }
        else -> ContactPlan.Invalid("Unknown tool: $tool")
    }

    /**
     * A phone number as digits with an optional leading plus, 3 to 15 digits; null for anything else. Spaces,
     * dashes, dots and brackets are dropped. `*` and `#` are refused on purpose: they make service codes.
     */
    fun cleanNumber(raw: Any?): String? {
        val text = (raw as? String)?.trim() ?: return null
        if (text.any { it !in "0123456789 -().+ " }) return null
        if (text.lastIndexOf('+') > 0) return null
        val digits = text.filter { it in '0'..'9' }
        if (digits.length !in 3..15) return null
        return if (text.startsWith("+")) "+$digits" else digits
    }

    /** `mobile`, `home`, `work` or `other` from `ContactsContract.CommonDataKinds.Phone.TYPE` (2, 1, 3). */
    fun typeName(type: Int): String = when (type) {
        1 -> "home"
        2 -> "mobile"
        3 -> "work"
        else -> "other"
    }

    /** Rows of one person (same [ContactRow.id]) become one entry. Rows without a name or a valid number are dropped. */
    fun group(rows: List<ContactRow>): List<ContactEntry> {
        val byId = LinkedHashMap<Long, Pair<String, MutableList<ContactNumber>>>()
        for (row in rows) {
            val name = row.name.trim().replace(WHITESPACE, " ")
            val number = cleanNumber(row.number)
            if (name.isEmpty() || number == null) continue
            val entry = byId.getOrPut(row.id) { Pair(name, mutableListOf<ContactNumber>()) }
            if (entry.second.none { it.number == number }) {
                entry.second.add(ContactNumber(number, typeName(row.type)))
            }
        }
        return byId.values.map { ContactEntry(it.first, it.second.toList()) }
    }

    /** Lower case, `ё` as `е`, only letters and digits, single spaces. */
    fun normalize(text: String): String =
        text.lowercase(Locale.ROOT).replace('ё', 'е').replace(NOT_WORD, " ").trim()

    /**
     * The contacts that [query] names. The full name wins when it is written exactly. Else every word of the query
     * must match a word of the name: the name word starts with it, or both share a long beginning (so the Russian
     * "маме" finds "Мама").
     */
    fun find(query: String, entries: List<ContactEntry>): List<ContactEntry> {
        val queryWords = words(query)
        if (queryWords.isEmpty()) return emptyList()
        val full = normalize(query)
        val exact = entries.filter { normalize(it.name) == full }
        if (exact.isNotEmpty()) return exact
        return entries.filter { entry ->
            val nameWords = words(entry.name)
            queryWords.all { q -> nameWords.any { c -> wordMatches(q, c) } }
        }
    }

    /** What to do after the name [name] was looked up in [entries]. */
    fun outcome(name: String, thenDial: Boolean, entries: List<ContactEntry>): ContactOutcome {
        val matches = find(name, entries)
        if (matches.isEmpty()) {
            return ContactOutcome.Say(
                false,
                "No contact matches \"$name\". Ask the user for the exact name or the number.",
            )
        }
        if (!thenDial) return ContactOutcome.Say(true, "Found: " + list(matches) + ".")
        val numbers = matches.flatMap { it.numbers }.distinctBy { it.number }
        if (numbers.isEmpty()) {
            return ContactOutcome.Say(false, "\"$name\" has no phone number. Tell the user.")
        }
        if (numbers.size == 1) return ContactOutcome.Dial(numbers[0].number, matches[0].name)
        if (matches.size == 1) {
            val mobiles = numbers.filter { it.type == "mobile" }
            if (mobiles.size == 1) return ContactOutcome.Dial(mobiles[0].number, matches[0].name)
            return ContactOutcome.Say(
                false,
                matches[0].name + " has several numbers: " + describeNumbers(matches[0]) +
                    ". Ask the user which one, then call dial with that number.",
            )
        }
        return ContactOutcome.Say(
            false,
            "Several contacts match \"$name\": " + list(matches) +
                ". Ask the user which one, then call dial with that number.",
        )
    }

    /** The dialer with [number]; [who] is the contact name when it came from the contacts. */
    fun dialLaunch(number: String, who: String?): ToolPlan.Launch = ToolPlan.Launch(
        intents = listOf(IntentSpec(ACTION_DIAL, "tel:$number")),
        okText = "The dialer is open with " + (if (who != null) "$who, " else "") + number +
            ". The user presses Call themselves. Tell the user.",
        noAppText = "No phone app was found on this phone. Tell the user.",
        leavesPanel = true,
    )

    private fun words(text: String): List<String> = normalize(text).split(' ').filter { it.isNotEmpty() }

    private fun wordMatches(query: String, word: String): Boolean {
        if (word.startsWith(query)) return true
        var common = 0
        while (common < query.length && common < word.length && query[common] == word[common]) common++
        return common >= maxOf(3, minOf(query.length, word.length) - 2)
    }

    private fun list(matches: List<ContactEntry>): String {
        val shown = matches.take(MAX_SHOWN).joinToString("; ") { it.name + ": " + describeNumbers(it) }
        val more = matches.size - MAX_SHOWN
        return if (more > 0) "$shown (and $more more)" else shown
    }

    private fun describeNumbers(entry: ContactEntry): String =
        entry.numbers.take(MAX_NUMBERS_SHOWN).joinToString(", ") { it.number + " (" + it.type + ")" }

    /** Trimmed text on one line, at most [MAX_NAME] characters; null when empty or not text. */
    private fun textArg(args: Map<*, *>?, key: String): String? {
        val raw = args?.get(key) as? String ?: return null
        return raw.trim().replace(WHITESPACE, " ").take(MAX_NAME).ifEmpty { null }
    }
}

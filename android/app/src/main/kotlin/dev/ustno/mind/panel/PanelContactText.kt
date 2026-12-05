package dev.ustno.mind.panel

import dev.ustno.mind.tools.MindContactPlans

/** The contact tools the panel words itself for (T30). */
enum class ContactTool { Dial, Find }

/** Pure helpers for the wording of contact tool steps and requests, no Android classes. */
object PanelContactText {
    fun kind(name: String): ContactTool? = when (name) {
        MindContactPlans.DIAL -> ContactTool.Dial
        MindContactPlans.FIND_CONTACT -> ContactTool.Find
        else -> null
    }

    /** `Anna (+79991234567)`, or the name or the number alone; null when the call has neither. */
    fun target(call: QuickAskCall): String? {
        val name = (call.args["name"] as? String)?.trim().orEmpty()
        val number = (call.args["number"] as? String)?.trim().orEmpty()
        return when {
            name.isNotEmpty() && number.isNotEmpty() -> "$name ($number)"
            name.isNotEmpty() -> name
            number.isNotEmpty() -> number
            else -> null
        }
    }
}

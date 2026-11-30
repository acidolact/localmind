package dev.ustno.mind.assist

import android.text.InputType
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs

/**
 * The diagnostic report. It lives as long as the process, so it survives a hidden
 * panel. It holds facts only: never screen text, addresses or field values.
 */
object MindReport {
    private const val MAX_LINES = 400
    private val lines = ArrayDeque<String>()
    private var shows = 0

    fun nextShow(): Int = ++shows

    fun add(line: String) {
        val time = SimpleDateFormat("HH:mm:ss.SSS", Locale.US).format(Date())
        lines.addLast("$time $line")
        if (lines.size > MAX_LINES) lines.removeFirst()
    }

    fun text(header: List<String>): String = (header + lines).joinToString("\n")
}

private val IDENTIFIER = Regex("[A-Za-z0-9_.-]{1,64}")

/** An invocation argument. Of all strings only identifier-like ones are shown. */
fun mindDescribe(value: Any?): String = when (value) {
    null, is Boolean, is Number -> value.toString()
    is CharSequence -> if (IDENTIFIER.matches(value)) "$value" else "text(len=${value.length})"
    else -> "${value?.javaClass?.simpleName}"
}

/** What the report needs to know about one view of an assist structure. */
class MindNode(
    val textLength: Int, val inputType: Int,
    val selectionStart: Int, val selectionEnd: Int, val blocked: Boolean
)

private val PASSWORD_TYPES = setOf(
    InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD,
    InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD,
    InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD,
    InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_VARIATION_PASSWORD
)

/** Counts over a screen. The text and selection of password fields are left out. */
class MindScreenTotals {
    var nodes = 0
    var textChars = 0
    var passwordFields = 0
    var selectionChars = 0
    var blocked = false

    fun add(node: MindNode) {
        nodes++
        if (node.blocked) blocked = true
        val kind = node.inputType and (InputType.TYPE_MASK_CLASS or InputType.TYPE_MASK_VARIATION)
        if (kind in PASSWORD_TYPES) {
            passwordFields++
            return
        }
        textChars += node.textLength
        if (node.selectionStart >= 0 && node.selectionEnd >= 0) {
            selectionChars += abs(node.selectionEnd - node.selectionStart)
        }
    }

    override fun toString(): String =
        "nodes=$nodes textChars=$textChars passwordFields=$passwordFields " +
            "selection=${selectionChars > 0} selectionChars=$selectionChars blocked=$blocked"
}

/** Walks a view tree without recursion, however deep it is. */
fun <T> mindScreenTotals(
    roots: List<T>, children: (T) -> List<T>, facts: (T) -> MindNode
): MindScreenTotals {
    val totals = MindScreenTotals()
    val left = ArrayDeque(roots)
    while (left.isNotEmpty()) {
        val node = left.removeLast()
        totals.add(facts(node))
        left.addAll(children(node))
    }
    return totals
}

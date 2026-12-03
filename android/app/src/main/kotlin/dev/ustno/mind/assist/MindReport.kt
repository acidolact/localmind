package dev.ustno.mind.assist

import android.content.Context
import android.text.InputType
import java.io.File
import java.io.IOException
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs

/**
 * The diagnostic report. It holds facts only: never screen text, addresses or field values.
 * After [init] every line is also appended to a file in the app folder, so the lines of a process that died
 * (a crash while the panel was shown) can be read after the next start.
 */
object MindReport {
    private const val MAX_LINES = 400
    private const val FILE_NAME = "mind-report.log"

    /** When the file is longer than this, it is written again from the lines in memory. */
    private const val REWRITE_BYTES = 64L * 1024L
    private val lines = ArrayDeque<String>()
    private var shows = 0
    private var file: File? = null
    private var hooked = false

    @Synchronized
    fun nextShow(): Int = ++shows

    /**
     * Starts the file: reads the lines of earlier processes, writes a start marker, reads the reasons why
     * earlier processes ended, and hooks crashes of this process into the report. Safe to call many times.
     */
    @Synchronized
    fun init(context: Context) {
        if (file != null) return
        val app = context.applicationContext
        attach(File(app.filesDir, FILE_NAME), "process ${android.os.Process.myPid()} started")
        for (line in mindExitLines(app).asReversed()) {
            if (lines.none { it.endsWith(line) }) add(line)
        }
        if (!hooked) {
            hooked = true
            hookCrashes()
        }
    }

    /** Uses [target] as the report file. The lines already in memory stay, after the marker [marker]. */
    @Synchronized
    internal fun attach(target: File, marker: String) {
        val early = lines.toList()
        lines.clear()
        file = target
        try {
            if (target.isFile) target.readLines().takeLast(MAX_LINES).forEach { lines.addLast(it) }
        } catch (e: IOException) {
            // The file cannot be read: the report starts again from this process.
        }
        lines.addLast(stamp(marker))
        early.forEach { lines.addLast(it) }
        while (lines.size > MAX_LINES) lines.removeFirst()
        rewrite()
    }

    /** Forgets everything in memory and the file. For tests only. */
    @Synchronized
    internal fun clearMemory() {
        lines.clear()
        shows = 0
        file = null
    }

    @Synchronized
    fun add(line: String) {
        val entry = stamp(line)
        lines.addLast(entry)
        if (lines.size > MAX_LINES) lines.removeFirst()
        save(entry)
    }

    /** Writes a failure: the place, the exception type and the code position, never the message. */
    fun addFailure(place: String, error: Throwable) = add(mindFailureLine(place, error))

    @Synchronized
    fun text(header: List<String>): String = (header + lines).joinToString("\n")

    private fun stamp(line: String): String =
        SimpleDateFormat("HH:mm:ss.SSS", Locale.US).format(Date()) + " " + line.replace('\n', ' ')

    private fun save(entry: String) {
        val target = file ?: return
        if (target.length() > REWRITE_BYTES) {
            rewrite()
            return
        }
        try {
            target.appendText(entry + "\n")
        } catch (e: IOException) {
            // A full disk must not stop the app: the report stays in memory.
        }
    }

    private fun rewrite() {
        val target = file ?: return
        try {
            target.writeText(lines.joinToString("\n", postfix = "\n"))
        } catch (e: IOException) {
            // A full disk must not stop the app: the report stays in memory.
        }
    }

    /** A crash of any thread of this process goes to the report first, then to the handler that was there. */
    private fun hookCrashes() {
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            try {
                addFailure("uncaught in thread ${thread.name}", error)
            } catch (_: Throwable) {
                // The report must never hide the crash itself.
            }
            previous?.uncaughtException(thread, error)
        }
    }
}

/** One report line for a failure: where, the exception type, the first code position of ours and of all. */
fun mindFailureLine(place: String, error: Throwable): String {
    val frames = error.stackTrace
    val first = frames.firstOrNull()?.let { "${it.className}.${it.methodName}:${it.lineNumber}" } ?: "unknown"
    val ours = frames.firstOrNull {
        it.className.startsWith("dev.ustno.mind") || it.className.startsWith("pro.momin.localmind")
    }?.let { " ours=${it.className}.${it.methodName}:${it.lineNumber}" } ?: ""
    val cause = error.cause?.let { " cause=${it.javaClass.name}" } ?: ""
    return "FAILURE place=$place type=${error.javaClass.name} at=$first$ours$cause"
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

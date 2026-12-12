package dev.ustno.mind.panel

/**
 * Mind (T64a): undoes one command (a reminder, a note, the volume...). T64b-d give the real actions; this is only
 * the shape. The panel calls [undo] on the main thread; the action calls [onDone] once, on the main thread:
 * true when the undo worked, false when it did not. It must not log what it undoes.
 */
fun interface UndoAction {
    fun undo(onDone: (Boolean) -> Unit)
}

/** Mind (T64a): the undo of a summary line: [Ready] not pressed, [Running] pressed, [Done] worked, [Failed] did not. */
enum class UndoStep { Ready, Running, Done, Failed }

/**
 * Mind (T64a): the line shown after a command with no text answer ("Alarm set for 07:30 · Undo").
 * [text] is already worded for the person (private: never log it). [undo] is null when the command cannot be undone.
 * [held] is true after a touch of the panel or the undo: the panel then does not close by itself.
 */
data class SummaryLine(
    val text: String,
    val undo: UndoAction?,
    val step: UndoStep = UndoStep.Ready,
    val held: Boolean = false,
    // Mind (T64e): the "Close the panel after an action" switch when the line was shown; off: no auto close.
    val autoClose: Boolean = true,
)

/** Backend: the command of question [id] ran; [text] is its summary, [undo] its undo or null. */
data class SummaryShown(val id: Int, val text: String, val undo: UndoAction?) : PanelEvent

/** The "Undo" button of the summary line. */
object UndoPressed : PanelEvent

/** The undo of question [id] ended: [ok] true when it worked. */
data class UndoFinished(val id: Int, val ok: Boolean) : PanelEvent

/** A finger went down on the body of the panel: the panel stays open. */
object SummaryTouched : PanelEvent

/** The wait after the summary of question [id] is over: the panel may close. */
data class SummaryExpired(val id: Int) : PanelEvent

/** Run [action]; report the result with [UndoFinished] carrying [id]. */
data class RunUndo(val id: Int, val action: UndoAction) : PanelEffect

/** Decisions about the summary line with no Android classes, so unit tests can run them. */
object PanelSummaryLogic {
    /** How long the summary hangs before the panel closes. */
    const val CLOSE_MS = 2500L

    /** Mind (T64e): where the settings screen keeps the switch: the Flutter preferences file and its key. */
    const val AUTO_CLOSE_PREFS = "FlutterSharedPreferences"
    const val AUTO_CLOSE_KEY = "flutter.mindPanelAutoClose"

    /** The line is drawn while a question is answered or has just been answered. */
    fun visible(state: PanelState): Boolean =
        state.summary != null && (state.phase == Phase.Sending || state.phase == Phase.Answer)

    /** The "Undo" button is drawn: there is an action and it has not worked or failed yet. */
    fun undoShown(line: SummaryLine): Boolean =
        line.undo != null && (line.step == UndoStep.Ready || line.step == UndoStep.Running)

    /** The "Undo" button can be pressed: not pressed before. */
    fun undoEnabled(line: SummaryLine): Boolean = line.undo != null && line.step == UndoStep.Ready

    /**
     * The panel may close by itself: there is a summary nobody touched, the answer has no text, nothing is read
     * aloud and the answer does not go on in the chat. An answer with text never closes the panel.
     */
    fun closeDue(state: PanelState): Boolean {
        val line = state.summary ?: return false
        // Mind (T64e): the switch off means the panel never closes by itself.
        return line.autoClose && state.phase == Phase.Answer && !line.held && state.answer.isBlank() &&
            !state.speaking && !state.inChat
    }
}

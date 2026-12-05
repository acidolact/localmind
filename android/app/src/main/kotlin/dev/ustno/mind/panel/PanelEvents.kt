package dev.ustno.mind.panel

/** Everything that can happen to the panel. Sent to [PanelController.handle]. */
sealed interface PanelEvent {
    /** The system asked to show the panel. [wasVisible]: it was on screen already. [fromCamera]: coming back from the camera. */
    data class Show(val wasVisible: Boolean, val env: Env, val fromCamera: Boolean) : PanelEvent

    /** The panel left the screen. [forCamera]: only to let the camera open, keep everything. */
    data class Hide(val forCamera: Boolean) : PanelEvent

    /** Lock state, microphone permission or model changed. */
    data class EnvChanged(val env: Env) : PanelEvent

    /** The "Send" button. */
    object Send : PanelEvent

    /** The "Text" button. */
    object EditText : PanelEvent

    /** The "Add more" button. */
    object AppendMore : PanelEvent

    /** Finger down on the main button. */
    object MainDown : PanelEvent

    /** Finger up on the main button, [heldMs] after [MainDown]. */
    data class MainUp(val heldMs: Long) : PanelEvent

    /** The cross, a touch outside the panel, Back. */
    object Cancel : PanelEvent

    /** "Open in chat". */
    object OpenChat : PanelEvent

    /** "New dialog": wipe the feed, the next question starts a new conversation. */
    object NewDialog : PanelEvent

    /** The user changed the text in the edit field. */
    data class TextEdited(val text: String) : PanelEvent

    /** Dictation: full text of the current recording so far. */
    data class RecordingText(val text: String) : PanelEvent

    /** Dictation: the final text after stop. */
    data class RecordingFinished(val text: String) : PanelEvent

    /** Dictation: a [dev.ustno.mind.asr.DictationError] code. */
    data class RecordingError(val code: String) : PanelEvent

    /** Backend: the answer to question [id], full text so far. */
    data class AnswerPart(val id: Int, val text: String) : PanelEvent

    /** Backend: the answer to question [id] is complete. */
    data class AnswerDone(val id: Int, val text: String) : PanelEvent

    /** Backend: question [id] failed. */
    data class AnswerFailed(val id: Int, val code: String) : PanelEvent

    /** Model download: what to show in [Phase.NeedsModel]. Ignored in other phases. */
    data class DownloadChanged(val download: DownloadUi, val percent: Int) : PanelEvent

    /** The "Copy" button under the answer. */
    object CopyAnswer : PanelEvent

    /** Backend: tool step, sources and pending request of question [id]. */
    data class AnswerFrame(
        val id: Int,
        val tool: QuickAskCall?,
        val sources: List<QuickAskSource>,
        val approval: QuickAskCall?,
    ) : PanelEvent

    /** Backend: the answer to question [id] goes on in the chat screen. */
    data class AnswerElsewhere(val id: Int) : PanelEvent

    /** Backend: the answer to question [id] was stopped; [text] is what was written. */
    data class AnswerStopped(val id: Int, val text: String) : PanelEvent

    /** The "Yes" or "No" of the request card. */
    data class Approve(val ok: Boolean) : PanelEvent

    // Mind: the "Edit" button of a `reply_message` card: the reply goes into the edit field (T32e2).
    object EditReply : PanelEvent

    /** The "Read aloud" button under the answer. */
    object Speak : PanelEvent

    /** Backend: the reading of the answer to question [id] started ([on]) or ended. */
    data class SpeechChanged(val id: Int, val on: Boolean) : PanelEvent

    /** A touch on the label [id]. */
    data class ToggleChip(val id: String) : PanelEvent

    /** Backend: the search switch. [ready]: search is set up (the label may be touched); [on]: the switch value. */
    data class SearchInfoChanged(val ready: Boolean, val on: Boolean) : PanelEvent
}

/** What the outside world must do, in the given order. */
sealed interface PanelEffect {
    object StartRecording : PanelEffect

    /** Stop recording and report the final text with [PanelEvent.RecordingFinished]. */
    object StopRecording : PanelEffect

    /** Stop recording and drop the sound and the text. */
    object CancelRecording : PanelEffect
    object Vibrate : PanelEffect

    // Mind: a short pattern for [kind] (T43b).
    data class Buzz(val kind: BuzzKind) : PanelEffect
    object Prewarm : PanelEffect
    object ShowKeyboard : PanelEffect
    object HideKeyboard : PanelEffect

    /** Close the panel (`hide()`). */
    object Hide : PanelEffect
    data class Ask(val question: Question) : PanelEffect
    object StopBackend : PanelEffect
    object OpenInChat : PanelEffect

    /** Open the screen that asks for the microphone permission. */
    object RequestMic : PanelEffect

    /** Start the model download. */
    object StartDownload : PanelEffect

    /** Put [text] (the answer) on the clipboard. */
    data class CopyAnswer(val text: String) : PanelEffect

    /** Pass the person's yes or no to [PanelBackend.approve]. */
    data class Approve(val ok: Boolean) : PanelEffect

    // Mind: yes to the reply card with the person's own text (T32e2). [text] is private: never log it.
    data class ApproveEdited(val text: String) : PanelEffect

    /** Read the answer aloud ([PanelBackend.speak]). */
    object SpeakAnswer : PanelEffect

    /** Stop the reading ([PanelBackend.stopSpeaking]). */
    object StopSpeaking : PanelEffect

    /** The label [id] was switched to [selected]. */
    data class ChipChanged(val id: String, val selected: Boolean) : PanelEffect
}

/** Which vibration pattern [PanelEffect.Buzz] asks for. */
enum class BuzzKind { SEND, CONFIRM, ERROR }

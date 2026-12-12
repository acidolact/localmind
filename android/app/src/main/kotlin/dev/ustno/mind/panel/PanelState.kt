package dev.ustno.mind.panel

/** Where the panel is. [Idle] is the cleared state of a hidden panel. */
enum class Phase { Idle, Locked, NeedsMic, NeedsModel, Recording, Finishing, Editing, Sending, Answer, Error }

/** Model download shown in [Phase.NeedsModel]. [None] is "nothing started or shown". */
enum class DownloadUi { None, Running, WaitingNetwork, Installing, Failed, NoStorage }

/**
 * A label under the text. The label with the id [SEARCH] is the web search switch: its [label] is empty, the view
 * writes the text; it keeps [selected] between questions.
 */
data class Chip(
    val id: String,
    val label: String,
    val selected: Boolean,
    val enabled: Boolean,
    /** Only for the label [SCREEN]: what it can offer now (the view writes the text). Null for other labels. */
    val screen: ScreenInfo? = null,
) {
    companion object {
        const val SEARCH = "search"

        /** The "Screen" label: off at every call of the panel, never remembered. */
        const val SCREEN = "screen"

        /** The "Screenshot" label: exists only while a screenshot is held; off at every call, never remembered. */
        const val SHOT = "shot"
    }
}

/** Something attached to the question (a photo). Nothing creates attachments yet. */
data class Attachment(val id: String, val label: String)

/** What the system says right now. [canRecord] is true only when the panel may listen. */
// Mind (T64e): autoClose is the "Close the panel after an action" switch of the settings.
data class Env(
    val locked: Boolean,
    val micGranted: Boolean,
    val modelReady: Boolean,
    val autoClose: Boolean = true,
) {
    fun canRecord(): Boolean = !locked && micGranted && modelReady
}

/** What goes to [PanelBackend.ask]. Only chips that are selected and enabled are listed. */
data class Question(
    val id: Int,
    val text: String,
    val chipIds: List<String>,
    val attachmentIds: List<String>,
    /** The person pressed "New dialog": this question starts a new conversation at the model. */
    val newConversation: Boolean = false,
)

/** One finished exchange of the dialog, shown in the feed above the current question. */
data class Turn(val question: String, val answer: String, val sources: List<QuickAskSource>)

/**
 * Everything the view draws. [base], [sendWhenDone] and [holdFrom] are the controller's own bookkeeping:
 * the view must not read them.
 */
data class PanelState(
    val phase: Phase = Phase.Idle,
    /** The question text: what was heard (and typed) so far. */
    val text: String = "",
    /** The answer so far (full text, not a delta). */
    val answer: String = "",
    /** A [dev.ustno.mind.asr.DictationError] code or a backend code, only in [Phase.Error]. */
    val errorCode: String = "",
    val chips: List<Chip> = emptyList(),
    val attachments: List<Attachment> = emptyList(),
    /** Number of the last question sent. Answers with another number are stale and are ignored. */
    val questionId: Int = 0,
    val base: String = "",
    val sendWhenDone: Boolean = false,
    val holdFrom: Phase? = null,
    /** Model download, read only in [Phase.NeedsModel]. */
    val download: DownloadUi = DownloadUi.None,
    /** Percent 0..100 of [download]. */
    val downloadPercent: Int = 0,
    /** The answer was copied: the "Copy" button says "Copied". */
    val copied: Boolean = false,
    /** The last tool step of the answer ("Searching: …"). Null when there is none. */
    val tool: QuickAskCall? = null,
    /** Sources of the answer, newest frame wins. */
    val sources: List<QuickAskSource> = emptyList(),
    /** A request the person must answer with yes or no, only in [Phase.Sending]. */
    val approval: QuickAskCall? = null,
    /** The person switched the chat in the app: the answer goes on there. */
    val inChat: Boolean = false,
    /** The answer is being read aloud. */
    val speaking: Boolean = false,
    // Mind: "Read aloud" is a switch (T39): while on, every finished answer is read. Reset when the panel closes.
    val speakMode: Boolean = false,
    /** Earlier questions and answers of this dialog, oldest first. The current question is not in it. */
    val history: List<Turn> = emptyList(),
    /** "New dialog" was pressed and no answer has come yet. The controller's own bookkeeping. */
    val newDialog: Boolean = false,
    /** The answer failed (not the speech): "Try again" sends [text] again. The controller's own bookkeeping. */
    val retry: Boolean = false,
    // Mind: not null while the edit field holds the draft of a reply (T32e2); it keeps the question text. Private.
    val replyOf: String? = null,
    // Mind (T13c-b4): the person allowed the screenshot (kept for good in the preferences). The controller's own bookkeeping.
    val shotConsent: Boolean = false,
    // Mind (T13c-b4): the "Screenshot" label shows the question "Allow?" and waits for a second touch. The view draws it.
    val shotAsk: Boolean = false,
    // Mind (T64a): the line after a command with no text answer ("Alarm set · Undo"). Null when there is none.
    val summary: SummaryLine? = null,
)

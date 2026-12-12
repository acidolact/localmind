package dev.ustno.mind.panel

import dev.ustno.mind.asr.DictationError

/** The one message line of the body. The view maps each value to a string resource. */
enum class BodyMessage {
    None, Recognizing, Waiting, Locked, NeedsMic, NeedsModel, ErrorLoad, ErrorRecognition, ErrorGeneric,
    ErrorNoModel, ErrorNotReady, ErrorNotSent, ErrorChat, ErrorInternal, ErrorMicBusy, ErrorMicSilenced,
    ErrorServerDown, // Mind (T63c)
    NoticeLimit, NoticeNothingHeard,
    DownloadRunning, DownloadWaiting, DownloadInstalling, DownloadFailed, DownloadNoStorage
}

/** What the body shows in one phase. */
data class BodyPlan(
    /** The text heard so far (or "Speak…"). */
    val heard: Boolean,
    /** The edit field. */
    val edit: Boolean,
    /** The wave and the timer. */
    val wave: Boolean,
    /** The question in a card (after sending). */
    val question: Boolean,
    /** The answer text. */
    val answer: Boolean,
    /** The row of labels. */
    val chips: Boolean,
    val message: BodyMessage,
    /** The download bar (model download, [Phase.NeedsModel]). */
    val progress: Boolean = false,
    /** The "Cancel download" button. */
    val cancel: Boolean = false,
    /** The "Copy" button under the answer. */
    val copyAnswer: Boolean = false,
)

/** Decisions of the body with no Android classes, so unit tests can run them. */
object PanelBodyLogic {
    const val BARS = 22
    const val MIN_SCALE = 0.12f

    /** Mind (T42b): in [Phase.Editing] the code in `errorCode` says why the recording ended: nothing was heard. */
    const val NOTHING_HEARD = "nothing_heard"

    /** Mind (T42b): the line above the field after a recording that stopped at the limit or heard nothing. */
    fun noticeMessage(code: String): BodyMessage = when (code) {
        DictationError.LIMIT_REACHED -> BodyMessage.NoticeLimit
        NOTHING_HEARD -> BodyMessage.NoticeNothingHeard
        else -> BodyMessage.None
    }

    fun planFor(
        phase: Phase,
        errorCode: String,
        hasAnswer: Boolean,
        download: DownloadUi = DownloadUi.None,
    ): BodyPlan = when (phase) {
        Phase.Idle -> BodyPlan(false, false, false, false, false, false, BodyMessage.None)
        Phase.Locked -> BodyPlan(false, false, false, false, false, false, BodyMessage.Locked)
        Phase.NeedsMic -> BodyPlan(false, false, false, false, false, false, BodyMessage.NeedsMic)
        Phase.NeedsModel -> BodyPlan(
            false, false, false, false, false, false, downloadMessage(download),
            progress = isDownloading(download), cancel = isDownloading(download),
        )
        Phase.Recording -> BodyPlan(true, false, true, false, false, true, BodyMessage.None)
        // Mind: "Recognizing…" is on the disabled main button only (T42b).
        Phase.Finishing -> BodyPlan(true, false, false, false, false, true, BodyMessage.None)
        Phase.Editing -> BodyPlan(false, true, false, false, false, true, noticeMessage(errorCode))
        Phase.Sending -> BodyPlan(
            false, false, false, true, hasAnswer, false,
            if (hasAnswer) BodyMessage.None else BodyMessage.Waiting,
        )
        Phase.Answer -> BodyPlan(false, false, false, true, true, false, BodyMessage.None, copyAnswer = hasAnswer)
        Phase.Error -> BodyPlan(false, false, false, true, false, false, errorMessage(errorCode))
    }

    /** The moving bar under "Waiting for the answer…"; off when the user removed animations. */
    fun waitingBar(message: BodyMessage, reducedMotion: Boolean): Boolean =
        message == BodyMessage.Waiting && !reducedMotion

    /** Running or waiting for the network: the download can be cancelled. */
    fun isDownloading(download: DownloadUi): Boolean =
        download == DownloadUi.Running || download == DownloadUi.WaitingNetwork

    /** The main button is off while the model downloads or installs (a second tap would do nothing). */
    fun downloadBusy(phase: Phase, download: DownloadUi): Boolean =
        phase == Phase.NeedsModel && (isDownloading(download) || download == DownloadUi.Installing)

    fun downloadMessage(download: DownloadUi): BodyMessage = when (download) {
        DownloadUi.None -> BodyMessage.NeedsModel
        DownloadUi.Running -> BodyMessage.DownloadRunning
        DownloadUi.WaitingNetwork -> BodyMessage.DownloadWaiting
        DownloadUi.Installing -> BodyMessage.DownloadInstalling
        DownloadUi.Failed -> BodyMessage.DownloadFailed
        DownloadUi.NoStorage -> BodyMessage.DownloadNoStorage
    }

    /** True when the string of this message has a `%1$d` for the percent. */
    fun hasPercent(kind: BodyMessage): Boolean =
        kind == BodyMessage.DownloadRunning || kind == BodyMessage.DownloadWaiting

    /** Percent for the text: steps of 5, so a screen reader does not read every second. */
    fun shownPercent(percent: Int): Int = percent.coerceIn(0, 100) / 5 * 5

    // Mind: an unavailable "Screen" label is hidden; the search switch lives in the header, not in this row (T45c2).
    fun visibleChips(chips: List<Chip>): List<Chip> =
        chips.filter { it.id != Chip.SEARCH && (it.id != Chip.SCREEN || it.enabled) }

    /** Mind (T45c2): the search switch for the header, or null while the state has none. */
    fun searchChip(chips: List<Chip>): Chip? = chips.firstOrNull { it.id == Chip.SEARCH }

    fun isError(kind: BodyMessage): Boolean = kind == BodyMessage.ErrorLoad ||
        kind == BodyMessage.ErrorRecognition ||
        kind == BodyMessage.ErrorGeneric ||
        kind == BodyMessage.ErrorNoModel ||
        kind == BodyMessage.ErrorNotReady ||
        kind == BodyMessage.ErrorNotSent ||
        kind == BodyMessage.ErrorChat ||
        kind == BodyMessage.ErrorInternal ||
        kind == BodyMessage.ErrorServerDown ||
        kind == BodyMessage.ErrorMicBusy ||
        kind == BodyMessage.ErrorMicSilenced ||
        kind == BodyMessage.DownloadFailed ||
        kind == BodyMessage.DownloadNoStorage

    fun errorMessage(code: String): BodyMessage = when (code) {
        DictationError.MODEL_LOAD_FAILED -> BodyMessage.ErrorLoad
        DictationError.RECOGNITION_FAILED -> BodyMessage.ErrorRecognition
        DictationError.MIC_BUSY -> BodyMessage.ErrorMicBusy
        DictationError.MIC_SILENCED -> BodyMessage.ErrorMicSilenced
        AskError.NO_MODEL -> BodyMessage.ErrorNoModel
        AskError.NOT_READY -> BodyMessage.ErrorNotReady
        AskError.NOT_SENT -> BodyMessage.ErrorNotSent
        AskError.CHAT -> BodyMessage.ErrorChat
        AskError.INTERNAL -> BodyMessage.ErrorInternal
        AskError.SERVER_UNREACHABLE -> BodyMessage.ErrorServerDown // Mind (T63c)
        else -> BodyMessage.ErrorGeneric
    }

    /** Height of a wave bar as a share of its full height, from an input level 0..1. */
    fun barScale(level: Float): Float {
        val clean = if (level.isNaN()) 0f else level.coerceIn(0f, 1f)
        return MIN_SCALE + (1f - MIN_SCALE) * clean
    }

    /** Moves every level one place to the left and puts [level] last. Changes [levels] itself. */
    fun pushLevel(levels: FloatArray, level: Float) {
        if (levels.isEmpty()) return
        System.arraycopy(levels, 1, levels, 0, levels.size - 1)
        levels[levels.size - 1] = if (level.isNaN()) 0f else level.coerceIn(0f, 1f)
    }

    /** Whole seconds between two readings of the same clock, never negative. */
    fun elapsedSeconds(startMs: Long, nowMs: Long): Int = (maxOf(0L, nowMs - startMs) / 1000L).toInt()

    /** `m:ss`. */
    fun clock(seconds: Int): String {
        val total = maxOf(0, seconds)
        return "${total / 60}:${(total % 60).toString().padStart(2, '0')}"
    }
}

/** Failure codes of the answer (`lib/mind/quick_ask_controller.dart`), as they arrive in [PanelEvent.AnswerFailed]. */
object AskError {
    const val NO_MODEL = "no_model"
    const val NOT_READY = "not_ready"
    const val NOT_SENT = "not_sent"
    const val CHAT = "chat"
    const val INTERNAL = "internal"

    /** Mind (T63c): the server did not answer the quick ping (`server_unreachable` in `quick_ask_controller.dart`). */
    const val SERVER_UNREACHABLE = "server_unreachable"
}

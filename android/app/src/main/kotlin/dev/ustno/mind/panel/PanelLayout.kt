package dev.ustno.mind.panel

/** What the main button says. The view maps each value to a string resource. */
enum class MainLabel { Send, AskAgain, TryAgain, Stop, Recognizing, AllowMic, DownloadModel, Unlock, OpenMind, Yes }

/** What the button right of the main one does. */
// Mind: [No] and [CancelReply] answer a request of the card (T43a).
enum class SideButton { Hidden, Text, AddMore, No, CancelReply, Settings }

/** The request the person must answer: none, a plain yes or no, or the reply to a message ("Send" / "Cancel"). */
enum class ApprovalKind { None, Yes, Reply }

/** The bottom row for one phase. [recording] paints the main button in the recording colour. */
data class Bottom(
    val main: MainLabel,
    val mainEnabled: Boolean,
    val recording: Boolean,
    val side: SideButton,
)

/** Sizes and the phase-to-buttons table, no Android classes, so unit tests can run them. */
object PanelLayout {
    /** Same value as `ViewGroup.LayoutParams.MATCH_PARENT`. */
    const val MATCH = -1
    const val WIDE_FROM_DP = 600
    const val WIDE_CARD_DP = 560
    const val MAX_HEIGHT_PERCENT = 82

    /** Card width in pixels, or [MATCH] on a narrow screen (full width). */
    fun cardWidthPx(containerWidthPx: Int, density: Float): Int {
        if (containerWidthPx < WIDE_FROM_DP * density) return MATCH
        return minOf((WIDE_CARD_DP * density).toInt(), containerWidthPx)
    }

    fun maxCardHeightPx(containerHeightPx: Int): Int = containerHeightPx * MAX_HEIGHT_PERCENT / 100

    /** Mind (T45b): the main button is not drawn while the phone is locked; the body says why. */
    fun mainShown(phase: Phase): Boolean = phase != Phase.Locked

    /** Mind (T45c): the read-aloud switch of the header is shown in every phase but a hidden and a locked panel. */
    fun speakToggleShown(phase: Phase): Boolean = phase != Phase.Idle && phase != Phase.Locked

    /** Mind (T45c2): the search switch of the header is shown in the same phases as the read-aloud switch. */
    fun searchToggleShown(phase: Phase): Boolean = speakToggleShown(phase)

    /** The "New dialog" button: after an answer; after an error only when earlier questions are in the feed. */
    fun newDialogVisible(phase: Phase, hasHistory: Boolean): Boolean = when (phase) {
        Phase.Answer -> true
        Phase.Error -> hasHistory
        else -> false
    }

    /** How long the main button was held. Both times come from the same clock (MotionEvent.downTime, eventTime). */
    fun heldMs(downTime: Long, upTime: Long): Long = maxOf(0L, upTime - downTime)

    /**
     * Mind (T38r): the release of the drag handle closes the panel after a tap ([dragPx] within [slopPx] either way)
     * or after a downward pull of a quarter of the card; a shorter pull and any pull up return the card.
     * [dragPx] is signed: down is positive, up is negative.
     */
    fun handleCloses(dragPx: Float, cardHeightPx: Int, slopPx: Int): Boolean =
        kotlin.math.abs(dragPx) <= slopPx || dragPx >= cardHeightPx / 4f

    /** Which request is open: only in [Phase.Sending] with a pending [request]; a reply to a message is [ApprovalKind.Reply]. */
    fun approvalKind(phase: Phase, request: QuickAskCall?): ApprovalKind = when {
        phase != Phase.Sending || request == null -> ApprovalKind.None
        PanelMessageText.kind(request.name) == MessageTool.Reply -> ApprovalKind.Reply
        else -> ApprovalKind.Yes
    }

    /**
     * The release of the main button must be dropped (no [PanelEvent.MainUp]) when it could answer a request by
     * accident: the gesture was cancelled while a request is open, or a request opened or closed after the touch began.
     */
    fun suppressRelease(cancelled: Boolean, requestAtDown: Boolean, requestNow: Boolean): Boolean =
        requestAtDown != requestNow || (cancelled && requestNow)

    fun bottomFor(phase: Phase, errorCode: String = "", approval: ApprovalKind = ApprovalKind.None): Bottom = when (phase) {
        Phase.Idle -> Bottom(MainLabel.Send, false, false, SideButton.Hidden)
        Phase.Locked -> Bottom(MainLabel.Unlock, false, false, SideButton.Hidden)
        Phase.NeedsMic -> Bottom(MainLabel.AllowMic, true, false, SideButton.Text)
        Phase.NeedsModel -> Bottom(MainLabel.DownloadModel, true, false, SideButton.Text)
        Phase.Recording -> Bottom(MainLabel.Send, true, true, SideButton.Text)
        Phase.Finishing -> Bottom(MainLabel.Recognizing, false, false, SideButton.Hidden)
        Phase.Editing -> Bottom(MainLabel.Send, true, false, SideButton.AddMore)
        Phase.Sending -> when (approval) {
            ApprovalKind.None -> Bottom(MainLabel.Stop, true, false, SideButton.Hidden)
            ApprovalKind.Yes -> Bottom(MainLabel.Yes, true, false, SideButton.No)
            ApprovalKind.Reply -> Bottom(MainLabel.Send, true, false, SideButton.CancelReply)
        }
        Phase.Answer -> Bottom(MainLabel.AskAgain, true, false, SideButton.Text)
        Phase.Error -> Bottom(
            if (errorCode == AskError.NO_MODEL) MainLabel.OpenMind else MainLabel.TryAgain,
            true, false,
            // Mind (T63c): the server is down: "Open settings" instead of "Text".
            if (errorCode == AskError.SERVER_UNREACHABLE) SideButton.Settings else SideButton.Text,
        )
    }
}

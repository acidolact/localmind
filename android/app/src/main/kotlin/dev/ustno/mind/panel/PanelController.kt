package dev.ustno.mind.panel

import dev.ustno.mind.asr.DictationError
import dev.ustno.mind.asr.TextJoin

/**
 * The rules of the panel, no Android and no threads. [handle] takes one event, changes [state] and returns what
 * the outside world must do. The text of a question is never logged.
 */
class PanelController(
    initial: PanelState = PanelState(),
    initialEnv: Env = Env(locked = false, micGranted = false, modelReady = false),
) {
    var state: PanelState = initial
        private set

    private var env: Env = initialEnv

    fun handle(event: PanelEvent): List<PanelEffect> {
        val wasSpeaking = state.speaking
        // Mind: an answer or a gone request ends the reply edit before the event is applied (T32e2).
        val effects = endReplyEdit(event) + dispatch(event)
        val stopped = wasSpeaking && !state.speaking && event !is PanelEvent.SpeechChanged
        return if (stopped && effects.none { it is PanelEffect.StopSpeaking }) {
            effects + PanelEffect.StopSpeaking
        } else {
            effects
        }
    }

    private fun dispatch(event: PanelEvent): List<PanelEffect> = when (event) {
        is PanelEvent.Show -> onShow(event)
        is PanelEvent.Hide -> onHide(event.forCamera)
        is PanelEvent.EnvChanged -> onEnv(event.env)
        is PanelEvent.Send -> send()
        is PanelEvent.EditText -> editText()
        is PanelEvent.AppendMore -> appendMore()
        is PanelEvent.MainDown -> mainDown()
        is PanelEvent.MainUp -> mainUp(event.heldMs)
        is PanelEvent.Cancel -> cancel(openChat = false)
        is PanelEvent.OpenChat -> cancel(openChat = true)
        is PanelEvent.NewDialog -> startNewDialog()
        is PanelEvent.TextEdited -> textEdited(event.text)
        is PanelEvent.RecordingText -> recordingText(event.text)
        is PanelEvent.RecordingFinished -> recordingFinished(event.text)
        is PanelEvent.RecordingError -> recordingError(event.code)
        is PanelEvent.AnswerPart -> answerPart(event.id, event.text)
        is PanelEvent.AnswerDone -> answerDone(event.id, event.text)
        is PanelEvent.AnswerFailed -> answerFailed(event.id, event.code)
        is PanelEvent.DownloadChanged -> downloadChanged(event.download, event.percent)
        is PanelEvent.CopyAnswer -> copyAnswer()
        is PanelEvent.AnswerFrame -> answerFrame(event)
        is PanelEvent.AnswerElsewhere -> answerElsewhere(event.id)
        is PanelEvent.AnswerStopped -> answerStopped(event.id, event.text)
        is PanelEvent.Approve -> approve(event.ok)
        is PanelEvent.EditReply -> editReply()
        is PanelEvent.Speak -> speak()
        is PanelEvent.SpeechChanged -> speechChanged(event.id, event.on)
        is PanelEvent.ToggleChip -> toggleChip(event.id)
        is PanelEvent.SearchInfoChanged -> searchInfoChanged(event.ready, event.on)
        is ScreenInfoChanged -> screenInfoChanged(event.info)
        // Mind (T64a): the summary line after a command with no text answer.
        is SummaryShown -> summaryShown(event)
        is UndoPressed -> undoPressed()
        is UndoFinished -> undoFinished(event)
        is SummaryTouched -> summaryTouched()
        is SummaryExpired -> summaryExpired(event.id)
    }

    private fun fresh(phase: Phase, closing: Boolean = false): PanelState = PanelState(
        phase = phase,
        // Mind: the search switch keeps its value between questions.
        // Mind: the "Screen" label is off at every question and goes when the panel closes.
        chips = state.chips
            .filter { !closing || (it.id != Chip.SCREEN && it.id != Chip.SHOT) }
            .map { if (it.id == Chip.SEARCH) it else it.copy(selected = false) },
        questionId = state.questionId,
        shotConsent = state.shotConsent, // Mind (T13c-b4)
        // Mind: the feed of the dialog survives a new question; closing the panel wipes it.
        history = if (closing) emptyList() else historyAfter(),
        newDialog = !closing && state.newDialog,
        // Mind: the read-aloud switch survives a question, not a closed or locked panel (T39).
        speakMode = !closing && phase != Phase.Locked && state.speakMode,
    )

    /** The feed after the current state is left: an answered question joins it; an answer in the chat ends it. */
    private fun historyAfter(): List<Turn> {
        if (state.phase != Phase.Answer || state.text.isBlank()) return state.history
        if (state.inChat) return emptyList()
        return state.history + Turn(state.text.trim(), state.answer, state.sources)
    }

    private fun recordingNow(): Boolean =
        state.phase == Phase.Recording || state.phase == Phase.Finishing

    private fun stopWork(): List<PanelEffect> =
        if (recordingNow()) listOf(PanelEffect.CancelRecording) else emptyList()

    /** A new question from a clean state: records at once when everything is ready. */
    private fun begin(vibrate: Boolean): List<PanelEffect> {
        if (env.locked) {
            state = fresh(Phase.Locked)
            return emptyList()
        }
        if (!env.micGranted) {
            state = fresh(Phase.NeedsMic)
            return listOf(PanelEffect.Prewarm)
        }
        if (!env.modelReady) {
            state = fresh(Phase.NeedsModel)
            return listOf(PanelEffect.Prewarm)
        }
        state = fresh(Phase.Recording)
        return if (vibrate) {
            listOf(PanelEffect.StartRecording, PanelEffect.Vibrate, PanelEffect.Prewarm)
        } else {
            listOf(PanelEffect.StartRecording, PanelEffect.Prewarm)
        }
    }

    private fun lock(): List<PanelEffect> {
        val effects = stopWork()
        state = fresh(Phase.Locked)
        return effects
    }

    private fun onShow(event: PanelEvent.Show): List<PanelEffect> {
        env = event.env
        if (env.locked) return lock()
        if (event.fromCamera) return listOf(PanelEffect.Prewarm)
        if (!event.wasVisible) return stopWork() + begin(vibrate = true)
        return when (state.phase) {
            Phase.Recording -> send()
            Phase.Idle, Phase.Locked, Phase.NeedsMic, Phase.NeedsModel, Phase.Answer -> begin(vibrate = true)
            else -> listOf(PanelEffect.Prewarm)
        }
    }

    private fun onHide(forCamera: Boolean): List<PanelEffect> {
        if (forCamera) return emptyList()
        val effects = stopWork()
        state = fresh(Phase.Idle, closing = true)
        return effects
    }

    private fun onEnv(changed: Env): List<PanelEffect> {
        env = changed
        if (state.phase == Phase.Idle) return emptyList()
        if (env.locked) return if (state.phase == Phase.Locked) emptyList() else lock()
        return when (state.phase) {
            Phase.Locked, Phase.NeedsMic, Phase.NeedsModel -> begin(vibrate = false)
            else -> emptyList()
        }
    }

    private fun send(): List<PanelEffect> = when (state.phase) {
        Phase.Recording -> {
            // Mind: a reply under edit is never sent by dictation (T32e2).
            state = state.copy(phase = Phase.Finishing, sendWhenDone = state.replyOf == null, holdFrom = null)
            listOf(PanelEffect.StopRecording)
        }
        Phase.Editing -> if (state.text.isBlank()) emptyList() else submit()
        else -> emptyList()
    }

    private fun ask(): List<PanelEffect> {
        val id = state.questionId + 1
        val question = Question(
            id = id,
            text = state.text.trim(),
            // Mind (T13c-b4): the screenshot never goes without the consent.
            chipIds = state.chips.filter { it.selected && it.enabled && (it.id != Chip.SHOT || state.shotConsent) }.map { it.id },
            attachmentIds = state.attachments.map { it.id },
            newConversation = state.newDialog,
        )
        state = state.copy(
            phase = Phase.Sending,
            questionId = id,
            answer = "",
            sendWhenDone = false,
            holdFrom = null,
            tool = null,
            sources = emptyList(),
            approval = null,
            inChat = false,
            errorCode = "",
            retry = false,
            summary = null, // Mind (T64a)
        )
        // Mind: the question left: a short buzz (T43b).
        return listOf(PanelEffect.Ask(question), PanelEffect.Buzz(BuzzKind.SEND))
    }

    /** "New dialog" after an answer or an error: the feed and the current exchange go, recording starts. */
    private fun startNewDialog(): List<PanelEffect> {
        if (state.phase != Phase.Answer && state.phase != Phase.Error) return emptyList()
        state = state.copy(history = emptyList(), text = "", answer = "", sources = emptyList(), newDialog = true)
        return begin(vibrate = false)
    }

    private fun editText(): List<PanelEffect> = when (state.phase) {
        Phase.Recording -> {
            state = state.copy(phase = Phase.Finishing, sendWhenDone = false, holdFrom = null)
            listOf(PanelEffect.StopRecording)
        }
        Phase.Answer -> {
            state = fresh(Phase.Editing)
            listOf(PanelEffect.ShowKeyboard)
        }
        Phase.NeedsMic, Phase.NeedsModel, Phase.Error -> {
            state = state.copy(phase = Phase.Editing, errorCode = "", holdFrom = null, retry = false)
            listOf(PanelEffect.ShowKeyboard)
        }
        else -> emptyList()
    }

    private fun appendMore(): List<PanelEffect> {
        if (state.phase != Phase.Editing || !env.canRecord()) return emptyList()
        state = state.copy(phase = Phase.Recording, base = state.text, sendWhenDone = false, holdFrom = null, errorCode = "")
        return listOf(PanelEffect.HideKeyboard, PanelEffect.StartRecording)
    }

    private fun mainDown(): List<PanelEffect> {
        if (!env.canRecord()) return emptyList()
        return when (state.phase) {
            Phase.Answer -> {
                state = fresh(Phase.Recording).copy(holdFrom = Phase.Answer)
                listOf(PanelEffect.StartRecording)
            }
            Phase.Editing -> {
                state = state.copy(
                    phase = Phase.Recording,
                    base = state.text,
                    sendWhenDone = false,
                    holdFrom = Phase.Editing,
                    errorCode = "",
                )
                listOf(PanelEffect.HideKeyboard, PanelEffect.StartRecording)
            }
            else -> emptyList()
        }
    }

    private fun mainUp(heldMs: Long): List<PanelEffect> {
        val from = state.holdFrom ?: return tap()
        if (state.phase != Phase.Recording) {
            state = state.copy(holdFrom = null)
            return emptyList()
        }
        if (heldMs >= HOLD_MS) return send()
        state = state.copy(holdFrom = null)
        if (from != Phase.Editing) return emptyList()
        state = state.copy(phase = Phase.Editing, text = state.base, sendWhenDone = false)
        return listOf(PanelEffect.CancelRecording) + send()
    }

    private fun tap(): List<PanelEffect> = when (state.phase) {
        Phase.Recording, Phase.Editing -> send()
        Phase.Answer -> begin(vibrate = false)
        Phase.Error -> when {
            // Mind: no server or model: the button says "Open Mind" (T42a).
            state.errorCode == AskError.NO_MODEL -> cancel(openChat = true)
            // Mind: the answer failed: send the same question again (T42a).
            state.retry && state.text.isNotBlank() -> ask()
            else -> begin(vibrate = false)
        }
        Phase.NeedsMic -> listOf(PanelEffect.RequestMic)
        Phase.NeedsModel -> listOf(PanelEffect.StartDownload)
        // Mind: while a request waits, the main button is "Yes" / "Send" (T43a); otherwise it stops the answer.
        Phase.Sending -> if (state.approval != null) {
            approve(true)
        } else {
            state = state.copy(phase = Phase.Answer, approval = null)
            listOf(PanelEffect.StopBackend)
        }
        else -> emptyList()
    }

    /** The cross, outside touch and Back (and "Open in chat" when [openChat]): everything is wiped, the panel closes. */
    private fun cancel(openChat: Boolean): List<PanelEffect> {
        val effects = ArrayList<PanelEffect>(stopWork())
        if ((state.phase == Phase.Sending || state.replyOf != null) && !openChat) effects.add(PanelEffect.StopBackend)
        if (openChat) effects.add(PanelEffect.OpenInChat)
        effects.add(PanelEffect.Hide)
        state = fresh(Phase.Idle, closing = true)
        return effects
    }

    private fun textEdited(text: String): List<PanelEffect> {
        if (state.phase == Phase.Editing) state = state.copy(text = text, base = text, errorCode = "")
        return emptyList()
    }

    private fun recordingText(text: String): List<PanelEffect> {
        if (state.phase == Phase.Recording) state = state.copy(text = TextJoin.append(state.base, text))
        return emptyList()
    }

    private fun recordingFinished(text: String): List<PanelEffect> {
        if (state.phase != Phase.Finishing) return emptyList()
        val joined = TextJoin.append(state.base, text)
        val sendNow = state.sendWhenDone
        // Mind: why the recording ended, for the line above the field (T42b).
        val reason = when {
            joined.isBlank() -> PanelBodyLogic.NOTHING_HEARD
            state.errorCode == DictationError.LIMIT_REACHED -> DictationError.LIMIT_REACHED
            else -> ""
        }
        state = state.copy(
            phase = Phase.Editing, text = joined, base = joined, sendWhenDone = false, holdFrom = null, errorCode = reason,
        )
        return if (sendNow && joined.isNotBlank()) ask() else listOf(PanelEffect.ShowKeyboard)
    }

    private fun recordingError(code: String): List<PanelEffect> {
        if (!recordingNow()) return emptyList()
        if (code == DictationError.LIMIT_REACHED) {
            if (state.phase != Phase.Recording) return emptyList()
            // Mind: the reason is kept for the line above the field (T42b).
            state = state.copy(
                phase = Phase.Finishing, sendWhenDone = false, holdFrom = null, errorCode = DictationError.LIMIT_REACHED,
            )
            return listOf(PanelEffect.StopRecording)
        }
        val next = when (code) {
            DictationError.MIC_UNAVAILABLE -> {
                env = env.copy(micGranted = false)
                Phase.NeedsMic
            }
            DictationError.MODEL_MISSING -> {
                env = env.copy(modelReady = false)
                Phase.NeedsModel
            }
            else -> Phase.Error
        }
        state = state.copy(
            phase = next,
            errorCode = code,
            sendWhenDone = false,
            holdFrom = null,
            download = DownloadUi.None,
            downloadPercent = 0,
        )
        // Mind: a real error buzzes; a lost microphone or model only changes the screen (T43b).
        return if (next == Phase.Error) {
            listOf(PanelEffect.CancelRecording, PanelEffect.Buzz(BuzzKind.ERROR))
        } else {
            listOf(PanelEffect.CancelRecording)
        }
    }

    private fun current(id: Int): Boolean = state.phase == Phase.Sending && id == state.questionId

    private fun answerPart(id: Int, text: String): List<PanelEffect> {
        if (current(id)) state = state.copy(answer = text, newDialog = false)
        return emptyList()
    }

    private fun answerDone(id: Int, text: String): List<PanelEffect> {
        if (!current(id)) return emptyList()
        state = state.copy(phase = Phase.Answer, answer = text, approval = null, newDialog = false)
        // Mind: the read-aloud switch is on: the new answer is read at once (T39).
        if (!state.speakMode || text.isBlank()) return emptyList()
        state = state.copy(speaking = true)
        return listOf(PanelEffect.SpeakAnswer)
    }

    private fun copyAnswer(): List<PanelEffect> {
        if (state.phase != Phase.Answer || state.answer.isBlank()) return emptyList()
        state = state.copy(copied = true)
        return listOf(PanelEffect.CopyAnswer(state.answer))
    }

    private fun answerFrame(event: PanelEvent.AnswerFrame): List<PanelEffect> {
        if (!current(event.id)) return emptyList()
        // Mind: a new request waiting for the person buzzes once (T43b).
        val newRequest = event.approval != null && event.approval != state.approval
        state = state.copy(tool = event.tool, sources = event.sources, approval = event.approval)
        return if (newRequest) listOf(PanelEffect.Buzz(BuzzKind.CONFIRM)) else emptyList()
    }

    private fun answerElsewhere(id: Int): List<PanelEffect> {
        if (current(id)) state = state.copy(phase = Phase.Answer, approval = null, inChat = true)
        return emptyList()
    }

    private fun answerStopped(id: Int, text: String): List<PanelEffect> {
        if (current(id)) state = state.copy(phase = Phase.Answer, answer = text, approval = null)
        return emptyList()
    }

    /**
     * Mind (T39): switches the reading mode. On: read this answer and every next one. Off: stop the voice.
     * Mind (T45c): the header switch works in every shown phase; with no answer yet it only turns the mode on.
     */
    private fun speak(): List<PanelEffect> {
        if (!PanelLayout.speakToggleShown(state.phase)) return emptyList()
        if (!state.speakMode && (state.phase != Phase.Answer || state.answer.isBlank())) {
            state = state.copy(speakMode = true)
            return emptyList()
        }
        if (state.speakMode) {
            val wasSpeaking = state.speaking
            state = state.copy(speakMode = false, speaking = false)
            return if (wasSpeaking) listOf(PanelEffect.StopSpeaking) else emptyList()
        }
        state = state.copy(speakMode = true, speaking = true)
        return listOf(PanelEffect.SpeakAnswer)
    }

    private fun speechChanged(id: Int, on: Boolean): List<PanelEffect> {
        if (state.phase == Phase.Answer && id == state.questionId) state = state.copy(speaking = on)
        return emptyList()
    }

    /** A touch on a label: only where the row of labels is shown and only when the label is enabled. */
    private fun toggleChip(id: String): List<PanelEffect> {
        val inputPhase = state.phase == Phase.Recording || state.phase == Phase.Finishing || state.phase == Phase.Editing
        // Mind (T45c2): the search switch is in the header, so it works in every phase with a header.
        val shown = if (id == Chip.SEARCH) PanelLayout.searchToggleShown(state.phase) else inputPhase
        if (!shown) return emptyList()
        val chip = state.chips.firstOrNull { it.id == id } ?: return emptyList()
        if (!chip.enabled) return emptyList()
        // Mind (T13c-b4): without consent the first touch of "Screenshot" only asks; the second gives the consent.
        if (id == Chip.SHOT && !chip.selected && !state.shotConsent) {
            if (!state.shotAsk) {
                state = state.copy(shotAsk = true)
                return emptyList()
            }
            state = state.copy(shotConsent = true)
        }
        val selected = !chip.selected
        // Mind (T13c-b4): any touch that goes on ends the question step.
        state = state.copy(
            shotAsk = false,
            chips = state.chips.map { if (it.id == id) it.copy(selected = selected) else it },
        )
        return listOf(PanelEffect.ChipChanged(id, selected))
    }

    /**
     * The "Screen" label follows what the collector holds. It is last in the row, enabled only when the text is
     * ready, and a touched label stays on only while the text is ready. A hidden panel ignores the event.
     */
    private fun screenInfoChanged(info: ScreenInfo): List<PanelEffect> {
        if (state.phase == Phase.Idle) return emptyList()
        val ready = info.label == ScreenLabel.Ready
        val wasOn = state.chips.firstOrNull { it.id == Chip.SCREEN }?.selected == true
        val chip = Chip(Chip.SCREEN, "", selected = ready && wasOn, enabled = ready, screen = info)
        // Mind (T13c-b2a): the "Screenshot" label is last, only while a screenshot is held, and keeps its touch.
        val shotWasOn = state.chips.firstOrNull { it.id == Chip.SHOT }?.selected == true
        val rest = state.chips.filter { it.id != Chip.SCREEN && it.id != Chip.SHOT }
        val shotChip = if (info.shot) listOf(Chip(Chip.SHOT, "", selected = shotWasOn, enabled = true)) else emptyList()
        // Mind (T13c-b4): the consent comes from the preferences; the question step ends when the screenshot is gone.
        state = state.copy(
            chips = rest + chip + shotChip,
            shotConsent = state.shotConsent || info.shotConsent,
            shotAsk = state.shotAsk && info.shot,
        )
        return emptyList()
    }

    /** Puts the search label first; it is off and disabled when search is not [ready]. */
    private fun searchInfoChanged(ready: Boolean, on: Boolean): List<PanelEffect> {
        val chip = Chip(Chip.SEARCH, "", selected = ready && on, enabled = ready)
        state = state.copy(chips = listOf(chip) + state.chips.filter { it.id != Chip.SEARCH })
        return emptyList()
    }

    // Mind: the reply edit (T32e2). Texts here are private and never logged.

    /** "Edit" on the reply card: the reply goes into the field, the question text waits in [PanelState.replyOf]. */
    private fun editReply(): List<PanelEffect> {
        val request = state.approval
        if (state.phase != Phase.Sending || request == null) return emptyList()
        if (PanelMessageText.kind(request.name) != MessageTool.Reply) return emptyList()
        val draft = request.args["text"] as? String
        if (draft.isNullOrBlank()) return emptyList()
        state = state.copy(phase = Phase.Editing, replyOf = state.text, text = draft, base = draft)
        return listOf(PanelEffect.ShowKeyboard)
    }

    /** "Send" in the field: a reply under edit is approved with the written text, any other text is a question. */
    private fun submit(): List<PanelEffect> {
        val question = state.replyOf ?: return ask()
        val draft = state.text.trim()
        state = state.copy(phase = Phase.Sending, text = question, base = question, replyOf = null, approval = null)
        return listOf(PanelEffect.HideKeyboard, PanelEffect.ApproveEdited(draft))
    }

    /** The request is gone or the answer came while the field holds a draft: back to [Phase.Sending] and the question. */
    private fun endReplyEdit(event: PanelEvent): List<PanelEffect> {
        val question = state.replyOf ?: return emptyList()
        val over = when (event) {
            is PanelEvent.AnswerFrame -> event.id == state.questionId && event.approval == null
            is PanelEvent.AnswerDone -> event.id == state.questionId
            is PanelEvent.AnswerFailed -> event.id == state.questionId
            is PanelEvent.AnswerStopped -> event.id == state.questionId
            is PanelEvent.AnswerElsewhere -> event.id == state.questionId
            else -> false
        }
        if (!over) return emptyList()
        val effects = stopWork() + PanelEffect.HideKeyboard
        state = state.copy(phase = Phase.Sending, text = question, base = question, replyOf = null)
        return effects
    }

    private fun approve(ok: Boolean): List<PanelEffect> {
        if (state.phase != Phase.Sending || state.approval == null) return emptyList()
        state = state.copy(approval = null)
        return listOf(PanelEffect.Approve(ok))
    }

    // Mind (T64a): the summary line. Its text is private and never logged.

    /** The summary of the current question arrives while it is answered or just answered. */
    private fun summaryShown(event: SummaryShown): List<PanelEffect> {
        val live = state.phase == Phase.Sending || state.phase == Phase.Answer
        if (!live || event.id != state.questionId || event.text.isBlank()) return emptyList()
        state = state.copy(summary = SummaryLine(event.text.trim(), event.undo, autoClose = env.autoClose))
        return emptyList()
    }

    /** "Undo": runs the action once; the button is held from then on, so the panel does not close. */
    private fun undoPressed(): List<PanelEffect> {
        val line = state.summary ?: return emptyList()
        val action = line.undo
        if (action == null || line.step != UndoStep.Ready) return emptyList()
        state = state.copy(summary = line.copy(step = UndoStep.Running, held = true))
        return listOf(RunUndo(state.questionId, action))
    }

    private fun undoFinished(event: UndoFinished): List<PanelEffect> {
        val line = state.summary
        if (line == null || line.step != UndoStep.Running || event.id != state.questionId) return emptyList()
        // Mind (T64e): after a good undo the panel may close by itself again; after a failure it stays open.
        state = state.copy(
            summary = line.copy(
                step = if (event.ok) UndoStep.Done else UndoStep.Failed,
                held = if (event.ok && line.autoClose) false else line.held,
            ),
        )
        return emptyList()
    }

    /** A touch of the panel: it stays open. */
    private fun summaryTouched(): List<PanelEffect> {
        val line = state.summary ?: return emptyList()
        if (!line.held) state = state.copy(summary = line.copy(held = true))
        return emptyList()
    }

    /** The wait is over: close the panel only when [PanelSummaryLogic.closeDue] still says so. */
    private fun summaryExpired(id: Int): List<PanelEffect> {
        if (id != state.questionId || !PanelSummaryLogic.closeDue(state)) return emptyList()
        return cancel(openChat = false)
    }

    private fun downloadChanged(download: DownloadUi, percent: Int): List<PanelEffect> {
        if (state.phase == Phase.NeedsModel) {
            state = state.copy(download = download, downloadPercent = percent.coerceIn(0, 100))
        }
        return emptyList()
    }

    private fun answerFailed(id: Int, code: String): List<PanelEffect> {
        if (!current(id)) return emptyList()
        state = state.copy(phase = Phase.Error, errorCode = code, approval = null, retry = true)
        // Mind: the answer failed: a long buzz (T43b).
        return listOf(PanelEffect.Buzz(BuzzKind.ERROR))
    }

    companion object {
        /** A touch on the main button this long or longer is a hold: record while pressed, send on release. */
        const val HOLD_MS = 300L
    }
}

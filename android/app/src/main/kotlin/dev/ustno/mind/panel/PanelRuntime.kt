package dev.ustno.mind.panel

import dev.ustno.mind.asr.Dictation

/** What the panel needs from the screen and the system. T7e implements it; every call comes on the main thread. */
interface PanelUi {
    fun showKeyboard()

    fun hideKeyboard()

    /** Close the panel window (`hide()`). */
    fun hidePanel()

    /** Open the screen that asks for the microphone permission. */
    fun requestMic()

    /** Start the model download. */
    fun startDownload()

    /** Put [text] on the clipboard (marked sensitive). */
    fun copyText(text: String)
}

/** A short vibration when recording starts. */
fun interface Haptics {
    fun tick()

    // Mind: other patterns; the default is the tick (T43b).
    fun buzz(kind: BuzzKind) {
        tick()
    }
}

/**
 * [PanelController] plus the doer of its effects. No Android classes: every outside part is passed in, so tests
 * use fakes. All calls and all callbacks must be on the main thread. Events sent while another event is being
 * handled wait in a queue, so the order is always: handle one event, run its effects, then the next event.
 * The text of a question is never logged.
 */
class PanelRuntime(
    private val dictation: Dictation,
    private val backend: PanelBackend,
    private val haptics: Haptics,
    initialEnv: Env,
) {
    private val controller = PanelController(initialEnv = initialEnv)
    private val queue = ArrayDeque<PanelEvent>()
    private val stateListeners = ArrayList<(PanelState) -> Unit>()
    private var draining = false

    /** Number of the current recording. Callbacks of an older recording are dropped. */
    private var generation = 0

    /** The screen side. Null while no panel window exists: screen effects are then skipped. */
    var ui: PanelUi? = null

    /** Input level 0..1 of the current recording, for the wave. */
    var levelListener: ((Float) -> Unit)? = null

    val state: PanelState get() = controller.state

    fun addStateListener(listener: (PanelState) -> Unit) {
        stateListeners.add(listener)
    }

    fun removeStateListener(listener: (PanelState) -> Unit) {
        stateListeners.remove(listener)
    }

    fun dispatch(event: PanelEvent) {
        queue.addLast(event)
        if (draining) return
        draining = true
        try {
            while (queue.isNotEmpty()) {
                val next = queue.removeFirst()
                val before = controller.state
                val effects = controller.handle(next)
                for (effect in effects) run(effect)
                val after = controller.state
                if (after != before) {
                    for (listener in ArrayList(stateListeners)) listener(after)
                }
            }
        } finally {
            draining = false
        }
    }

    private fun run(effect: PanelEffect) {
        when (effect) {
            is PanelEffect.StartRecording -> startRecording()
            is PanelEffect.StopRecording -> stopRecording()
            is PanelEffect.CancelRecording -> {
                generation++
                dictation.cancel()
            }
            is PanelEffect.Vibrate -> haptics.tick()
            is PanelEffect.Buzz -> haptics.buzz(effect.kind)
            is PanelEffect.Prewarm -> {
                backend.prewarm()
                backend.searchInfo { info -> dispatch(PanelEvent.SearchInfoChanged(info.ready, info.on)) }
            }
            is PanelEffect.ShowKeyboard -> ui?.showKeyboard()
            is PanelEffect.HideKeyboard -> ui?.hideKeyboard()
            is PanelEffect.Hide -> ui?.hidePanel()
            is PanelEffect.Ask -> ask(effect.question)
            is PanelEffect.StopBackend -> backend.stop()
            is PanelEffect.OpenInChat -> backend.openInChat()
            is PanelEffect.RequestMic -> ui?.requestMic()
            is PanelEffect.StartDownload -> ui?.startDownload()
            is PanelEffect.CopyAnswer -> ui?.copyText(effect.text)
            is PanelEffect.Approve -> backend.approve(effect.ok)
            is PanelEffect.ApproveEdited -> backend.approveEdited(effect.text)
            is PanelEffect.SpeakAnswer -> backend.speak()
            is PanelEffect.StopSpeaking -> backend.stopSpeaking()
            is PanelEffect.ChipChanged -> if (effect.id == Chip.SEARCH) backend.setSearch(effect.selected)
            is RunUndo -> runUndo(effect) // Mind (T64a)
        }
    }

    // Mind (T64a): an action that throws counts as a failed undo. The exception is not logged: it may hold content.
    private fun runUndo(effect: RunUndo) {
        try {
            effect.action.undo { ok -> dispatch(UndoFinished(effect.id, ok)) }
        } catch (e: RuntimeException) {
            dispatch(UndoFinished(effect.id, false))
        }
    }

    private fun startRecording() {
        val mine = ++generation
        dictation.start(object : Dictation.Listener {
            override fun onText(fullSoFar: String) {
                if (mine == generation) dispatch(PanelEvent.RecordingText(fullSoFar))
            }

            override fun onLevel(level: Float) {
                if (mine == generation) levelListener?.invoke(level)
            }

            override fun onError(code: String) {
                if (mine == generation) dispatch(PanelEvent.RecordingError(code))
            }
        })
    }

    private fun stopRecording() {
        val mine = generation
        dictation.stop { text ->
            if (mine == generation) dispatch(PanelEvent.RecordingFinished(text))
        }
    }

    private fun ask(question: Question) {
        val id = question.id
        backend.ask(question, object : AnswerSink {
            override fun onPart(fullSoFar: String) {
                dispatch(PanelEvent.AnswerPart(id, fullSoFar))
            }

            override fun onDone(text: String) {
                dispatch(PanelEvent.AnswerDone(id, text))
            }

            override fun onFailed(code: String) {
                dispatch(PanelEvent.AnswerFailed(id, code))
            }

            override fun onFrame(frame: QuickAskFrame) {
                dispatch(PanelEvent.AnswerFrame(id, frame.tool, frame.sources, frame.approval))
            }

            override fun onElsewhere() {
                dispatch(PanelEvent.AnswerElsewhere(id))
            }

            override fun onStopped(text: String) {
                dispatch(PanelEvent.AnswerStopped(id, text))
            }

            override fun onSpeaking(on: Boolean) {
                dispatch(PanelEvent.SpeechChanged(id, on))
            }
        })
    }
}

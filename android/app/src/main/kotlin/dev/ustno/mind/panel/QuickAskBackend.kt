package dev.ustno.mind.panel

/** The Flutter engine as seen by [QuickAskBackend]. The real one is [EngineLink]; tests use a fake. Main thread only. */
interface QuickAskLink {
    interface Listener {
        /** Dart sent `ready`. */
        fun onReady()

        /** Dart sent `state` with [raw] as the argument. */
        fun onState(raw: Any?)
    }

    /** Gets the engine and listens to it. False when the engine could not be created. */
    fun start(listener: Listener): Boolean

    /** Calls [method] in Dart. [onReply] gets the reply, or null when the call failed. */
    fun invoke(method: String, args: Map<String, Any?>?, onReply: ((Any?) -> Unit)?)

    /** Opens the main screen of the app (not the assistant). */
    fun openChat()
}

/** Remembers the search switch between launches. Null from [get] means "never set". */
interface SearchStore {
    fun get(): Boolean?

    fun set(on: Boolean)
}

/** Runs [block] once after [delayMs] on the main thread. Returns a function that cancels it. */
fun interface QuickAskTimer {
    fun after(delayMs: Long, block: () -> Unit): () -> Unit
}

/**
 * The real [PanelBackend]: asks the Dart side over the channel `dev.ustno.mind/quick_ask`. A question that comes
 * before Dart is ready waits; after [readyLimitMs] without `ready` it fails with the code `engine`.
 * The text of questions and answers is never logged. Main thread only.
 */
class QuickAskBackend(
    private val link: QuickAskLink,
    private val timer: QuickAskTimer,
    private val readyLimitMs: Long = 30_000L,
    private val pingEveryMs: Long = 500L,
    private val store: SearchStore? = null,
) : PanelBackend {
    private var started = false
    private var ready = false
    private var waiting = false
    private var cancelTick: (() -> Unit)? = null
    private var cancelLimit: (() -> Unit)? = null
    private var pending: Question? = null
    private var activeId: Int? = null
    private var sink: AnswerSink? = null

    /** Who waits for [SearchInfo] until the engine is ready (the last one only). */
    private var infoWaiter: ((SearchInfo) -> Unit)? = null

    /** Dart has answered `searchInfo`: the label of the panel decides `search`. */
    private var searchKnown = false

    /** The last finished question: only it may report `speaking`. */
    private var endedId: Int? = null
    private var endedSink: AnswerSink? = null

    /** True until the first question of an open panel is sent. */
    private var newConversation = true

    /** The last frame of the current question. T9b2 reads the tool, the sources and the request from it. */
    var lastFrame: QuickAskFrame? = null
        private set

    private val listener = object : QuickAskLink.Listener {
        override fun onReady() = becameReady()

        override fun onState(raw: Any?) = handleState(raw)
    }

    override fun prewarm() {
        if (ready || waiting) return
        if (!started) {
            started = true
            if (!link.start(listener)) {
                started = false
                failPending()
                return
            }
        }
        waiting = true
        tick()
        cancelLimit = timer.after(readyLimitMs) { giveUp() }
    }

    override fun ask(question: Question, sink: AnswerSink) {
        activeId = question.id
        this.sink = sink
        lastFrame = null
        endedId = null
        endedSink = null
        if (ready) {
            send(question)
            return
        }
        pending = question
        prewarm()
    }

    override fun stop() {
        if (pending != null) {
            pending = null
            activeId = null
            sink = null
        }
        if (ready) link.invoke("stop", null, null)
    }

    override fun approve(ok: Boolean) {
        if (ready) link.invoke("approve", mapOf("ok" to ok), null)
    }

    override fun openInChat() {
        if (!ready) {
            link.openChat()
            return
        }
        link.invoke("openInChat", null) { link.openChat() }
    }

    override fun speak() {
        if (ready) link.invoke("speak", null, null)
    }

    override fun stopSpeaking() {
        if (ready) link.invoke("stopSpeaking", null, null)
    }

    override fun searchInfo(onInfo: (SearchInfo) -> Unit) {
        if (ready) fetchInfo(onInfo) else infoWaiter = onInfo
    }

    override fun setSearch(on: Boolean) {
        store?.set(on)
    }

    private fun fetchInfo(onInfo: (SearchInfo) -> Unit) {
        link.invoke("searchInfo", null) { reply ->
            val map = reply as? Map<*, *>
            searchKnown = map != null
            val isReady = map?.get("ready") == true
            val byTools = map?.get("byTools") == true
            onInfo(SearchInfo(ready = isReady, on = isReady && (store?.get() ?: byTools)))
        }
    }

    /** The value of `search` for [question]: the label when Dart has told about search, else the saved value. */
    private fun wantsSearch(question: Question): Boolean =
        if (searchKnown) question.chipIds.contains(Chip.SEARCH) else store?.get() ?: true

    override fun panelClosed() {
        newConversation = true
        endedId = null
        endedSink = null
        pending = null
        activeId = null
        sink = null
        if (ready) link.invoke("panelClosed", null, null)
    }

    private fun tick() {
        if (!waiting) return
        link.invoke("ping", null) { reply ->
            if ((reply as? Map<*, *>)?.get("ready") == true) becameReady()
        }
        cancelTick = timer.after(pingEveryMs) { tick() }
    }

    private fun stopWaiting() {
        waiting = false
        cancelTick?.invoke()
        cancelTick = null
        cancelLimit?.invoke()
        cancelLimit = null
    }

    private fun becameReady() {
        if (ready) return
        ready = true
        stopWaiting()
        infoWaiter?.let { waiter ->
            infoWaiter = null
            fetchInfo(waiter)
        }
        val question = pending ?: return
        pending = null
        send(question)
    }

    private fun giveUp() {
        infoWaiter = null
        stopWaiting()
        failPending()
    }

    private fun failPending() {
        if (pending == null) return
        val target = sink
        pending = null
        activeId = null
        sink = null
        target?.onFailed("engine")
    }

    private fun send(question: Question) {
        val args = mapOf(
            "requestId" to question.id.toString(),
            "text" to question.text,
            "files" to emptyList<String>(),
            "search" to wantsSearch(question),
            "confirmSearch" to true,
            "newConversation" to (newConversation || question.newConversation),
        )
        newConversation = false
        val id = question.id
        link.invoke("ask", args) { reply ->
            if ((reply as? Map<*, *>)?.get("accepted") == false && activeId == id) {
                val target = sink
                activeId = null
                sink = null
                target?.onFailed("internal")
            }
        }
    }

    private fun handleState(raw: Any?) {
        val frame = parseQuickAskFrame(raw) ?: return
        val id = activeId
        if (id == null) {
            val ended = endedId
            if (ended != null && frame.requestId == ended.toString()) endedSink?.onSpeaking(frame.speaking)
            return
        }
        if (frame.requestId != id.toString()) return
        lastFrame = frame
        val target = sink ?: return
        target.onFrame(frame)
        when (frame.phase) {
            "elsewhere" -> {
                activeId = null
                sink = null
                target.onElsewhere()
            }
            "stopped" -> {
                endedId = id
                endedSink = target
                activeId = null
                sink = null
                target.onStopped(frame.text)
            }
            "streaming" -> target.onPart(frame.text)
            "done" -> {
                endedId = id
                endedSink = target
                activeId = null
                sink = null
                target.onDone(frame.text)
            }
            "error" -> {
                activeId = null
                sink = null
                target.onFailed(frame.errorCode ?: "error")
            }
            else -> Unit
        }
    }
}

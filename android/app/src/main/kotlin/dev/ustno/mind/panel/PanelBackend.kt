package dev.ustno.mind.panel

/** What answers questions. T7 has a stub; the real one comes with T9. */
interface PanelBackend {
    /** Called on every show: the engine may start now while the person is still talking. */
    fun prewarm()

    /** Starts the answer. Results come through [sink], on the main thread. */
    fun ask(question: Question, sink: AnswerSink)

    /** Stops the running answer. */
    fun stop()

    /** The person's yes or no to a pending request (search). */
    fun approve(ok: Boolean)

    // Mind: yes with the reply text the person wrote (T32e2). The text is private, never log it.
    fun approveEdited(text: String) {}

    /** Opens the conversation in the chat screen. */
    fun openInChat()

    /** The panel left the screen for good (not for the camera): the next question starts a new conversation. */
    fun panelClosed() {}

    /** Reads the finished answer aloud (the Dart side holds the text). */
    fun speak() {}

    /** Stops the reading. */
    fun stopSpeaking() {}

    /** Asks what the search switch shows. [onInfo] is called once, on the main thread, or never. */
    fun searchInfo(onInfo: (SearchInfo) -> Unit) {}

    /** The person switched the search label: remember [on] for the next time. */
    fun setSearch(on: Boolean) {}
}

/** The search switch: [ready] search is set up and on in the app; [on] the value of the switch. */
data class SearchInfo(val ready: Boolean, val on: Boolean)

/** Receives the answer to one question. Every call carries the full text so far, not a delta. */
interface AnswerSink {
    fun onPart(fullSoFar: String)

    fun onDone(text: String)

    /** [code] is a short code, never the question or the answer. */
    fun onFailed(code: String)

    /** Every frame of the question, before [onPart] or the final call: tool step, sources, pending request. */
    fun onFrame(frame: QuickAskFrame) {}

    /** The person switched the chat in the app: the answer goes on there and no more calls come. */
    fun onElsewhere() {}

    /** The answer was stopped; [text] is what was written. No more calls come. */
    fun onStopped(text: String) {}

    /** The reading of the finished answer started or ended. May come after [onDone] or [onStopped]. */
    fun onSpeaking(on: Boolean) {}
}

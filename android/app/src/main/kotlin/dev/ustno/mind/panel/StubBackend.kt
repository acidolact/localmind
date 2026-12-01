package dev.ustno.mind.panel

/**
 * The stand-in for the real answerer (T9 replaces it). It answers with the question itself, at once, so the
 * panel shows the question as the answer and the view offers "Copy". Nothing leaves the phone, nothing is logged.
 */
class StubBackend : PanelBackend {
    override fun prewarm() {}

    override fun ask(question: Question, sink: AnswerSink) {
        sink.onDone(question.text)
    }

    override fun stop() {}

    override fun approve(ok: Boolean) {}

    override fun openInChat() {}
}

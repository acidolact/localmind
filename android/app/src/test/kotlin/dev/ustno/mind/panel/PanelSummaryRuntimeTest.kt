package dev.ustno.mind.panel

import dev.ustno.mind.asr.Dictation
import org.junit.Assert.assertEquals
import org.junit.Test

/** Mind (T64a): the runtime runs the undo of a summary line and reports the result. */
class PanelSummaryRuntimeTest {
    private val ready = Env(locked = false, micGranted = true, modelReady = true)

    private class FakeDictation : Dictation {
        override fun start(listener: Dictation.Listener) {}

        override fun stop(onDone: (String) -> Unit) {
            onDone("hello")
        }

        override fun cancel() {}
    }

    private class FakeBackend : PanelBackend {
        override fun prewarm() {}

        override fun ask(question: Question, sink: AnswerSink) {}

        override fun stop() {}

        override fun approve(ok: Boolean) {}

        override fun openInChat() {}
    }

    /** A runtime with question 1 sent and no answer yet. */
    private fun sending(): PanelRuntime {
        val runtime = PanelRuntime(FakeDictation(), FakeBackend(), { }, ready)
        runtime.dispatch(PanelEvent.Show(wasVisible = false, env = ready, fromCamera = false))
        runtime.dispatch(PanelEvent.EditText)
        runtime.dispatch(PanelEvent.Send)
        assertEquals(Phase.Sending, runtime.state.phase)
        assertEquals(1, runtime.state.questionId)
        return runtime
    }

    @Test fun undoDoneIsReported() {
        var finish: ((Boolean) -> Unit)? = null
        val runtime = sending()
        runtime.dispatch(SummaryShown(1, "Alarm set", UndoAction { done -> finish = done }))
        runtime.dispatch(UndoPressed)
        assertEquals(UndoStep.Running, runtime.state.summary?.step)
        finish?.invoke(true)
        assertEquals(UndoStep.Done, runtime.state.summary?.step)
    }

    @Test fun undoFailureIsReported() {
        var finish: ((Boolean) -> Unit)? = null
        val runtime = sending()
        runtime.dispatch(SummaryShown(1, "Alarm set", UndoAction { done -> finish = done }))
        runtime.dispatch(UndoPressed)
        finish?.invoke(false)
        assertEquals(UndoStep.Failed, runtime.state.summary?.step)
    }

    @Test fun anActionThatThrowsIsAFailure() {
        val runtime = sending()
        runtime.dispatch(SummaryShown(1, "Alarm set", UndoAction { _ -> throw IllegalStateException("x") }))
        runtime.dispatch(UndoPressed)
        assertEquals(UndoStep.Failed, runtime.state.summary?.step)
    }
}

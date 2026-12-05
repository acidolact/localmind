package dev.ustno.mind.panel

import dev.ustno.mind.asr.Dictation
import dev.ustno.mind.asr.DictationError
import org.junit.Assert.assertEquals
import org.junit.Test

class PanelBuzzTest {
    private val ready = Env(locked = false, micGranted = true, modelReady = true)

    private fun editing(): PanelController {
        val c = PanelController()
        c.handle(PanelEvent.Show(wasVisible = false, env = ready, fromCamera = false))
        c.handle(PanelEvent.EditText)
        c.handle(PanelEvent.RecordingFinished("q"))
        return c
    }

    private fun sending(): PanelController {
        val c = editing()
        c.handle(PanelEvent.Send)
        return c
    }

    @Test fun askBuzzesSend() {
        val c = editing()
        assertEquals(
            listOf<PanelEffect>(
                PanelEffect.Ask(Question(1, "q", emptyList(), emptyList())),
                PanelEffect.Buzz(BuzzKind.SEND),
            ),
            c.handle(PanelEvent.Send),
        )
    }

    @Test fun failedAnswerBuzzesErrorAndStaleOneIsSilent() {
        val c = sending()
        assertEquals(emptyList<PanelEffect>(), c.handle(PanelEvent.AnswerFailed(5, "network")))
        assertEquals(listOf<PanelEffect>(PanelEffect.Buzz(BuzzKind.ERROR)), c.handle(PanelEvent.AnswerFailed(1, "network")))
    }

    @Test fun newRequestBuzzesConfirmOnlyOnce() {
        val c = sending()
        val call = QuickAskCall("set_alarm", null, null, null)
        val confirm = listOf<PanelEffect>(PanelEffect.Buzz(BuzzKind.CONFIRM))
        assertEquals(confirm, c.handle(PanelEvent.AnswerFrame(1, call, emptyList(), call)))
        assertEquals(emptyList<PanelEffect>(), c.handle(PanelEvent.AnswerFrame(1, call, emptyList(), call)))
        assertEquals(emptyList<PanelEffect>(), c.handle(PanelEvent.AnswerFrame(1, call, emptyList(), null)))
    }

    @Test fun dictationErrorBuzzesErrorButLostMicDoesNot() {
        val failed = PanelController()
        failed.handle(PanelEvent.Show(wasVisible = false, env = ready, fromCamera = false))
        assertEquals(
            listOf<PanelEffect>(PanelEffect.CancelRecording, PanelEffect.Buzz(BuzzKind.ERROR)),
            failed.handle(PanelEvent.RecordingError(DictationError.RECOGNITION_FAILED)),
        )
        val lost = PanelController()
        lost.handle(PanelEvent.Show(wasVisible = false, env = ready, fromCamera = false))
        assertEquals(
            listOf<PanelEffect>(PanelEffect.CancelRecording),
            lost.handle(PanelEvent.RecordingError(DictationError.MIC_UNAVAILABLE)),
        )
    }

    @Test fun runtimeSendsBuzzToHaptics() {
        val kinds = ArrayList<BuzzKind>()
        var ticks = 0
        val haptics = object : Haptics {
            override fun tick() {
                ticks++
            }

            override fun buzz(kind: BuzzKind) {
                kinds.add(kind)
            }
        }
        val dictation = object : Dictation {
            override fun start(listener: Dictation.Listener) {}

            override fun stop(onDone: (String) -> Unit) {
                onDone("q")
            }

            override fun cancel() {}
        }
        val backend = object : PanelBackend {
            override fun prewarm() {}

            override fun ask(question: Question, sink: AnswerSink) {
                sink2 = sink
            }

            override fun stop() {}

            override fun approve(ok: Boolean) {}

            override fun openInChat() {}

            var sink2: AnswerSink? = null
        }
        val runtime = PanelRuntime(dictation, backend, haptics, ready)
        runtime.dispatch(PanelEvent.Show(wasVisible = false, env = ready, fromCamera = false))
        runtime.dispatch(PanelEvent.EditText)
        runtime.dispatch(PanelEvent.Send)
        backend.sink2!!.onFailed("network")
        assertEquals(1, ticks)
        assertEquals(listOf(BuzzKind.SEND, BuzzKind.ERROR), kinds)
    }
}

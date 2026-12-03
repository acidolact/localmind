package dev.ustno.mind.panel

import dev.ustno.mind.asr.Dictation
import dev.ustno.mind.asr.DictationError
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PanelRuntimeTest {
    private val ready = Env(locked = false, micGranted = true, modelReady = true)
    private val noMic = Env(locked = false, micGranted = false, modelReady = true)
    private val noModel = Env(locked = false, micGranted = true, modelReady = false)

    private class FakeDictation : Dictation {
        val listeners = ArrayList<Dictation.Listener>()
        var stops = 0
        var cancels = 0

        /** When set, [stop] answers at once with this text; otherwise the answer waits in [pendingStop]. */
        var stopText: String? = null
        var pendingStop: ((String) -> Unit)? = null

        override fun start(listener: Dictation.Listener) {
            listeners.add(listener)
        }

        override fun stop(onDone: (String) -> Unit) {
            stops++
            val text = stopText
            if (text != null) onDone(text) else pendingStop = onDone
        }

        override fun cancel() {
            cancels++
        }
    }

    private class FakeBackend : PanelBackend {
        var prewarms = 0
        var stops = 0
        var chats = 0
        val asked = ArrayList<Pair<Question, AnswerSink>>()

        override fun prewarm() {
            prewarms++
        }

        override fun ask(question: Question, sink: AnswerSink) {
            asked.add(question to sink)
        }

        override fun stop() {
            stops++
        }

        override fun approve(ok: Boolean) {}

        override fun openInChat() {
            chats++
        }
    }

    private class FakeUi : PanelUi {
        val calls = ArrayList<String>()

        override fun showKeyboard() {
            calls.add("showKeyboard")
        }

        override fun hideKeyboard() {
            calls.add("hideKeyboard")
        }

        override fun hidePanel() {
            calls.add("hidePanel")
        }

        override fun requestMic() {
            calls.add("requestMic")
        }

        override fun startDownload() {
            calls.add("startDownload")
        }

        override fun copyText(text: String) {
            calls.add("copyText:$text")
        }
    }

    private class Rig(env: Env, backend: PanelBackend = FakeBackend()) {
        val dictation = FakeDictation()
        val backend = backend
        val ui = FakeUi()
        var ticks = 0
        val runtime = PanelRuntime(dictation, backend, { ticks++ }, env).also { it.ui = ui }
    }

    private fun show(env: Env, visible: Boolean = false) =
        PanelEvent.Show(wasVisible = visible, env = env, fromCamera = false)

    @Test fun hiddenShowStartsRecordingVibratesAndPrewarms() {
        val rig = Rig(ready)
        rig.runtime.dispatch(show(ready))
        assertEquals(Phase.Recording, rig.runtime.state.phase)
        assertEquals(1, rig.dictation.listeners.size)
        assertEquals(1, rig.ticks)
        assertEquals(1, (rig.backend as FakeBackend).prewarms)
    }

    @Test fun prewarmAsksForSearchInfoAndAToggleIsSaved() {
        val saved = ArrayList<Boolean>()
        val backend = object : PanelBackend {
            override fun prewarm() {}

            override fun ask(question: Question, sink: AnswerSink) {}

            override fun stop() {}

            override fun approve(ok: Boolean) {}

            override fun openInChat() {}

            override fun searchInfo(onInfo: (SearchInfo) -> Unit) {
                onInfo(SearchInfo(ready = true, on = true))
            }

            override fun setSearch(on: Boolean) {
                saved.add(on)
            }
        }
        val rig = Rig(ready, backend)
        rig.runtime.dispatch(show(ready))
        assertEquals(listOf(Chip("search", "", selected = true, enabled = true)), rig.runtime.state.chips)
        rig.runtime.dispatch(PanelEvent.ToggleChip("search"))
        assertEquals(listOf(false), saved)
        assertTrue(!rig.runtime.state.chips[0].selected)
    }

    @Test fun dictationTextReachesTheState() {
        val rig = Rig(ready)
        rig.runtime.dispatch(show(ready))
        rig.dictation.listeners[0].onText("привет")
        assertEquals("привет", rig.runtime.state.text)
    }

    @Test fun cancelDropsTheRecordingAndLateCallbacks() {
        val rig = Rig(ready)
        rig.runtime.dispatch(show(ready))
        val old = rig.dictation.listeners[0]
        rig.runtime.dispatch(PanelEvent.Cancel)
        assertEquals(1, rig.dictation.cancels)
        assertEquals(listOf("hidePanel"), rig.ui.calls)
        old.onText("поздно")
        assertEquals(Phase.Idle, rig.runtime.state.phase)
        assertEquals("", rig.runtime.state.text)
    }

    @Test fun callbacksOfAnOlderRecordingAreIgnored() {
        val rig = Rig(ready)
        rig.runtime.dispatch(show(ready))
        val first = rig.dictation.listeners[0]
        rig.runtime.dispatch(PanelEvent.Cancel)
        rig.runtime.dispatch(show(ready))
        val second = rig.dictation.listeners[1]
        first.onText("старое")
        second.onText("новое")
        assertEquals("новое", rig.runtime.state.text)
    }

    @Test fun levelsReachTheListenerOnlyForTheCurrentRecording() {
        val rig = Rig(ready)
        val levels = ArrayList<Float>()
        rig.runtime.levelListener = { levels.add(it) }
        rig.runtime.dispatch(show(ready))
        val old = rig.dictation.listeners[0]
        old.onLevel(0.5f)
        rig.runtime.dispatch(PanelEvent.Cancel)
        old.onLevel(0.7f)
        assertEquals(listOf(0.5f), levels)
    }

    @Test fun sendStopsRecordingAndAsksWithTheFinalText() {
        val rig = Rig(ready)
        rig.dictation.stopText = "вопрос"
        rig.runtime.dispatch(show(ready))
        rig.runtime.dispatch(PanelEvent.Send)
        val backend = rig.backend as FakeBackend
        assertEquals(1, rig.dictation.stops)
        assertEquals(1, backend.asked.size)
        assertEquals("вопрос", backend.asked[0].first.text)
        assertEquals(1, backend.asked[0].first.id)
        assertEquals(Phase.Sending, rig.runtime.state.phase)
    }

    @Test fun answerPartsAndDoneReachTheState() {
        val rig = Rig(ready)
        rig.dictation.stopText = "вопрос"
        rig.runtime.dispatch(show(ready))
        rig.runtime.dispatch(PanelEvent.Send)
        val sink = (rig.backend as FakeBackend).asked[0].second
        sink.onPart("от")
        assertEquals("от", rig.runtime.state.answer)
        sink.onDone("ответ")
        assertEquals(Phase.Answer, rig.runtime.state.phase)
        assertEquals("ответ", rig.runtime.state.answer)
    }

    @Test fun answerFailureShowsTheError() {
        val rig = Rig(ready)
        rig.dictation.stopText = "вопрос"
        rig.runtime.dispatch(show(ready))
        rig.runtime.dispatch(PanelEvent.Send)
        (rig.backend as FakeBackend).asked[0].second.onFailed("net")
        assertEquals(Phase.Error, rig.runtime.state.phase)
        assertEquals("net", rig.runtime.state.errorCode)
    }

    @Test fun cancelWhileSendingStopsTheBackendAndLateAnswerIsIgnored() {
        val rig = Rig(ready)
        rig.dictation.stopText = "вопрос"
        rig.runtime.dispatch(show(ready))
        rig.runtime.dispatch(PanelEvent.Send)
        val backend = rig.backend as FakeBackend
        rig.runtime.dispatch(PanelEvent.Cancel)
        assertEquals(1, backend.stops)
        backend.asked[0].second.onDone("поздно")
        assertEquals(Phase.Idle, rig.runtime.state.phase)
        assertEquals("", rig.runtime.state.answer)
    }

    @Test fun limitReachedStopsRecordingAndShowsTheKeyboardWithTheText() {
        val rig = Rig(ready)
        rig.runtime.dispatch(show(ready))
        rig.dictation.listeners[0].onError(DictationError.LIMIT_REACHED)
        assertEquals(1, rig.dictation.stops)
        assertEquals(Phase.Finishing, rig.runtime.state.phase)
        rig.dictation.pendingStop!!.invoke("длинный текст")
        assertEquals(Phase.Editing, rig.runtime.state.phase)
        assertEquals("длинный текст", rig.runtime.state.text)
        assertEquals(listOf("showKeyboard"), rig.ui.calls)
    }

    @Test fun microphoneErrorMovesToNeedsMicAndCancelsRecording() {
        val rig = Rig(ready)
        rig.runtime.dispatch(show(ready))
        rig.dictation.listeners[0].onError(DictationError.MIC_UNAVAILABLE)
        assertEquals(Phase.NeedsMic, rig.runtime.state.phase)
        assertEquals(1, rig.dictation.cancels)
    }

    @Test fun tapInNeedsMicAsksTheScreenForPermission() {
        val rig = Rig(noMic)
        rig.runtime.dispatch(show(noMic))
        assertEquals(Phase.NeedsMic, rig.runtime.state.phase)
        rig.runtime.dispatch(PanelEvent.MainUp(10))
        assertEquals(listOf("requestMic"), rig.ui.calls)
        assertTrue(rig.dictation.listeners.isEmpty())
    }

    @Test fun tapInNeedsModelStartsTheDownload() {
        val rig = Rig(noModel)
        rig.runtime.dispatch(show(noModel))
        assertEquals(Phase.NeedsModel, rig.runtime.state.phase)
        rig.runtime.dispatch(PanelEvent.MainUp(10))
        assertEquals(listOf("startDownload"), rig.ui.calls)
    }

    @Test fun openChatCallsTheBackendAndClosesThePanel() {
        val rig = Rig(ready)
        rig.runtime.dispatch(show(ready))
        rig.runtime.dispatch(PanelEvent.OpenChat)
        assertEquals(1, (rig.backend as FakeBackend).chats)
        assertEquals(listOf("hidePanel"), rig.ui.calls)
    }

    @Test fun screenEffectsAreSkippedWithoutUi() {
        val rig = Rig(ready)
        rig.runtime.ui = null
        rig.runtime.dispatch(show(ready))
        rig.runtime.dispatch(PanelEvent.Cancel)
        assertEquals(Phase.Idle, rig.runtime.state.phase)
    }

    @Test fun stateListenerIsCalledOnChangeAndNotAfterRemoval() {
        val rig = Rig(ready)
        val seen = ArrayList<Phase>()
        val listener: (PanelState) -> Unit = { seen.add(it.phase) }
        rig.runtime.addStateListener(listener)
        rig.runtime.dispatch(show(ready))
        assertEquals(listOf(Phase.Recording), seen)
        rig.runtime.removeStateListener(listener)
        rig.runtime.dispatch(PanelEvent.Cancel)
        assertEquals(listOf(Phase.Recording), seen)
    }

    @Test fun copyAnswerGivesTheTextToTheScreen() {
        val rig = Rig(ready, StubBackend())
        rig.dictation.stopText = "вопрос"
        rig.runtime.dispatch(show(ready))
        rig.runtime.dispatch(PanelEvent.Send)
        rig.runtime.dispatch(PanelEvent.CopyAnswer)
        assertEquals("copyText:вопрос", rig.ui.calls.last())
        assertTrue(rig.runtime.state.copied)
    }

    @Test fun stubBackendAnswersWithTheQuestionAtOnce() {
        val rig = Rig(ready, StubBackend())
        rig.dictation.stopText = "вопрос"
        rig.runtime.dispatch(show(ready))
        rig.runtime.dispatch(PanelEvent.Send)
        assertEquals(Phase.Answer, rig.runtime.state.phase)
        assertEquals("вопрос", rig.runtime.state.answer)
    }
}

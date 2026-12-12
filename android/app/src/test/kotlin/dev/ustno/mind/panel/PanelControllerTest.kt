package dev.ustno.mind.panel

import dev.ustno.mind.asr.DictationError
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class PanelControllerTest {
    private val ready = Env(locked = false, micGranted = true, modelReady = true)
    private val noMic = Env(locked = false, micGranted = false, modelReady = true)
    private val noModel = Env(locked = false, micGranted = true, modelReady = false)
    private val locked = Env(locked = true, micGranted = true, modelReady = true)

    private fun show(visible: Boolean, env: Env = ready, camera: Boolean = false) =
        PanelEvent.Show(wasVisible = visible, env = env, fromCamera = camera)

    private fun recording(): PanelController {
        val c = PanelController()
        c.handle(show(false))
        return c
    }

    private fun editing(text: String): PanelController {
        val c = recording()
        c.handle(PanelEvent.EditText)
        c.handle(PanelEvent.RecordingFinished(text))
        return c
    }

    private fun answered(): PanelController {
        val c = editing("вопрос")
        c.handle(PanelEvent.Send)
        c.handle(PanelEvent.AnswerDone(1, "ответ"))
        return c
    }

    @Test fun hiddenShowStartsRecordingAtOnce() {
        val c = PanelController()
        val effects = c.handle(show(false))
        assertEquals(Phase.Recording, c.state.phase)
        assertEquals(
            listOf(PanelEffect.StartRecording, PanelEffect.Vibrate, PanelEffect.Prewarm),
            effects,
        )
    }

    @Test fun showWithoutMicAsksForMic() {
        val c = PanelController()
        val effects = c.handle(show(false, noMic))
        assertEquals(Phase.NeedsMic, c.state.phase)
        assertEquals(listOf(PanelEffect.Prewarm), effects)
    }

    @Test fun showWithoutModelAsksForModel() {
        val c = PanelController()
        c.handle(show(false, noModel))
        assertEquals(Phase.NeedsModel, c.state.phase)
    }

    @Test fun lockedPhoneDoesNotRecord() {
        val c = PanelController()
        val effects = c.handle(show(false, locked))
        assertEquals(Phase.Locked, c.state.phase)
        assertEquals(emptyList<PanelEffect>(), effects)
    }

    @Test fun lockWhileRecordingCancelsAndWipes() {
        val c = recording()
        c.handle(PanelEvent.RecordingText("секрет"))
        val effects = c.handle(PanelEvent.EnvChanged(locked))
        assertEquals(listOf(PanelEffect.CancelRecording), effects)
        assertEquals(Phase.Locked, c.state.phase)
        assertEquals("", c.state.text)
    }

    @Test fun unlockWhileLockedStartsRecording() {
        val c = PanelController()
        c.handle(show(false, locked))
        val effects = c.handle(PanelEvent.EnvChanged(ready))
        assertEquals(Phase.Recording, c.state.phase)
        assertEquals(listOf(PanelEffect.StartRecording, PanelEffect.Prewarm), effects)
    }

    @Test fun lockWhileHiddenKeepsIdleAndDoesNotRecord() {
        val c = PanelController()
        val effects = c.handle(PanelEvent.EnvChanged(locked))
        assertEquals(Phase.Idle, c.state.phase)
        assertEquals(emptyList<PanelEffect>(), effects)
    }

    @Test fun readyWhileHiddenDoesNotOpenMicrophone() {
        val c = PanelController()
        c.handle(PanelEvent.EnvChanged(locked))
        val effects = c.handle(PanelEvent.EnvChanged(ready))
        assertEquals(Phase.Idle, c.state.phase)
        assertEquals(emptyList<PanelEffect>(), effects)
        c.handle(show(false, ready))
        assertEquals(Phase.Recording, c.state.phase)
    }

    @Test fun visibleShowWhileLockedAndNowUnlockedStartsRecording() {
        val c = PanelController()
        c.handle(show(false, locked))
        c.handle(show(true, ready))
        assertEquals(Phase.Recording, c.state.phase)
    }

    @Test fun secondShowWhileRecordingStopsAndSends() {
        val c = recording()
        c.handle(PanelEvent.RecordingText("привет"))
        val effects = c.handle(show(true))
        assertEquals(listOf(PanelEffect.StopRecording), effects)
        assertEquals(Phase.Finishing, c.state.phase)
        val sent = c.handle(PanelEvent.RecordingFinished("привет мир"))
        assertEquals(Phase.Sending, c.state.phase)
        assertEquals(
            listOf(PanelEffect.Ask(Question(1, "привет мир", emptyList(), emptyList())), PanelEffect.Buzz(BuzzKind.SEND)),
            sent,
        )
    }

    @Test fun thirdShowWhileFinishingDoesNotSendTwice() {
        val c = recording()
        c.handle(show(true))
        val effects = c.handle(show(true))
        assertEquals(listOf(PanelEffect.Prewarm), effects)
        assertEquals(Phase.Finishing, c.state.phase)
    }

    @Test fun visibleShowWhileEditingOnlyPrewarms() {
        val c = editing("текст")
        val effects = c.handle(show(true))
        assertEquals(listOf(PanelEffect.Prewarm), effects)
        assertEquals(Phase.Editing, c.state.phase)
        assertEquals("текст", c.state.text)
    }

    @Test fun visibleShowWhileSendingOnlyPrewarms() {
        val c = editing("вопрос")
        c.handle(PanelEvent.Send)
        assertEquals(Phase.Sending, c.state.phase)
        val effects = c.handle(show(true))
        assertEquals(listOf(PanelEffect.Prewarm), effects)
        assertEquals(Phase.Sending, c.state.phase)
    }

    @Test fun visibleShowWhileAnswerStartsNewQuestion() {
        val c = answered()
        val effects = c.handle(show(true))
        assertEquals(Phase.Recording, c.state.phase)
        assertEquals("", c.state.text)
        assertEquals("", c.state.answer)
        assertEquals(listOf(PanelEffect.StartRecording, PanelEffect.Vibrate, PanelEffect.Prewarm), effects)
    }

    @Test fun returnFromCameraIsNotASecondPress() {
        val c = recording()
        c.handle(PanelEvent.RecordingText("раз"))
        assertEquals(emptyList<PanelEffect>(), c.handle(PanelEvent.Hide(forCamera = true)))
        val effects = c.handle(show(false, camera = true))
        assertEquals(listOf(PanelEffect.Prewarm), effects)
        assertEquals(Phase.Recording, c.state.phase)
        assertEquals("раз", c.state.text)
    }

    @Test fun hideCancelsRecordingAndWipesText() {
        val c = recording()
        c.handle(PanelEvent.RecordingText("раз"))
        val effects = c.handle(PanelEvent.Hide(forCamera = false))
        assertEquals(listOf(PanelEffect.CancelRecording), effects)
        assertEquals(Phase.Idle, c.state.phase)
        assertEquals("", c.state.text)
    }

    @Test fun hideWhileSendingKeepsAnswerRunningAndIgnoresItsResult() {
        val c = editing("вопрос")
        c.handle(PanelEvent.Send)
        val effects = c.handle(PanelEvent.Hide(forCamera = false))
        assertEquals(emptyList<PanelEffect>(), effects)
        assertEquals(Phase.Idle, c.state.phase)
        c.handle(PanelEvent.AnswerDone(1, "поздно"))
        assertEquals(Phase.Idle, c.state.phase)
        assertEquals("", c.state.answer)
    }

    @Test fun staleAnswerDoesNotTouchNewQuestion() {
        val c = editing("первый")
        c.handle(PanelEvent.Send)
        c.handle(PanelEvent.Hide(forCamera = false))
        c.handle(show(false))
        c.handle(PanelEvent.EditText)
        c.handle(PanelEvent.RecordingFinished("второй"))
        c.handle(PanelEvent.Send)
        assertEquals(2, c.state.questionId)
        c.handle(PanelEvent.AnswerDone(1, "старый"))
        assertEquals(Phase.Sending, c.state.phase)
        c.handle(PanelEvent.AnswerDone(2, "новый"))
        assertEquals(Phase.Answer, c.state.phase)
        assertEquals("новый", c.state.answer)
    }

    @Test fun sendButtonWhileRecordingFinishesThenAsks() {
        val c = recording()
        assertEquals(listOf(PanelEffect.StopRecording), c.handle(PanelEvent.Send))
        assertEquals(Phase.Finishing, c.state.phase)
        val effects = c.handle(PanelEvent.RecordingFinished("сколько"))
        assertEquals(Phase.Sending, c.state.phase)
        assertEquals(
            listOf(PanelEffect.Ask(Question(1, "сколько", emptyList(), emptyList())), PanelEffect.Buzz(BuzzKind.SEND)),
            effects,
        )
    }

    @Test fun emptySendStaysInEditing() {
        val c = editing("")
        assertEquals(emptyList<PanelEffect>(), c.handle(PanelEvent.Send))
        assertEquals(Phase.Editing, c.state.phase)
    }

    @Test fun emptyRecordingThenSendGoesToEditing() {
        val c = recording()
        c.handle(PanelEvent.Send)
        val effects = c.handle(PanelEvent.RecordingFinished(""))
        assertEquals(Phase.Editing, c.state.phase)
        assertEquals(listOf(PanelEffect.ShowKeyboard), effects)
    }

    @Test fun textButtonStopsRecordingAndShowsKeyboard() {
        val c = recording()
        assertEquals(listOf(PanelEffect.StopRecording), c.handle(PanelEvent.EditText))
        val effects = c.handle(PanelEvent.RecordingFinished("раз два"))
        assertEquals(Phase.Editing, c.state.phase)
        assertEquals("раз два", c.state.text)
        assertEquals(listOf(PanelEffect.ShowKeyboard), effects)
    }

    @Test fun typedTextIsKept() {
        val c = editing("раз")
        c.handle(PanelEvent.TextEdited("раз два"))
        assertEquals("раз два", c.state.text)
    }

    @Test fun appendMoreJoinsNewSpeechToOldText() {
        val c = editing("один")
        val effects = c.handle(PanelEvent.AppendMore)
        assertEquals(listOf(PanelEffect.HideKeyboard, PanelEffect.StartRecording), effects)
        assertEquals(Phase.Recording, c.state.phase)
        c.handle(PanelEvent.RecordingText("два"))
        assertEquals("один два", c.state.text)
        c.handle(PanelEvent.EditText)
        c.handle(PanelEvent.RecordingFinished("два три"))
        assertEquals("один два три", c.state.text)
    }

    @Test fun holdInAnswerRecordsAndSendsOnRelease() {
        val c = answered()
        assertEquals(listOf(PanelEffect.StartRecording), c.handle(PanelEvent.MainDown))
        assertEquals(Phase.Recording, c.state.phase)
        assertEquals("", c.state.answer)
        assertEquals(listOf(PanelEffect.StopRecording), c.handle(PanelEvent.MainUp(500)))
        assertEquals(Phase.Finishing, c.state.phase)
        val effects = c.handle(PanelEvent.RecordingFinished("еще вопрос"))
        assertEquals(2, c.state.questionId)
        assertEquals(
            listOf(PanelEffect.Ask(Question(2, "еще вопрос", emptyList(), emptyList())), PanelEffect.Buzz(BuzzKind.SEND)),
            effects,
        )
    }

    @Test fun holdOfExactlyThreeHundredMsCountsAsHold() {
        val c = answered()
        c.handle(PanelEvent.MainDown)
        assertEquals(listOf(PanelEffect.StopRecording), c.handle(PanelEvent.MainUp(300)))
    }

    @Test fun shortTapInAnswerKeepsRecording() {
        val c = answered()
        c.handle(PanelEvent.MainDown)
        assertEquals(emptyList<PanelEffect>(), c.handle(PanelEvent.MainUp(100)))
        assertEquals(Phase.Recording, c.state.phase)
        assertEquals(null, c.state.holdFrom)
    }

    @Test fun holdInEditingAppendsAndSendsOnRelease() {
        val c = editing("abc")
        assertEquals(listOf(PanelEffect.HideKeyboard, PanelEffect.StartRecording), c.handle(PanelEvent.MainDown))
        assertEquals(listOf(PanelEffect.StopRecording), c.handle(PanelEvent.MainUp(400)))
        val effects = c.handle(PanelEvent.RecordingFinished("def"))
        assertEquals(
            listOf(PanelEffect.Ask(Question(1, "abc def", emptyList(), emptyList())), PanelEffect.Buzz(BuzzKind.SEND)),
            effects,
        )
    }

    @Test fun shortTapInEditingDropsTentativeRecordingAndSends() {
        val c = editing("abc")
        c.handle(PanelEvent.MainDown)
        c.handle(PanelEvent.RecordingText("шум"))
        val effects = c.handle(PanelEvent.MainUp(100))
        assertEquals(
            listOf(
                PanelEffect.CancelRecording,
                PanelEffect.Ask(Question(1, "abc", emptyList(), emptyList())),
                PanelEffect.Buzz(BuzzKind.SEND),
            ),
            effects,
        )
        assertEquals(Phase.Sending, c.state.phase)
    }

    @Test fun holdDoesNothingWithoutMic() {
        val c = PanelController()
        c.handle(show(false, noMic))
        assertEquals(emptyList<PanelEffect>(), c.handle(PanelEvent.MainDown))
        assertEquals(Phase.NeedsMic, c.state.phase)
    }

    @Test fun cancelWhileRecordingWipesAndHides() {
        val c = recording()
        c.handle(PanelEvent.RecordingText("раз"))
        val effects = c.handle(PanelEvent.Cancel)
        assertEquals(listOf(PanelEffect.CancelRecording, PanelEffect.Hide), effects)
        assertEquals(Phase.Idle, c.state.phase)
        assertEquals("", c.state.text)
    }

    @Test fun cancelWhileFinishingIgnoresTheLateText() {
        val c = recording()
        c.handle(PanelEvent.Send)
        val effects = c.handle(PanelEvent.Cancel)
        assertEquals(listOf(PanelEffect.CancelRecording, PanelEffect.Hide), effects)
        assertEquals(emptyList<PanelEffect>(), c.handle(PanelEvent.RecordingFinished("поздно")))
        assertEquals(Phase.Idle, c.state.phase)
        assertEquals("", c.state.text)
    }

    @Test fun cancelWhileSendingStopsBackend() {
        val c = editing("вопрос")
        c.handle(PanelEvent.Send)
        assertEquals(listOf(PanelEffect.StopBackend, PanelEffect.Hide), c.handle(PanelEvent.Cancel))
    }

    @Test fun openChatClosesPanel() {
        val c = answered()
        assertEquals(listOf(PanelEffect.OpenInChat, PanelEffect.Hide), c.handle(PanelEvent.OpenChat))
        assertEquals(Phase.Idle, c.state.phase)
    }

    @Test fun answerStreamsThenCompletes() {
        val c = editing("вопрос")
        c.handle(PanelEvent.Send)
        c.handle(PanelEvent.AnswerPart(1, "от"))
        assertEquals("от", c.state.answer)
        c.handle(PanelEvent.AnswerDone(1, "ответ"))
        assertEquals(Phase.Answer, c.state.phase)
        assertEquals("ответ", c.state.answer)
    }

    @Test fun answerFailureShowsError() {
        val c = editing("вопрос")
        c.handle(PanelEvent.Send)
        c.handle(PanelEvent.AnswerFailed(1, "network"))
        assertEquals(Phase.Error, c.state.phase)
        assertEquals("network", c.state.errorCode)
        assertEquals("вопрос", c.state.text)
    }

    @Test fun tapAfterAnswerFailureAsksTheSameQuestionAgain() {
        val c = editing("вопрос")
        c.handle(PanelEvent.Send)
        c.handle(PanelEvent.AnswerFailed(1, "chat"))
        val effects = c.handle(PanelEvent.MainUp(0))
        assertEquals(Phase.Sending, c.state.phase)
        assertEquals("", c.state.errorCode)
        assertFalse(c.state.retry)
        val question = (effects.first() as PanelEffect.Ask).question
        assertEquals("вопрос", question.text)
        assertEquals(2, question.id)
        c.handle(PanelEvent.AnswerDone(1, "старый"))
        assertEquals(Phase.Sending, c.state.phase)
        c.handle(PanelEvent.AnswerDone(2, "ответ"))
        assertEquals(Phase.Answer, c.state.phase)
    }

    @Test fun typingAfterAnswerFailureTurnsRetryOff() {
        val c = editing("вопрос")
        c.handle(PanelEvent.Send)
        c.handle(PanelEvent.AnswerFailed(1, "chat"))
        assertEquals(true, c.state.retry)
        c.handle(PanelEvent.EditText)
        assertEquals(Phase.Editing, c.state.phase)
        assertFalse(c.state.retry)
    }

    @Test fun tapOnNoModelErrorOpensMind() {
        val c = editing("вопрос")
        c.handle(PanelEvent.Send)
        c.handle(PanelEvent.AnswerFailed(1, AskError.NO_MODEL))
        assertEquals(listOf(PanelEffect.OpenInChat, PanelEffect.Hide), c.handle(PanelEvent.MainUp(0)))
        assertEquals(Phase.Idle, c.state.phase)
    }

    @Test fun serverUnreachableRetryAsksSameQuestionAndOpenChatOpensApp() {
        val c = editing("вопрос")
        c.handle(PanelEvent.Send)
        c.handle(PanelEvent.AnswerFailed(1, AskError.SERVER_UNREACHABLE))
        assertEquals(Phase.Error, c.state.phase)
        assertEquals(AskError.SERVER_UNREACHABLE, c.state.errorCode)
        assertEquals(listOf(PanelEffect.OpenInChat, PanelEffect.Hide), c.handle(PanelEvent.OpenChat))
        val again = editing("вопрос")
        again.handle(PanelEvent.Send)
        again.handle(PanelEvent.AnswerFailed(1, AskError.SERVER_UNREACHABLE))
        val question = (again.handle(PanelEvent.MainUp(0)).first() as PanelEffect.Ask).question
        assertEquals("вопрос", question.text)
        assertEquals(Phase.Sending, again.state.phase)
    }

    @Test fun tapWhileSendingStopsAnswerAndKeepsPartText() {
        val c = editing("вопрос")
        c.handle(PanelEvent.Send)
        c.handle(PanelEvent.AnswerPart(1, "часть"))
        assertEquals(listOf(PanelEffect.StopBackend), c.handle(PanelEvent.MainUp(50)))
        assertEquals(Phase.Answer, c.state.phase)
        c.handle(PanelEvent.AnswerPart(1, "позже"))
        assertEquals("часть", c.state.answer)
    }

    @Test fun tapWhileRequestIsOpenApprovesInsteadOfStopping() {
        val c = editing("вопрос")
        c.handle(PanelEvent.Send)
        val call = QuickAskCall("set_alarm", null, null, null)
        c.handle(PanelEvent.AnswerFrame(1, call, emptyList(), call))
        assertEquals(listOf(PanelEffect.Approve(true)), c.handle(PanelEvent.MainUp(50)))
        assertEquals(Phase.Sending, c.state.phase)
        assertEquals(null, c.state.approval)
    }

    @Test fun tapOnReplyRequestApprovesAndSecondTapStops() {
        val c = editing("вопрос")
        c.handle(PanelEvent.Send)
        val call = QuickAskCall("reply_message", null, null, null, mapOf("chat" to "Anna", "text" to "Hi"))
        c.handle(PanelEvent.AnswerFrame(1, call, emptyList(), call))
        assertEquals(listOf(PanelEffect.Approve(true)), c.handle(PanelEvent.MainUp(50)))
        // The request is closed: the same button stops the answer again.
        assertEquals(listOf(PanelEffect.StopBackend), c.handle(PanelEvent.MainUp(50)))
        assertEquals(Phase.Answer, c.state.phase)
    }

    @Test fun mainButtonWithoutMicOpensPermissionThenGrantStartsRecording() {
        val c = PanelController()
        c.handle(show(false, noMic))
        assertEquals(listOf(PanelEffect.RequestMic), c.handle(PanelEvent.MainUp(50)))
        c.handle(PanelEvent.EnvChanged(ready))
        assertEquals(Phase.Recording, c.state.phase)
    }

    @Test fun mainButtonWithoutModelStartsDownloadAndTextStillWorks() {
        val c = PanelController()
        c.handle(show(false, noModel))
        assertEquals(listOf(PanelEffect.StartDownload), c.handle(PanelEvent.MainUp(50)))
        assertEquals(listOf(PanelEffect.ShowKeyboard), c.handle(PanelEvent.EditText))
        assertEquals(Phase.Editing, c.state.phase)
    }

    @Test fun micLostDuringRecordingGoesToNeedsMic() {
        val c = recording()
        val effects = c.handle(PanelEvent.RecordingError(DictationError.MIC_UNAVAILABLE))
        assertEquals(listOf(PanelEffect.CancelRecording), effects)
        assertEquals(Phase.NeedsMic, c.state.phase)
    }

    @Test fun limitReachedKeepsTextInEditing() {
        val c = recording()
        c.handle(PanelEvent.RecordingText("длинно"))
        assertEquals(listOf(PanelEffect.StopRecording), c.handle(PanelEvent.RecordingError(DictationError.LIMIT_REACHED)))
        c.handle(PanelEvent.RecordingFinished("длинно"))
        assertEquals(Phase.Editing, c.state.phase)
        assertEquals("длинно", c.state.text)
    }

    @Test fun otherDictationErrorShowsErrorAndTapRetries() {
        val c = recording()
        c.handle(PanelEvent.RecordingError(DictationError.RECOGNITION_FAILED))
        assertEquals(Phase.Error, c.state.phase)
        assertEquals(DictationError.RECOGNITION_FAILED, c.state.errorCode)
        c.handle(PanelEvent.MainUp(50))
        assertEquals(Phase.Recording, c.state.phase)
        assertEquals("", c.state.errorCode)
    }

    @Test fun onlySelectedEnabledChipsAndAllAttachmentsGoToTheQuestion() {
        val chips = listOf(
            Chip("a", "A", selected = true, enabled = true),
            Chip("b", "B", selected = true, enabled = false),
            Chip("c", "C", selected = false, enabled = true),
        )
        val start = PanelState(
            phase = Phase.Editing,
            text = " вопрос ",
            chips = chips,
            attachments = listOf(Attachment("p", "Photo")),
        )
        val c = PanelController(start)
        val effects = c.handle(PanelEvent.Send)
        assertEquals(
            listOf(PanelEffect.Ask(Question(1, "вопрос", listOf("a"), listOf("p"))), PanelEffect.Buzz(BuzzKind.SEND)),
            effects,
        )
    }

    private fun editingWithSearch(ready: Boolean, on: Boolean): PanelController {
        val c = PanelController(PanelState(phase = Phase.Editing, text = "q"), this.ready)
        c.handle(PanelEvent.SearchInfoChanged(ready, on))
        return c
    }

    @Test fun searchInfoPutsTheSearchChipFirst() {
        val c = PanelController(
            PanelState(phase = Phase.Editing, chips = listOf(Chip("a", "A", selected = false, enabled = true))),
        )
        c.handle(PanelEvent.SearchInfoChanged(ready = true, on = true))
        assertEquals(listOf("search", "a"), c.state.chips.map { it.id })
        assertEquals(Chip("search", "", selected = true, enabled = true), c.state.chips[0])
    }

    @Test fun searchNotReadyIsOffAndDisabled() {
        val c = editingWithSearch(ready = false, on = true)
        assertEquals(Chip("search", "", selected = false, enabled = false), c.state.chips[0])
        assertEquals(emptyList<PanelEffect>(), c.handle(PanelEvent.ToggleChip("search")))
        assertFalse(c.state.chips[0].selected)
    }

    @Test fun toggleSearchFlipsAndReports() {
        val c = editingWithSearch(ready = true, on = true)
        val effects = c.handle(PanelEvent.ToggleChip("search"))
        assertEquals(listOf<PanelEffect>(PanelEffect.ChipChanged("search", false)), effects)
        assertFalse(c.state.chips[0].selected)
    }

    @Test fun searchGoesToTheQuestionOnlyWhenOn() {
        val on = editingWithSearch(ready = true, on = true)
        assertEquals(
            listOf<PanelEffect>(PanelEffect.Ask(Question(1, "q", listOf("search"), emptyList())), PanelEffect.Buzz(BuzzKind.SEND)),
            on.handle(PanelEvent.Send),
        )
        val off = editingWithSearch(ready = true, on = false)
        assertEquals(
            listOf<PanelEffect>(PanelEffect.Ask(Question(1, "q", emptyList(), emptyList())), PanelEffect.Buzz(BuzzKind.SEND)),
            off.handle(PanelEvent.Send),
        )
    }

    @Test fun searchToggleWorksInAnswerOtherLabelsAreIgnoredThere() {
        val c = PanelController(
            PanelState(
                phase = Phase.Answer,
                chips = listOf(
                    Chip("search", "", selected = true, enabled = true),
                    Chip("a", "A", selected = true, enabled = true),
                ),
            ),
        )
        assertEquals(emptyList<PanelEffect>(), c.handle(PanelEvent.ToggleChip("a")))
        assertEquals(true, c.state.chips[1].selected)
        assertEquals(
            listOf<PanelEffect>(PanelEffect.ChipChanged("search", false)),
            c.handle(PanelEvent.ToggleChip("search")),
        )
        assertFalse(c.state.chips[0].selected)
    }

    @Test fun searchToggleIsIgnoredWhenIdleAndLocked() {
        for (phase in listOf(Phase.Idle, Phase.Locked)) {
            val c = PanelController(
                PanelState(phase = phase, chips = listOf(Chip("search", "", selected = true, enabled = true))),
            )
            assertEquals(emptyList<PanelEffect>(), c.handle(PanelEvent.ToggleChip("search")))
            assertEquals(true, c.state.chips[0].selected)
        }
    }

    @Test fun unavailableSearchToggleIsIgnoredInAnswerToo() {
        val c = PanelController(
            PanelState(phase = Phase.Answer, chips = listOf(Chip("search", "", selected = false, enabled = false))),
        )
        assertEquals(emptyList<PanelEffect>(), c.handle(PanelEvent.ToggleChip("search")))
        assertFalse(c.state.chips[0].selected)
    }

    @Test fun searchChipKeepsItsValueOnANewQuestion() {
        val start = PanelState(
            phase = Phase.Answer,
            chips = listOf(
                Chip("search", "", selected = true, enabled = true),
                Chip("a", "A", selected = true, enabled = true),
            ),
        )
        val c = PanelController(start, ready)
        c.handle(show(true))
        assertEquals(true, c.state.chips[0].selected)
        assertFalse(c.state.chips[1].selected)
    }

    @Test fun freshQuestionDeselectsChipsAndDropsAttachments() {
        val start = PanelState(
            phase = Phase.Answer,
            chips = listOf(Chip("a", "A", selected = true, enabled = true)),
            attachments = listOf(Attachment("p", "Photo")),
        )
        val c = PanelController(start, ready)
        c.handle(show(true))
        assertFalse(c.state.chips[0].selected)
        assertEquals(emptyList<Attachment>(), c.state.attachments)
    }
}

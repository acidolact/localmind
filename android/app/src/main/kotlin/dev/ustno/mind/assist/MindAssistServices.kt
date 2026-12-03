package dev.ustno.mind.assist

import android.annotation.TargetApi
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.os.RemoteException
import android.service.voice.VoiceInteractionService
import android.service.voice.VoiceInteractionSession
import android.service.voice.VoiceInteractionSessionService
import android.speech.RecognitionService
import android.speech.SpeechRecognizer

/** Lets Android offer Mind as the digital assistant app. */
class MindAssistantService : VoiceInteractionService() {
    override fun onReady() {
        super.onReady()
        ready = this
        MindReport.init(this)
        MindReport.add("assistant service ready")
    }

    override fun onShutdown() {
        if (ready === this) ready = null
        super.onShutdown()
    }

    companion object {
        @Volatile
        private var ready: MindAssistantService? = null

        /** Shows the panel again, for example after the microphone question. False when the service is not ready. */
        fun showPanel(): Boolean {
            val service = ready ?: return false
            return try {
                service.showSession(Bundle(), 0)
                true
            } catch (e: IllegalStateException) {
                false
            }
        }
    }
}

/** Creates the window shown on an assistant invocation. */
class MindSessionService : VoiceInteractionSessionService() {
    override fun onNewSession(args: Bundle?): VoiceInteractionSession {
        MindReport.init(this)
        MindReport.add("onNewSession")
        try {
            return MindSession(this)
        } catch (e: Throwable) {
            MindReport.addFailure("MindSession.create", e)
            throw e
        }
    }
}

/**
 * Android requires an assistant to name a recognition service. Mind offers no
 * recognition to other apps, so every request fails at once.
 */
class MindRecognitionService : RecognitionService() {
    override fun onStartListening(recognizerIntent: Intent?, listener: RecognitionService.Callback?) {
        try {
            listener?.error(SpeechRecognizer.ERROR_CLIENT)
        } catch (_: RemoteException) {
            // The caller is gone, so there is nobody to tell.
        }
    }

    override fun onCancel(listener: RecognitionService.Callback?) = Unit

    override fun onStopListening(listener: RecognitionService.Callback?) = Unit

    // Only called by Android 13 and later.
    @TargetApi(Build.VERSION_CODES.TIRAMISU)
    override fun onCheckRecognitionSupport(
        recognizerIntent: Intent,
        supportCallback: RecognitionService.SupportCallback
    ) {
        supportCallback.onError(SpeechRecognizer.ERROR_CLIENT)
    }
}

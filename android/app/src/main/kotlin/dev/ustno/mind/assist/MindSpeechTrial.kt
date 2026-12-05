package dev.ustno.mind.assist

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import dev.ustno.mind.asr.Dictation
import dev.ustno.mind.asr.DictationError
import dev.ustno.mind.asr.MindAsr
import io.flutter.plugin.common.BinaryMessenger
import io.flutter.plugin.common.MethodChannel

/**
 * Trial dictation of the onboarding step (T49b2), over `dev.ustno.mind/speech_trial`.
 * Dart to Kotlin: `start` (answers "ok", "mic_denied" or "model_missing"), `stop` (always answers a String: the final text, or the last text so far when the session was dropped),
 * `cancel` (drops the session, answers null). Kotlin to Dart: `text` (the whole text so far, String) and
 * `error` (a [DictationError] code, String). The engine is the app one ([MindAsr]); it answers on the main thread.
 * Audio is not saved; the text goes only to the screen that asked, never to a log or to disk. Main thread only.
 */
object MindSpeechTrial {
    const val CHANNEL = "dev.ustno.mind/speech_trial"

    private var channel: MethodChannel? = null
    private var app: Context? = null
    private var active = false
    private var session = 0
    private var lastText = ""
    private var pendingStop: MethodChannel.Result? = null

    /** Listens on the engine of [messenger]. Safe to call again for the same engine: the handler is replaced. */
    fun attach(messenger: BinaryMessenger, context: Context) {
        val appContext = context.applicationContext
        app = appContext
        val made = MethodChannel(messenger, CHANNEL)
        channel = made
        made.setMethodCallHandler { call, result ->
            when (call.method) {
                "start" -> result.success(start(appContext))
                "stop" -> stop(appContext, result)
                "cancel" -> {
                    drop()
                    result.success(null)
                }
                else -> result.notImplemented()
            }
        }
    }

    private fun start(context: Context): String {
        if (context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            return "mic_denied"
        }
        if (!MindAsr.files(context).isReady()) return "model_missing"
        drop()
        val engine = MindAsr.dictation(context)
        val mine = ++session
        active = true
        lastText = ""
        engine.start(object : Dictation.Listener {
            override fun onText(fullSoFar: String) {
                if (mine != session || !active) return
                lastText = fullSoFar
                channel?.invokeMethod("text", fullSoFar)
            }

            override fun onLevel(level: Float) = Unit

            override fun onError(code: String) {
                if (mine != session) return
                if (code != DictationError.LIMIT_REACHED) {
                    engine.cancel()
                    active = false
                    answerStop()
                }
                channel?.invokeMethod("error", code)
            }
        })
        return "ok"
    }

    private fun stop(context: Context, result: MethodChannel.Result) {
        if (!active) {
            result.success(lastText)
            return
        }
        if (pendingStop != null) {
            result.error("stop_active", "A stop is already waiting.", null)
            return
        }
        pendingStop = result
        val mine = session
        MindAsr.dictation(context).stop { text ->
            if (mine != session) return@stop
            active = false
            lastText = text
            answerStop()
        }
    }

    /** Answers a waiting `stop` with the last text and forgets it. Every `stop` gets exactly one answer. */
    private fun answerStop() {
        val waiting = pendingStop ?: return
        pendingStop = null
        waiting.success(lastText)
    }

    private fun drop() {
        val context = app
        if (active && context != null) MindAsr.dictation(context).cancel()
        active = false
        session++
        answerStop()
    }

    /** The activity is going away: a running trial is dropped and the handler removed. */
    fun release() {
        drop()
        channel?.setMethodCallHandler(null)
        channel = null
    }
}

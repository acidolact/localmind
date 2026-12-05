package dev.ustno.mind.assist

import android.Manifest
import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import dev.ustno.mind.asr.MindAsr
import io.flutter.plugin.common.BinaryMessenger
import io.flutter.plugin.common.MethodChannel

/**
 * Checks for the readiness list of the assistant settings (T49b): whether Mind may use the microphone and whether
 * the speech model files are all there. Over `dev.ustno.mind/speech_check`:
 * `state` (map `mic`, `model`, both Boolean), `requestMic` (asks the system, answers true or false after the
 * person decides), `openAppSettings` (the app page of the phone settings, answers whether it opened).
 * Nothing is recorded, read from the model or logged here. Main thread only.
 */
object MindSpeechCheck {
    const val CHANNEL = "dev.ustno.mind/speech_check"

    /** Request code of the microphone question; other codes in the app: 43 (debug screen). */
    const val REQUEST_MIC = 4901

    private var pending: MethodChannel.Result? = null

    /** True when the first grant result of a permission answer says yes. */
    fun answerGranted(grants: IntArray): Boolean =
        grants.isNotEmpty() && grants[0] == PackageManager.PERMISSION_GRANTED

    /** Listens on the engine of [messenger]. Safe to call again for the same engine: the handler is replaced. */
    fun attach(messenger: BinaryMessenger, activity: Activity) {
        val app = activity.applicationContext
        MindSpeechTrial.attach(messenger, app)
        MethodChannel(messenger, CHANNEL).setMethodCallHandler { call, result ->
            when (call.method) {
                "state" -> result.success(
                    mapOf(
                        "mic" to (app.checkSelfPermission(Manifest.permission.RECORD_AUDIO) ==
                            PackageManager.PERMISSION_GRANTED),
                        "model" to MindAsr.files(app).isReady(),
                    )
                )
                "requestMic" -> requestMic(activity, result)
                "openAppSettings" -> result.success(openAppSettings(activity))
                else -> result.notImplemented()
            }
        }
    }

    private fun requestMic(activity: Activity, result: MethodChannel.Result) {
        if (activity.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
            result.success(true)
            return
        }
        if (pending != null) {
            result.error("mic_request_active", "A microphone request is already active.", null)
            return
        }
        pending = result
        activity.requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO), REQUEST_MIC)
    }

    /** The activity passes every permission answer here. Returns true when it was the microphone answer. */
    fun onPermissionResult(requestCode: Int, grants: IntArray): Boolean {
        if (requestCode != REQUEST_MIC) return false
        val answer = pending
        pending = null
        answer?.success(answerGranted(grants))
        return true
    }

    /** The activity is going away: a waiting question gets an error. */
    fun release() {
        MindSpeechTrial.release()
        pending?.error("activity_detached", "Activity detached", null)
        pending = null
    }

    private fun openAppSettings(activity: Activity): Boolean = try {
        activity.startActivity(
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${activity.packageName}"))
        )
        true
    } catch (_: ActivityNotFoundException) {
        false
    }
}

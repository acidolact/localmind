package dev.ustno.mind.asr

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioManager
import android.media.AudioRecord
import android.os.Build
import dev.ustno.mind.assist.MindReport

/** Facts about the microphone at one moment. A null value means "could not be read". Never audio. */
class MicFacts(
    val state: Int?,
    val recordingState: Int?,
    val clientSilenced: Boolean?,
    val activeRecordings: Int?,
    val audioMode: Int?,
    val micMuted: Boolean?,
    val permissionGranted: Boolean?,
)

/** AudioRecord.state: 0 UNINITIALIZED, 1 INITIALIZED. */
fun micStateName(state: Int?): String = when (state) {
    null -> "n/a"
    0 -> "0(UNINITIALIZED)"
    1 -> "1(INITIALIZED)"
    else -> "$state(OTHER)"
}

/** AudioRecord.recordingState: 1 STOPPED, 3 RECORDING. */
fun micRecordingStateName(state: Int?): String = when (state) {
    null -> "n/a"
    1 -> "1(STOPPED)"
    3 -> "3(RECORDING)"
    else -> "$state(OTHER)"
}

/** AudioManager.mode: 0 NORMAL, 1 RINGTONE, 2 IN_CALL, 3 IN_COMMUNICATION, 4 CALL_SCREENING. */
fun micAudioModeName(mode: Int?): String = when (mode) {
    null -> "n/a"
    0 -> "0(NORMAL)"
    1 -> "1(RINGTONE)"
    2 -> "2(IN_CALL)"
    3 -> "3(IN_COMMUNICATION)"
    4 -> "4(CALL_SCREENING)"
    else -> "$mode(OTHER)"
}

/**
 * Error code after startRecording(): null when recordingState is RECORDING (3), otherwise "mic_busy"
 * (another app holds the microphone, or the state could not be read).
 */
fun micStartErrorCode(recordingState: Int?): String? =
    if (recordingState == 3) null else AudioCapture.ERROR_MIC_BUSY

private fun micValue(value: Any?): String = value?.toString() ?: "n/a"

/**
 * One report line about the microphone. [event] is "start" or "fail", [code] is the error code or "none",
 * [create] says how the AudioRecord was created, [detail] is a short fixed word or "-". Numbers and words only.
 */
fun micJournalLine(event: String, code: String, create: String, detail: String, facts: MicFacts): String =
    "mic journal: event=$event code=$code create=$create state=${micStateName(facts.state)} " +
        "recordingState=${micRecordingStateName(facts.recordingState)} " +
        "clientSilenced=${micValue(facts.clientSilenced)} activeRecordings=${micValue(facts.activeRecordings)} " +
        "audioMode=${micAudioModeName(facts.audioMode)} micMuted=${micValue(facts.micMuted)} " +
        "recordPermission=${micValue(facts.permissionGranted)} detail=$detail"

/** Reads the microphone facts and writes one line to [MindReport]. Never throws, never reads audio. */
object MindMicJournal {
    fun record(
        context: Context?,
        event: String,
        code: String,
        create: String,
        detail: String,
        recorder: AudioRecord?,
    ) {
        try {
            MindReport.add(micJournalLine(event, code, create, detail, collect(context, recorder)))
        } catch (e: Exception) {
            // The journal must never break the capture.
        }
    }

    private fun collect(context: Context?, recorder: AudioRecord?): MicFacts {
        val audio: AudioManager? = context?.let {
            runCatching { it.getSystemService(Context.AUDIO_SERVICE) as? AudioManager }.getOrNull()
        }
        return MicFacts(
            state = recorder?.let { runCatching { it.state }.getOrNull() },
            recordingState = recorder?.let { runCatching { it.recordingState }.getOrNull() },
            clientSilenced = silenced(recorder),
            activeRecordings = audio?.let { runCatching { it.activeRecordingConfigurations.size }.getOrNull() },
            audioMode = audio?.let { runCatching { it.mode }.getOrNull() },
            micMuted = audio?.let { runCatching { it.isMicrophoneMute }.getOrNull() },
            permissionGranted = context?.let {
                runCatching {
                    it.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
                }.getOrNull()
            },
        )
    }

    private fun silenced(recorder: AudioRecord?): Boolean? {
        if (recorder == null || Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return null
        return runCatching { recorder.activeRecordingConfiguration?.isClientSilenced }.getOrNull()
    }
}

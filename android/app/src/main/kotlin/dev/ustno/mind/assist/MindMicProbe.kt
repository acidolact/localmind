package dev.ustno.mind.assist

import android.annotation.SuppressLint
import android.content.Context
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import kotlin.math.abs

/** The loudest sample among the first [count] samples: 0..32768. */
fun mindPeakLevel(samples: ShortArray, count: Int): Int {
    var peak = 0
    for (i in 0 until minOf(count, samples.size)) {
        val level = abs(samples[i].toInt())
        if (level > peak) peak = level
    }
    return peak
}

/** One report line about one microphone source. Numbers and words only, never audio. */
fun mindMicLine(source: String, samples: Int, peak: Int, silenced: String, result: String): String =
    "source=$source result=$result samples=$samples peak=$peak peakPercent=${peak * 100 / 32768} " +
        "clientSilenced=$silenced"

/**
 * Records 3 seconds from each of two sources into memory, keeps only the peak level and the counts, and
 * writes one report line per source. The audio is never stored, logged or sent. Call [start] from the main
 * thread; the recording runs on its own thread and the lines are added on the main thread when it ends.
 * The caller must hold the RECORD_AUDIO permission.
 */
object MindMicProbe {
    private const val RATE = 16_000
    private const val SOURCE_MS = 3_000L
    private val SOURCES = listOf(
        "VOICE_RECOGNITION" to MediaRecorder.AudioSource.VOICE_RECOGNITION,
        "MIC" to MediaRecorder.AudioSource.MIC
    )
    private val main = Handler(Looper.getMainLooper())
    private var running = false

    /** Returns false, and does nothing, if a probe is already running. [label] names the situation. */
    fun start(label: String, onDone: () -> Unit): Boolean {
        if (running) return false
        running = true
        MindReport.add("mic: start case=$label")
        Thread {
            val lines = SOURCES.map { (name, source) -> record(name, source) }
            main.post {
                lines.forEach { MindReport.add("mic: case=$label $it") }
                running = false
                onDone()
            }
        }.start()
        return true
    }

    @SuppressLint("MissingPermission")
    private fun record(name: String, source: Int): String {
        val minBytes = AudioRecord.getMinBufferSize(
            RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT
        )
        if (minBytes <= 0) return mindMicLine(name, 0, 0, "n/a", "no buffer size $minBytes")
        var recorder: AudioRecord? = null
        try {
            recorder = AudioRecord(
                source, RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, minBytes * 2
            )
            if (recorder.state != AudioRecord.STATE_INITIALIZED) {
                return mindMicLine(name, 0, 0, "n/a", "not initialized")
            }
            recorder.startRecording()
            if (recorder.recordingState != AudioRecord.RECORDSTATE_RECORDING) {
                return mindMicLine(name, 0, 0, "n/a", "not recording")
            }
            val buffer = ShortArray(minBytes / 2)
            var total = 0
            var peak = 0
            var silenced = "n/a"
            val endAt = SystemClock.elapsedRealtime() + SOURCE_MS
            while (SystemClock.elapsedRealtime() < endAt) {
                val read = recorder.read(buffer, 0, buffer.size)
                if (read < 0) return mindMicLine(name, total, peak, silenced, "read error $read")
                total += read
                peak = maxOf(peak, mindPeakLevel(buffer, read))
                if (silenced == "n/a") silenced = silencedState(recorder)
            }
            return mindMicLine(name, total, peak, silenced, "ok")
        } catch (e: RuntimeException) {
            return mindMicLine(name, 0, 0, "n/a", "failed ${e.javaClass.simpleName}")
        } finally {
            runCatching { recorder?.release() }
        }
    }

    private fun silencedState(recorder: AudioRecord): String {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return "n/a"
        return runCatching { recorder.activeRecordingConfiguration?.isClientSilenced?.toString() ?: "null" }
            .getOrElse { "unreadable(${it.javaClass.simpleName})" }
    }
}

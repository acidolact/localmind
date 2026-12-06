package dev.ustno.mind.asr

import android.annotation.SuppressLint
import android.content.Context
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.Process
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger

/**
 * Microphone capture, 16 kHz mono, source VOICE_RECOGNITION. Audio lives only in memory: frames of
 * [AsrChecks.FRAME] samples go to [onFrame]; nothing is written to disk or to the log.
 * All three callbacks run on the capture thread. The caller must hold the RECORD_AUDIO permission.
 */
class AudioCapture(
    private val onFrame: (FloatArray) -> Unit,
    private val onLevel: (Float) -> Unit,
    private val onError: (String) -> Unit,
    private val context: Context? = null,
) {
    private val running = AtomicBoolean(false)
    private val generation = AtomicInteger(0)
    private var thread: Thread? = null

    /** Thread that did not finish within [JOIN_MS] after stop(); the next start() waits for it. */
    @Volatile
    private var lingering: Thread? = null

    val isRunning: Boolean get() = running.get()

    fun start() {
        if (!running.compareAndSet(false, true)) return
        awaitLingering()
        val gen = generation.incrementAndGet()
        thread = Thread({
            runCatching { Process.setThreadPriority(Process.THREAD_PRIORITY_URGENT_AUDIO) }
            recordLoop(gen, 0)
        }, "mind-mic").also { it.start() }
    }

    fun stop() {
        running.set(false)
        generation.incrementAndGet()
        val t = thread
        thread = null
        if (t != null && t !== Thread.currentThread()) {
            t.join(JOIN_MS)
            if (t.isAlive) {
                lingering = t
                MindMicJournal.record(context, "fail", JOURNAL_STOP_TIMEOUT, "-", "join=${JOIN_MS}ms", null)
            }
        }
    }

    @SuppressLint("MissingPermission")
    private fun recordLoop(gen: Int, attempt: Int) {
        val recorder: AudioRecord = try {
            val minBuf = AudioRecord.getMinBufferSize(
                ModelCatalog.SAMPLE_RATE,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
            )
            val bufferSize = maxOf(minBuf, AsrChecks.FRAME * 2 * 4)
            AudioRecord(
                MediaRecorder.AudioSource.VOICE_RECOGNITION,
                ModelCatalog.SAMPLE_RATE,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
                bufferSize,
            )
        } catch (e: SecurityException) {
            if (generation.get() == gen) running.set(false)
            MindMicJournal.record(context, "fail", ERROR_MIC_DENIED, "SecurityException", "-", null)
            onError(ERROR_MIC_DENIED)
            return
        } catch (e: RuntimeException) {
            if (canRetry(gen, attempt, ERROR_MIC_INIT)) {
                retryAfterDelay(gen, attempt, ERROR_MIC_INIT, e.javaClass.simpleName)
                return
            }
            if (generation.get() == gen) running.set(false)
            MindMicJournal.record(context, "fail", ERROR_MIC_INIT, e.javaClass.simpleName, "-", null)
            onError(ERROR_MIC_INIT)
            return
        }
        if (recorder.state != AudioRecord.STATE_INITIALIZED) {
            val retry = canRetry(gen, attempt, ERROR_MIC_INIT)
            if (!retry) {
                if (generation.get() == gen) running.set(false)
                MindMicJournal.record(context, "fail", ERROR_MIC_INIT, "not_initialized", "-", recorder)
            }
            recorder.release()
            if (retry) {
                retryAfterDelay(gen, attempt, ERROR_MIC_INIT, "not_initialized")
                return
            }
            onError(ERROR_MIC_INIT)
            return
        }
        val slicer = FrameSlicer { frame ->
            onLevel(AsrChecks.levelOf(frame))
            onFrame(frame)
        }
        val buf = ShortArray(AsrChecks.FRAME)
        var failed = false
        var started = false
        var busy = false
        var silenced = false
        val silence = MindSilenceDetector()
        try {
            recorder.startRecording()
            started = true
            val startCode = micStartErrorCode(recorder.recordingState)
            if (startCode == null) {
                MindMicJournal.record(context, "start", "none", "ok", "-", recorder)
            } else {
                busy = true
                MindMicJournal.record(context, "fail", startCode, "ok", "recordingState", recorder)
            }
            while (!busy && running.get() && generation.get() == gen) {
                val n = recorder.read(buf, 0, buf.size)
                if (n < 0) {
                    failed = true
                    MindMicJournal.record(context, "fail", ERROR_MIC_READ, "ok", "read=$n", recorder)
                    break
                }
                if (n > 0) slicer.push(buf, n)
                if (n > 0 && silence.feed(buf, n) { MindMicJournal.silenced(recorder) }) {
                    silenced = true
                    MindMicJournal.record(context, "fail", ERROR_MIC_SILENCED, "ok", "silence", recorder)
                    break
                }
            }
        } catch (e: IllegalStateException) {
            failed = true
            val place = if (started) "read" else "start"
            MindMicJournal.record(context, "fail", ERROR_MIC_READ, "ok", "IllegalStateException@$place", recorder)
        } finally {
            runCatching { recorder.stop() }
            recorder.release()
        }
        if (busy && canRetry(gen, attempt, ERROR_MIC_BUSY)) {
            retryAfterDelay(gen, attempt, ERROR_MIC_BUSY, "ok")
            return
        }
        if ((failed || busy || silenced) && generation.get() == gen && running.compareAndSet(true, false)) {
            onError(
                when {
                    busy -> ERROR_MIC_BUSY
                    silenced -> ERROR_MIC_SILENCED
                    else -> ERROR_MIC_READ
                },
            )
        }
    }

    /** True when the failure [code] gets one more attempt and this capture was not stopped meanwhile. */
    private fun canRetry(gen: Int, attempt: Int, code: String): Boolean =
        micShouldRetry(code, attempt) && running.get() && generation.get() == gen

    /** Writes the retry to the journal, pauses, and runs the next attempt unless stop() came meanwhile. */
    private fun retryAfterDelay(gen: Int, attempt: Int, code: String, create: String) {
        MindMicJournal.record(context, "retry", code, create, "attempt=${attempt + 1}", null)
        try {
            Thread.sleep(MIC_RETRY_DELAY_MS)
        } catch (e: InterruptedException) {
            Thread.currentThread().interrupt()
            return
        }
        if (running.get() && generation.get() == gen) recordLoop(gen, attempt + 1)
    }

    /** Waits for a thread left over from a timed out stop(), so its AudioRecord is released first. */
    private fun awaitLingering() {
        val t = lingering ?: return
        lingering = null
        if (t === Thread.currentThread()) return
        try {
            t.join(JOIN_MS)
        } catch (e: InterruptedException) {
            Thread.currentThread().interrupt()
            return
        }
        if (t.isAlive) {
            MindMicJournal.record(context, "fail", JOURNAL_STOP_TIMEOUT, "-", "start_wait=${JOIN_MS}ms", null)
        }
    }

    companion object {
        const val ERROR_MIC_DENIED = "mic_denied"
        const val ERROR_MIC_INIT = "mic_init"
        const val ERROR_MIC_READ = "mic_read"
        const val ERROR_MIC_BUSY = "mic_busy"
        const val ERROR_MIC_SILENCED = "mic_silenced"
        private const val JOIN_MS = 2_000L
        private const val JOURNAL_STOP_TIMEOUT = "stop_timeout"
    }
}

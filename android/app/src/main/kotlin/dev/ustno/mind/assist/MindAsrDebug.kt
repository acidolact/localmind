package dev.ustno.mind.assist

import android.Manifest
import android.app.Activity
import android.content.pm.PackageManager
import android.os.Handler
import android.os.Looper
import android.widget.Button
import android.widget.TextView
import dev.ustno.mind.asr.Dictation
import dev.ustno.mind.asr.DictationError
import dev.ustno.mind.asr.DownloadPhase
import dev.ustno.mind.asr.InstallOutcome
import dev.ustno.mind.asr.MindAsr
import dev.ustno.mind.asr.ModelDownloader
import dev.ustno.mind.asr.StartResult
import pro.momin.localmind.R
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

/** What to do with a download after one poll. */
enum class AsrDebugStep { POLL_AGAIN, INSTALL, IDLE }

/** Pure decisions and report lines of [MindAsrDebug], no Android calls, so unit tests can run them. */
object AsrDebugLogic {
    const val POLL_MS = 1000L

    fun stepFor(phase: DownloadPhase): AsrDebugStep = when (phase) {
        DownloadPhase.RUNNING, DownloadPhase.WAITING_NETWORK -> AsrDebugStep.POLL_AGAIN
        DownloadPhase.SUCCESS, DownloadPhase.FAILED -> AsrDebugStep.INSTALL
        DownloadPhase.IDLE -> AsrDebugStep.IDLE
    }

    fun progressLine(phase: DownloadPhase, percent: Int): String =
        "model download: ${phase.name.lowercase()} $percent%"

    fun startLine(result: StartResult): String = "model download: start ${result.name.lowercase()}"

    fun installLine(outcome: InstallOutcome): String = "model install: ${outcome.name.lowercase()}"

    fun errorLine(code: String): String = "dictation: error $code"

    /** Every error except the 3 minute limit ends the session; at the limit the text so far is kept for Stop. */
    fun dropsSession(code: String): Boolean = code != DictationError.LIMIT_REACHED
}

/**
 * Temporary debug item of the diagnostics screen: downloads the speech model over Wi-Fi, dictates with the
 * app engine and shows the recognized text on the screen. The text goes only into [textView]: never into the
 * report, never into a log, never to disk. The report gets facts only (phases, error codes, text length).
 * Audio is not saved. All methods are called on the main thread.
 */
class MindAsrDebug(
    private val activity: Activity,
    private val downloadButton: Button,
    private val dictateButton: Button,
    private val textView: TextView,
    private val changed: () -> Unit,
) {
    private val app = activity.applicationContext
    private val handler = Handler(Looper.getMainLooper())
    private val tick = Runnable { onTick() }
    private val worker: ExecutorService by lazy {
        Executors.newSingleThreadExecutor { r -> Thread(r, "mind-dbg").also { it.isDaemon = true } }
    }
    private var downloader: ModelDownloader? = null
    private var polling = false
    private var installing = false
    private var lastPhase: DownloadPhase? = null
    private var recording = false
    private var closed = false

    /** Button tap: starts (or continues) the Wi-Fi download. */
    fun downloadClicked() {
        if (polling || installing) return
        val dl = downloader ?: ModelDownloader(app).also { downloader = it }
        val result = dl.start(
            true,
            app.getString(R.string.mind_model_download_title),
            app.getString(R.string.mind_model_download_description),
        )
        MindReport.add(AsrDebugLogic.startLine(result))
        if (result == StartResult.STARTED) {
            polling = true
            downloadButton.isEnabled = false
            handler.post(tick)
        }
        changed()
    }

    private fun onTick() {
        val dl = downloader ?: return
        if (!polling || closed) return
        val snapshot = dl.poll()
        if (snapshot.phase != lastPhase) {
            lastPhase = snapshot.phase
            MindReport.add(AsrDebugLogic.progressLine(snapshot.phase, snapshot.percent))
            changed()
        }
        when (AsrDebugLogic.stepFor(snapshot.phase)) {
            AsrDebugStep.POLL_AGAIN -> {
                downloadButton.text = activity.getString(R.string.mind_diag_asr_progress, snapshot.percent)
                handler.postDelayed(tick, AsrDebugLogic.POLL_MS)
            }
            AsrDebugStep.INSTALL -> install(dl)
            AsrDebugStep.IDLE -> finishDownload()
        }
    }

    /** SHA-256 of 240 MB: on a background thread. */
    private fun install(dl: ModelDownloader) {
        polling = false
        installing = true
        downloadButton.setText(R.string.mind_diag_asr_installing)
        worker.execute {
            val outcome = try {
                dl.installFinished()
            } catch (e: Exception) {
                InstallOutcome.FAILED
            }
            handler.post {
                installing = false
                MindReport.add(AsrDebugLogic.installLine(outcome))
                if (outcome == InstallOutcome.NOT_FINISHED && !closed) {
                    polling = true
                    handler.postDelayed(tick, AsrDebugLogic.POLL_MS)
                } else {
                    finishDownload()
                }
            }
        }
    }

    private fun finishDownload() {
        polling = false
        lastPhase = null
        downloadButton.isEnabled = true
        downloadButton.setText(R.string.mind_diag_asr_download)
        changed()
    }

    /** Button tap: starts dictation, or stops it when it runs. Asks for the microphone only now. */
    fun dictateClicked() {
        if (recording) {
            stopDictation()
            return
        }
        if (!MindAsr.files(app).isReady()) {
            MindReport.add("dictation: model missing")
            changed()
            return
        }
        if (activity.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
            beginDictation()
        } else {
            activity.requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO), REQUEST_CODE)
        }
    }

    /** The activity passes the answer of the microphone question here. */
    fun onMicAnswer(granted: Boolean) {
        if (granted) {
            beginDictation()
        } else {
            MindReport.add("dictation: microphone permission denied")
            changed()
        }
    }

    private fun beginDictation() {
        if (recording) return
        recording = true
        textView.text = ""
        dictateButton.setText(R.string.mind_diag_asr_stop)
        MindAsr.dictation(app).start(object : Dictation.Listener {
            override fun onText(fullSoFar: String) {
                if (recording) textView.text = fullSoFar
            }

            override fun onLevel(level: Float) = Unit

            override fun onError(code: String) {
                MindReport.add(AsrDebugLogic.errorLine(code))
                if (AsrDebugLogic.dropsSession(code)) {
                    MindAsr.dictation(app).cancel()
                    endRecording()
                }
                changed()
            }
        })
        MindReport.add("dictation: started")
        changed()
    }

    private fun stopDictation() {
        dictateButton.isEnabled = false
        MindAsr.dictation(app).stop { text ->
            textView.text = text
            endRecording()
            MindReport.add("dictation: finished chars=${text.length}")
            changed()
        }
    }

    private fun endRecording() {
        recording = false
        dictateButton.isEnabled = true
        dictateButton.setText(R.string.mind_diag_asr_dictate)
    }

    /** The screen closes: stops the polling and drops a running dictation. A running download goes on. */
    fun close() {
        closed = true
        handler.removeCallbacks(tick)
        if (recording) {
            recording = false
            MindAsr.dictation(app).cancel()
        }
    }

    companion object {
        const val REQUEST_CODE = 43
    }
}

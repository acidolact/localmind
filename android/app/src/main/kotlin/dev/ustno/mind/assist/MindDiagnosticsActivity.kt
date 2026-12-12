package dev.ustno.mind.assist

import android.Manifest
import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Typeface
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.view.WindowInsets
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import pro.momin.localmind.R

/**
 * Shows the diagnostic report, shares it on request, and tries the system speech recognition once on request.
 * The recognized words are never read into the report: only the number of results. The report holds facts only.
 */
class MindDiagnosticsActivity : Activity() {
    private lateinit var reportView: TextView
    private lateinit var checkButton: Button
    private lateinit var micButton: Button
    private lateinit var engineButton: Button
    private lateinit var allButton: Button
    private lateinit var asrDebug: MindAsrDebug
    private val handler = Handler(Looper.getMainLooper())
    private var recognizer: SpeechRecognizer? = null
    private var startedAt = 0L
    private val giveUp = Runnable { finishCheck("no answer in ${CHECK_LIMIT_MS / 1000} s") }

    private val listener = object : RecognitionListener {
        override fun onReadyForSpeech(params: Bundle?) = MindReport.add("check: ready for speech")
        override fun onBeginningOfSpeech() = MindReport.add("check: speech began")
        override fun onRmsChanged(rmsdB: Float) = Unit
        override fun onBufferReceived(buffer: ByteArray?) = Unit
        override fun onEndOfSpeech() = MindReport.add("check: speech ended")
        override fun onError(error: Int) = finishCheck("error $error ${mindSpeechErrorName(error)}")
        override fun onResults(results: Bundle?) {
            val count = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.size ?: 0
            finishCheck("results=$count")
        }
        override fun onPartialResults(partialResults: Bundle?) = Unit
        override fun onEvent(eventType: Int, params: Bundle?) = Unit
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setTitle(R.string.mind_diag_title)
        reportView = TextView(this).apply {
            setTextIsSelectable(true)
            typeface = Typeface.MONOSPACE
            textSize = 12f
        }
        val share = Button(this).apply {
            setText(R.string.mind_diag_share)
            setAllCaps(false)
            setOnClickListener { shareReport() }
        }
        checkButton = Button(this).apply {
            setText(R.string.mind_diag_check)
            setAllCaps(false)
            setOnClickListener { startCheck() }
        }
        micButton = Button(this).apply {
            setText(R.string.mind_diag_mic)
            setAllCaps(false)
            setOnClickListener { startMicProbe() }
        }
        engineButton = Button(this).apply {
            setText(R.string.mind_diag_engine)
            setAllCaps(false)
            setOnClickListener { startEngineProbe() }
        }
        allButton = Button(this).apply {
            setText(R.string.mind_diag_all)
            setAllCaps(false)
            setOnClickListener { startAllChecks() }
        }
        val asrDownload = Button(this).apply {
            setText(R.string.mind_diag_asr_download)
            setAllCaps(false)
        }
        val asrDictate = Button(this).apply {
            setText(R.string.mind_diag_asr_dictate)
            setAllCaps(false)
        }
        val asrText = TextView(this).apply {
            setTextIsSelectable(true)
            textSize = 16f
        }
        asrDebug = MindAsrDebug(this, asrDownload, asrDictate, asrText) { refresh() }
        asrDownload.setOnClickListener { asrDebug.downloadClicked() }
        asrDictate.setOnClickListener { asrDebug.dictateClicked() }
        val scroll = ScrollView(this).apply { addView(reportView) }
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            addView(share, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
            addView(checkButton, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
            addView(micButton, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
            addView(engineButton, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
            addView(allButton, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
            addView(asrDownload, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
            addView(asrDictate, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
            addView(asrText, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
            addView(scroll, LinearLayout.LayoutParams(MATCH_PARENT, 0, 1f))
            setOnApplyWindowInsetsListener { view, insets ->
                applyInsets(view, insets)
                insets
            }
        }
        setContentView(root)
    }

    override fun onResume() {
        super.onResume()
        refresh()
    }

    override fun onDestroy() {
        handler.removeCallbacks(giveUp)
        recognizer?.destroy()
        recognizer = null
        asrDebug.close()
        super.onDestroy()
    }

    private fun refresh() {
        reportView.text = MindReport.text(mindDeviceHeader(this))
    }

    private fun shareReport() {
        val send = Intent(Intent.ACTION_SEND)
            .setType("text/plain")
            .putExtra(Intent.EXTRA_TEXT, MindReport.text(mindDeviceHeader(this)))
        try {
            startActivity(Intent.createChooser(send, getString(R.string.mind_diag_share_chooser)))
        } catch (e: ActivityNotFoundException) {
            MindReport.add("share: no app to share to")
            refresh()
        }
    }

    /** Button tap: asks for the microphone only now, then runs one try of the system recognition. */
    private fun startCheck() {
        if (recognizer != null) return
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
            runCheck()
        } else {
            requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO), REQUEST_MIC)
        }
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == MindAsrDebug.REQUEST_CODE) {
            asrDebug.onMicAnswer(grantResults.isNotEmpty() && grantResults[0] == PackageManager.PERMISSION_GRANTED)
            return
        }
        if (requestCode == REQUEST_PROBE) {
            if (grantResults.isNotEmpty() && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
                runMicProbe()
            } else {
                MindReport.add("mic: permission denied")
                refresh()
            }
            return
        }
        if (requestCode != REQUEST_MIC) return
        if (grantResults.isNotEmpty() && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
            runCheck()
        } else {
            MindReport.add("check: microphone permission denied")
            refresh()
        }
    }

    /** Button tap: asks for the microphone only now, then records 3 s per source into memory. */
    private fun startMicProbe() {
        if (recognizer != null) return
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
            runMicProbe()
        } else {
            requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO), REQUEST_PROBE)
        }
    }

    private fun runMicProbe() {
        micButton.isEnabled = false
        val started = MindMicProbe.start("diagnostics screen on top") {
            micButton.isEnabled = true
            refresh()
        }
        if (!started) micButton.isEnabled = true
        refresh()
    }

    /** Button tap: starts the shared engine without a screen and reports how long Dart took to answer. */
    private fun startEngineProbe() {
        engineButton.isEnabled = false
        val started = MindEngineProbe.start(applicationContext) {
            engineButton.isEnabled = true
            refresh()
        }
        if (!started) engineButton.isEnabled = true
        refresh()
    }

    /** Button tap: runs all self-checks off the main thread and writes the summary into the report. */
    private fun startAllChecks() {
        allButton.isEnabled = false
        allButton.setText(R.string.mind_diag_all_running)
        val started = MindAllChecks.start(applicationContext) {
            allButton.setText(R.string.mind_diag_all)
            allButton.isEnabled = true
            refresh()
        }
        if (!started) {
            allButton.setText(R.string.mind_diag_all)
            allButton.isEnabled = true
        }
        refresh()
    }

    private fun runCheck() {
        if (recognizer != null) return
        val available = SpeechRecognizer.isRecognitionAvailable(this)
        val granted = checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        MindReport.add("check: start available=$available micGranted=$granted")
        if (!available || !granted) {
            MindReport.add("check: not started")
            refresh()
            return
        }
        val made = runCatching { SpeechRecognizer.createSpeechRecognizer(this) }.getOrNull()
        if (made == null) {
            MindReport.add("check: no recognizer could be created")
            refresh()
            return
        }
        recognizer = made
        checkButton.isEnabled = false
        startedAt = SystemClock.elapsedRealtime()
        made.setRecognitionListener(listener)
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
        handler.postDelayed(giveUp, CHECK_LIMIT_MS)
        try {
            made.startListening(intent)
        } catch (e: RuntimeException) {
            finishCheck("start failed ${e.javaClass.simpleName}")
            return
        }
        refresh()
    }

    private fun finishCheck(outcome: String) {
        handler.removeCallbacks(giveUp)
        val tookMs = SystemClock.elapsedRealtime() - startedAt
        recognizer?.destroy()
        recognizer = null
        MindReport.add("check: $outcome after ${tookMs} ms")
        checkButton.isEnabled = true
        refresh()
    }

    @Suppress("DEPRECATION")
    private fun applyInsets(view: View, insets: WindowInsets) {
        val pad = (12 * resources.displayMetrics.density).toInt()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val bars = insets.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout())
            view.setPadding(bars.left + pad, bars.top + pad, bars.right + pad, bars.bottom + pad)
        } else {
            view.setPadding(
                insets.systemWindowInsetLeft + pad,
                insets.systemWindowInsetTop + pad,
                insets.systemWindowInsetRight + pad,
                insets.systemWindowInsetBottom + pad,
            )
        }
    }

    private companion object {
        const val CHECK_LIMIT_MS = 15_000L
        const val REQUEST_MIC = 41
        const val REQUEST_PROBE = 42
    }
}

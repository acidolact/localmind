package dev.ustno.mind.asr

import android.content.ComponentCallbacks2
import android.content.Context
import android.content.res.Configuration
import android.os.Handler
import android.os.Looper
import java.io.File
import java.util.concurrent.Executors
import java.util.concurrent.ThreadFactory

/**
 * Entry point of the speech engine for the rest of the app: one [GigaDictation] per process, built on first
 * use. Answers (listener calls and `onDone`) always arrive on the main thread, posted, never inline.
 * The model leaves memory after [IdleUnload.DEFAULT_MS] without a session and on memory trim.
 * Audio and text are never logged.
 */
object MindAsr : ComponentCallbacks2 {
    private class Parts(val files: ModelFiles, val engine: GigaDictation)

    private class CaptureSource(private val capture: AudioCapture) : FrameSource {
        override fun start() = capture.start()

        override fun stop() = capture.stop()
    }

    private var current: Parts? = null

    /** The engine. Call from any thread. */
    fun dictation(context: Context): Dictation = ensure(context).engine

    /** The model files folder (`filesDir/mind-asr`), the same one the engine reads. */
    fun files(context: Context): ModelFiles = ensure(context).files

    /** Frees the model now if no session is running. */
    @Synchronized
    fun unloadModel() {
        current?.engine?.unloadModel()
    }

    @Synchronized
    private fun ensure(context: Context): Parts {
        current?.let { return it }
        val app = context.applicationContext
        val files = ModelFiles(File(app.filesDir, ModelCatalog.DIR_NAME))
        val transcriber = SherpaTranscriber(files)
        val main = Handler(Looper.getMainLooper())
        val engine = GigaDictation(
            modelReady = { files.isReady() },
            openScorer = { VadScorer(files) },
            openCapture = { onFrame, onLevel, onError ->
                CaptureSource(AudioCapture(onFrame, onLevel, onError, app))
            },
            transcriber = transcriber,
            warmUp = { transcriber.load() },
            worker = Executors.newSingleThreadExecutor(
                ThreadFactory { r -> Thread(r, "mind-asr").also { it.isDaemon = true } },
            ),
            deliver = { task -> main.post { task() } },
            scheduler = ThreadScheduler(),
            idleUnloadMs = IdleUnload.DEFAULT_MS,
        )
        val made = Parts(files, engine)
        current = made
        app.registerComponentCallbacks(this)
        return made
    }

    override fun onTrimMemory(level: Int) {
        if (IdleUnload.shouldUnloadOnTrim(level)) unloadModel()
    }

    override fun onLowMemory() {
        unloadModel()
    }

    override fun onConfigurationChanged(newConfig: Configuration) {}
}

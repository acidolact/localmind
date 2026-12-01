package dev.ustno.mind.panel

import android.content.Context
import android.os.Handler
import android.os.Looper
import dev.ustno.mind.asr.DownloadPhase
import dev.ustno.mind.asr.InstallOutcome
import dev.ustno.mind.asr.ModelDownloader
import dev.ustno.mind.asr.StartResult
import pro.momin.localmind.R
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

/** What to do after [ModelDownloader.installFinished]. */
enum class InstallStep { READY, KEEP_POLLING, FAILED }

/** Pure decisions of [ModelDownloadRunner], no Android calls, so unit tests can run them. */
object DownloadUiMap {
    const val POLL_MS = 1000L

    /** The progress event for a running download, or null when the download is not running. */
    fun progress(phase: DownloadPhase, percent: Int): PanelEvent.DownloadChanged? = when (phase) {
        DownloadPhase.RUNNING -> PanelEvent.DownloadChanged(DownloadUi.Running, percent)
        DownloadPhase.WAITING_NETWORK -> PanelEvent.DownloadChanged(DownloadUi.WaitingNetwork, percent)
        else -> null
    }

    fun step(outcome: InstallOutcome): InstallStep = when (outcome) {
        InstallOutcome.READY -> InstallStep.READY
        InstallOutcome.NOT_FINISHED -> InstallStep.KEEP_POLLING
        InstallOutcome.FAILED, InstallOutcome.NOT_STARTED -> InstallStep.FAILED
    }
}

/**
 * Runs the model download for the panel: starts [ModelDownloader] only when [start] is called (the user's
 * button), polls it once a second on the main thread, sends [PanelEvent.DownloadChanged] to the panel, and
 * when the files are there checks and installs them on a background thread (SHA-256 of 240 MB). After a
 * good install it sends [PanelEvent.EnvChanged] (through [PanelHolder.refreshEnv]), so a visible panel starts
 * recording. The download goes over Wi-Fi only. It lives in the system DownloadManager, so closing the
 * panel does not stop it. Every method may be called from any thread. Nothing is logged.
 */
object ModelDownloadRunner {
    /** Mobile data is never used for the 250 MB model; a setting for it is a later task. */
    private const val WIFI_ONLY = true

    private val main = Handler(Looper.getMainLooper())
    private val tick = Runnable { onTick() }
    private val worker: ExecutorService by lazy {
        Executors.newSingleThreadExecutor { r -> Thread(r, "mind-dl").also { it.isDaemon = true } }
    }

    // All fields below are used on the main thread only.
    private var app: Context? = null
    private var downloader: ModelDownloader? = null
    private var polling = false
    private var installing = false

    /** The "Download model" button. Safe to call again while a download runs: it continues the same one. */
    fun start(context: Context) {
        val ctx = context.applicationContext
        PanelHolder.onMain { startNow(ctx) }
    }

    /** Stops the download and deletes the partial files. Ignored while the files are being checked. */
    fun cancel(context: Context) {
        val ctx = context.applicationContext
        PanelHolder.onMain { cancelNow(ctx) }
    }

    private fun downloaderFor(ctx: Context): ModelDownloader {
        app = ctx
        return downloader ?: ModelDownloader(ctx).also { downloader = it }
    }

    private fun startNow(ctx: Context) {
        if (installing) return
        val dl = downloaderFor(ctx)
        val result = dl.start(
            WIFI_ONLY,
            ctx.getString(R.string.mind_model_download_title),
            ctx.getString(R.string.mind_model_download_description),
        )
        when (result) {
            StartResult.NO_STORAGE -> {
                stopPolling()
                PanelHolder.send(ctx, PanelEvent.DownloadChanged(DownloadUi.NoStorage, 0))
            }
            StartResult.ALREADY_READY -> {
                stopPolling()
                PanelHolder.send(ctx, PanelEvent.DownloadChanged(DownloadUi.None, 0))
                PanelHolder.refreshEnv(ctx)
            }
            StartResult.STARTED -> {
                main.removeCallbacks(tick)
                polling = true
                main.post(tick)
            }
        }
    }

    private fun cancelNow(ctx: Context) {
        if (installing) return
        stopPolling()
        downloaderFor(ctx).cancel()
        PanelHolder.send(ctx, PanelEvent.DownloadChanged(DownloadUi.None, 0))
    }

    private fun stopPolling() {
        polling = false
        main.removeCallbacks(tick)
    }

    private fun onTick() {
        val ctx = app ?: return
        val dl = downloader ?: return
        if (!polling || installing) return
        val snapshot = dl.poll()
        val progress = DownloadUiMap.progress(snapshot.phase, snapshot.percent)
        if (progress != null) {
            PanelHolder.send(ctx, progress)
            main.postDelayed(tick, DownloadUiMap.POLL_MS)
            return
        }
        polling = false
        if (snapshot.phase == DownloadPhase.IDLE) {
            // Nothing is tracked any more (cancelled or installed elsewhere): show the real state.
            PanelHolder.send(ctx, PanelEvent.DownloadChanged(DownloadUi.None, 0))
            PanelHolder.refreshEnv(ctx)
            return
        }
        install(ctx, dl, announce = snapshot.phase == DownloadPhase.SUCCESS)
    }

    /** SUCCESS and FAILED both go here: [ModelDownloader.installFinished] installs good files and cleans bad ones. */
    private fun install(ctx: Context, dl: ModelDownloader, announce: Boolean) {
        installing = true
        if (announce) PanelHolder.send(ctx, PanelEvent.DownloadChanged(DownloadUi.Installing, 100))
        worker.execute {
            val outcome = try {
                dl.installFinished()
            } catch (e: Exception) {
                InstallOutcome.FAILED
            }
            PanelHolder.onMain { finishInstall(ctx, outcome) }
        }
    }

    private fun finishInstall(ctx: Context, outcome: InstallOutcome) {
        installing = false
        when (DownloadUiMap.step(outcome)) {
            InstallStep.READY -> {
                PanelHolder.send(ctx, PanelEvent.DownloadChanged(DownloadUi.None, 0))
                PanelHolder.refreshEnv(ctx)
            }
            InstallStep.KEEP_POLLING -> {
                polling = true
                main.postDelayed(tick, DownloadUiMap.POLL_MS)
            }
            InstallStep.FAILED -> PanelHolder.send(ctx, PanelEvent.DownloadChanged(DownloadUi.Failed, 0))
        }
    }
}

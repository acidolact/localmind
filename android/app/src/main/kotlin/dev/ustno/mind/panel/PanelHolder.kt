package dev.ustno.mind.panel

import android.Manifest
import android.app.KeyguardManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Handler
import android.os.Looper
import android.os.VibrationEffect
import android.os.Vibrator
import dev.ustno.mind.assist.MindScreenFiles
import dev.ustno.mind.assist.MindScreenStore
import dev.ustno.mind.assist.MindShotStore
import dev.ustno.mind.assist.mindScreenFileText
import dev.ustno.mind.assist.mindScreenInfo
import dev.ustno.mind.assist.mindScreenNoteName
import dev.ustno.mind.asr.MindAsr
import pro.momin.localmind.R

/**
 * The one [PanelRuntime] of the process. The state and the recording live here, not in the session: the panel
 * may leave the screen for the camera and come back. Every method may be called from any thread; the work
 * runs on the main thread. The text of a question is never logged.
 */
object PanelHolder {
    private val main = Handler(Looper.getMainLooper())
    private var current: PanelRuntime? = null
    private var backend: PanelBackend? = null

    private class VibratorHaptics(context: Context) : Haptics {
        private val vibrator: Vibrator? = context.getSystemService(Vibrator::class.java)

        override fun tick() {
            try {
                val target = vibrator ?: return
                if (!target.hasVibrator()) return
                target.vibrate(VibrationEffect.createOneShot(TICK_MS, VibrationEffect.DEFAULT_AMPLITUDE))
            } catch (e: SecurityException) {
                // The VIBRATE permission is not granted: a silent start is better than a crash.
            }
        }

        // Mind: three patterns: one short (send), two short (request), one long (error) (T43b).
        override fun buzz(kind: BuzzKind) {
            try {
                val target = vibrator ?: return
                if (!target.hasVibrator()) return
                val pattern = when (kind) {
                    BuzzKind.SEND -> longArrayOf(0, 40)
                    BuzzKind.CONFIRM -> longArrayOf(0, 30, 60, 30)
                    BuzzKind.ERROR -> longArrayOf(0, 250)
                }
                target.vibrate(VibrationEffect.createWaveform(pattern, -1))
            } catch (e: SecurityException) {
                // The VIBRATE permission is not granted: stay silent.
            }
        }
    }

    /** The search switch, kept in the private preferences of the app. */
    private class PrefsSearchStore(context: Context) : SearchStore {
        private val prefs = context.getSharedPreferences("mind_panel_prefs", Context.MODE_PRIVATE)

        override fun get(): Boolean? =
            if (prefs.contains("mind_search_on")) prefs.getBoolean("mind_search_on", false) else null

        override fun set(on: Boolean) {
            prefs.edit().putBoolean("mind_search_on", on).apply()
        }
    }

    /** Mind (T13c-b4): the consent to send a screenshot, kept in the private preferences. Only a yes is stored. */
    private class PrefsShotConsent(context: Context) {
        private val prefs = context.getSharedPreferences("mind_panel_prefs", Context.MODE_PRIVATE)

        fun given(): Boolean = prefs.getBoolean("mind_shot_consent", false)

        fun save() {
            prefs.edit().putBoolean("mind_shot_consent", true).apply()
        }
    }

    /** True when the person switched the screen text off in the system settings; told at every show. */
    private var screenTextOff = false

    /** Hands the screen of the open panel to the backend once, then erases it and tells the label. */
    private class StoreScreenSource(private val context: Context) : ScreenSource {
        override fun take(): ScreenAttachment? {
            val store = MindScreenStore.shared
            val snapshot = store.forAsk() ?: return null
            if (mindScreenInfo(snapshot, false).label != ScreenLabel.Ready) return null
            val name = mindScreenNoteName(appLabel(snapshot.packageName), snapshot.packageName)
            val attachment = ScreenAttachment(
                note = context.getString(R.string.mind_panel_screen_note, name),
                text = mindScreenFileText(snapshot),
            )
            store.clear()
            PanelHolder.screenChanged(context)
            return attachment
        }

        /** The name of the app, or its package when the system does not show it to us. */
        @Suppress("DEPRECATION")
        private fun appLabel(packageName: String): String = try {
            val manager = context.packageManager
            manager.getApplicationLabel(manager.getApplicationInfo(packageName, 0)).toString()
        } catch (e: PackageManager.NameNotFoundException) {
            packageName
        }
    }

    /**
     * Mind (T13c-b3): writes the held screenshot to a file in the cache, erases the picture from memory, tells the
     * label and returns the path. Null when there is no picture or the file cannot be written. Never logs.
     */
    private class StoreShotSource(private val context: Context) : ShotSource {
        override fun take(): String? {
            val store = MindShotStore.shared
            val shot = store.forAsk() ?: return null
            val file = try {
                MindScreenFiles.writeShot(MindScreenFiles.dir(context), shot.bytes, System.currentTimeMillis())
            } finally {
                shot.bytes.fill(0)
                store.clear()
                PanelHolder.screenChanged(context)
            }
            return file?.absolutePath
        }
    }

    /** Lock, microphone and model state right now. */
    fun readEnv(context: Context): Env {
        val app = context.applicationContext
        val keyguard = app.getSystemService(KeyguardManager::class.java)
        return Env(
            locked = keyguard?.isKeyguardLocked ?: false,
            micGranted = app.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED,
            modelReady = MindAsr.files(app).isReady(),
            // Mind (T64e): the switch of the settings screen; on when it was never saved.
            autoClose = app.getSharedPreferences(PanelSummaryLogic.AUTO_CLOSE_PREFS, Context.MODE_PRIVATE)
                .getBoolean(PanelSummaryLogic.AUTO_CLOSE_KEY, true),
        )
    }

    /** The runtime, built on first use. Main thread only: use [onMain] to get there. */
    fun runtime(context: Context): PanelRuntime {
        current?.let { return it }
        val app = context.applicationContext
        val made = PanelRuntime(
            dictation = MindAsr.dictation(app),
            backend = QuickAskBackend(
                EngineLink(app),
                MainTimer(),
                store = PrefsSearchStore(app),
                screens = StoreScreenSource(app),
                shots = StoreShotSource(app), // Mind (T13c-b3)
            ).also { backend = it },
            haptics = VibratorHaptics(app),
            initialEnv = readEnv(app),
        )
        // Mind (T13c-b4): the consent given in the panel is written once.
        val consent = PrefsShotConsent(app)
        made.addStateListener { shown -> if (shown.shotConsent && !consent.given()) consent.save() }
        current = made
        return made
    }

    /** Runs [block] on the main thread: at once when already there, otherwise posted. */
    fun onMain(block: () -> Unit) {
        if (Looper.myLooper() == Looper.getMainLooper()) block() else main.post { block() }
    }

    /** The system asked to show the panel. */
    fun show(context: Context, wasVisible: Boolean, fromCamera: Boolean) {
        val app = context.applicationContext
        onMain {
            runtime(app).dispatch(PanelEvent.Show(wasVisible, readEnv(app), fromCamera))
        }
    }

    /** The panel left the screen. [forCamera]: only to let the camera open. */
    fun hide(context: Context, forCamera: Boolean) {
        val app = context.applicationContext
        onMain {
            runtime(app).dispatch(PanelEvent.Hide(forCamera))
            if (!forCamera) backend?.panelClosed()
        }
    }

    /** Lock, microphone or model may have changed: read them again. */
    fun refreshEnv(context: Context) {
        val app = context.applicationContext
        onMain { runtime(app).dispatch(PanelEvent.EnvChanged(readEnv(app))) }
    }

    /**
     * The collector holds new data, or a show began: tell the "Screen" label what it can offer. [textOff]: whether
     * the person switched the screen text off in the system settings; null keeps the last value.
     */
    fun screenChanged(context: Context, textOff: Boolean? = null) {
        val app = context.applicationContext
        onMain {
            if (textOff != null) screenTextOff = textOff
            // Mind (T13c-b2b): the "Screenshot" label exists while a screenshot is held.
            val info = mindScreenInfo(MindScreenStore.shared.forAsk(), screenTextOff, MindShotStore.shared.forAsk() != null)
                .copy(shotConsent = PrefsShotConsent(app).given()) // Mind (T13c-b4)
            runtime(app).dispatch(ScreenInfoChanged(info))
        }
    }

    // Mind (T64b): a phone tool ran and has a summary line. Nothing happens without a panel runtime; the
    // controller ignores it when no question is being answered. [text] is private: never log it.
    fun summaryShown(text: String, undo: UndoAction?) {
        onMain {
            val runtime = current
            if (runtime != null) runtime.dispatch(SummaryShown(runtime.state.questionId, text, undo))
        }
    }

    /** Any other event: buttons, text edits. */
    fun send(context: Context, event: PanelEvent) {
        val app = context.applicationContext
        onMain { runtime(app).dispatch(event) }
    }

    private const val TICK_MS = 30L
}

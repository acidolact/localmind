package dev.ustno.mind.assist

import android.annotation.TargetApi
import android.Manifest
import android.app.KeyguardManager
import android.app.assist.AssistStructure
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.graphics.Bitmap
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.service.voice.VoiceInteractionSession
import android.service.voice.VoiceInteractionSession.AssistState
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.view.ViewTreeObserver
import android.view.inputmethod.InputMethodManager
import dev.ustno.mind.panel.MindMicActivity
import dev.ustno.mind.panel.ModelDownloadRunner
import dev.ustno.mind.panel.PanelClipboard
import dev.ustno.mind.panel.PanelEvent
import dev.ustno.mind.panel.panelKeyboardLine
import dev.ustno.mind.panel.panelKeyboardRequestLine
import dev.ustno.mind.panel.PanelHolder
import dev.ustno.mind.panel.PanelState
import dev.ustno.mind.panel.PanelUi
import dev.ustno.mind.panel.PanelView
import dev.ustno.mind.tools.MindToolLauncher

/**
 * The assistant window: shows the [PanelView] and connects it to the process-wide [PanelHolder]. The state and
 * the recording live in the holder, so this class keeps no question data. All callbacks arrive on the main
 * thread. The text of a question is never logged.
 */
class MindSession(context: Context) : VoiceInteractionSession(context) {
    private var panel: PanelView? = null
    private var attached = false

    /** Listens for the unlock while the panel is shown; null when not registered. */
    private var unlockReceiver: BroadcastReceiver? = null
    private val ui = SessionUi()
    private val handler = Handler(Looper.getMainLooper())
    private val onState: (PanelState) -> Unit = { state -> panel?.render(state) }

    /** The last key line written to the report, so a repeated key does not fill it. */
    private var lastKeyLine = ""

    /** The last keyboard line written to the report, so equal insets do not fill it. */
    private var lastKeyboardLine = ""

    /** What the panel asks of this window: keyboard, closing. Microphone permission and the model download. */
    private inner class SessionUi : PanelUi {
        override fun showKeyboard() {
            val view = panel ?: return
            // The state listeners run after the effects, so wait until the edit field is on screen.
            view.post {
                val field = view.editField
                field.requestFocus()
                val accepted = context.getSystemService(InputMethodManager::class.java)
                    ?.showSoftInput(field, 0) ?: false
                MindReport.add(panelKeyboardRequestLine(field.hasFocus(), field.isShown, accepted))
            }
        }

        override fun hideKeyboard() {
            val token = panel?.windowToken ?: return
            context.getSystemService(InputMethodManager::class.java)?.hideSoftInputFromWindow(token, 0)
        }

        override fun hidePanel() {
            try {
                this@MindSession.hide()
            } catch (e: IllegalStateException) {
                // The session has no token: it is not shown, nothing to close.
            }
        }

        override fun requestMic() {
            // The panel window would cover the system question, so the panel closes; the screen brings it back.
            startAssistantActivity(Intent(context, MindMicActivity::class.java))
            hidePanel()
        }

        override fun startDownload() = ModelDownloadRunner.start(context)

        override fun copyText(text: String) = PanelClipboard.copy(context, text)
    }

    override fun onPrepareShow(args: Bundle?, showFlags: Int) {
        super.onPrepareShow(args, showFlags)
        logShow("onPrepareShow", args, showFlags, shownBy != null)
        // A new show starts a new screen; files of earlier questions are swept by age.
        MindScreenStore.shared.beginShow(shownBy != null)
        MindScreenFiles.sweep(MindScreenFiles.dir(context), System.currentTimeMillis())
        MindShotStore.shared.beginShow(shownBy != null) // Mind: the screenshot follows the screen text (T13c)
        MindReport.add("screen userDisabledShowContext=${runCatching { userDisabledShowContext }.getOrDefault(-1)}")
    }

    override fun onShow(args: Bundle?, showFlags: Int) {
        super.onShow(args, showFlags)
        val began = SystemClock.elapsedRealtime()
        reported("onShow") {
            // The panel is "visible" for the whole process: a second press may reach a new session object.
            val wasVisible = shownBy != null
            logShow("onShow #${MindReport.nextShow()}", args, showFlags, wasVisible)
            shownBy = this
            lastKeyLine = ""
            lastKeyboardLine = ""
            attach()
            MindReport.add("onShow attach took ${SystemClock.elapsedRealtime() - began} ms")
            // Returning from the camera is not possible yet: T11 will set this flag.
            PanelHolder.show(context, wasVisible = wasVisible, fromCamera = false)
            // Mind: the "Screen" label learns what the collector holds and whether the screen text is off (T13b).
            val disabled = runCatching { userDisabledShowContext }.getOrDefault(0)
            PanelHolder.screenChanged(
                context,
                textOff = (disabled and VoiceInteractionSession.SHOW_WITH_ASSIST) != 0,
            )
            MindReport.add("onShow done in ${SystemClock.elapsedRealtime() - began} ms")
        }
        val shown = panel
        if (shown != null) {
            shown.post {
                MindReport.add(
                    "panel after show +${SystemClock.elapsedRealtime() - began} ms " +
                        "attached=${shown.isAttachedToWindow} size=${shown.width}x${shown.height}"
                )
            }
        }
    }

    override fun onHide() {
        MindReport.add("onHide")
        detach()
        MindScreenFiles.sweep(MindScreenFiles.dir(context), System.currentTimeMillis(), MindScreenFiles.HIDE_KEEP_MS) // Mind: T13c-sweep
        if (shownBy === this) MindShotStore.shared.clear() // Mind: T13c
        if (shownBy === this) MindScreenStore.shared.clear()
        if (shownBy === this) {
            shownBy = null
            PanelHolder.hide(context, forCamera = false)
        }
        super.onHide()
    }

    override fun onDestroy() {
        MindReport.add("onDestroy")
        detach()
        MindScreenFiles.sweep(MindScreenFiles.dir(context), System.currentTimeMillis(), MindScreenFiles.HIDE_KEEP_MS) // Mind: T13c-sweep
        if (shownBy === this) MindShotStore.shared.clear() // Mind: T13c
        if (shownBy === this) MindScreenStore.shared.clear()
        if (shownBy === this) {
            shownBy = null
            PanelHolder.hide(context, forCamera = false)
        }
        panel = null
        super.onDestroy()
    }

    /** Back closes the panel and wipes the question, the same as the cross. */
    override fun onBackPressed() {
        MindReport.add("onBackPressed")
        // Mind (T38r): the same slide as the handle; without a drawn panel the plain event.
        val shown = panel
        if (shown != null) shown.dismiss() else PanelHolder.send(context, PanelEvent.Cancel)
    }

    /** The phone locked: stay on screen, stop listening, say "Unlock". The base class would hide the panel. */
    override fun onLockscreenShown() {
        MindReport.add("onLockscreenShown current=${shownBy === this}")
        if (shownBy !== this) return
        PanelHolder.send(context, PanelEvent.EnvChanged(PanelHolder.readEnv(context).copy(locked = true)))
    }

    /** Rebuilds the layout and colours; the state and the recording are in the holder and stay. */
    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        MindReport.add(
            "onConfigurationChanged orientation=${newConfig.orientation} " +
                "uiMode=${newConfig.uiMode} fontScale=${newConfig.fontScale}"
        )
        panel?.dispatchConfigurationChanged(newConfig)
    }

    /** Reports a key without its code when it prints a character; the answer is the base class's. */
    override fun onKeyDown(keyCode: Int, event: KeyEvent): Boolean {
        val line = if (event.isPrintingKey) {
            "onKeyDown printing key"
        } else {
            "onKeyDown key=${KeyEvent.keyCodeToString(keyCode)}"
        }
        if (line != lastKeyLine) {
            lastKeyLine = line
            MindReport.add(line)
        }
        return super.onKeyDown(keyCode, event)
    }

    override fun onCreateContentView(): View {
        val began = SystemClock.elapsedRealtime()
        val view = reported("onCreateContentView") { buildPanel() }
        MindReport.add("onCreateContentView built in ${SystemClock.elapsedRealtime() - began} ms")
        return view
    }

    /** Runs [block]. A failure goes to the report (place and type, no text) and is thrown again unchanged. */
    private inline fun <T> reported(place: String, block: () -> T): T {
        try {
            return block()
        } catch (e: Throwable) {
            MindReport.addFailure(place, e)
            throw e
        }
    }

    private fun buildPanel(): PanelView {
        val existing = panel
        if (existing != null) {
            (existing.parent as? ViewGroup)?.removeView(existing)
            return existing
        }
        val made = PanelView(context) { event -> PanelHolder.send(context, event) }
        // Mind (T45c): no gear in the panel header; diagnostics open from the settings of Mind (T48b).
        made.onKeyboard = { facts ->
            val line = panelKeyboardLine(facts)
            if (line != lastKeyboardLine) {
                lastKeyboardLine = line
                MindReport.add(line)
            }
        }
        panel = made
        val firstDraw = object : ViewTreeObserver.OnPreDrawListener {
            override fun onPreDraw(): Boolean {
                made.viewTreeObserver.removeOnPreDrawListener(this)
                MindReport.add("panel first draw size=${made.width}x${made.height}")
                return true
            }
        }
        made.viewTreeObserver.addOnPreDrawListener(firstDraw)
        return made
    }

    private fun attach() {
        // Mind: do not call buildPanel() here. Its "existing" branch takes the view out of the window's
        // content frame, which left the window empty: haptic feedback, no panel, touches swallowed (T25b).
        val view = panel ?: buildPanel()
        val runtime = PanelHolder.runtime(context)
        runtime.ui = ui
        // Mind: phone tools start their activities from this window and close it when the map opens (T28).
        MindToolLauncher.bind(this, { intent -> startAssistantActivity(intent) }, { ui.hidePanel() })
        runtime.levelListener = { level -> view.setLevel(level) }
        runtime.removeStateListener(onState)
        runtime.addStateListener(onState)
        attached = true
        registerUnlock()
        view.render(runtime.state)
    }

    private fun detach() {
        if (!attached) return
        attached = false
        unregisterUnlock()
        val runtime = PanelHolder.runtime(context)
        runtime.removeStateListener(onState)
        MindToolLauncher.unbind(this) // Mind: T28
        if (runtime.ui === ui) {
            runtime.ui = null
            runtime.levelListener = null
        }
    }

    /** The user unlocked the phone: the holder reads the lock again, a locked panel starts recording. */
    private fun registerUnlock() {
        if (unlockReceiver != null) return
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(receiverContext: Context, intent: Intent) {
                if (intent.action != Intent.ACTION_USER_PRESENT) return
                if (shownBy !== this@MindSession) return
                PanelHolder.refreshEnv(context)
            }
        }
        val filter = IntentFilter(Intent.ACTION_USER_PRESENT)
        val app = context.applicationContext
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            app.registerReceiver(receiver, filter, Context.RECEIVER_NOT_EXPORTED)
        } else {
            app.registerReceiver(receiver, filter)
        }
        unlockReceiver = receiver
    }

    private fun unregisterUnlock() {
        val receiver = unlockReceiver ?: return
        unlockReceiver = null
        try {
            context.applicationContext.unregisterReceiver(receiver)
        } catch (e: IllegalArgumentException) {
            // Already unregistered: nothing to release.
        }
    }

    @TargetApi(Build.VERSION_CODES.Q)
    override fun onHandleAssist(state: AssistState) {
        val structure = state.assistStructure
        val content = state.assistContent
        MindReport.add(
            "onHandleAssist index=${state.index} count=${state.count} focused=${state.isFocused} " +
                "package=${structure?.activityComponent?.packageName} " +
                "data=${state.assistData != null} structure=${structure != null} " +
                "content=${content != null} webUri=${content?.webUri != null}"
        )
        if (structure == null) return
        // A structure that fails to load must not take the process down.
        val totals = runCatching { readStructure(structure) }
            .getOrElse { "unreadable(${it.javaClass.simpleName})" }
        MindReport.add("structure index=${state.index} $totals")
        keepScreen(state)
    }

    /** Keeps the text of the activity in memory (never on disk, never logged) and reports numbers only. */
    @TargetApi(Build.VERSION_CODES.Q)
    private fun keepScreen(state: AssistState) {
        MindReport.add(mindContentFacts(state.assistContent))
        val keyguard = context.getSystemService(KeyguardManager::class.java)
        if (keyguard?.isKeyguardLocked == true) {
            MindReport.add("screen not kept: phone locked")
            return
        }
        runCatching { mindCaptureScreen(state, context.packageName) }
            .onSuccess { snapshot ->
                if (snapshot == null) {
                    MindReport.add("screen not kept: no structure or own window")
                } else {
                    MindScreenStore.shared.put(snapshot)
                    MindReport.add(snapshot.facts())
                    PanelHolder.screenChanged(context)
                }
            }
            .onFailure { MindReport.add("screen capture failed ${it.javaClass.simpleName}") }
    }

    override fun onAssistStructureFailure(failure: Throwable) {
        MindReport.add("onAssistStructureFailure ${failure.javaClass.simpleName}")
    }

    override fun onHandleScreenshot(screenshot: Bitmap?) {
        MindReport.add(
            "onHandleScreenshot arrived=${screenshot != null} " +
                "size=${screenshot?.width}x${screenshot?.height}"
        )
        keepShot(screenshot)
    }

    /** Keeps the screenshot as a JPEG in memory (never on disk, never logged) and reports numbers only. */
    private fun keepShot(screenshot: Bitmap?) {
        if (screenshot == null) return
        val keyguard = context.getSystemService(KeyguardManager::class.java)
        if (keyguard?.isKeyguardLocked == true) {
            MindReport.add("screenshot not kept: phone locked")
            return
        }
        runCatching { mindShotFromBitmap(screenshot) }
            .onSuccess { shot ->
                if (shot == null) {
                    MindReport.add("screenshot not kept: could not be encoded or too big")
                } else {
                    MindShotStore.shared.put(shot)
                    PanelHolder.screenChanged(context) // Mind (T13c-b2b): the shot comes after the structure; tell the label
                    MindReport.add(shot.facts())
                }
            }
            .onFailure { MindReport.add("screenshot failed ${it.javaClass.simpleName}") }
    }

    /**
     * Long press on the gear: probes the microphone with the panel visible, then hides the panel and probes
     * again. Only by touch; the permission is never asked here, a missing one goes to the report.
     */
    private fun probeFromPanel() {
        if (context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            MindReport.add(mindProbeDeniedLine())
            return
        }
        runProbeCase(mindProbeNext(null))
    }

    private fun runProbeCase(probeCase: MindProbeCase?) {
        if (probeCase == null) return
        val started = MindMicProbe.start(probeCase.label) {
            val next = mindProbeNext(probeCase)
            if (next != null) {
                ui.hidePanel()
                handler.postDelayed({ runProbeCase(next) }, PROBE_HIDE_DELAY_MS)
            }
        }
        if (!started) MindReport.add("mic: probe already running")
    }

    /** Opens the report screen over the panel's place; the panel closes the same way as for the microphone. */
    private fun openDiagnostics() {
        MindReport.add("diagnostics opened from the panel")
        startAssistantActivity(Intent(context, MindDiagnosticsActivity::class.java))
        ui.hidePanel()
    }

    private fun logShow(name: String, args: Bundle?, flags: Int, wasVisible: Boolean) {
        val keyguard = context.getSystemService(KeyguardManager::class.java)
        val pressed = args?.getLong("invocation_time_ms") ?: 0L
        val sincePress = if (pressed > 0) SystemClock.elapsedRealtime() - pressed else null
        MindReport.add(
            "$name flags=$flags msSincePress=$sincePress alreadyVisible=$wasVisible " +
                "keyguardLocked=${keyguard.isKeyguardLocked} " +
                "deviceLocked=${keyguard.isDeviceLocked} args=${describeArgs(args)}"
        )
    }

    @Suppress("DEPRECATION")
    private fun describeArgs(args: Bundle?): String =
        if (args == null) "null" else args.keySet().joinToString(", ", "{", "}") { key ->
            val value = runCatching { args.get(key) }.getOrElse { "unreadable" }
            "$key=" + if (value is Bundle) describeArgs(value) else mindDescribe(value)
        }

    private fun readStructure(structure: AssistStructure): MindScreenTotals =
        mindScreenTotals(
            List(structure.windowNodeCount) { structure.getWindowNodeAt(it).rootViewNode },
            { node -> List(node.childCount) { node.getChildAt(it) } },
            { node ->
                MindNode(
                    node.text?.length ?: 0,
                    node.inputType,
                    node.textSelectionStart,
                    node.textSelectionEnd,
                    node.isAssistBlocked
                )
            }
        )

    private companion object {
        /** The session that shows the panel now, for the whole process. Main thread only. */
        var shownBy: MindSession? = null

        /** Pause between hiding the panel and the second probe. */
        const val PROBE_HIDE_DELAY_MS = 500L
    }
}

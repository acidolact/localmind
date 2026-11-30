package dev.ustno.mind.assist

import android.annotation.TargetApi
import android.app.KeyguardManager
import android.app.assist.AssistStructure
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.provider.Settings
import android.service.voice.VoiceInteractionSession
import android.service.voice.VoiceInteractionSession.AssistState
import android.view.ContextThemeWrapper
import android.view.Gravity
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.Button
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import pro.momin.localmind.R

/**
 * Draft assistant panel: a dimmed screen with a card at the bottom. Back is
 * handled by the base class, which hides the session.
 */
class MindSession(context: Context) : VoiceInteractionSession(context) {
    /** Whether the panel is on screen when a show request arrives. */
    private var visible = false

    override fun onPrepareShow(args: Bundle?, showFlags: Int) {
        super.onPrepareShow(args, showFlags)
        logShow("onPrepareShow", args, showFlags)
    }

    override fun onShow(args: Bundle?, showFlags: Int) {
        super.onShow(args, showFlags)
        logShow("onShow #${MindReport.nextShow()}", args, showFlags)
        visible = true
    }

    override fun onHide() {
        visible = false
        MindReport.add("onHide")
        super.onHide()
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
    }

    override fun onAssistStructureFailure(failure: Throwable) {
        MindReport.add("onAssistStructureFailure ${failure.javaClass.simpleName}")
    }

    override fun onHandleScreenshot(screenshot: Bitmap?) {
        MindReport.add(
            "onHandleScreenshot arrived=${screenshot != null} " +
                "size=${screenshot?.width}x${screenshot?.height}"
        )
    }

    override fun onCreateContentView(): View {
        val night = context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK
        val dark = night == Configuration.UI_MODE_NIGHT_YES
        val themed = ContextThemeWrapper(
            context,
            if (dark) {
                android.R.style.Theme_DeviceDefault
            } else {
                android.R.style.Theme_DeviceDefault_Light
            }
        )

        val title = TextView(themed).apply {
            setText(R.string.mind_panel_title)
            textSize = 18f
        }
        val copy = Button(themed).apply {
            setText(R.string.mind_panel_copy_report)
            minHeight = dp(48)
            setOnClickListener { copyReport() }
        }
        val close = Button(themed).apply {
            setText(R.string.mind_panel_close)
            minHeight = dp(48)
            setOnClickListener { hide() }
        }
        val card = LinearLayout(themed).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(24), dp(24), dp(24), dp(16))
            background = GradientDrawable().apply {
                setColor(Color.parseColor(if (dark) "#212121" else "#FAFAFA"))
                val radius = dp(24).toFloat()
                // Only the top corners are rounded.
                cornerRadii = floatArrayOf(radius, radius, radius, radius, 0f, 0f, 0f, 0f)
            }
            // Taps on the card must not reach the dimmed area behind it.
            isClickable = true
            addView(title, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
            addView(copy, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
            addView(
                close,
                LinearLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT).apply {
                    gravity = Gravity.END
                    topMargin = dp(16)
                }
            )
        }

        return FrameLayout(themed).apply {
            setBackgroundColor(Color.argb(128, 0, 0, 0))
            setOnClickListener { hide() }
            // The session window does not keep clear of the system bars itself.
            // The background still covers the whole screen.
            setOnApplyWindowInsetsListener { view, insets ->
                @Suppress("DEPRECATION")
                view.setPadding(
                    insets.systemWindowInsetLeft,
                    insets.systemWindowInsetTop,
                    insets.systemWindowInsetRight,
                    insets.systemWindowInsetBottom
                )
                insets
            }
            addView(card, FrameLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT, Gravity.BOTTOM))
        }
    }

    private fun logShow(name: String, args: Bundle?, flags: Int) {
        val keyguard = context.getSystemService(KeyguardManager::class.java)
        val pressed = args?.getLong("invocation_time_ms") ?: 0L
        val sincePress = if (pressed > 0) SystemClock.elapsedRealtime() - pressed else null
        MindReport.add(
            "$name flags=$flags msSincePress=$sincePress alreadyVisible=$visible " +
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

    // No toast: Android 13 and later confirms a copy itself.
    private fun copyReport() {
        val header = listOf("assist_structure_enabled", "assist_screenshot_enabled").map { key ->
            val value = runCatching { Settings.Secure.getString(context.contentResolver, key) }
            "$key=" + value.getOrElse { "unreadable" }
        }
        context.getSystemService(ClipboardManager::class.java)
            .setPrimaryClip(ClipData.newPlainText("Mind report", MindReport.text(header)))
    }

    private fun dp(value: Int): Int =
        (value * context.resources.displayMetrics.density).toInt()
}

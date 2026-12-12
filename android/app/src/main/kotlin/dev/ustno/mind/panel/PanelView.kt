package dev.ustno.mind.panel

import android.annotation.SuppressLint
import android.content.Context
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.text.TextUtils
import android.view.ContextThemeWrapper
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.view.WindowInsets
import android.view.WindowManager
import android.widget.Button
import android.widget.FrameLayout
import android.widget.ImageButton
import android.widget.LinearLayout
import android.widget.TextView
import pro.momin.localmind.R

private class Palette(
    val panel: Int,
    val card: Int,
    val text: Int,
    val sub: Int,
    val accent: Int,
    val accentInk: Int,
    val rec: Int,
    val recInk: Int,
)

private val DARK = Palette(
    Color.parseColor("#14161A"), Color.parseColor("#1E2127"), Color.parseColor("#EEF0F4"),
    Color.parseColor("#9AA0AC"), Color.parseColor("#7C9CFF"), Color.parseColor("#0B1020"),
    Color.parseColor("#FF5D6C"), Color.parseColor("#0B1020"),
)
private val LIGHT = Palette(
    Color.parseColor("#FFFFFF"), Color.parseColor("#EEF0F5"), Color.parseColor("#17181C"),
    Color.parseColor("#5D616B"), Color.parseColor("#2F55D4"), Color.parseColor("#FFFFFF"),
    Color.parseColor("#D6293E"), Color.parseColor("#FFFFFF"),
)

private fun isDark(config: Configuration): Boolean =
    (config.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES

private fun themed(base: Context): Context = ContextThemeWrapper(
    base,
    if (isDark(base.resources.configuration)) {
        android.R.style.Theme_DeviceDefault
    } else {
        android.R.style.Theme_DeviceDefault_Light
    },
)

/** The card is capped at [maxHeightPx]; the middle part (weight 1) shrinks first. */
private class Card(context: Context) : LinearLayout(context) {
    var maxHeightPx = 0

    override fun onMeasure(widthSpec: Int, heightSpec: Int) {
        if (maxHeightPx <= 0) return super.onMeasure(widthSpec, heightSpec)
        val size = View.MeasureSpec.getSize(heightSpec)
        val limit = if (View.MeasureSpec.getMode(heightSpec) == View.MeasureSpec.UNSPECIFIED) {
            maxHeightPx
        } else {
            minOf(size, maxHeightPx)
        }
        super.onMeasure(widthSpec, View.MeasureSpec.makeMeasureSpec(limit, View.MeasureSpec.AT_MOST))
    }
}

/**
 * Draws a [PanelState]: a dimmed screen with the card at the bottom. Call [render] on every state change. Every
 * user action goes out through [send] as a [PanelEvent]. The middle of the card is [body], empty here: T7c fills
 * it. No text of a question is logged. Volume keys are not handled.
 */
class PanelView(base: Context, private val send: (PanelEvent) -> Unit) : FrameLayout(themed(base)) {
    private var dark = isDark(base.resources.configuration)
    private var last = PanelState()
    private var bottom = PanelLayout.bottomFor(Phase.Idle)
    private var mainPressed = false

    private companion object {
        // Mind: the "You can hold" hint shows on "Ask again" until the first touch of it in this process (T45a).
        @Volatile
        var holdHintSeen = false

        // Mind (T38r): the slide of the card when it closes or returns, in milliseconds.
        const val CLOSE_MS = 180L
    }

    // Mind: was a request open when the touch of the main button began (T43a); see [PanelLayout.suppressRelease].
    private var requestAtDown = false
    private val palette: Palette get() = if (dark) DARK else LIGHT
    private var bodyColors = BodyColors(
        palette.text, palette.sub, palette.accent, palette.accentInk, palette.rec, palette.card,
    )

    private val model = TextView(context).apply {
        setText(R.string.mind_panel_model_stub)
        textSize = 13f
        maxLines = 1
        ellipsize = TextUtils.TruncateAt.END
    }
    // Mind: vector icons instead of text glyphs (T45a).
    private val openChat = iconButton(R.string.mind_panel_open_chat, R.drawable.mind_ic_open)
    // Mind (T45c): the read-aloud switch; the gear moved to the settings of Mind.
    private val speakToggle = iconButton(R.string.mind_panel_speak, R.drawable.mind_ic_speaker)
    // Mind (T45c2): the web search switch, left of the read-aloud switch.
    private val searchToggle = iconButton(R.string.mind_panel_search, R.drawable.mind_ic_search)

    /** Set by the session: gets the keyboard facts after every window insets change. */
    var onKeyboard: ((PanelKeyboardFacts) -> Unit)? = null
    // Mind (T38r): the drag handle replaces the cross; a tap or a pull down closes the panel with a slide.
    private val handleZone = FrameLayout(context)
    private val handleBar = View(context)
    private var dragFrom = 0f
    private var dragged = 0f
    private var closing = false
    private val camera = button(0, null, 12f)
    private val main = button(0, null, 16f)
    private val side = button(0, null, 14f)

    /** The middle of the card: [panelBody] sits inside. */
    val body = FrameLayout(context).apply { minimumHeight = dp(96) }
    private val panelBody = PanelBody(context, send)
    private val card = Card(context)

    // Mind (T46c): copy, read aloud, new dialog in one pinned row above the bottom buttons.
    private val actionRow = PanelActionRow(context, send)

    init {
        openChat.setOnClickListener { send(PanelEvent.OpenChat) }
        speakToggle.setOnClickListener { send(PanelEvent.Speak) }
        // Mind (T45c2): search not set up: open the app, like the old label did (T46b).
        searchToggle.setOnClickListener {
            val chip = PanelBodyLogic.searchChip(last.chips)
            send(if (chip?.enabled == true) PanelEvent.ToggleChip(Chip.SEARCH) else PanelEvent.OpenChat)
        }
        handleZone.contentDescription = context.getString(R.string.mind_panel_cancel)
        handleZone.setOnClickListener { dismiss() } // a screen reader click; a touch goes through onHandleTouch
        handleZone.setOnTouchListener { _, event -> onHandleTouch(event) }
        side.setOnClickListener {
            when (bottom.side) {
                SideButton.Text -> send(PanelEvent.EditText)
                SideButton.AddMore -> send(PanelEvent.AppendMore)
                SideButton.No, SideButton.CancelReply -> send(PanelEvent.Approve(false))
                SideButton.Settings -> send(PanelEvent.OpenChat) // Mind (T63c): opens the app
                SideButton.Hidden -> Unit
            }
        }
        // A touch is MainDown and MainUp. A screen reader click has no touch: it is a tap, MainDown and MainUp(0).
        main.setOnTouchListener { v, event -> onMainTouch(v, event) }
        main.setOnClickListener {
            send(PanelEvent.MainDown)
            send(PanelEvent.MainUp(0L))
        }
        camera.setText(R.string.mind_panel_camera)
        camera.contentDescription = context.getString(R.string.mind_panel_camera)
        camera.visibility = View.GONE

        val top = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(18), dp(8), dp(8), dp(4))
            addView(model, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
            addView(searchToggle, LinearLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT))
            addView(speakToggle, LinearLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT))
            addView(openChat, LinearLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT))
        }
        val foot = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(14), dp(8), dp(14), dp(14))
            addView(camera, LinearLayout.LayoutParams(dp(56), dp(56)))
            // Mind: the small button on the left, the big one under the right thumb (T43a, T38 п.13).
            addView(
                side,
                LinearLayout.LayoutParams(WRAP_CONTENT, dp(56)).apply { marginStart = dp(10) },
            )
            addView(
                main,
                LinearLayout.LayoutParams(0, dp(56), 1f).apply { marginStart = dp(10) },
            )
        }
        body.addView(panelBody, FrameLayout.LayoutParams(PanelLayout.MATCH, WRAP_CONTENT))
        card.orientation = LinearLayout.VERTICAL
        card.isClickable = true // taps on the card must not reach the dimmed area
        handleZone.addView(handleBar, FrameLayout.LayoutParams(dp(36), dp(4), Gravity.CENTER)) // Mind (T38r)
        card.addView(handleZone, LinearLayout.LayoutParams(PanelLayout.MATCH, dp(32)))
        card.addView(top, LinearLayout.LayoutParams(PanelLayout.MATCH, WRAP_CONTENT))
        card.addView(body, LinearLayout.LayoutParams(PanelLayout.MATCH, 0, 1f))
        card.addView(actionRow, LinearLayout.LayoutParams(PanelLayout.MATCH, WRAP_CONTENT)) // Mind (T46c)
        card.addView(foot, LinearLayout.LayoutParams(PanelLayout.MATCH, WRAP_CONTENT))
        addView(card, FrameLayout.LayoutParams(PanelLayout.MATCH, WRAP_CONTENT, Gravity.BOTTOM))

        setOnClickListener { dismiss() } // a touch outside the card (T38r: with the slide)
        setOnApplyWindowInsetsListener { _, insets ->
            applyInsets(insets)
            onKeyboard?.invoke(keyboardFacts(insets)) // Mind: facts for the report
            insets
        }
        applyTheme()
        render(last)
    }

    fun render(state: PanelState) {
        val wasIdle = last.phase == Phase.Idle
        last = state
        // Mind (T38r): the panel was slid away (state Idle) and is shown again: put the card back. A render during
        // the slide (a recording text, for example) must not stop it, so only the step out of Idle counts.
        if (closing && wasIdle && state.phase != Phase.Idle) {
            card.animate().cancel()
            card.translationY = 0f
            closing = false
        }
        bottom = PanelLayout.bottomFor(
            state.phase,
            state.errorCode,
            PanelLayout.approvalKind(state.phase, state.approval),
        )
        val label = when (bottom.main) {
            MainLabel.Send -> R.string.mind_panel_send
            MainLabel.AskAgain -> R.string.mind_panel_ask_again
            MainLabel.TryAgain -> R.string.mind_panel_try_again
            MainLabel.Stop -> R.string.mind_panel_stop
            MainLabel.Recognizing -> R.string.mind_panel_recognizing
            MainLabel.AllowMic -> R.string.mind_panel_allow_mic
            MainLabel.DownloadModel -> R.string.mind_panel_download_model
            MainLabel.Unlock -> R.string.mind_panel_unlock
            MainLabel.OpenMind -> R.string.mind_panel_open_mind
            MainLabel.Yes -> R.string.mind_panel_yes
        }
        // Mind: two-line label with the hold hint until the first touch of "Ask again" (T45a).
        if (bottom.main == MainLabel.AskAgain && !holdHintSeen) {
            main.setText(R.string.mind_panel_ask_again_hold)
        } else {
            main.setText(label)
        }
        main.contentDescription = context.getString(label)
        // Off while the model downloads or installs: a second tap would do nothing.
        val mainOn = bottom.mainEnabled && !PanelBodyLogic.downloadBusy(state.phase, state.download)
        main.isEnabled = mainOn
        // Mind: off state by colour (card background, grey text), not by alpha; Locked has no main button (T45b).
        main.alpha = 1f
        main.visibility = if (PanelLayout.mainShown(state.phase)) View.VISIBLE else View.GONE
        val ink = when {
            !mainOn -> palette.sub
            bottom.recording -> palette.recInk
            else -> palette.accentInk
        }
        main.background = pill(if (!mainOn) palette.card else if (bottom.recording) palette.rec else palette.accent)
        main.setTextColor(ink)
        // Mind: icon left of the label: send, stop, microphone (T45a).
        val mainIcon = when (bottom.main) {
            MainLabel.Send -> R.drawable.mind_ic_send
            MainLabel.Stop -> R.drawable.mind_ic_stop
            MainLabel.AskAgain -> R.drawable.mind_ic_mic
            else -> 0
        }
        main.setCompoundDrawablesRelativeWithIntrinsicBounds(tinted(mainIcon, ink), null, null, null)
        main.compoundDrawablePadding = dp(8)
        val sideLabel = when (bottom.side) {
            SideButton.AddMore -> R.string.mind_panel_add_more
            SideButton.No -> R.string.mind_panel_no
            SideButton.CancelReply -> R.string.mind_panel_cancel_reply
            SideButton.Settings -> R.string.mind_panel_open_settings // Mind (T63c)
            else -> R.string.mind_panel_text
        }
        side.setText(sideLabel)
        side.contentDescription = context.getString(sideLabel)
        side.visibility = if (bottom.side == SideButton.Hidden) View.GONE else View.VISIBLE // Mind: GONE (T45b)
        panelBody.render(state, bodyColors)
        actionRow.render(state, bodyColors) // Mind (T46c)
        // Mind (T45c): header switch of the reading mode: filled with the accent while it is on.
        val speakOn = state.speakMode
        speakToggle.visibility = if (PanelLayout.speakToggleShown(state.phase)) View.VISIBLE else View.GONE
        speakToggle.setColorFilter(if (speakOn) palette.accentInk else palette.text)
        speakToggle.background = if (speakOn) speakOnBackground() else pressFeedback()
        speakToggle.contentDescription = context.getString(
            if (speakOn) R.string.mind_panel_speak_off else R.string.mind_panel_speak,
        )
        // Mind (T45c2): header search switch: accent circle while on, grey while not set up.
        val searchChip = PanelBodyLogic.searchChip(state.chips)
        val searchReady = searchChip?.enabled == true
        val searchOn = searchReady && searchChip?.selected == true
        searchToggle.visibility =
            if (searchChip != null && PanelLayout.searchToggleShown(state.phase)) View.VISIBLE else View.GONE
        searchToggle.setColorFilter(
            when {
                searchOn -> palette.accentInk
                searchReady -> palette.text
                else -> palette.sub
            },
        )
        searchToggle.background = if (searchOn) speakOnBackground() else pressFeedback()
        searchToggle.isSelected = searchOn
        searchToggle.contentDescription = context.getString(
            if (searchReady) R.string.mind_panel_search else R.string.mind_panel_search_setup,
        )
    }

    /** Input level 0..1 of the current recording, for the wave. Main thread. T7e connects it to `levelListener`. */
    fun setLevel(level: Float) = panelBody.setLevel(level)

    /** The edit field of the body: T7e shows the keyboard for it. */
    val editField: android.widget.EditText get() = panelBody.editField

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        dark = isDark(newConfig)
        applyTheme()
        render(last)
        requestLayout()
    }

    /**
     * Mind (T38r): slides the card down, then sends [PanelEvent.Cancel] (stops a recording and an answer in progress,
     * wipes the question, closes the panel). The handle, a touch outside the card and Back all come here.
     */
    fun dismiss() {
        if (closing) return
        if (last.phase == Phase.Idle || card.height == 0) {
            send(PanelEvent.Cancel)
            return
        }
        closing = true
        card.animate().cancel()
        card.animate()
            .translationY(card.height.toFloat())
            .setDuration(CLOSE_MS)
            .withEndAction { if (closing && isAttachedToWindow) send(PanelEvent.Cancel) }
            .start()
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun onHandleTouch(event: MotionEvent): Boolean {
        if (closing) return true
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                card.animate().cancel()
                dragFrom = event.rawY
                dragged = 0f
            }
            MotionEvent.ACTION_MOVE -> {
                dragged = event.rawY - dragFrom
                card.translationY = maxOf(0f, dragged)
            }
            MotionEvent.ACTION_UP -> {
                if (PanelLayout.handleCloses(dragged, card.height, dp(8))) {
                    dismiss()
                } else {
                    card.animate().translationY(0f).setDuration(CLOSE_MS).start()
                }
            }
            MotionEvent.ACTION_CANCEL -> card.animate().translationY(0f).setDuration(CLOSE_MS).start()
            else -> Unit
        }
        return true
    }

    override fun onDetachedFromWindow() {
        closing = false
        card.animate().cancel()
        card.translationY = 0f
        super.onDetachedFromWindow()
    }

    override fun onMeasure(widthSpec: Int, heightSpec: Int) {
        val width = PanelLayout.cardWidthPx(View.MeasureSpec.getSize(widthSpec), resources.displayMetrics.density)
        val wide = width != PanelLayout.MATCH
        val gravity = if (wide) Gravity.BOTTOM or Gravity.END else Gravity.BOTTOM
        val margin = if (wide) dp(16) else 0
        val params = card.layoutParams as FrameLayout.LayoutParams
        if (params.width != width || params.gravity != gravity || params.marginEnd != margin) {
            params.width = width
            params.gravity = gravity
            params.marginEnd = margin
            card.layoutParams = params
        }
        card.maxHeightPx = PanelLayout.maxCardHeightPx(View.MeasureSpec.getSize(heightSpec))
        super.onMeasure(widthSpec, heightSpec)
    }

    /** True while the panel waits for a yes or no (the last drawn state). */
    private fun requestOpen(): Boolean =
        PanelLayout.approvalKind(last.phase, last.approval) != ApprovalKind.None

    @SuppressLint("ClickableViewAccessibility")
    private fun onMainTouch(v: View, event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                if (!v.isEnabled) return false
                mainPressed = true
                v.isPressed = true
                v.parent.requestDisallowInterceptTouchEvent(true)
                requestAtDown = requestOpen()
                if (bottom.main == MainLabel.AskAgain) holdHintSeen = true // Mind (T45a)
                send(PanelEvent.MainDown)
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                if (!mainPressed) return false
                mainPressed = false
                v.isPressed = false
                val cancelled = event.actionMasked == MotionEvent.ACTION_CANCEL
                if (PanelLayout.suppressRelease(cancelled, requestAtDown, requestOpen())) return true
                send(PanelEvent.MainUp(PanelLayout.heldMs(event.downTime, event.eventTime)))
            }
            else -> Unit
        }
        return true
    }

    @Suppress("DEPRECATION")
    private fun applyInsets(insets: WindowInsets) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val bars = insets.getInsets(
                WindowInsets.Type.systemBars() or WindowInsets.Type.ime() or WindowInsets.Type.displayCutout(),
            )
            setPadding(bars.left, bars.top, bars.right, bars.bottom)
        } else {
            setPadding(
                insets.systemWindowInsetLeft,
                insets.systemWindowInsetTop,
                insets.systemWindowInsetRight,
                insets.systemWindowInsetBottom,
            )
        }
    }

    private fun keyboardFacts(insets: WindowInsets): PanelKeyboardFacts {
        var visible: Boolean? = null
        var imePx = 0
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            visible = insets.isVisible(WindowInsets.Type.ime())
            imePx = insets.getInsets(WindowInsets.Type.ime()).bottom
        }
        val mode = (rootView.layoutParams as? WindowManager.LayoutParams)?.softInputMode
        return PanelKeyboardFacts(
            visible, imePx, paddingBottom, mode,
            editField.hasFocus(), editField.isShown, resources.displayMetrics.density,
        )
    }

    private fun applyTheme() {
        val colors = palette
        setBackgroundColor(Color.argb(72, 0, 0, 0)) // Mind: 28% dim, was 50% (T45b)
        val radius = dp(28).toFloat()
        card.background = GradientDrawable().apply {
            setColor(colors.panel)
            cornerRadii = floatArrayOf(radius, radius, radius, radius, 0f, 0f, 0f, 0f)
        }
        model.setTextColor(colors.sub)
        bodyColors = BodyColors(
            colors.text, colors.sub, colors.accent, colors.accentInk, colors.rec, colors.card,
        )
        openChat.setColorFilter(colors.text)
        handleBar.background = GradientDrawable().apply {
            setColor(colors.sub)
            cornerRadius = dp(2).toFloat()
        }
        for (item in listOf(camera, side)) {
            item.setTextColor(colors.text)
            item.background = pill(colors.card)
        }
    }

    /** Mind (T45a): a 48dp round-ripple button with a 24dp vector icon; the colour is set in [applyTheme]. */
    private fun iconButton(description: Int, icon: Int): ImageButton = ImageButton(context).apply {
        setImageResource(icon)
        scaleType = android.widget.ImageView.ScaleType.CENTER
        minimumWidth = dp(48)
        minimumHeight = dp(48)
        setPadding(dp(12), dp(12), dp(12), dp(12))
        background = pressFeedback()
        contentDescription = context.getString(description)
    }

    /** Mind (T45a): a private copy of a vector drawable painted [color], or null for resource 0. */
    private fun tinted(res: Int, color: Int): android.graphics.drawable.Drawable? {
        if (res == 0) return null
        val drawable = context.getDrawable(res)?.mutate() ?: return null
        drawable.setTint(color)
        return drawable
    }

    private fun button(description: Int, glyph: String?, size: Float): Button = Button(context).apply {
        setAllCaps(false)
        textSize = size
        minWidth = dp(48)
        minimumWidth = dp(48)
        minHeight = dp(48)
        minimumHeight = dp(48)
        setPadding(dp(12), 0, dp(12), 0)
        if (glyph != null) {
            text = glyph
            background = pressFeedback()
        }
        if (description != 0) contentDescription = context.getString(description)
    }

    /** A round grey ripple: shows a press or focus on the icon buttons. Works on light and dark cards. */
    private fun pressFeedback(): android.graphics.drawable.RippleDrawable {
        val mask = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(Color.WHITE)
        }
        return android.graphics.drawable.RippleDrawable(
            android.content.res.ColorStateList.valueOf(Color.argb(70, 128, 128, 128)),
            null,
            mask,
        )
    }

    /** Mind (T45c): an accent circle with a grey ripple, the background of the switched-on reading mode. */
    private fun speakOnBackground(): android.graphics.drawable.RippleDrawable {
        val fill = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(palette.accent)
        }
        val mask = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(Color.WHITE)
        }
        return android.graphics.drawable.RippleDrawable(
            android.content.res.ColorStateList.valueOf(Color.argb(70, 128, 128, 128)),
            fill,
            mask,
        )
    }

    private fun pill(color: Int): GradientDrawable = GradientDrawable().apply {
        setColor(color)
        cornerRadius = dp(28).toFloat()
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()
}

package dev.ustno.mind.panel

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.os.SystemClock
import android.provider.Settings
import android.text.Editable
import android.text.InputType
import android.text.TextWatcher
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.view.ViewTreeObserver
import android.view.inputmethod.EditorInfo
import android.widget.Button
import android.widget.EditText
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.ScrollView
import android.widget.TextView
import android.content.ActivityNotFoundException
import android.content.Intent
import android.graphics.Typeface
import android.net.Uri
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.style.StyleSpan
import android.text.style.TypefaceSpan
import dev.ustno.mind.messages.MessageApp
import dev.ustno.mind.messages.MindNotes
import dev.ustno.mind.tools.DevicePlan
import dev.ustno.mind.tools.MindAppPlans
import dev.ustno.mind.tools.MindDevicePlans
import dev.ustno.mind.tools.MindMediaPlans
import dev.ustno.mind.tools.MindSettingsPlans
import dev.ustno.mind.tools.MindToolPlans
import java.util.Locale
import pro.momin.localmind.R

/** Colours the body needs, taken from the palette of [PanelView]. */
class BodyColors(
    val text: Int,
    val sub: Int,
    val accent: Int,
    val accentInk: Int,
    val rec: Int,
    val card: Int,
)

/**
 * The middle of the card: what each [Phase] shows (heard text, wave and timer, edit field, question, answer,
 * messages, row of labels). Call [render] on every state change and [setLevel] with the input level while
 * recording. The edit field sends [PanelEvent.TextEdited]. No text of a question is logged.
 * With "remove animations" on, the wave stands still.
 */
class PanelBody(context: Context, private val send: (PanelEvent) -> Unit) : ScrollView(context) {
    private var colors: BodyColors? = null
    private var phase = Phase.Idle
    private var updating = false
    private var startedAt = 0L
    private val levels = FloatArray(PanelBodyLogic.BARS)

    private val heard = TextView(context).apply {
        textSize = 19f
        minHeight = dp(30)
    }

    /** The edit field. T7e shows the keyboard for it. */
    val editField = EditText(context).apply {
        textSize = 17f
        minLines = 2
        gravity = Gravity.TOP or Gravity.START
        inputType = InputType.TYPE_CLASS_TEXT or
            InputType.TYPE_TEXT_FLAG_MULTI_LINE or
            InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
        imeOptions = EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING
        setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO)
        setHint(R.string.mind_panel_hint_type)
        setPadding(dp(10), dp(8), dp(10), dp(8))
        addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}

            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}

            override fun afterTextChanged(s: Editable?) {
                if (!updating) send(PanelEvent.TextEdited(s?.toString() ?: ""))
            }
        })
    }

    private val question = TextView(context).apply {
        textSize = 16f
        setPadding(dp(12), dp(10), dp(12), dp(10))
    }
    private val answer = MdView(context) // Mind: Markdown blocks (T52c1)
    private val message = TextView(context).apply {
        textSize = 15f
        accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_POLITE
    }
    private val progressBar = ProgressBar(context, null, android.R.attr.progressBarStyleHorizontal).apply {
        max = 100
    }
    private val cancelDownload = Button(context).apply {
        setAllCaps(false)
        textSize = 14f
        minHeight = dp(48)
        minimumHeight = dp(48)
        setPadding(dp(16), 0, dp(16), 0)
        setText(R.string.mind_panel_cancel_download)
        setOnClickListener { ModelDownloadRunner.cancel(context) }
    }
    /** Earlier questions and answers of the dialog, oldest first. Rebuilt only when the feed or the palette changes. */
    private val feedBox = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
    private var shownHistory: List<Turn> = emptyList()
    private var feedPalette: BodyColors? = null
    private var shownSources: List<QuickAskSource> = emptyList()
    private val toolLine = TextView(context).apply {
        textSize = 14f
        accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_POLITE
        // Mind: step icon left of the text; its colour is set in applyColors (T46b).
        setCompoundDrawablesRelativeWithIntrinsicBounds(context.getDrawable(R.drawable.mind_ic_tool)?.mutate(), null, null, null)
        compoundDrawablePadding = (8 * resources.displayMetrics.density).toInt()
    }
    private val sourcesTitle = TextView(context).apply { textSize = 13f }
    private val sourcesBox = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
    private val approvalTitle = TextView(context).apply {
        textSize = 16f
        accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_POLITE
    }
    private val approvalDetail = TextView(context).apply {
        textSize = 15f
        setTextIsSelectable(true)
    }
    // Mind: "Yes" and "No" are in the bottom row of the panel now (T43a). "Edit" of the reply card (T32e2a2).
    private val approveEdit = Button(context).apply {
        setAllCaps(false)
        textSize = 16f
        minHeight = dp(48)
        minimumHeight = dp(48)
        setText(R.string.mind_panel_edit)
        setOnClickListener { send(PanelEvent.EditReply) }
    }
    private val approvalCard = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dp(12), dp(10), dp(12), dp(10))
        addView(approvalTitle, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, WRAP_CONTENT))
        addView(
            approvalDetail,
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, WRAP_CONTENT).apply {
                topMargin = dp(4)
                bottomMargin = dp(8)
            },
        )
        addView(approveEdit, LinearLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT))
    }
    // Mind (T64a): the summary line "text · Undo" of a command with no text answer.
    private val summaryText = TextView(context).apply {
        textSize = 16f
        accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_POLITE
    }
    private val summaryUndo = Button(context).apply {
        setAllCaps(false)
        textSize = 15f
        minHeight = dp(48)
        minimumHeight = dp(48)
        setText(R.string.mind_panel_undo)
        setOnClickListener { send(UndoPressed) }
    }
    private val summaryRow = LinearLayout(context).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        setPadding(dp(12), dp(6), dp(12), dp(6))
        addView(summaryText, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
        addView(summaryUndo, LinearLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT))
    }

    // Mind (T64a): the question number whose close timer runs, or -1.
    private var closeFor = -1
    private val closeTimer = Runnable { send(SummaryExpired(closeFor)) }

    // Mind: the reply card of the open request (T32e); private, cleared when the card closes.
    private var cardCall: QuickAskCall? = null
    private var cardText = ""
    private val bars = List(PanelBodyLogic.BARS) { View(context) }
    private val timer = TextView(context).apply { textSize = 13f }
    private val wave = LinearLayout(context).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
    }
    private val chipsRow = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
    private val chipsScroll = HorizontalScrollView(context).apply { isHorizontalScrollBarEnabled = false }

    /** Mind (T13c-b2b): under the labels while "Screenshot" is on. */
    private val shotHint = TextView(context).apply {
        textSize = 13f
        text = context.getString(R.string.mind_panel_shot_hint)
        visibility = View.GONE
    }

    private val tick = object : Runnable {
        override fun run() {
            timer.text = PanelBodyLogic.clock(PanelBodyLogic.elapsedSeconds(startedAt, SystemClock.elapsedRealtime()))
            postDelayed(this, 1000L)
        }
    }

    init {
        overScrollMode = View.OVER_SCROLL_NEVER
        // Mind (T38r): older messages fade out under the header instead of being cut by a hard edge.
        isVerticalFadingEdgeEnabled = true
        setFadingEdgeLength(dp(28))
        for (bar in bars) {
            wave.addView(
                bar,
                LinearLayout.LayoutParams(dp(4), dp(30)).apply { setMargins(dp(1), 0, dp(1), 0) },
            )
        }
        wave.addView(
            timer,
            LinearLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT).apply { marginStart = dp(10) },
        )
        chipsScroll.addView(chipsRow)

        val content = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(4), dp(16), dp(4))
        }
        content.addView(heard, wide(0))
        content.addView(editField, wide(0))
        content.addView(wave, wide(0, dp(34)).apply { topMargin = dp(6); bottomMargin = dp(6) })
        content.addView(feedBox, wide(0))
        content.addView(
            question,
            LinearLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT).apply {
                gravity = Gravity.END
                marginStart = dp(40)
                bottomMargin = dp(10)
            },
        )
        content.addView(toolLine, wide(dp(6)))
        content.addView(answer, wide(dp(10)))
        content.addView(sourcesBox, wide(dp(10)))
        content.addView(summaryRow, wide(dp(10))) // Mind (T64a)
        content.addView(approvalCard, wide(dp(10)))
        content.addView(message, wide(dp(10)))
        content.addView(progressBar, wide(dp(4), dp(8)))
        content.addView(
            cancelDownload,
            LinearLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT).apply { topMargin = dp(8) },
        )
        content.addView(chipsScroll, wide(0).apply { topMargin = dp(8) })
        content.addView(shotHint, wide(0).apply { topMargin = dp(6) }) // Mind (T13c-b2b)
        addView(content)
    }

    /** Draws [state]. [palette] must be the same object until the theme changes. */
    fun render(state: PanelState, palette: BodyColors) {
        if (palette !== colors) {
            colors = palette
            applyColors(palette)
        }
        val plan = PanelBodyLogic.planFor(state.phase, state.errorCode, state.answer.isNotBlank(), state.download)
        val previous = phase
        phase = state.phase

        show(feedBox, state.history.isNotEmpty() && state.phase != Phase.Idle)
        if (state.history != shownHistory || palette !== feedPalette) {
            shownHistory = state.history
            feedPalette = palette
            feedBox.removeAllViews()
            for (turn in state.history) feedBox.addView(feedView(turn, palette))
        }

        show(heard, plan.heard)
        if (plan.heard) {
            val hint = state.phase == Phase.Recording && state.text.isBlank()
            heard.text = if (hint) context.getString(R.string.mind_panel_hint_speak) else state.text
            heard.setTextColor(if (hint) palette.sub else palette.text)
        }

        show(editField, plan.edit)
        if (plan.edit) {
            if (editField.text.toString() != state.text) {
                updating = true
                try {
                    editField.setText(state.text)
                    editField.setSelection(editField.text.length)
                } finally {
                    updating = false
                }
            }
            if (previous != Phase.Editing) editField.requestFocus()
        }

        show(wave, plan.wave)
        if (plan.wave) {
            if (previous != Phase.Recording) startWave()
        } else {
            removeCallbacks(tick)
        }

        val showQuestion = plan.question && state.text.isNotBlank()
        show(question, showQuestion)
        if (showQuestion) question.text = state.text

        val showAnswer = plan.answer && state.answer.isNotBlank()
        show(answer, showAnswer)
        if (showAnswer) {
            // Mind: Markdown blocks, unchanged blocks keep their views (T52c1)
            answer.show(MdBlockParser.parse(state.answer), palette, palette.text, ::openSource)
        }

        val toolCall = state.tool
        val showTool = state.phase == Phase.Sending && toolCall != null && PanelAnswerLogic.toolVisible(toolCall)
        show(toolLine, showTool)
        if (showTool && toolCall != null) toolLine.text = toolText(toolCall)

        val showSources = (state.phase == Phase.Sending || state.phase == Phase.Answer) && state.sources.isNotEmpty()
        show(sourcesBox, showSources)
        if (showSources && state.sources != shownSources) {
            shownSources = state.sources
            sourcesTitle.setText(R.string.mind_panel_sources)
            sourcesBox.removeAllViews()
            sourcesBox.addView(sourcesTitle)
            for (source in state.sources) sourcesBox.addView(sourceView(source, palette))
        }

        // Mind (T64a): the summary line; with no text answer and no touch the panel closes after a short wait.
        val line = state.summary
        val showSummary = PanelSummaryLogic.visible(state)
        show(summaryRow, showSummary)
        if (showSummary && line != null) {
            summaryText.text = when (line.step) {
                UndoStep.Done -> context.getString(R.string.mind_panel_undone)
                UndoStep.Failed -> context.getString(R.string.mind_panel_undo_failed)
                else -> line.text
            }
            show(summaryUndo, PanelSummaryLogic.undoShown(line))
            summaryUndo.isEnabled = PanelSummaryLogic.undoEnabled(line)
        }
        if (PanelSummaryLogic.closeDue(state)) {
            if (closeFor != state.questionId) {
                closeFor = state.questionId
                postDelayed(closeTimer, PanelSummaryLogic.CLOSE_MS)
            }
        } else {
            removeCallbacks(closeTimer)
            closeFor = -1
        }

        val request = state.approval
        val showApproval = state.phase == Phase.Sending && request != null
        show(approvalCard, showApproval)
        if (!showApproval) {
            cardCall = null
            cardText = ""
        }
        if (showApproval && request != null) {
            approvalTitle.text = approvalText(request)
            // Mind: a reply asks "Send / Cancel" and shows chat, app, way and text (T32e).
            val reply = PanelMessageText.kind(request.name) == MessageTool.Reply
            show(approveEdit, reply)
            // Mind: the addresses of open_url, one per line (T51d).
            val detail = replyDetail(request) ?: PanelDeviceText.detail(request)
                ?: PanelToolText.detail(request, Locale.getDefault())
            show(approvalDetail, detail.isNotBlank())
            approvalDetail.text = detail
        }

        val res = if (showApproval) {
            0
        } else if (state.inChat && state.phase == Phase.Answer) {
            R.string.mind_panel_in_chat
        } else {
            messageRes(plan.message)
        }
        show(message, res != 0)
        if (res != 0) {
            if (PanelBodyLogic.hasPercent(plan.message)) {
                val line = context.getString(res, PanelBodyLogic.shownPercent(state.downloadPercent))
                if (message.text.toString() != line) message.text = line
            } else {
                message.setText(res)
            }
            message.setTextColor(if (isError(plan.message)) palette.rec else palette.sub)
        }

        val waitingBar = PanelBodyLogic.waitingBar(plan.message, reducedMotion())
        show(progressBar, plan.progress || waitingBar)
        progressBar.isIndeterminate = waitingBar
        if (plan.progress) progressBar.progress = state.downloadPercent.coerceIn(0, 100)
        show(cancelDownload, plan.cancel)

        val chipList = PanelBodyLogic.visibleChips(state.chips) // Mind (T46b)
        val showChips = plan.chips && chipList.isNotEmpty()
        show(chipsScroll, showChips)
        // Mind (T13c-b2b): the hint is visible only while the "Screenshot" label is on.
        show(shotHint, showChips && chipList.any { it.id == Chip.SHOT && it.selected })
        shotHint.setTextColor(palette.sub)
        chipsRow.removeAllViews()
        if (showChips) {
            // Mind (T13c-b4): "Screenshot" shows the question while the consent step is on.
            for (chip in chipList) {
                chipsRow.addView(chipView(chip, palette, state.shotAsk && chip.id == Chip.SHOT && !chip.selected))
            }
        }

        if (previous != state.phase) scrollForPhase(state.phase)
    }

    /** Sending: the new question goes to the top, so the answer is read from its start. Input: the newest part. */
    private fun scrollForPhase(next: Phase) {
        when (next) {
            Phase.Sending -> afterLayout { scrollTo(0, question.top) }
            Phase.Recording, Phase.Editing -> afterLayout { scrollTo(0, getChildAt(0).height) }
            else -> Unit
        }
    }

    /** Runs [block] once, after the next layout pass. */
    private fun afterLayout(block: () -> Unit) {
        viewTreeObserver.addOnGlobalLayoutListener(object : ViewTreeObserver.OnGlobalLayoutListener {
            override fun onGlobalLayout() {
                if (viewTreeObserver.isAlive) viewTreeObserver.removeOnGlobalLayoutListener(this)
                block()
            }
        })
    }

    /** One earlier exchange: the question in a card, the answer, its sources. */
    private fun feedView(turn: Turn, p: BodyColors): LinearLayout = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        val ask = TextView(context).apply {
            textSize = 16f
            setPadding(dp(12), dp(10), dp(12), dp(10))
            setTextColor(p.text)
            background = GradientDrawable().apply {
                setColor(p.card)
                cornerRadius = dp(16).toFloat()
            }
            text = turn.question
        }
        addView(
            ask,
            LinearLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT).apply {
                gravity = Gravity.END
                marginStart = dp(40)
                bottomMargin = dp(10)
            },
        )
        if (turn.answer.isNotBlank()) {
            // Mind: Markdown blocks in the history (T52c1)
            val reply = MdView(context).apply {
                show(MdBlockParser.parse(turn.answer), p, p.sub, ::openSource)
            }
            addView(reply, wide(dp(10)))
        }
        for (source in turn.sources) addView(sourceView(source, p))
        setPadding(0, 0, 0, dp(6))
    }

    /** Mind (T38r): only the top edge fades; the bottom stays sharp. */
    override fun getBottomFadingEdgeStrength(): Float = 0f

    /** Input level 0..1 of the current recording. Main thread. */
    fun setLevel(level: Float) {
        if (phase != Phase.Recording || reducedMotion()) return
        PanelBodyLogic.pushLevel(levels, level)
        paintBars()
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        if (phase == Phase.Recording) {
            removeCallbacks(tick)
            tick.run()
        }
    }

    // Mind (T64a): a finger on the body keeps the panel open (the controller ignores it when there is no summary).
    override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
        if (ev.actionMasked == MotionEvent.ACTION_DOWN) send(SummaryTouched)
        return super.dispatchTouchEvent(ev)
    }

    override fun onDetachedFromWindow() {
        removeCallbacks(tick)
        removeCallbacks(closeTimer) // Mind (T64a)
        closeFor = -1
        super.onDetachedFromWindow()
    }

    private fun startWave() {
        levels.fill(0f)
        paintBars()
        startedAt = SystemClock.elapsedRealtime()
        removeCallbacks(tick)
        tick.run()
    }

    private fun paintBars() {
        val still = reducedMotion()
        for (i in bars.indices) {
            bars[i].scaleY = if (still) STILL_SCALE else PanelBodyLogic.barScale(levels[i])
        }
    }

    /** True when the user turned animations off in the system settings. */
    private fun reducedMotion(): Boolean =
        Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f

    private fun applyColors(p: BodyColors) {
        editField.setTextColor(p.text)
        editField.setHintTextColor(p.sub)
        editField.background = GradientDrawable().apply {
            setColor(Color.TRANSPARENT)
            setStroke(dp(1), p.accent)
            cornerRadius = dp(12).toFloat()
        }
        question.setTextColor(p.text)
        question.background = GradientDrawable().apply {
            setColor(p.card)
            cornerRadius = dp(16).toFloat()
        }
        toolLine.setTextColor(p.sub)
        toolLine.compoundDrawablesRelative[0]?.setTint(p.sub) // Mind (T46b)
        sourcesTitle.setTextColor(p.sub)
        approvalTitle.setTextColor(p.text)
        approvalDetail.setTextColor(p.text)
        approvalCard.background = GradientDrawable().apply {
            setColor(p.card)
            cornerRadius = dp(16).toFloat()
        }
        summaryText.setTextColor(p.text) // Mind (T64a)
        summaryUndo.setTextColor(p.text)
        summaryUndo.background = GradientDrawable().apply {
            setColor(Color.TRANSPARENT)
            setStroke(dp(1), p.sub)
            cornerRadius = dp(24).toFloat()
        }
        summaryRow.background = GradientDrawable().apply {
            setColor(p.card)
            cornerRadius = dp(16).toFloat()
        }
        approveEdit.setTextColor(p.text)
        approveEdit.background = GradientDrawable().apply {
            setColor(Color.TRANSPARENT)
            setStroke(dp(1), p.sub)
            cornerRadius = dp(24).toFloat()
        }
        progressBar.progressTintList = ColorStateList.valueOf(p.accent)
        progressBar.progressBackgroundTintList = ColorStateList.valueOf(p.card)
        progressBar.indeterminateTintList = ColorStateList.valueOf(p.accent)
        cancelDownload.setTextColor(p.text)
        cancelDownload.background = GradientDrawable().apply {
            setColor(p.card)
            cornerRadius = dp(24).toFloat()
        }
        timer.setTextColor(p.rec)
        for (bar in bars) {
            bar.background = GradientDrawable().apply {
                setColor(p.rec)
                cornerRadius = dp(2).toFloat()
            }
        }
    }

    private fun chipLabel(chip: Chip, asking: Boolean = false): String = when {
        chip.id == Chip.SHOT && asking -> context.getString(R.string.mind_panel_shot_ask) // Mind (T13c-b4)
        chip.id == Chip.SCREEN -> context.getString(R.string.mind_panel_screen_ready)
        chip.id == Chip.SHOT -> context.getString(R.string.mind_panel_shot_ready) // Mind (T13c-b2b)
        chip.id != Chip.SEARCH -> chip.label
        chip.enabled -> context.getString(R.string.mind_panel_search)
        else -> context.getString(R.string.mind_panel_search_setup)
    }

    // Mind (T46b): 40dp high; an unavailable search label opens the app (like "Open in chat") instead of being dead.
    private fun chipView(chip: Chip, p: BodyColors, asking: Boolean = false): TextView = TextView(context).apply {
        val setup = !chip.enabled
        text = if (asking) {
            chipLabel(chip, true)
        } else if (setup) {
            chipLabel(chip)
        } else {
            (if (chip.selected) "✓ " else "+ ") + chipLabel(chip)
        }
        if (asking) maxWidth = dp(280) // Mind (T13c-b4): the question is long, it wraps
        setOnClickListener {
            send(if (setup) PanelEvent.OpenChat else PanelEvent.ToggleChip(chip.id))
        }
        textSize = 14f
        gravity = Gravity.CENTER_VERTICAL
        minHeight = dp(40)
        minimumHeight = dp(40)
        setPadding(dp(14), if (asking) dp(8) else 0, dp(14), if (asking) dp(8) else 0)
        setTextColor(if (chip.selected) p.accentInk else if (setup) p.text else p.sub)
        background = GradientDrawable().apply {
            setColor(if (chip.selected) p.accent else p.card)
            cornerRadius = dp(20).toFloat()
        }
        layoutParams = LinearLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT).apply { marginEnd = dp(8) }
    }

    private fun styled(md: MdText, paint: android.graphics.Paint): SpannableStringBuilder {
        val result = SpannableStringBuilder(md.text)
        for (span in md.spans) {
            val what: Any = if (span.kind == MdKind.Bold) StyleSpan(Typeface.BOLD) else TypefaceSpan("monospace")
            result.setSpan(what, span.start, span.end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        }
        // Mind (T38r): a bullet line is indented by 8dp and its wrapped lines start under the text, not under the bullet.
        val first = dp(8)
        val rest = first + Math.ceil(paint.measureText("• ").toDouble()).toInt()
        var at = 0
        for (line in md.text.split("\n")) {
            if (line.startsWith("• ")) {
                result.setSpan(
                    android.text.style.LeadingMarginSpan.Standard(first, rest),
                    at,
                    at + line.length,
                    Spanned.SPAN_EXCLUSIVE_EXCLUSIVE,
                )
            }
            at += line.length + 1
        }
        return result
    }

    private fun toolText(call: QuickAskCall): String = when (PanelAnswerLogic.toolKind(call.name)) {
        ToolKind.Search -> context.getString(R.string.mind_panel_tool_search, PanelAnswerLogic.detail(call))
        ToolKind.Fetch -> context.getString(R.string.mind_panel_tool_fetch, PanelAnswerLogic.detail(call))
        ToolKind.Other -> phoneToolText(call) ?: contactToolText(call) ?: messageToolText(call)
            ?: deviceToolText(call) // Mind: T51d
            ?: context.getString(R.string.mind_panel_tool_other, call.name)
    }

    private fun approvalText(call: QuickAskCall): String = when (PanelAnswerLogic.toolKind(call.name)) {
        ToolKind.Search -> context.getString(R.string.mind_panel_approve_search)
        ToolKind.Fetch -> context.getString(R.string.mind_panel_approve_fetch)
        ToolKind.Other -> phoneApprovalText(call) ?: contactApprovalText(call) ?: messageApprovalText(call)
            ?: deviceApprovalText(call) // Mind: T51d
            ?: context.getString(R.string.mind_panel_approve_other, call.name)
    }

    /** The step line of a phone tool (alarm, timer, map); null for any other tool or arguments that are not valid. */
    private fun phoneToolText(call: QuickAskCall): String? = when (PanelToolText.kind(call.name)) {
        PhoneTool.Alarm -> PanelToolText.clock(call)?.let { context.getString(R.string.mind_panel_tool_alarm, it) }
        PhoneTool.Timer -> PanelToolText.seconds(call)?.let {
            context.getString(R.string.mind_panel_tool_timer, durationText(it))
        }
        PhoneTool.ShowAlarms -> context.getString(R.string.mind_panel_tool_alarms)
        PhoneTool.NextAlarm -> context.getString(R.string.mind_panel_tool_next_alarm)
        PhoneTool.OpenMap -> context.getString(
            if (PanelToolText.isRoute(call)) R.string.mind_panel_tool_route else R.string.mind_panel_tool_map,
            PanelAnswerLogic.detail(call),
        )
        PhoneTool.CalendarEvents -> context.getString(R.string.mind_panel_tool_calendar_events)
        PhoneTool.CalendarNewEvent -> context.getString(R.string.mind_panel_tool_calendar_new)
        null -> null
    }

    /** The question of a phone tool request ("Set an alarm for 07:30?"); null for any other tool. */
    private fun phoneApprovalText(call: QuickAskCall): String? = when (PanelToolText.kind(call.name)) {
        PhoneTool.Alarm -> PanelToolText.clock(call)?.let { context.getString(R.string.mind_panel_approve_alarm, it) }
        PhoneTool.Timer -> PanelToolText.seconds(call)?.let {
            context.getString(R.string.mind_panel_approve_timer, durationText(it))
        }
        PhoneTool.ShowAlarms -> context.getString(R.string.mind_panel_approve_alarms)
        PhoneTool.NextAlarm -> context.getString(R.string.mind_panel_approve_next_alarm)
        PhoneTool.OpenMap -> context.getString(
            if (PanelToolText.isRoute(call)) R.string.mind_panel_approve_route else R.string.mind_panel_approve_map,
        )
        PhoneTool.CalendarEvents -> context.getString(R.string.mind_panel_approve_calendar_events)
        PhoneTool.CalendarNewEvent -> context.getString(R.string.mind_panel_approve_calendar_new)
        null -> null
    }

    /** The step line of a contact tool (dial, find contact); null for any other tool or a call with no target. */
    private fun contactToolText(call: QuickAskCall): String? {
        val target = PanelContactText.target(call) ?: return null
        return when (PanelContactText.kind(call.name)) {
            ContactTool.Dial -> context.getString(R.string.mind_panel_tool_dial, target)
            ContactTool.Find -> context.getString(R.string.mind_panel_tool_contact, target)
            null -> null
        }
    }

    /** The question of a contact tool request ("Dial Anna?"); null for any other tool or a call with no target. */
    private fun contactApprovalText(call: QuickAskCall): String? {
        val target = PanelContactText.target(call) ?: return null
        return when (PanelContactText.kind(call.name)) {
            ContactTool.Dial -> context.getString(R.string.mind_panel_approve_dial, target)
            ContactTool.Find -> context.getString(R.string.mind_panel_approve_contact, target)
            null -> null
        }
    }

    /** The step line of open_url, flashlight and set_volume (T51d); null for any other tool or arguments that are not valid. */
    private fun deviceToolText(call: QuickAskCall): String? = when (PanelDeviceText.kind(call.name)) {
        DeviceTool.OpenUrl -> PanelDeviceText.urls(call)?.let {
            context.getString(if (it.size == 1) R.string.mind_panel_tool_url else R.string.mind_panel_tool_urls)
        }
        DeviceTool.Flashlight -> PanelDeviceText.torch(call)?.let {
            context.getString(if (it) R.string.mind_panel_tool_flashlight_on else R.string.mind_panel_tool_flashlight_off)
        }
        DeviceTool.Volume -> PanelDeviceText.volume(call)?.let { volumeText(it, false) }
        DeviceTool.LaunchApp -> PanelDeviceText.appName(call)?.let {
            context.getString(R.string.mind_panel_tool_launch, it)
        }
        DeviceTool.DoNotDisturb -> PanelDeviceText.dndMode(call)?.let { context.getString(dndRes(it, false)) }
        DeviceTool.Media -> PanelDeviceText.mediaAction(call)?.let { context.getString(mediaRes(it, false)) }
        DeviceTool.OpenSettings -> PanelDeviceText.settingsScreen(call)?.let {
            context.getString(
                if (it == MindSettingsPlans.WIFI) R.string.mind_panel_tool_settings_wifi else R.string.mind_panel_tool_settings_bluetooth,
            )
        }
        DeviceTool.WhereAmI -> context.getString(R.string.mind_panel_tool_where)
        DeviceTool.Places -> PanelDeviceText.placeQuery(call)?.let {
            context.getString(R.string.mind_panel_tool_places, it)
        }
        // Mind: share (T54d).
        DeviceTool.Share -> PanelDeviceText.shareText(call)?.let { context.getString(R.string.mind_panel_tool_share) }
        // Mind: reminders and notes (T53f).
        DeviceTool.SetReminder -> PanelDeviceText.reminderText(call)?.let {
            context.getString(R.string.mind_panel_tool_reminder_set)
        }
        DeviceTool.ListReminders -> context.getString(R.string.mind_panel_tool_reminder_list)
        DeviceTool.CancelReminder -> PanelDeviceText.reminderCancelId(call)?.let {
            context.getString(R.string.mind_panel_tool_reminder_cancel, it)
        }
        DeviceTool.RememberNote -> PanelDeviceText.noteText(call)?.let {
            context.getString(R.string.mind_panel_tool_note_save)
        }
        DeviceTool.ListNotes -> context.getString(R.string.mind_panel_tool_note_list)
        // Mind: app usage and file search (T56f2).
        DeviceTool.AppUsage -> PanelDeviceText.usage(call)?.let {
            context.getString(if (it.week) R.string.mind_panel_tool_usage_week else R.string.mind_panel_tool_usage_today)
        }
        DeviceTool.FindFile -> PanelDeviceText.fileQuery(call)?.let {
            context.getString(R.string.mind_panel_tool_file_find)
        }
        // Mind: brightness, theme, clipboard (T56e2).
        DeviceTool.SetBrightness -> PanelDeviceText.brightness(call)?.let { plan ->
            val level = plan.level
            if (level == null) {
                context.getString(R.string.mind_panel_tool_brightness_auto)
            } else {
                context.getString(R.string.mind_panel_tool_brightness, level)
            }
        }
        DeviceTool.SetTheme -> PanelDeviceText.themeDark(call)?.let {
            context.getString(if (it) R.string.mind_panel_tool_theme_dark else R.string.mind_panel_tool_theme_light)
        }
        DeviceTool.ClipboardRead -> context.getString(R.string.mind_panel_tool_clipboard_read)
        DeviceTool.ClipboardWrite -> PanelDeviceText.clipboardWriteText(call)?.let {
            context.getString(R.string.mind_panel_tool_clipboard_write)
        }
        DeviceTool.DeleteNote -> PanelDeviceText.noteDeleteId(call)?.let {
            context.getString(R.string.mind_panel_tool_note_delete, it)
        }
        null -> null
    }

    /** The question of open_url, flashlight and set_volume (T51d); null for any other tool or arguments that are not valid. */
    private fun deviceApprovalText(call: QuickAskCall): String? = when (PanelDeviceText.kind(call.name)) {
        DeviceTool.OpenUrl -> PanelDeviceText.urls(call)?.let {
            context.getString(if (it.size == 1) R.string.mind_panel_approve_url else R.string.mind_panel_approve_urls)
        }
        DeviceTool.Flashlight -> PanelDeviceText.torch(call)?.let {
            context.getString(
                if (it) R.string.mind_panel_approve_flashlight_on else R.string.mind_panel_approve_flashlight_off,
            )
        }
        DeviceTool.Volume -> PanelDeviceText.volume(call)?.let { volumeText(it, true) }
        DeviceTool.LaunchApp -> PanelDeviceText.appName(call)?.let {
            context.getString(R.string.mind_panel_approve_launch, it)
        }
        DeviceTool.DoNotDisturb -> PanelDeviceText.dndMode(call)?.let { context.getString(dndRes(it, true)) }
        DeviceTool.Media -> PanelDeviceText.mediaAction(call)?.let { context.getString(mediaRes(it, true)) }
        DeviceTool.OpenSettings -> PanelDeviceText.settingsScreen(call)?.let {
            context.getString(
                if (it == MindSettingsPlans.WIFI) R.string.mind_panel_approve_settings_wifi else R.string.mind_panel_approve_settings_bluetooth,
            )
        }
        DeviceTool.WhereAmI -> context.getString(R.string.mind_panel_approve_where)
        DeviceTool.Places -> PanelDeviceText.placeQuery(call)?.let {
            context.getString(R.string.mind_panel_approve_places, it)
        }
        // Mind: share (T54d).
        DeviceTool.Share -> PanelDeviceText.shareText(call)?.let { context.getString(R.string.mind_panel_approve_share) }
        // Mind: reminders and notes (T53f); the list tools ask nothing, so they give null.
        DeviceTool.SetReminder -> PanelDeviceText.reminderWhen(call)?.let {
            context.getString(R.string.mind_panel_approve_reminder_set, it)
        }
        DeviceTool.CancelReminder -> PanelDeviceText.reminderCancelId(call)?.let {
            context.getString(R.string.mind_panel_approve_reminder_cancel, it)
        }
        DeviceTool.RememberNote -> PanelDeviceText.noteText(call)?.let {
            context.getString(R.string.mind_panel_approve_note_save)
        }
        DeviceTool.DeleteNote -> PanelDeviceText.noteDeleteId(call)?.let {
            context.getString(R.string.mind_panel_approve_note_delete, it)
        }
        DeviceTool.ListReminders, DeviceTool.ListNotes -> null
        // Mind: app usage and file search (T56f2); app_usage only reads and asks nothing, so it gives null.
        DeviceTool.AppUsage -> null
        DeviceTool.FindFile -> PanelDeviceText.fileQuery(call)?.let {
            context.getString(R.string.mind_panel_approve_file_find)
        }
        // Mind: brightness, theme, clipboard (T56e2).
        DeviceTool.SetBrightness -> PanelDeviceText.brightness(call)?.let { plan ->
            val level = plan.level
            if (level == null) {
                context.getString(R.string.mind_panel_approve_brightness_auto)
            } else {
                context.getString(R.string.mind_panel_approve_brightness, level)
            }
        }
        DeviceTool.SetTheme -> PanelDeviceText.themeDark(call)?.let {
            context.getString(if (it) R.string.mind_panel_approve_theme_dark else R.string.mind_panel_approve_theme_light)
        }
        DeviceTool.ClipboardRead -> context.getString(R.string.mind_panel_approve_clipboard_read)
        DeviceTool.ClipboardWrite -> PanelDeviceText.clipboardWriteText(call)?.let {
            context.getString(R.string.mind_panel_approve_clipboard_write)
        }
        null -> null
    }

    /** The string of a Do Not Disturb [mode]: the step line ([ask] false) or the question ([ask] true). */
    private fun dndRes(mode: String, ask: Boolean): Int = when (mode) {
        MindAppPlans.MODE_OFF -> if (ask) R.string.mind_panel_approve_dnd_off else R.string.mind_panel_tool_dnd_off
        MindAppPlans.MODE_PRIORITY ->
            if (ask) R.string.mind_panel_approve_dnd_priority else R.string.mind_panel_tool_dnd_priority
        MindAppPlans.MODE_ALARMS ->
            if (ask) R.string.mind_panel_approve_dnd_alarms else R.string.mind_panel_tool_dnd_alarms
        else -> if (ask) R.string.mind_panel_approve_dnd_silence else R.string.mind_panel_tool_dnd_silence
    }

    /** The string of a music [action]: the step line ([ask] false) or the question ([ask] true). */
    private fun mediaRes(action: String, ask: Boolean): Int = when (action) {
        MindMediaPlans.PLAY -> if (ask) R.string.mind_panel_approve_media_play else R.string.mind_panel_tool_media_play
        MindMediaPlans.PAUSE ->
            if (ask) R.string.mind_panel_approve_media_pause else R.string.mind_panel_tool_media_pause
        MindMediaPlans.NEXT -> if (ask) R.string.mind_panel_approve_media_next else R.string.mind_panel_tool_media_next
        else -> if (ask) R.string.mind_panel_approve_media_previous else R.string.mind_panel_tool_media_previous
    }

    /** The step line ([ask] false) or the question ([ask] true) of a volume change. */
    private fun volumeText(plan: DevicePlan.Volume, ask: Boolean): String {
        val stream = context.getString(
            when (plan.stream) {
                MindDevicePlans.STREAM_RING -> R.string.mind_panel_stream_ring
                MindDevicePlans.STREAM_ALARM -> R.string.mind_panel_stream_alarm
                else -> R.string.mind_panel_stream_media
            },
        )
        val res = when {
            plan.level != null -> if (ask) R.string.mind_panel_approve_volume_level else R.string.mind_panel_tool_volume_level
            plan.direction == MindDevicePlans.UP ->
                if (ask) R.string.mind_panel_approve_volume_up else R.string.mind_panel_tool_volume_up
            else -> if (ask) R.string.mind_panel_approve_volume_down else R.string.mind_panel_tool_volume_down
        }
        return context.getString(res, stream, plan.level ?: 0)
    }

    /** The step line of a message tool; null for any other tool. */
    private fun messageToolText(call: QuickAskCall): String? = when (PanelMessageText.kind(call.name)) {
        MessageTool.Read -> context.getString(R.string.mind_panel_tool_read_messages)
        MessageTool.Reply -> context.getString(R.string.mind_panel_tool_reply)
        MessageTool.Access -> context.getString(R.string.mind_panel_tool_messages_access)
        null -> null
    }

    /** The question of a message tool request; null for any other tool (`read_messages` never asks). */
    private fun messageApprovalText(call: QuickAskCall): String? = when (PanelMessageText.kind(call.name)) {
        MessageTool.Reply -> context.getString(R.string.mind_panel_approve_reply)
        MessageTool.Access -> context.getString(R.string.mind_panel_approve_messages_access)
        MessageTool.Read, null -> null
    }

    /**
     * Chat, app, way and text of a `reply_message` request; null for any other call. The notifications are read once
     * per request. Nothing here is logged.
     */
    private fun replyDetail(call: QuickAskCall): String? {
        if (PanelMessageText.kind(call.name) != MessageTool.Reply) return null
        if (call != cardCall) {
            val notes = if (MindNotes.isAllowed(context) && MindNotes.isConnected()) MindNotes.messages(context) else emptyList()
            val card = PanelMessageText.card(call, notes)
            cardText = if (card == null) "" else PanelMessageText.lines(card, appLabel(card.app), wayLabel(card.way))
            cardCall = call
        }
        return cardText
    }

    private fun appLabel(app: MessageApp?): String? = when (app) {
        MessageApp.Sms -> context.getString(R.string.mind_panel_app_sms)
        MessageApp.Telegram -> context.getString(R.string.mind_panel_app_telegram)
        MessageApp.WhatsApp -> context.getString(R.string.mind_panel_app_whatsapp)
        MessageApp.MissedCall -> context.getString(R.string.mind_panel_app_missed_call)
        MessageApp.Other -> context.getString(R.string.mind_panel_app_other)
        null -> null
    }

    private fun wayLabel(way: ReplyWay): String? = when (way) {
        ReplyWay.Now -> context.getString(R.string.mind_panel_way_now)
        ReplyWay.Opens -> context.getString(R.string.mind_panel_way_opens)
        ReplyWay.Unknown -> null
    }

    private fun durationText(seconds: Int): String = MindToolPlans.duration(
        seconds,
        context.getString(R.string.mind_unit_hour),
        context.getString(R.string.mind_unit_minute),
        context.getString(R.string.mind_unit_second),
    )

    private fun sourceView(source: QuickAskSource, p: BodyColors): TextView = TextView(context).apply {
        text = PanelAnswerLogic.sourceLabel(source.title, source.url)
        textSize = 14f
        minHeight = dp(48)
        gravity = Gravity.CENTER_VERTICAL
        setTextColor(p.accent)
        setOnClickListener { openSource(source.url) }
    }

    /** Opens a web address in the browser. Other schemes are ignored. */
    private fun openSource(url: String) {
        if (!PanelAnswerLogic.isOpenable(url)) return
        try {
            context.startActivity(
                Intent(Intent.ACTION_VIEW, Uri.parse(url.trim())).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            )
        } catch (e: ActivityNotFoundException) {
            // No browser: nothing to open.
        }
    }

    private fun messageRes(kind: BodyMessage): Int = when (kind) {
        BodyMessage.None -> 0
        BodyMessage.Recognizing -> R.string.mind_panel_recognizing
        BodyMessage.NoticeLimit -> R.string.mind_panel_notice_limit
        BodyMessage.NoticeNothingHeard -> R.string.mind_panel_notice_nothing_heard
        BodyMessage.Waiting -> R.string.mind_panel_waiting
        BodyMessage.Locked -> R.string.mind_panel_locked_body
        BodyMessage.NeedsMic -> R.string.mind_panel_needs_mic_body
        BodyMessage.NeedsModel -> R.string.mind_panel_needs_model_body
        BodyMessage.ErrorLoad -> R.string.mind_panel_error_load
        BodyMessage.ErrorRecognition -> R.string.mind_panel_error_recognition
        BodyMessage.ErrorGeneric -> R.string.mind_panel_error_generic
        BodyMessage.ErrorNoModel -> R.string.mind_panel_error_no_model
        BodyMessage.ErrorNotReady -> R.string.mind_panel_error_not_ready
        BodyMessage.ErrorNotSent -> R.string.mind_panel_error_not_sent
        BodyMessage.ErrorChat -> R.string.mind_panel_error_chat
        BodyMessage.ErrorInternal -> R.string.mind_panel_error_internal
        BodyMessage.ErrorServerDown -> R.string.mind_panel_error_server_down // Mind (T63c)
        BodyMessage.ErrorMicBusy -> R.string.mind_panel_error_mic_busy
        BodyMessage.ErrorMicSilenced -> R.string.mind_panel_error_mic_silenced
        BodyMessage.DownloadRunning -> R.string.mind_panel_download_running
        BodyMessage.DownloadWaiting -> R.string.mind_panel_download_waiting
        BodyMessage.DownloadInstalling -> R.string.mind_panel_download_installing
        BodyMessage.DownloadFailed -> R.string.mind_panel_download_failed
        BodyMessage.DownloadNoStorage -> R.string.mind_panel_download_no_storage
    }

    private fun isError(kind: BodyMessage): Boolean =
        PanelBodyLogic.isError(kind)

    private fun show(view: View, visible: Boolean) {
        view.visibility = if (visible) View.VISIBLE else View.GONE
    }

    private fun wide(bottom: Int, height: Int = WRAP_CONTENT): LinearLayout.LayoutParams =
        LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, height).apply { bottomMargin = bottom }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    private companion object {
        const val STILL_SCALE = 0.5f
    }
}

package dev.ustno.mind.panel

import android.content.Context
import android.graphics.drawable.GradientDrawable
import android.text.TextUtils
import android.view.View
import android.widget.Button
import android.widget.LinearLayout
import pro.momin.localmind.R

/** Which buttons of the action row are shown. No Android classes, so unit tests can run it. */
data class ActionRowPlan(val copy: Boolean, val speak: Boolean, val newDialog: Boolean) {
    val any: Boolean get() = copy || speak || newDialog
}

object PanelActionLogic {
    /** Copy and read-aloud follow the answer; "New dialog" follows [PanelLayout.newDialogVisible]. */
    fun rowFor(phase: Phase, hasAnswer: Boolean, hasHistory: Boolean): ActionRowPlan {
        val answer = PanelBodyLogic.planFor(phase, "", hasAnswer).copyAnswer
        return ActionRowPlan(answer, answer, PanelLayout.newDialogVisible(phase, hasHistory))
    }
}

/**
 * Mind (T46c): one pinned row of small action buttons (copy, read aloud, new dialog) between the body and the
 * bottom buttons. It stays on screen while a long answer scrolls. Call [render] on every state change.
 */
class PanelActionRow(context: Context, private val send: (PanelEvent) -> Unit) : LinearLayout(context) {
    private val copyButton = smallButton().apply {
        accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_POLITE
        setOnClickListener { send(PanelEvent.CopyAnswer) }
    }
    private val speakButton = smallButton().apply { setOnClickListener { send(PanelEvent.Speak) } }
    private val newDialogButton = smallButton().apply {
        setText(R.string.mind_panel_new_dialog)
        setOnClickListener { send(PanelEvent.NewDialog) }
    }

    init {
        orientation = HORIZONTAL
        setPadding(dp(10), dp(4), dp(10), dp(4))
        for (item in listOf(copyButton, speakButton, newDialogButton)) {
            addView(
                item,
                LayoutParams(0, dp(44), 1f).apply {
                    marginStart = dp(4)
                    marginEnd = dp(4)
                },
            )
        }
        visibility = View.GONE
    }

    fun render(state: PanelState, p: BodyColors) {
        val plan = PanelActionLogic.rowFor(state.phase, state.answer.isNotBlank(), state.history.isNotEmpty())
        visibility = if (plan.any) View.VISIBLE else View.GONE
        copyButton.visibility = if (plan.copy) View.VISIBLE else View.GONE
        speakButton.visibility = if (plan.speak) View.VISIBLE else View.GONE
        newDialogButton.visibility = if (plan.newDialog) View.VISIBLE else View.GONE

        copyButton.setText(if (state.copied) R.string.mind_panel_copied else R.string.mind_panel_copy)
        paint(copyButton, p.card, p.text)
        // Mind (T39): read aloud is a switch; the row shows it: filled with the accent while the mode is on.
        speakButton.setText(if (state.speakMode) R.string.mind_panel_speak_on else R.string.mind_panel_speak)
        speakButton.contentDescription = context.getString(
            if (state.speakMode) R.string.mind_panel_speak_off else R.string.mind_panel_speak,
        )
        paint(speakButton, if (state.speakMode) p.accent else p.card, if (state.speakMode) p.accentInk else p.text)
        paint(newDialogButton, p.card, p.text)
    }

    private fun paint(button: Button, fill: Int, ink: Int) {
        button.setTextColor(ink)
        button.background = GradientDrawable().apply {
            setColor(fill)
            cornerRadius = dp(22).toFloat()
        }
    }

    private fun smallButton(): Button = Button(context).apply {
        setAllCaps(false)
        textSize = 13f
        minHeight = 0
        minimumHeight = 0
        minWidth = 0
        minimumWidth = 0
        maxLines = 1
        ellipsize = TextUtils.TruncateAt.END
        setPadding(dp(6), 0, dp(6), 0)
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()
}

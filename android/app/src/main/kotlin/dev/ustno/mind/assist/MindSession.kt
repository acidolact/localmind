package dev.ustno.mind.assist

import android.content.Context
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.service.voice.VoiceInteractionSession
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

    private fun dp(value: Int): Int =
        (value * context.resources.displayMetrics.density).toInt()
}

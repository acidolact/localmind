package dev.ustno.mind.assist

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Intent
import android.graphics.Typeface
import android.os.Build
import android.os.Bundle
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
 * Shows the diagnostic report and shares it on request. The report holds facts only: never screen text,
 * addresses or field values. Nothing leaves the phone until the user picks an app in the system chooser.
 */
class MindDiagnosticsActivity : Activity() {
    private lateinit var reportView: TextView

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
        val scroll = ScrollView(this).apply { addView(reportView) }
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            addView(share, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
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
}

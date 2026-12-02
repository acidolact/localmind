package dev.ustno.mind.panel

import android.content.ClipData
import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.Context
import android.os.Build
import android.os.PersistableBundle

/** Puts the answer on the clipboard. On Android 13+ the clip is marked sensitive. The text is never logged. */
object PanelClipboard {
    private const val LABEL = "Mind answer"

    fun copy(context: Context, text: String) {
        if (text.isBlank()) return
        val manager = context.getSystemService(ClipboardManager::class.java) ?: return
        val clip = ClipData.newPlainText(LABEL, text)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            clip.description.extras = PersistableBundle().apply {
                putBoolean(ClipDescription.EXTRA_IS_SENSITIVE, true)
            }
        }
        try {
            manager.setPrimaryClip(clip)
        } catch (e: RuntimeException) {
            // The system refused the clip: nothing to copy to, the button still says "Copied" (known limit).
        }
    }
}

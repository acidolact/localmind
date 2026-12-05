package dev.ustno.mind.panel

import android.Manifest
import android.app.Activity
import android.content.pm.PackageManager
import android.os.Bundle
import dev.ustno.mind.assist.MindAssistantService

/**
 * A see-through screen that asks for the contacts (T30). The panel window cannot ask for a permission itself.
 * Whatever the answer, the screen closes; when it was opened from the panel ([EXTRA_PANEL]) the panel comes back.
 * The person then repeats the request. No data is read, stored or logged here.
 */
class MindContactsActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (checkSelfPermission(Manifest.permission.READ_CONTACTS) == PackageManager.PERMISSION_GRANTED) {
            finishAndShowPanel()
            return
        }
        // After a rotation the system still holds the open question and delivers its answer here.
        if (savedInstanceState == null) {
            requestPermissions(arrayOf(Manifest.permission.READ_CONTACTS), REQUEST_CONTACTS)
        }
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode != REQUEST_CONTACTS) return
        finishAndShowPanel()
    }

    private fun finishAndShowPanel() {
        if (intent.getBooleanExtra(EXTRA_PANEL, false)) MindAssistantService.showPanel()
        finish()
    }

    companion object {
        /** Boolean extra: the screen was opened from the assistant panel, which must be shown again. */
        const val EXTRA_PANEL = "dev.ustno.mind.extra.PANEL"
        private const val REQUEST_CONTACTS = 1
    }
}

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
        if (requestedPermissions().any { checkSelfPermission(it) == PackageManager.PERMISSION_GRANTED }) {
            finishAndShowPanel()
            return
        }
        // After a rotation the system still holds the open question and delivers its answer here.
        if (savedInstanceState == null) {
            requestPermissions(requestedPermissions(), REQUEST_CONTACTS)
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

    /** Mind (T32h): the SMS permission when [EXTRA_PERMISSION] asks for it; the contacts otherwise. */
    private fun requestedPermission(): String =
        if (intent.getStringExtra(EXTRA_PERMISSION) == Manifest.permission.READ_SMS) {
            Manifest.permission.READ_SMS
        } else {
            Manifest.permission.READ_CONTACTS
        }

    /** Mind (T34g1): the location asks for the fine and the coarse permission together; the others ask for one. */
    private fun requestedPermissions(): Array<String> =
        if (intent.getStringExtra(EXTRA_PERMISSION) == Manifest.permission.ACCESS_FINE_LOCATION) {
            arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)
        } else if (intent.getStringExtra(EXTRA_PERMISSION) == Manifest.permission.POST_NOTIFICATIONS) {
            // Mind (T53g): the notification permission for reminders.
            arrayOf(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            arrayOf(requestedPermission())
        }

    private fun finishAndShowPanel() {
        if (intent.getBooleanExtra(EXTRA_PANEL, false)) MindAssistantService.showPanel()
        finish()
    }

    companion object {
        /** Boolean extra: the screen was opened from the assistant panel, which must be shown again. */
        const val EXTRA_PANEL = "dev.ustno.mind.extra.PANEL"
        /** String extra: the permission to ask, `android.permission.READ_SMS`; absent: the contacts. */
        const val EXTRA_PERMISSION = "dev.ustno.mind.extra.PERMISSION"
        private const val REQUEST_CONTACTS = 1
    }
}

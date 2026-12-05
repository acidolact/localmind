package dev.ustno.mind.tools

import android.Manifest
import android.app.Activity
import android.os.Bundle
import dev.ustno.mind.assist.MindAssistantService

/**
 * A see-through screen that asks for the calendar permission and shows the panel again. The panel window cannot ask
 * for a permission itself. Whatever the answer, the panel comes back and the person asks again. No data is read,
 * stored or logged here.
 */
class MindCalendarAccessActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (checkSelfPermission(Manifest.permission.READ_CALENDAR) == android.content.pm.PackageManager.PERMISSION_GRANTED) {
            finishAndShowPanel()
            return
        }
        // After a rotation the system still holds the open question and delivers its answer here.
        if (savedInstanceState == null) {
            requestPermissions(arrayOf(Manifest.permission.READ_CALENDAR), REQUEST_CALENDAR)
        }
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray,
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode != REQUEST_CALENDAR) return
        finishAndShowPanel()
    }

    private fun finishAndShowPanel() {
        MindAssistantService.showPanel()
        finish()
    }

    private companion object {
        const val REQUEST_CALENDAR = 1
    }
}

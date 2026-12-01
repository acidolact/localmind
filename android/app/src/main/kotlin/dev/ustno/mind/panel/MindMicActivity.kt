package dev.ustno.mind.panel

import android.Manifest
import android.app.Activity
import android.content.pm.PackageManager
import android.os.Bundle
import dev.ustno.mind.assist.MindAssistantService

/**
 * A see-through screen that asks for the microphone and shows the panel again. The panel window cannot ask for
 * a permission itself. Whatever the answer, the panel comes back: it reads the permission again and shows
 * either the recording or the "Allow microphone" button. No data is read, stored or logged here.
 */
class MindMicActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
            finishAndShowPanel()
            return
        }
        // After a rotation the system still holds the open question and delivers its answer here.
        if (savedInstanceState == null) {
            requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO), REQUEST_MIC)
        }
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode != REQUEST_MIC) return
        finishAndShowPanel()
    }

    private fun finishAndShowPanel() {
        MindAssistantService.showPanel()
        finish()
    }

    private companion object {
        const val REQUEST_MIC = 1
    }
}

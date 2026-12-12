package dev.ustno.mind.assist

import android.Manifest
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.net.Uri
import dev.ustno.mind.tools.IntentSpec

/**
 * The self-checks of the group "intents and permissions" (T62b). Dry run only: it asks the system whether an app
 * could handle an intent (`resolveActivity`) and whether a permission is held. Nothing is started, changed or sent.
 * The caller adds the list to the registry: `mindSelfChecks(mindIntentChecks(context))`.
 */
fun mindIntentChecks(app: Context): List<MindCheck> {
    val pm = app.packageManager

    fun handled(spec: IntentSpec): Boolean {
        val intent = Intent(spec.action)
        val data = spec.data
        val type = spec.type
        if (data != null && type != null) {
            intent.setDataAndType(Uri.parse(data), type)
        } else if (data != null) {
            intent.data = Uri.parse(data)
        } else if (type != null) {
            intent.type = type
        }
        return pm.resolveActivity(intent, 0) != null
    }

    fun granted(permission: String): Boolean =
        app.checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED

    fun intentCheck(id: String, what: String, spec: IntentSpec) =
        MindCheck(id) { mindMissingResult(id, listOf(what to handled(spec))) }

    fun permissionCheck(id: String, permission: String) =
        MindCheck(id) { mindMissingResult(id, listOf(permission.substringAfterLast('.') to granted(permission))) }

    fun hasAudio(): Boolean = app.getSystemService(AudioManager::class.java) != null

    return listOf(
        intentCheck("set_alarm", "alarm app", MindIntentProbes.ALARM),
        intentCheck("set_timer", "timer app", MindIntentProbes.TIMER),
        intentCheck("show_alarms", "alarm list", MindIntentProbes.SHOW_ALARMS),
        MindCheck("open_map") {
            mindAnyResult(
                "open_map",
                listOf(
                    "yandex" to handled(MindIntentProbes.YANDEX_MAP),
                    "2gis" to handled(MindIntentProbes.DGIS_MAP),
                    "geo" to handled(MindIntentProbes.GEO_MAP),
                )
            )
        },
        permissionCheck("calendar_events", Manifest.permission.READ_CALENDAR),
        intentCheck("calendar_new_event", "calendar app", MindIntentProbes.NEW_EVENT),
        permissionCheck("find_contact", Manifest.permission.READ_CONTACTS),
        intentCheck("dial", "dialer", MindIntentProbes.DIAL),
        permissionCheck("read_sms", Manifest.permission.READ_SMS),
        MindCheck("media_control") { mindMissingResult("media_control", listOf("audio service" to hasAudio())) },
        MindCheck("set_volume") { mindMissingResult("set_volume", listOf("audio service" to hasAudio())) },
        MindCheck("flashlight") {
            val manager = app.getSystemService(CameraManager::class.java)
            val hasTorch = manager != null && manager.cameraIdList.any { id ->
                val characteristics = manager.getCameraCharacteristics(id)
                characteristics.get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true &&
                    characteristics.get(CameraCharacteristics.LENS_FACING) == CameraCharacteristics.LENS_FACING_BACK
            }
            mindMissingResult("flashlight", listOf("back flash" to hasTorch))
        },
        MindCheck("do_not_disturb") {
            val manager = app.getSystemService(NotificationManager::class.java)
            mindMissingResult(
                "do_not_disturb",
                listOf("policy access" to (manager?.isNotificationPolicyAccessGranted == true))
            )
        },
        intentCheck("open_settings_wifi", "wifi screen", MindIntentProbes.WIFI_SETTINGS),
        intentCheck("open_settings_bluetooth", "bluetooth screen", MindIntentProbes.BLUETOOTH_SETTINGS),
        intentCheck("open_url", "browser", MindIntentProbes.OPEN_URL),
        intentCheck("share", "share target", MindIntentProbes.SHARE),
    )
}

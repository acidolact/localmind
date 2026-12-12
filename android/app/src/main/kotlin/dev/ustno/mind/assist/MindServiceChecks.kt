package dev.ustno.mind.assist

import android.Manifest
import android.app.AlarmManager
import android.app.role.RoleManager
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import dev.ustno.mind.messages.MindNotes
import dev.ustno.mind.tools.MindNotePrefs

/**
 * The self-checks of the group "Mind services" (T62c). Dry run only: it reads the state of permissions, access
 * switches and private settings. It asks for nothing, starts nothing, changes nothing and sends nothing.
 * The caller adds the list to the registry: `mindSelfChecks(mindServiceChecks(context))`.
 */
fun mindServiceChecks(app: Context): List<MindCheck> {
    fun granted(permission: String): Boolean =
        app.checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED

    fun messagesCheck(id: String) = MindCheck(id) {
        val allowed = MindNotes.isAllowed(app)
        mindMissingResult(id, mindMessagesParts(allowed, if (allowed) MindNotes.isConnected() else false))
    }

    fun assistantHeld(): Boolean {
        val roleHeld = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val manager = app.getSystemService(RoleManager::class.java)
            manager != null && manager.isRoleHeld(RoleManager.ROLE_ASSISTANT)
        } else {
            false
        }
        val setting = Settings.Secure.getString(app.contentResolver, MindServiceProbes.ASSISTANT_SETTING)
        return roleHeld || mindAssistantSettingHeld(setting, app.packageName)
    }

    return listOf(
        messagesCheck("read_messages"),
        messagesCheck("reply_message"),
        MindCheck("set_reminder") {
            val manager = app.getSystemService(AlarmManager::class.java)
            val notifications = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
                granted(Manifest.permission.POST_NOTIFICATIONS)
            val exact = manager != null &&
                (Build.VERSION.SDK_INT < Build.VERSION_CODES.S || manager.canScheduleExactAlarms())
            mindMissingResult(
                "set_reminder",
                listOf("alarm service" to (manager != null), "notifications" to notifications, "exact alarms" to exact)
            )
        },
        MindCheck("remember_note") { mindNotesResult("remember_note", MindNotePrefs.load(app).size) },
        MindCheck("find_file") {
            val raw = app.getSharedPreferences(MindServiceProbes.FILES_PREFS, Context.MODE_PRIVATE)
                .getString(MindServiceProbes.FILES_KEY_TREE, null)
            val tree = raw?.let { Uri.parse(it) }
            val allowed = tree != null &&
                app.contentResolver.persistedUriPermissions.any { it.uri == tree && it.isReadPermission }
            mindMissingResult("find_file", mindFolderParts(tree != null, allowed))
        },
        MindCheck("where_am_i") {
            mindAnyResult(
                "where_am_i",
                listOf(
                    "FINE_LOCATION" to granted(Manifest.permission.ACCESS_FINE_LOCATION),
                    "COARSE_LOCATION" to granted(Manifest.permission.ACCESS_COARSE_LOCATION),
                )
            )
        },
        MindCheck("set_brightness") {
            mindMissingResult("set_brightness", listOf("write settings" to Settings.System.canWrite(app)))
        },
        MindCheck("screen_text") {
            mindMissingResult("screen_text", listOf("assistant role" to assistantHeld()))
        },
        MindCheck("screen_shot") {
            val consent = app.getSharedPreferences(MindServiceProbes.PANEL_PREFS, Context.MODE_PRIVATE)
                .getBoolean(MindServiceProbes.PANEL_KEY_SHOT_CONSENT, false)
            mindMissingResult("screen_shot", listOf("assistant role" to assistantHeld(), "shot consent" to consent))
        },
    )
}

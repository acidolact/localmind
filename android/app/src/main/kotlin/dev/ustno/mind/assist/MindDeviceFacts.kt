package dev.ustno.mind.assist

import android.app.role.RoleManager
import android.content.Context
import android.os.Build
import android.provider.Settings

private val SETTING_VALUE = Regex("[A-Za-z0-9_.\$/:,-]{1,200}")

/** A system setting value: only component-name-like text is shown, anything else as its length. */
fun mindSettingValue(value: String?): String = when {
    value == null -> "null"
    SETTING_VALUE.matches(value) -> value
    else -> "text(len=${value.length})"
}

private fun secure(context: Context, name: String): String =
    runCatching { mindSettingValue(Settings.Secure.getString(context.contentResolver, name)) }
        .getOrElse { "unreadable(${it.javaClass.simpleName})" }

private fun oneUiPlatform(): String =
    runCatching { Build.VERSION::class.java.getField("SEM_PLATFORM_INT").getInt(null).toString() }
        .getOrElse { "none" }

private fun assistantRole(context: Context): String {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return "n/a"
    return runCatching {
        val manager = context.getSystemService(RoleManager::class.java)
        "available=${manager.isRoleAvailable(RoleManager.ROLE_ASSISTANT)} " +
            "held=${manager.isRoleHeld(RoleManager.ROLE_ASSISTANT)}"
    }.getOrElse { "unreadable(${it.javaClass.simpleName})" }
}

/** Facts about the phone for the top of the report. No personal data. */
fun mindDeviceHeader(context: Context): List<String> = listOf(
    "device ${Build.MANUFACTURER} ${Build.MODEL}",
    "Android ${Build.VERSION.RELEASE} API ${Build.VERSION.SDK_INT} oneUiSemPlatformInt=${oneUiPlatform()}",
    "role assistant ${assistantRole(context)}",
    "settings assistant=${secure(context, "assistant")} " +
        "voice_interaction_service=${secure(context, "voice_interaction_service")} " +
        "voice_recognition_service=${secure(context, "voice_recognition_service")}"
)

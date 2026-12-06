package dev.ustno.mind.panel

import dev.ustno.mind.tools.AppPlan
import dev.ustno.mind.tools.DevicePlan
import dev.ustno.mind.tools.MediaPlan
import dev.ustno.mind.tools.MindAppPlans
import dev.ustno.mind.tools.MindDevicePlans
import dev.ustno.mind.tools.MindMediaPlans
import dev.ustno.mind.tools.MindSettingsPlans
import dev.ustno.mind.tools.MindUrlPlans
import dev.ustno.mind.tools.SettingsPlan
import dev.ustno.mind.tools.UrlPlan

/**
 * The device tools the panel words itself for (T51d, T34a2, T34d, T34h): links, flashlight, volume, apps, DND, music,
 * settings screens, where am I.
 */
enum class DeviceTool { OpenUrl, Flashlight, Volume, LaunchApp, DoNotDisturb, Media, OpenSettings, WhereAmI }

/**
 * Pure helpers for the wording of the steps and requests of `open_url`, `flashlight` and `set_volume`, no Android
 * classes. The arguments are checked by the same plans that run the tools, so the panel never words a call the tool
 * would refuse. Addresses are shown to the person and never logged.
 */
object PanelDeviceText {
    fun kind(name: String): DeviceTool? = when (name) {
        MindUrlPlans.OPEN_URL -> DeviceTool.OpenUrl
        MindDevicePlans.FLASHLIGHT -> DeviceTool.Flashlight
        MindDevicePlans.SET_VOLUME -> DeviceTool.Volume
        MindAppPlans.LAUNCH_APP -> DeviceTool.LaunchApp
        MindAppPlans.DO_NOT_DISTURB -> DeviceTool.DoNotDisturb
        MindMediaPlans.MEDIA_CONTROL -> DeviceTool.Media
        MindSettingsPlans.OPEN_SETTINGS -> DeviceTool.OpenSettings
        WHERE_AM_I -> DeviceTool.WhereAmI
        else -> null
    }

    /** The addresses of an `open_url` call in their order; null when the arguments are not valid. */
    fun urls(call: QuickAskCall): List<String>? = (MindUrlPlans.plan(call.name, call.args) as? UrlPlan.Open)?.urls

    /** True to turn the flashlight on, false to turn it off; null when the call does not say. */
    fun torch(call: QuickAskCall): Boolean? = (MindDevicePlans.plan(call.name, call.args) as? DevicePlan.Torch)?.on

    /** The volume change of a `set_volume` call; null when the arguments are not valid. */
    fun volume(call: QuickAskCall): DevicePlan.Volume? =
        MindDevicePlans.plan(call.name, call.args) as? DevicePlan.Volume

    /** The app name of a `launch_app` call; null when the arguments are not valid. */
    fun appName(call: QuickAskCall): String? = (MindAppPlans.plan(call.name, call.args) as? AppPlan.Launch)?.name

    /** The mode of a `do_not_disturb` call (`MindAppPlans.MODE_*`); null when the arguments are not valid. */
    fun dndMode(call: QuickAskCall): String? = (MindAppPlans.plan(call.name, call.args) as? AppPlan.Dnd)?.mode

    /** The action of a `media_control` call (`MindMediaPlans.PLAY|PAUSE|NEXT|PREVIOUS`); null when not valid. */
    fun mediaAction(call: QuickAskCall): String? =
        (MindMediaPlans.plan(call.name, call.args) as? MediaPlan.Key)?.action

    /** The tool name of `where_am_i` (T34g1, `MindLocationPlans.WHERE_AM_I`); the panel does not import that file. */
    const val WHERE_AM_I = "where_am_i"

    /** The screen of an `open_settings` call: `MindSettingsPlans.WIFI` or `BLUETOOTH`; null when not valid. */
    fun settingsScreen(call: QuickAskCall): String? =
        (MindSettingsPlans.plan(call.name, call.args) as? SettingsPlan.Open)?.screen

    /** The second line of an `open_url` request: every address on its own line; null for any other call. */
    fun detail(call: QuickAskCall): String? =
        if (kind(call.name) == DeviceTool.OpenUrl) urls(call)?.joinToString("\n") else null
}

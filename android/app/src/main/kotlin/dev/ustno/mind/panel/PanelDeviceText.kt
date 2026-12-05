package dev.ustno.mind.panel

import dev.ustno.mind.tools.DevicePlan
import dev.ustno.mind.tools.MindDevicePlans
import dev.ustno.mind.tools.MindUrlPlans
import dev.ustno.mind.tools.UrlPlan

/** The device tools the panel words itself for (T51d, T34a2): open links, flashlight, volume. */
enum class DeviceTool { OpenUrl, Flashlight, Volume }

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
        else -> null
    }

    /** The addresses of an `open_url` call in their order; null when the arguments are not valid. */
    fun urls(call: QuickAskCall): List<String>? = (MindUrlPlans.plan(call.name, call.args) as? UrlPlan.Open)?.urls

    /** True to turn the flashlight on, false to turn it off; null when the call does not say. */
    fun torch(call: QuickAskCall): Boolean? = (MindDevicePlans.plan(call.name, call.args) as? DevicePlan.Torch)?.on

    /** The volume change of a `set_volume` call; null when the arguments are not valid. */
    fun volume(call: QuickAskCall): DevicePlan.Volume? =
        MindDevicePlans.plan(call.name, call.args) as? DevicePlan.Volume

    /** The second line of an `open_url` request: every address on its own line; null for any other call. */
    fun detail(call: QuickAskCall): String? =
        if (kind(call.name) == DeviceTool.OpenUrl) urls(call)?.joinToString("\n") else null
}

package dev.ustno.mind.tools

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.provider.Settings
import dev.ustno.mind.assist.MindReport
import java.util.Locale

/** What a call of `open_settings` turns into. */
sealed interface SettingsPlan {
    /** Open the settings screen [screen]: `wifi` or `bluetooth`. */
    data class Open(val screen: String) : SettingsPlan

    /** The arguments are wrong; [text] tells the model what to fix. */
    data class Invalid(val text: String) : SettingsPlan
}

/**
 * Pure logic of the tool `open_settings` (T34f): the argument check and the texts. No Android classes. The texts go
 * to the model, so they are English.
 */
object MindSettingsPlans {
    const val OPEN_SETTINGS = "open_settings"

    const val WIFI = "wifi"
    const val BLUETOOTH = "bluetooth"

    private val SCREENS = setOf(WIFI, BLUETOOTH)

    fun handles(tool: String): Boolean = tool == OPEN_SETTINGS

    fun plan(tool: String, args: Map<*, *>?): SettingsPlan {
        if (tool != OPEN_SETTINGS) return SettingsPlan.Invalid("Unknown tool: $tool")
        val screen = (args?.get("screen") as? String)?.trim()?.lowercase(Locale.ROOT).orEmpty()
        if (screen !in SCREENS) {
            return SettingsPlan.Invalid("screen must be wifi or bluetooth. Ask the user which settings to open.")
        }
        return SettingsPlan.Open(screen)
    }

    /** The reply text after the screen [screen] was opened. */
    fun openedText(screen: String): String {
        val name = if (screen == WIFI) "Wi-Fi" else "Bluetooth"
        return "Opened the $name settings screen. Since Android 10 an app cannot switch $name on or off itself: " +
            "tell the user to use the switch on that screen."
    }
}

/**
 * Runs the tool `open_settings` for [MindAndroidTools] (T34f). It only opens the system settings screen, so no
 * permission is needed. The person has already said yes in the panel. The reply is the same map as in
 * [MindAndroidTools.execute]: `ok`, `text`, `code`. The report gets the tool name and the outcome only.
 */
object MindSettingsTools {
    private const val NO_SCREEN = "This phone has no such settings screen. Tell the user."
    private const val REFUSED = "The phone refused to open the settings screen. Tell the user."

    private enum class Started { Yes, NoApp, Failed }

    fun run(app: Context, tool: String, args: Map<*, *>?): Map<String, Any?> {
        val reply = when (val plan = MindSettingsPlans.plan(tool, args)) {
            is SettingsPlan.Invalid -> answer(false, plan.text, "bad_args")
            is SettingsPlan.Open -> open(app, plan.screen)
        }
        MindReport.add("tool $tool ok=${reply["ok"]} code=${reply["code"]}")
        return reply
    }

    private fun answer(ok: Boolean, text: String, code: String?): Map<String, Any?> =
        mapOf("ok" to ok, "text" to text, "code" to code)

    private fun open(app: Context, screen: String): Map<String, Any?> {
        val action = if (screen == MindSettingsPlans.WIFI) {
            Settings.ACTION_WIFI_SETTINGS
        } else {
            Settings.ACTION_BLUETOOTH_SETTINGS
        }
        val intent = Intent(action).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return when (start(app, intent)) {
            Started.Yes -> {
                MindToolLauncher.closePanel()
                answer(true, MindSettingsPlans.openedText(screen), null)
            }
            Started.NoApp -> answer(false, NO_SCREEN, "no_app")
            Started.Failed -> answer(false, REFUSED, "failed")
        }
    }

    private fun start(app: Context, intent: Intent): Started {
        try {
            if (MindToolLauncher.startInPanel(intent)) return Started.Yes
        } catch (e: ActivityNotFoundException) {
            return Started.NoApp
        } catch (e: RuntimeException) {
            // The assistant window may be gone already: start from the app as below.
        }
        return try {
            app.startActivity(intent)
            Started.Yes
        } catch (e: ActivityNotFoundException) {
            Started.NoApp
        } catch (e: RuntimeException) {
            Started.Failed
        }
    }
}

package dev.ustno.mind.tools

import android.app.UiModeManager
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import dev.ustno.mind.assist.MindReport
import java.util.Locale

/** What a call of `set_brightness` or `set_theme` turns into. */
sealed interface DisplayPlan {
    /** Set the screen brightness to [level] percent (0 to 100), or to automatic when [level] is null. */
    data class Brightness(val level: Int?) : DisplayPlan

    /** Switch the theme of Mind to dark ([dark] true) or light. */
    data class Theme(val dark: Boolean) : DisplayPlan

    /** The arguments are wrong; [text] tells the model what to fix. */
    data class Invalid(val text: String) : DisplayPlan
}

/**
 * Pure logic of the tools `set_brightness` and `set_theme` (T56b): argument checks, the brightness arithmetic and
 * the texts. No Android classes. The texts go to the model, so they are English.
 */
object MindDisplayPlans {
    const val SET_BRIGHTNESS = "set_brightness"
    const val SET_THEME = "set_theme"

    const val AUTO_TEXT = "Automatic brightness is on."

    private const val BAD_LEVEL = "level must be a whole number from 0 to 100 (percent)."
    private const val BAD_AUTO = "auto must be true or false."
    private const val BOTH = "Pass level or auto, not both."
    private const val NEITHER =
        "Pass level (0 to 100) or auto true. Ask the user how bright the screen should be."
    private const val BAD_MODE = "mode must be light or dark. Ask the user which theme they want."

    fun handles(tool: String): Boolean = tool == SET_BRIGHTNESS || tool == SET_THEME

    fun plan(tool: String, args: Map<*, *>?): DisplayPlan = when (tool) {
        SET_BRIGHTNESS -> brightness(args)
        SET_THEME -> theme(args)
        else -> DisplayPlan.Invalid("Unknown tool: $tool")
    }

    private fun brightness(args: Map<*, *>?): DisplayPlan {
        val rawAuto = args?.get("auto")
        if (rawAuto != null && rawAuto !is Boolean) return DisplayPlan.Invalid(BAD_AUTO)
        val rawLevel = args?.get("level")
        if (rawAuto == true) {
            if (rawLevel != null) return DisplayPlan.Invalid(BOTH)
            return DisplayPlan.Brightness(null)
        }
        if (rawLevel == null) return DisplayPlan.Invalid(NEITHER)
        val level = whole(rawLevel)
        if (level == null || level !in 0..100) return DisplayPlan.Invalid(BAD_LEVEL)
        return DisplayPlan.Brightness(level)
    }

    private fun theme(args: Map<*, *>?): DisplayPlan {
        val mode = (args?.get("mode") as? String)?.trim()?.lowercase(Locale.ROOT).orEmpty()
        return when (mode) {
            "dark" -> DisplayPlan.Theme(true)
            "light" -> DisplayPlan.Theme(false)
            else -> DisplayPlan.Invalid(BAD_MODE)
        }
    }

    /** A whole number from a number; null when it is not a number or has a fraction. */
    private fun whole(value: Any?): Int? {
        val number = value as? Number ?: return null
        val int = number.toInt()
        return if (number.toDouble() == int.toDouble()) int else null
    }

    /** The system brightness value (1 to 255) for [percent]; 0 is never used, because it can leave the screen black. */
    fun levelToValue(percent: Int): Int = ((percent * 255 + 50) / 100).coerceIn(1, 255)

    /** The percent (0 to 100) of a system brightness [value] (0 to 255). */
    fun valueToPercent(value: Int): Int = ((value * 100 + 127) / 255).coerceIn(0, 100)

    /** The reply text after the brightness was set to [percent]. */
    fun brightnessText(percent: Int): String = "The screen brightness is now $percent%. Automatic brightness is off."

    /** The reply text after the theme of Mind was switched. */
    fun themeText(dark: Boolean): String {
        val name = if (dark) "dark" else "light"
        return "The theme of Mind is now $name. The theme of the whole phone was not changed: Android does not let " +
            "an app do that."
    }
}

/**
 * Runs the tools `set_brightness` and `set_theme` for [MindAndroidTools] (T56b). The person has already said yes in
 * the panel. Brightness needs the special access `WRITE_SETTINGS`, which no dialog gives: when it is missing, the
 * system screen for it opens and the reply has the code `need_permission`. The theme is the theme of Mind only
 * (`UiModeManager.setApplicationNightMode`, Android 12 and newer); the system theme cannot be changed by an app. The
 * reply is the same map as in [MindAndroidTools.execute]: `ok`, `text`, `code`. The report gets the tool name and
 * the outcome only. Main thread only.
 */
object MindDisplayTools {
    private const val ASKING_ACCESS =
        "Changing the brightness is not allowed yet. The phone opened the settings screen for it. " +
            "Tell the user to allow it for this app and ask again."
    private const val NO_ACCESS_SCREEN =
        "Changing the brightness is not allowed. Tell the user to allow Modify system settings for this app " +
            "in the phone settings."
    private const val BRIGHTNESS_FAILED = "The phone did not let the app change the brightness. Tell the user."
    private const val THEME_OLD =
        "Switching the theme needs Android 12 or newer. Tell the user to change it in the phone settings."
    private const val NO_UI_MODE = "The phone does not give the theme control. Tell the user."
    private const val THEME_FAILED = "The phone did not let the app change the theme. Tell the user."

    private enum class Started { Yes, NoApp, Failed }

    fun run(app: Context, tool: String, args: Map<*, *>?): Map<String, Any?> {
        val reply = when (val plan = MindDisplayPlans.plan(tool, args)) {
            is DisplayPlan.Invalid -> answer(false, plan.text, "bad_args")
            is DisplayPlan.Brightness -> brightness(app, plan.level)
            is DisplayPlan.Theme -> theme(app, plan.dark)
        }
        MindReport.add("tool $tool ok=${reply["ok"]} code=${reply["code"]}")
        return reply
    }

    private fun answer(ok: Boolean, text: String, code: String?): Map<String, Any?> =
        mapOf("ok" to ok, "text" to text, "code" to code)

    private fun brightness(app: Context, level: Int?): Map<String, Any?> {
        if (!Settings.System.canWrite(app)) return askAccess(app)
        return try {
            val resolver = app.contentResolver
            if (level == null) {
                val done = Settings.System.putInt(
                    resolver,
                    Settings.System.SCREEN_BRIGHTNESS_MODE,
                    Settings.System.SCREEN_BRIGHTNESS_MODE_AUTOMATIC,
                )
                if (done) answer(true, MindDisplayPlans.AUTO_TEXT, null) else answer(false, BRIGHTNESS_FAILED, "failed")
            } else {
                val value = MindDisplayPlans.levelToValue(level)
                val done = Settings.System.putInt(
                    resolver,
                    Settings.System.SCREEN_BRIGHTNESS_MODE,
                    Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL,
                ) && Settings.System.putInt(resolver, Settings.System.SCREEN_BRIGHTNESS, value)
                if (done) {
                    answer(true, MindDisplayPlans.brightnessText(MindDisplayPlans.valueToPercent(value)), null)
                } else {
                    answer(false, BRIGHTNESS_FAILED, "failed")
                }
            }
        } catch (e: RuntimeException) {
            // Includes SecurityException when the access was taken back meanwhile.
            answer(false, BRIGHTNESS_FAILED, "failed")
        }
    }

    /** The panel closes, the system screen for this app shows; the person allows it and asks again. */
    private fun askAccess(app: Context): Map<String, Any?> {
        val intent = Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, Uri.parse("package:" + app.packageName))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (start(app, intent) != Started.Yes) return answer(false, NO_ACCESS_SCREEN, "need_permission")
        MindToolLauncher.closePanel()
        return answer(false, ASKING_ACCESS, "need_permission")
    }

    private fun theme(app: Context, dark: Boolean): Map<String, Any?> {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return answer(false, THEME_OLD, "unsupported")
        val manager = app.getSystemService(UiModeManager::class.java) ?: return answer(false, NO_UI_MODE, "failed")
        return try {
            manager.setApplicationNightMode(if (dark) UiModeManager.MODE_NIGHT_YES else UiModeManager.MODE_NIGHT_NO)
            answer(true, MindDisplayPlans.themeText(dark), null)
        } catch (e: RuntimeException) {
            answer(false, THEME_FAILED, "failed")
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

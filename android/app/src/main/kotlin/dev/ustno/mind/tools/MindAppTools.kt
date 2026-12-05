package dev.ustno.mind.tools

import android.app.NotificationManager
import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.provider.Settings
import dev.ustno.mind.assist.MindReport
import java.util.Locale

/** One app with a launcher icon. */
data class AppEntry(val label: String, val pkg: String, val activity: String)

/** What a call of `launch_app` or `do_not_disturb` turns into. */
sealed interface AppPlan {
    /** Open the app whose name is [name]. */
    data class Launch(val name: String) : AppPlan

    /** Set Do Not Disturb to [mode]: `off`, `priority`, `alarms` or `total_silence`. */
    data class Dnd(val mode: String) : AppPlan

    /** The arguments are wrong; [text] tells the model what to fix. */
    data class Invalid(val text: String) : AppPlan
}

/** The result of looking an app name up among the installed apps. */
sealed interface AppMatch {
    data class One(val app: AppEntry) : AppMatch

    data class Many(val apps: List<AppEntry>) : AppMatch

    data object None : AppMatch
}

/**
 * Pure logic of the tools `launch_app` and `do_not_disturb` (T34b): argument checks and the name search. No Android
 * classes. The texts go to the model, so they are English.
 */
object MindAppPlans {
    const val LAUNCH_APP = "launch_app"
    const val DO_NOT_DISTURB = "do_not_disturb"

    const val MODE_OFF = "off"
    const val MODE_PRIORITY = "priority"
    const val MODE_ALARMS = "alarms"
    const val MODE_TOTAL_SILENCE = "total_silence"

    const val MAX_NAME = 80
    const val MAX_LISTED = 5

    private val MODES = setOf(MODE_OFF, MODE_PRIORITY, MODE_ALARMS, MODE_TOTAL_SILENCE)
    private val SPACES = Regex("\\s+")

    fun handles(tool: String): Boolean = tool == LAUNCH_APP || tool == DO_NOT_DISTURB

    fun plan(tool: String, args: Map<*, *>?): AppPlan = when (tool) {
        LAUNCH_APP -> launch(args)
        DO_NOT_DISTURB -> dnd(args)
        else -> AppPlan.Invalid("Unknown tool: $tool")
    }

    private fun launch(args: Map<*, *>?): AppPlan {
        val name = (args?.get("name") as? String)?.trim().orEmpty()
        if (name.isEmpty() || name.length > MAX_NAME) {
            return AppPlan.Invalid("name must be the app name, 1 to 80 characters. Ask the user which app to open.")
        }
        return AppPlan.Launch(name)
    }

    private fun dnd(args: Map<*, *>?): AppPlan {
        val mode = (args?.get("mode") as? String)?.trim()?.lowercase(Locale.ROOT).orEmpty()
        if (mode !in MODES) {
            return AppPlan.Invalid("mode must be off, priority, alarms or total_silence. Ask the user what they want.")
        }
        return AppPlan.Dnd(mode)
    }

    /** Lower case, one space between words, `ё` as `е`. */
    fun normalize(text: String): String =
        text.trim().lowercase(Locale.ROOT).replace('ё', 'е').replace(SPACES, " ")

    /**
     * The app named [name]: the apps whose name is exactly it; when there are none, the apps whose name contains it.
     * One package counts once.
     */
    fun match(name: String, apps: List<AppEntry>): AppMatch {
        val query = normalize(name)
        if (query.isEmpty()) return AppMatch.None
        val unique = apps.distinctBy { it.pkg }
        val exact = unique.filter { normalize(it.label) == query }
        val found = if (exact.isNotEmpty()) exact else unique.filter { normalize(it.label).contains(query) }
        return when (found.size) {
            0 -> AppMatch.None
            1 -> AppMatch.One(found[0])
            else -> AppMatch.Many(found)
        }
    }

    /** The reply text when several apps fit: the first [MAX_LISTED] names, a package shown for equal names. */
    fun manyText(apps: List<AppEntry>): String {
        val sorted = apps.sortedBy { normalize(it.label) }
        val names = sorted.take(MAX_LISTED).map { app ->
            if (sorted.count { normalize(it.label) == normalize(app.label) } > 1) "${app.label} (${app.pkg})" else app.label
        }
        val more = if (sorted.size > MAX_LISTED) " and ${sorted.size - MAX_LISTED} more" else ""
        return "Several apps fit: ${names.joinToString(", ")}$more. Ask the user which one to open."
    }

    /** The reply text after Do Not Disturb was set to [mode]. */
    fun dndText(mode: String): String = when (mode) {
        MODE_OFF -> "Do Not Disturb is off."
        MODE_PRIORITY -> "Do Not Disturb is on: only priority interruptions get through."
        MODE_ALARMS -> "Do Not Disturb is on: only alarms get through."
        else -> "Do Not Disturb is on: total silence, nothing gets through."
    }
}

/**
 * Runs the tools `launch_app` and `do_not_disturb` for [MindAndroidTools] (T34b). The person has already said yes
 * in the panel. The reply is the same map as in [MindAndroidTools.execute]: `ok`, `text`, `code`. The report gets
 * the tool name and the outcome only: app names are never logged. Main thread only.
 */
object MindAppTools {
    private const val NO_APP = "No installed app has that name. Tell the user."
    private const val REFUSED = "The phone refused to open the app. Tell the user."
    private const val NO_LIST = "The phone does not give the list of apps. Tell the user."
    private const val NO_DND = "The phone does not give the Do Not Disturb control. Tell the user."
    private const val DND_REFUSED = "The phone did not let the app change Do Not Disturb. Tell the user."
    private const val ASKING_DND =
        "Do Not Disturb access is not allowed yet. The phone opened the settings screen for it. " +
            "Tell the user to allow it for this app and ask again."
    private const val NO_DND_SCREEN =
        "Do Not Disturb access is not allowed. Tell the user to allow it for this app in the phone settings."

    private enum class Started { Yes, NoApp, Failed }

    fun run(app: Context, tool: String, args: Map<*, *>?): Map<String, Any?> {
        val reply = when (val plan = MindAppPlans.plan(tool, args)) {
            is AppPlan.Invalid -> answer(false, plan.text, "bad_args")
            is AppPlan.Launch -> launch(app, plan.name)
            is AppPlan.Dnd -> dnd(app, plan.mode)
        }
        MindReport.add("tool $tool ok=${reply["ok"]} code=${reply["code"]}")
        return reply
    }

    private fun answer(ok: Boolean, text: String, code: String?): Map<String, Any?> =
        mapOf("ok" to ok, "text" to text, "code" to code)

    private fun launch(app: Context, name: String): Map<String, Any?> {
        val entries = try {
            installed(app)
        } catch (e: RuntimeException) {
            return answer(false, NO_LIST, "failed")
        }
        return when (val match = MindAppPlans.match(name, entries)) {
            AppMatch.None -> answer(false, NO_APP, "no_app")
            is AppMatch.Many -> answer(false, MindAppPlans.manyText(match.apps), "ambiguous")
            is AppMatch.One -> {
                val intent = Intent(Intent.ACTION_MAIN)
                    .addCategory(Intent.CATEGORY_LAUNCHER)
                    .setComponent(ComponentName(match.app.pkg, match.app.activity))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
                when (start(app, intent)) {
                    Started.Yes -> {
                        MindToolLauncher.closePanel()
                        answer(true, "Opened ${match.app.label}.", null)
                    }
                    Started.NoApp -> answer(false, NO_APP, "no_app")
                    Started.Failed -> answer(false, REFUSED, "failed")
                }
            }
        }
    }

    /** The apps with a launcher icon; needs the `<queries>` entry of the manifest. */
    private fun installed(app: Context): List<AppEntry> {
        val pm = app.packageManager
        val query = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        return pm.queryIntentActivities(query, 0).map { info ->
            AppEntry(info.loadLabel(pm).toString(), info.activityInfo.packageName, info.activityInfo.name)
        }
    }

    private fun dnd(app: Context, mode: String): Map<String, Any?> {
        val manager = app.getSystemService(NotificationManager::class.java) ?: return answer(false, NO_DND, "failed")
        if (!manager.isNotificationPolicyAccessGranted) return askAccess(app)
        val filter = when (mode) {
            MindAppPlans.MODE_OFF -> NotificationManager.INTERRUPTION_FILTER_ALL
            MindAppPlans.MODE_PRIORITY -> NotificationManager.INTERRUPTION_FILTER_PRIORITY
            MindAppPlans.MODE_ALARMS -> NotificationManager.INTERRUPTION_FILTER_ALARMS
            else -> NotificationManager.INTERRUPTION_FILTER_NONE
        }
        return try {
            manager.setInterruptionFilter(filter)
            answer(true, MindAppPlans.dndText(mode), null)
        } catch (e: RuntimeException) {
            // Includes SecurityException when the access was taken back meanwhile.
            answer(false, DND_REFUSED, "failed")
        }
    }

    /** The panel closes, the settings screen shows; the person allows it and asks again. */
    private fun askAccess(app: Context): Map<String, Any?> {
        val intent = Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (start(app, intent) != Started.Yes) return answer(false, NO_DND_SCREEN, "no_permission")
        MindToolLauncher.closePanel()
        return answer(false, ASKING_DND, "no_permission")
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

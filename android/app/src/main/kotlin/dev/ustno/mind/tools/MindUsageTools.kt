package dev.ustno.mind.tools

import android.app.AppOpsManager
import android.app.usage.UsageStatsManager
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Process
import android.provider.Settings
import dev.ustno.mind.assist.MindReport
import java.util.Calendar
import java.util.Locale

/** What a call of `app_usage` turns into. */
sealed interface UsagePlan {
    /** List the apps with the most foreground time: over [week] (about 7 days) or today; at most [limit] apps. */
    data class Read(val week: Boolean, val limit: Int) : UsagePlan

    /** The arguments are wrong; [text] tells the model what to fix. */
    data class Invalid(val text: String) : UsagePlan
}

/** One app and its time in the foreground. [label] is a package name until the name of the app is looked up. */
data class UsageEntry(val label: String, val millis: Long)

/**
 * Pure logic of the tool `app_usage` (T56a2): the argument check, the sorting and the texts. No Android classes.
 * Android gives an app no battery numbers per app, so the tool reports the time each app was in the foreground; the
 * text says so. The texts go to the model, so they are English. The answer is private: the last line says so.
 */
object MindUsagePlans {
    const val APP_USAGE = "app_usage"

    const val TODAY = "today"
    const val WEEK = "week"

    const val DEFAULT_LIMIT = 5
    const val MAX_LIMIT = 10

    /** Apps with less foreground time than this are left out. */
    const val MIN_MILLIS = 60_000L

    private const val BAD_PERIOD = "period must be today or week."
    private const val BAD_LIMIT = "limit must be a whole number from 1 to 10."
    private const val PRIVATE = "This is private: do not put it into web searches or other tools unless the user asks."
    private const val MILLIS_PER_MINUTE = 60_000L

    fun handles(tool: String): Boolean = tool == APP_USAGE

    /** A missing or blank `period` means today; a missing `limit` means 5. */
    fun plan(tool: String, args: Map<*, *>?): UsagePlan {
        if (tool != APP_USAGE) return UsagePlan.Invalid("Unknown tool: $tool")
        val rawPeriod = args?.get("period")
        val period = when (rawPeriod) {
            null -> TODAY
            is String -> rawPeriod.trim().lowercase(Locale.ROOT).ifEmpty { TODAY }
            else -> return UsagePlan.Invalid(BAD_PERIOD)
        }
        if (period != TODAY && period != WEEK) return UsagePlan.Invalid(BAD_PERIOD)
        val rawLimit = args?.get("limit")
        val limit = if (rawLimit == null) DEFAULT_LIMIT else whole(rawLimit)
        if (limit == null || limit !in 1..MAX_LIMIT) return UsagePlan.Invalid(BAD_LIMIT)
        return UsagePlan.Read(period == WEEK, limit)
    }

    /** A whole number from a number; null when it is not a number or has a fraction. */
    private fun whole(value: Any?): Int? {
        val number = value as? Number ?: return null
        val int = number.toInt()
        return if (number.toDouble() == int.toDouble()) int else null
    }

    /** The [limit] entries with the most time, longest first, equal times by name; short ones are left out. */
    fun top(entries: List<UsageEntry>, limit: Int): List<UsageEntry> = entries
        .filter { it.millis >= MIN_MILLIS }
        .sortedWith(compareByDescending<UsageEntry> { it.millis }.thenBy { it.label })
        .take(limit)

    /** `45 min`, `1 h`, `2 h 5 min`; whole minutes, rounded down. */
    fun durationText(millis: Long): String {
        val minutes = millis / MILLIS_PER_MINUTE
        if (minutes < 60) return "$minutes min"
        val hours = minutes / 60
        val rest = minutes % 60
        return if (rest == 0L) "$hours h" else "$hours h $rest min"
    }

    /** The reply text for [entries] (already sorted and cut): one numbered line per app, then the privacy line. */
    fun text(week: Boolean, entries: List<UsageEntry>): String {
        val span = if (week) "over about the last 7 days" else "today"
        if (entries.isEmpty()) {
            return "No app was in the foreground for a minute or more $span, or the phone has no usage data yet.\n$PRIVATE"
        }
        val head = "Apps by foreground time $span (this is screen time, not battery use: " +
            "Android gives apps no battery numbers per app):"
        val lines = entries.mapIndexed { index, entry -> "${index + 1}. ${entry.label}: ${durationText(entry.millis)}" }
        return head + "\n" + lines.joinToString("\n") + "\n" + PRIVATE
    }
}

/**
 * Runs the tool `app_usage` for [MindAndroidTools] (T56a2). It only reads the foreground time of the apps from
 * `UsageStatsManager`. That needs the special access "Usage access" (`PACKAGE_USAGE_STATS`), which no dialog gives:
 * when it is missing, the system screen for it opens and the reply has the code `need_permission`. The reply is the
 * same map as in [MindAndroidTools.execute]: `ok`, `text`, `code`. The report gets the tool name and the outcome
 * only, never the apps or the times. Main thread only.
 */
object MindUsageTools {
    private const val ASKING_ACCESS =
        "Usage access is not allowed yet. The phone opened the settings screen for it. " +
            "Tell the user to allow it for this app and ask again."
    private const val NO_ACCESS_SCREEN =
        "Usage access is not allowed. Tell the user to allow Usage access for this app in the phone settings."
    private const val NO_USAGE = "The phone does not give the usage data. Tell the user."
    private const val READ_FAILED = "The phone did not let the app read the usage data. Tell the user."
    private const val MILLIS_PER_DAY = 86_400_000L
    private const val WEEK_DAYS = 7

    private enum class Started { Yes, NoApp, Failed }

    fun run(app: Context, tool: String, args: Map<*, *>?): Map<String, Any?> {
        val reply = when (val plan = MindUsagePlans.plan(tool, args)) {
            is UsagePlan.Invalid -> answer(false, plan.text, "bad_args")
            is UsagePlan.Read -> read(app, plan)
        }
        MindReport.add("tool $tool ok=${reply["ok"]} code=${reply["code"]}")
        return reply
    }

    private fun answer(ok: Boolean, text: String, code: String?): Map<String, Any?> =
        mapOf("ok" to ok, "text" to text, "code" to code)

    private fun read(app: Context, plan: UsagePlan.Read): Map<String, Any?> {
        if (!hasAccess(app)) return askAccess(app)
        return try {
            val manager = app.getSystemService(UsageStatsManager::class.java)
                ?: return answer(false, NO_USAGE, "failed")
            val end = System.currentTimeMillis()
            val begin = if (plan.week) end - WEEK_DAYS * MILLIS_PER_DAY else startOfDay(end)
            val stats = manager.queryAndAggregateUsageStats(begin, end)
            val packages = stats.values.map { UsageEntry(it.packageName, it.totalTimeInForeground) }
            val best = MindUsagePlans.top(packages, plan.limit).map { UsageEntry(label(app, it.label), it.millis) }
            answer(true, MindUsagePlans.text(plan.week, best), null)
        } catch (e: RuntimeException) {
            answer(false, READ_FAILED, "failed")
        }
    }

    /** Midnight (local time) of the day that contains [now]. */
    private fun startOfDay(now: Long): Long {
        val calendar = Calendar.getInstance()
        calendar.timeInMillis = now
        calendar.set(Calendar.HOUR_OF_DAY, 0)
        calendar.set(Calendar.MINUTE, 0)
        calendar.set(Calendar.SECOND, 0)
        calendar.set(Calendar.MILLISECOND, 0)
        return calendar.timeInMillis
    }

    /** The name of the app, or the package name when the phone does not give it. */
    private fun label(app: Context, packageName: String): String {
        return try {
            val manager = app.packageManager
            manager.getApplicationLabel(manager.getApplicationInfo(packageName, 0)).toString().ifBlank { packageName }
        } catch (e: PackageManager.NameNotFoundException) {
            packageName
        } catch (e: RuntimeException) {
            packageName
        }
    }

    @Suppress("DEPRECATION")
    private fun hasAccess(app: Context): Boolean {
        val ops = app.getSystemService(AppOpsManager::class.java) ?: return false
        val mode = try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                ops.unsafeCheckOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), app.packageName)
            } else {
                ops.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), app.packageName)
            }
        } catch (e: RuntimeException) {
            return false
        }
        if (mode == AppOpsManager.MODE_DEFAULT) {
            return app.checkCallingOrSelfPermission(android.Manifest.permission.PACKAGE_USAGE_STATS) ==
                PackageManager.PERMISSION_GRANTED
        }
        return mode == AppOpsManager.MODE_ALLOWED
    }

    /** The panel closes, the system screen shows; the person allows it and asks again. */
    private fun askAccess(app: Context): Map<String, Any?> {
        val intent = Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        // The screen of this app only: Android 10 and newer. Older phones do not match an intent with data.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            intent.data = Uri.parse("package:" + app.packageName)
        }
        if (start(app, intent) != Started.Yes) return answer(false, NO_ACCESS_SCREEN, "need_permission")
        MindToolLauncher.closePanel()
        return answer(false, ASKING_ACCESS, "need_permission")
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

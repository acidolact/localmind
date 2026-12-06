package dev.ustno.mind.tools

import java.net.URLEncoder
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * An intent described without Android classes, so unit tests can read it.
 * [extras] hold Int, Long, Boolean, String or List of Int.
 */
data class IntentSpec(
    val action: String,
    val data: String? = null,
    val extras: Map<String, Any> = emptyMap(),
    // Mind: the MIME type and the system chooser (T54c).
    val type: String? = null,
    val chooser: Boolean = false,
)

/** What a phone tool call turns into. */
sealed interface ToolPlan {
    /** Open the first of [intents] that an app handles. [leavesPanel]: the panel closes once it is open. */
    data class Launch(
        val intents: List<IntentSpec>,
        val okText: String,
        val noAppText: String,
        val leavesPanel: Boolean,
    ) : ToolPlan

    /** Read the next alarm from the system, no intent. */
    data object NextAlarm : ToolPlan

    /** Read the calendar events of [days] days from [first] (T31). */
    data class ReadCalendar(val first: java.time.LocalDate, val days: Int) : ToolPlan

    /** The arguments are wrong; [text] tells the model what to fix. */
    data class Invalid(val text: String) : ToolPlan
}

/**
 * Turns the arguments of a phone tool call (from Dart, already checked there) into a [ToolPlan]. Checks them again.
 * No Android classes. The texts go to the model, not to the person, so they are English.
 */
object MindToolPlans {
    const val SET_ALARM = "set_alarm"
    const val SET_TIMER = "set_timer"
    const val SHOW_ALARMS = "show_alarms"
    const val NEXT_ALARM = "next_alarm"
    const val OPEN_MAP = "open_map"

    const val ACTION_VIEW = "android.intent.action.VIEW"

    /** Value of `AlarmClock.ACTION_SET_ALARM`. */
    const val ACTION_SET_ALARM = "android.intent.action.SET_ALARM"

    /** Value of `AlarmClock.ACTION_SET_TIMER`. */
    const val ACTION_SET_TIMER = "android.intent.action.SET_TIMER"

    /** Value of `AlarmClock.ACTION_SHOW_ALARMS`. */
    const val ACTION_SHOW_ALARMS = "android.intent.action.SHOW_ALARMS"

    /** Value of `AlarmClock.EXTRA_HOUR`. */
    const val EXTRA_HOUR = "android.intent.extra.alarm.HOUR"

    /** Value of `AlarmClock.EXTRA_MINUTES`. */
    const val EXTRA_MINUTES = "android.intent.extra.alarm.MINUTES"

    /** Value of `AlarmClock.EXTRA_MESSAGE`. */
    const val EXTRA_MESSAGE = "android.intent.extra.alarm.MESSAGE"

    /** Value of `AlarmClock.EXTRA_DAYS`: a list of Calendar day numbers (Sunday is 1). */
    const val EXTRA_DAYS = "android.intent.extra.alarm.DAYS"

    /** Value of `AlarmClock.EXTRA_SKIP_UI`. */
    const val EXTRA_SKIP_UI = "android.intent.extra.alarm.SKIP_UI"

    /** Value of `AlarmClock.EXTRA_LENGTH`: seconds. */
    const val EXTRA_LENGTH = "android.intent.extra.alarm.LENGTH"

    const val YANDEX_MAPS = "yandexmaps://maps.yandex.ru/?text="
    const val YANDEX_ROUTE = "yandexmaps://maps.yandex.ru/?rtext="
    const val DGIS_SEARCH = "dgis://2gis.ru/search/"
    const val GEO = "geo:0,0?q="

    /** Values of the map app setting, as the Dart side sends them in `app`. */
    const val APP_YANDEX = "yandex"
    const val APP_2GIS = "2gis"
    const val APP_OTHER = "other"

    private const val MAX_LABEL = 80
    private const val MAX_QUERY = 200
    private const val MAX_APP = 20
    private const val MAX_TIMER_SECONDS = 86_400
    private const val NO_CLOCK = "No app that sets alarms was found on this phone. Tell the user."
    private val WHITESPACE = Regex("\\s+")

    fun plan(tool: String, args: Map<*, *>?, zone: ZoneId = ZoneId.systemDefault()): ToolPlan = when (tool) {
        SET_ALARM -> setAlarm(args)
        SET_TIMER -> setTimer(args)
        SHOW_ALARMS -> ToolPlan.Launch(
            intents = listOf(IntentSpec(ACTION_SHOW_ALARMS)),
            okText = "The alarm list is open on the phone.",
            noAppText = NO_CLOCK,
            leavesPanel = true,
        )
        NEXT_ALARM -> ToolPlan.NextAlarm
        OPEN_MAP -> openMap(args)
        MindCalendarPlans.CALENDAR_EVENTS -> MindCalendarPlans.read(args, java.time.LocalDate.now(zone))
        MindCalendarPlans.CALENDAR_NEW_EVENT -> MindCalendarPlans.insert(args, zone)
        else -> ToolPlan.Invalid("Unknown tool: $tool")
    }

    /** `07:05`. */
    fun clock(hour: Int, minute: Int): String = String.format(Locale.ROOT, "%02d:%02d", hour, minute)

    /** `1 h 30 min 5 s`; zero parts are left out. The unit words are passed in, so the panel can use its language. */
    fun duration(totalSeconds: Int, hour: String = "h", minute: String = "min", second: String = "s"): String {
        val hours = totalSeconds / 3600
        val minutes = totalSeconds % 3600 / 60
        val seconds = totalSeconds % 60
        val parts = buildList {
            if (hours > 0) add("$hours $hour")
            if (minutes > 0) add("$minutes $minute")
            if (seconds > 0) add("$seconds $second")
        }
        return parts.joinToString(" ").ifEmpty { "0 $second" }
    }

    /** The answer for the model to "next alarm": [triggerMillis] is null when no alarm is set. */
    fun nextAlarmText(triggerMillis: Long?, zone: ZoneId): String {
        if (triggerMillis == null) return "No alarm is set."
        val formatter = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm", Locale.ROOT)
        return "Next alarm: " + formatter.format(Instant.ofEpochMilli(triggerMillis).atZone(zone)) + "."
    }

    private fun setAlarm(args: Map<*, *>?): ToolPlan {
        val hour = intArg(args, "hour")
        if (hour == null || hour !in 0..23) {
            return ToolPlan.Invalid("hour must be a whole number from 0 to 23. Ask the user for the time.")
        }
        val minute = intArg(args, "minute") ?: 0
        if (minute !in 0..59) return ToolPlan.Invalid("minute must be a whole number from 0 to 59.")
        val label = textArg(args, "label", MAX_LABEL)
        val days = (args?.get("days") as? List<*>)
            ?.mapNotNull { (it as? Number)?.toInt() }
            ?.filter { it in 1..7 }
            ?.distinct()
            ?.sorted()
            .orEmpty()
        val extras = linkedMapOf<String, Any>(
            EXTRA_HOUR to hour,
            EXTRA_MINUTES to minute,
            EXTRA_SKIP_UI to true,
        )
        if (label != null) extras[EXTRA_MESSAGE] = label
        if (days.isNotEmpty()) extras[EXTRA_DAYS] = days
        val text = buildString {
            append("Alarm set for ").append(clock(hour, minute))
            if (days.isNotEmpty()) append(", repeating")
            if (label != null) append(", label \"").append(label).append('"')
            append('.')
        }
        return ToolPlan.Launch(
            intents = listOf(IntentSpec(ACTION_SET_ALARM, extras = extras)),
            okText = text,
            noAppText = NO_CLOCK,
            leavesPanel = false,
        )
    }

    private fun setTimer(args: Map<*, *>?): ToolPlan {
        val seconds = intArg(args, "seconds")
        if (seconds == null || seconds !in 1..MAX_TIMER_SECONDS) {
            return ToolPlan.Invalid("seconds must be a whole number from 1 to 86400. Ask the user for the length.")
        }
        val label = textArg(args, "label", MAX_LABEL)
        val extras = linkedMapOf<String, Any>(
            EXTRA_LENGTH to seconds,
            EXTRA_SKIP_UI to true,
        )
        if (label != null) extras[EXTRA_MESSAGE] = label
        val text = buildString {
            append("Timer set for ").append(duration(seconds))
            if (label != null) append(", label \"").append(label).append('"')
            append('.')
        }
        return ToolPlan.Launch(
            intents = listOf(IntentSpec(ACTION_SET_TIMER, extras = extras)),
            okText = text,
            noAppText = NO_CLOCK,
            leavesPanel = false,
        )
    }

    private fun openMap(args: Map<*, *>?): ToolPlan {
        val query = textArg(args, "query", MAX_QUERY)
            ?: return ToolPlan.Invalid("query is required: the address or place to show. Ask the user where.")
        val encoded = encode(query)
        val route = args?.get("route") == true
        val from = if (route) textArg(args, "from", MAX_QUERY) else null
        val yandex = if (route) {
            IntentSpec(ACTION_VIEW, YANDEX_ROUTE + encode(from.orEmpty()) + "~" + encoded + "&rtt=auto")
        } else {
            IntentSpec(ACTION_VIEW, YANDEX_MAPS + encoded)
        }
        // 2GIS routes need coordinates, so for an address it opens the search and the person taps the route button.
        val dgis = IntentSpec(ACTION_VIEW, DGIS_SEARCH + encoded)
        val geo = IntentSpec(ACTION_VIEW, GEO + encoded)
        val intents = when (textArg(args, "app", MAX_APP)) {
            APP_YANDEX -> listOf(yandex, geo)
            APP_2GIS -> listOf(dgis, geo)
            APP_OTHER -> listOf(geo)
            else -> listOf(yandex, dgis, geo)
        }
        val okText = if (route) {
            buildString {
                append("The map is open with a route")
                if (from != null) append(" from \"").append(from).append('"')
                append(" to \"").append(query).append("\". ")
                append("If the app shows only a search, the user taps the route button.")
            }
        } else {
            "The map is open with the search \"$query\"."
        }
        return ToolPlan.Launch(
            intents = intents,
            okText = okText,
            noAppText = "No map app was found on this phone. Tell the user.",
            leavesPanel = true,
        )
    }

    private fun encode(text: String): String = URLEncoder.encode(text, "UTF-8").replace("+", "%20")

    /** A whole number from a number; null when there is none or it has a fraction. */
    private fun intArg(args: Map<*, *>?, key: String): Int? {
        val number = args?.get(key) as? Number ?: return null
        val whole = number.toInt()
        return if (number.toDouble() == whole.toDouble()) whole else null
    }

    /** Trimmed text on one line, at most [max] characters; null when empty or not text. */
    private fun textArg(args: Map<*, *>?, key: String, max: Int): String? {
        val raw = args?.get(key) as? String ?: return null
        return raw.trim().replace(WHITESPACE, " ").take(max).ifEmpty { null }
    }
}

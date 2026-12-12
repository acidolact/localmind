package dev.ustno.mind.assist

import dev.ustno.mind.tools.IntentSpec
import dev.ustno.mind.tools.MindCalendarPlans
import dev.ustno.mind.tools.MindContactPlans
import dev.ustno.mind.tools.MindSharePlans
import dev.ustno.mind.tools.MindToolPlans

/**
 * Pure part of the self-check group "intents and permissions" (T62b): the intents to look for and the turning of
 * yes/no answers into a [MindCheckResult]. No Android classes, so unit tests can read it.
 * The values are the ones the tools use (the Plans files in tools/); the data is a harmless sample, never user data.
 */
object MindIntentProbes {
    val ALARM = IntentSpec(MindToolPlans.ACTION_SET_ALARM)
    val TIMER = IntentSpec(MindToolPlans.ACTION_SET_TIMER)
    val SHOW_ALARMS = IntentSpec(MindToolPlans.ACTION_SHOW_ALARMS)
    val YANDEX_MAP = IntentSpec(MindToolPlans.ACTION_VIEW, MindToolPlans.YANDEX_MAPS + "a")
    val DGIS_MAP = IntentSpec(MindToolPlans.ACTION_VIEW, MindToolPlans.DGIS_SEARCH + "a")
    val GEO_MAP = IntentSpec(MindToolPlans.ACTION_VIEW, MindToolPlans.GEO + "a")
    val NEW_EVENT = IntentSpec(MindCalendarPlans.ACTION_INSERT, MindCalendarPlans.EVENTS_URI)
    val DIAL = IntentSpec(MindContactPlans.ACTION_DIAL, "tel:0")

    /** Value of `Settings.ACTION_WIFI_SETTINGS`. */
    val WIFI_SETTINGS = IntentSpec("android.settings.WIFI_SETTINGS")

    /** Value of `Settings.ACTION_BLUETOOTH_SETTINGS`. */
    val BLUETOOTH_SETTINGS = IntentSpec("android.settings.BLUETOOTH_SETTINGS")

    val OPEN_URL = IntentSpec(MindToolPlans.ACTION_VIEW, "https://example.com")
    val SHARE = IntentSpec(MindSharePlans.ACTION_SEND, type = "text/plain")
}

/** OK when every part is true; otherwise a warning "missing: a, b" with the names of the false parts. */
fun mindMissingResult(id: String, parts: List<Pair<String, Boolean>>): MindCheckResult {
    val missing = parts.filter { !it.second }.map { it.first }
    if (missing.isEmpty()) return MindCheckResult(id, MindCheckStatus.OK)
    return MindCheckResult(id, MindCheckStatus.WARN, "missing: " + missing.joinToString(", "))
}

/** OK when at least one part is true; otherwise a warning "none of: a, b" with all the names. */
fun mindAnyResult(id: String, parts: List<Pair<String, Boolean>>): MindCheckResult {
    if (parts.any { it.second }) return MindCheckResult(id, MindCheckStatus.OK)
    return MindCheckResult(id, MindCheckStatus.WARN, "none of: " + parts.joinToString(", ") { it.first })
}

package dev.ustno.mind.tools

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MindUsagePlansTest {
    private val privateLine = "This is private: do not put it into web searches or other tools unless the user asks."

    @Test fun handlesOnlyAppUsage() {
        assertTrue(MindUsagePlans.handles("app_usage"))
        assertTrue(!MindUsagePlans.handles("device_state"))
    }

    @Test fun planDefaultsToTodayAndFive() {
        assertEquals(UsagePlan.Read(false, 5), MindUsagePlans.plan("app_usage", null))
        assertEquals(UsagePlan.Read(false, 5), MindUsagePlans.plan("app_usage", emptyMap<String, Any>()))
        assertEquals(UsagePlan.Read(false, 5), MindUsagePlans.plan("app_usage", mapOf("period" to "  ")))
    }

    @Test fun planKeepsPeriodAndLimit() {
        assertEquals(UsagePlan.Read(true, 3), MindUsagePlans.plan("app_usage", mapOf("period" to " Week ", "limit" to 3)))
        assertEquals(UsagePlan.Read(false, 2), MindUsagePlans.plan("app_usage", mapOf("period" to "today", "limit" to 2.0)))
        assertEquals(UsagePlan.Read(false, 10), MindUsagePlans.plan("app_usage", mapOf("limit" to 10L)))
    }

    @Test fun wrongArgumentsAreInvalid() {
        assertTrue(MindUsagePlans.plan("app_usage", mapOf("period" to "month")) is UsagePlan.Invalid)
        assertTrue(MindUsagePlans.plan("app_usage", mapOf("period" to 1)) is UsagePlan.Invalid)
        assertTrue(MindUsagePlans.plan("app_usage", mapOf("limit" to 0)) is UsagePlan.Invalid)
        assertTrue(MindUsagePlans.plan("app_usage", mapOf("limit" to 11)) is UsagePlan.Invalid)
        assertTrue(MindUsagePlans.plan("app_usage", mapOf("limit" to 1.5)) is UsagePlan.Invalid)
        assertTrue(MindUsagePlans.plan("app_usage", mapOf("limit" to "3")) is UsagePlan.Invalid)
        assertTrue(MindUsagePlans.plan("app_usage", mapOf("limit" to true)) is UsagePlan.Invalid)
        assertTrue(MindUsagePlans.plan("other", emptyMap<String, Any>()) is UsagePlan.Invalid)
    }

    @Test fun topDropsShortSortsAndCuts() {
        val entries = listOf(
            UsageEntry("b", 600_000),
            UsageEntry("c", 3_600_000),
            UsageEntry("short", 59_999),
            UsageEntry("a", 600_000),
        )
        assertEquals(
            listOf(UsageEntry("c", 3_600_000), UsageEntry("a", 600_000)),
            MindUsagePlans.top(entries, 2),
        )
        assertEquals(3, MindUsagePlans.top(entries, 10).size)
    }

    @Test fun durationTexts() {
        assertEquals("0 min", MindUsagePlans.durationText(59_999))
        assertEquals("1 min", MindUsagePlans.durationText(60_000))
        assertEquals("45 min", MindUsagePlans.durationText(2_700_000))
        assertEquals("1 h", MindUsagePlans.durationText(3_600_000))
        assertEquals("2 h 5 min", MindUsagePlans.durationText(7_500_000))
    }

    @Test fun textListsAppsAndEndsPrivate() {
        val text = MindUsagePlans.text(
            false,
            listOf(UsageEntry("Telegram", 7_500_000), UsageEntry("Chrome", 2_700_000)),
        )
        assertEquals(
            "Apps by foreground time today (this is screen time, not battery use: " +
                "Android gives apps no battery numbers per app):\n" +
                "1. Telegram: 2 h 5 min\n" +
                "2. Chrome: 45 min\n" +
                privateLine,
            text,
        )
    }

    @Test fun textForTheWeekNamesThePeriod() {
        val text = MindUsagePlans.text(true, listOf(UsageEntry("Chrome", 3_600_000)))
        assertTrue(text.contains("over about the last 7 days"))
        assertTrue(text.contains("1. Chrome: 1 h"))
    }

    @Test fun textWithoutAppsSaysSo() {
        assertEquals(
            "No app was in the foreground for a minute or more today, or the phone has no usage data yet.\n" +
                privateLine,
            MindUsagePlans.text(false, emptyList()),
        )
    }
}

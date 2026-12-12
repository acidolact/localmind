package dev.ustno.mind.tools

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Mind (T64d): the summary line and the undo of an alarm and a timer. */
class MindAlarmSummariesTest {
    private fun spec(tool: String, args: Map<*, *>): IntentSpec {
        val plan = MindToolPlans.plan(tool, args)
        assertTrue("expected Launch but was $plan", plan is ToolPlan.Launch)
        return (plan as ToolPlan.Launch).intents.single()
    }

    @Test fun alarmTimeIsTheClockText() {
        assertEquals("07:30", MindToolSummaries.alarmTime(spec("set_alarm", mapOf("hour" to 7, "minute" to 30))))
        assertEquals("19:00", MindToolSummaries.alarmTime(spec("set_alarm", mapOf("hour" to 19))))
    }

    @Test fun alarmTimeIsNullForATimer() {
        assertNull(MindToolSummaries.alarmTime(spec("set_timer", mapOf("seconds" to 300))))
    }

    @Test fun timerSecondsAreTheLength() {
        assertEquals(300, MindToolSummaries.timerSeconds(spec("set_timer", mapOf("seconds" to 300))))
    }

    @Test fun timerSecondsAreNullForAnAlarm() {
        assertNull(MindToolSummaries.timerSeconds(spec("set_alarm", mapOf("hour" to 7, "minute" to 30))))
    }

    @Test fun dismissSearchesTheAlarmByTime() {
        val dismiss = MindToolSummaries.dismissAlarmIntent(spec("set_alarm", mapOf("hour" to 7, "minute" to 30)))!!
        assertEquals("android.intent.action.DISMISS_ALARM", dismiss.action)
        assertNull(dismiss.data)
        assertEquals("android.time", dismiss.extras["android.intent.extra.alarm.SEARCH_MODE"])
        assertEquals(7, dismiss.extras["android.intent.extra.alarm.HOUR"])
        assertEquals(30, dismiss.extras["android.intent.extra.alarm.MINUTES"])
        assertEquals(false, dismiss.extras["android.intent.extra.alarm.IS_PM"])
    }

    @Test fun dismissMarksTheAfternoonAsPm() {
        val evening = MindToolSummaries.dismissAlarmIntent(spec("set_alarm", mapOf("hour" to 19, "minute" to 5)))!!
        assertEquals(true, evening.extras["android.intent.extra.alarm.IS_PM"])
        val noon = MindToolSummaries.dismissAlarmIntent(spec("set_alarm", mapOf("hour" to 12, "minute" to 0)))!!
        assertEquals(true, noon.extras["android.intent.extra.alarm.IS_PM"])
        val midnight = MindToolSummaries.dismissAlarmIntent(spec("set_alarm", mapOf("hour" to 0, "minute" to 0)))!!
        assertEquals(false, midnight.extras["android.intent.extra.alarm.IS_PM"])
    }

    @Test fun repeatingAlarmHasNoUndo() {
        val repeating = spec("set_alarm", mapOf("hour" to 7, "minute" to 30, "days" to listOf(2, 3)))
        assertNull(MindToolSummaries.dismissAlarmIntent(repeating))
        assertEquals("07:30", MindToolSummaries.alarmTime(repeating))
    }

    @Test fun timerHasNoUndo() {
        assertNull(MindToolSummaries.dismissAlarmIntent(spec("set_timer", mapOf("seconds" to 300))))
    }
}

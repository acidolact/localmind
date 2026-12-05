package dev.ustno.mind.tools

import java.time.ZoneOffset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MindToolPlansTest {
    private fun launch(tool: String, args: Map<*, *>?): ToolPlan.Launch {
        val plan = MindToolPlans.plan(tool, args)
        assertTrue("expected Launch but was $plan", plan is ToolPlan.Launch)
        return plan as ToolPlan.Launch
    }

    @Test fun alarmHasTimeAndSkipsTheClockScreen() {
        val plan = launch("set_alarm", mapOf("hour" to 7, "minute" to 30))
        val spec = plan.intents.single()
        assertEquals("android.intent.action.SET_ALARM", spec.action)
        assertNull(spec.data)
        assertEquals(7, spec.extras["android.intent.extra.alarm.HOUR"])
        assertEquals(30, spec.extras["android.intent.extra.alarm.MINUTES"])
        assertEquals(true, spec.extras["android.intent.extra.alarm.SKIP_UI"])
        assertFalse(spec.extras.containsKey("android.intent.extra.alarm.MESSAGE"))
        assertFalse(spec.extras.containsKey("android.intent.extra.alarm.DAYS"))
        assertEquals("Alarm set for 07:30.", plan.okText)
        assertFalse(plan.leavesPanel)
    }

    @Test fun alarmWithLabelAndDays() {
        val plan = launch(
            "set_alarm",
            mapOf("hour" to 6, "minute" to 5, "label" to "  Gym \n now ", "days" to listOf(7, 2, 2, 9)),
        )
        val extras = plan.intents.single().extras
        assertEquals("Gym now", extras["android.intent.extra.alarm.MESSAGE"])
        assertEquals(listOf(2, 7), extras["android.intent.extra.alarm.DAYS"])
        assertEquals("Alarm set for 06:05, repeating, label \"Gym now\".", plan.okText)
    }

    @Test fun alarmMinuteDefaultsToZeroAndWholeDoublesCount() {
        val plan = launch("set_alarm", mapOf("hour" to 8.0))
        assertEquals(0, plan.intents.single().extras["android.intent.extra.alarm.MINUTES"])
        assertEquals("Alarm set for 08:00.", plan.okText)
    }

    @Test fun alarmWithWrongTimeIsInvalid() {
        assertTrue(MindToolPlans.plan("set_alarm", emptyMap<String, Any>()) is ToolPlan.Invalid)
        assertTrue(MindToolPlans.plan("set_alarm", null) is ToolPlan.Invalid)
        assertTrue(MindToolPlans.plan("set_alarm", mapOf("hour" to 24)) is ToolPlan.Invalid)
        assertTrue(MindToolPlans.plan("set_alarm", mapOf("hour" to 7.5)) is ToolPlan.Invalid)
        assertTrue(MindToolPlans.plan("set_alarm", mapOf("hour" to 7, "minute" to 60)) is ToolPlan.Invalid)
        assertTrue(MindToolPlans.plan("set_alarm", mapOf("hour" to "7")) is ToolPlan.Invalid)
    }

    @Test fun timerHasLengthInSeconds() {
        val plan = launch("set_timer", mapOf("seconds" to 5400, "label" to "tea"))
        val spec = plan.intents.single()
        assertEquals("android.intent.action.SET_TIMER", spec.action)
        assertEquals(5400, spec.extras["android.intent.extra.alarm.LENGTH"])
        assertEquals(true, spec.extras["android.intent.extra.alarm.SKIP_UI"])
        assertEquals("tea", spec.extras["android.intent.extra.alarm.MESSAGE"])
        assertEquals("Timer set for 1 h 30 min, label \"tea\".", plan.okText)
    }

    @Test fun timerOutOfRangeIsInvalid() {
        assertTrue(MindToolPlans.plan("set_timer", mapOf("seconds" to 0)) is ToolPlan.Invalid)
        assertTrue(MindToolPlans.plan("set_timer", mapOf("seconds" to 86_401)) is ToolPlan.Invalid)
        assertTrue(MindToolPlans.plan("set_timer", emptyMap<String, Any>()) is ToolPlan.Invalid)
        assertTrue(MindToolPlans.plan("set_timer", mapOf("seconds" to 86_400)) is ToolPlan.Launch)
    }

    @Test fun showAlarmsOpensTheListAndClosesThePanel() {
        val plan = launch("show_alarms", null)
        assertEquals("android.intent.action.SHOW_ALARMS", plan.intents.single().action)
        assertTrue(plan.leavesPanel)
    }

    @Test fun nextAlarmReadsTheSystem() {
        assertEquals(ToolPlan.NextAlarm, MindToolPlans.plan("next_alarm", null))
    }

    @Test fun mapTriesYandexThen2gisThenGeo() {
        val plan = launch("open_map", mapOf("query" to " Tverskaya 1 & more "))
        assertEquals(3, plan.intents.size)
        assertEquals("android.intent.action.VIEW", plan.intents[0].action)
        assertEquals("yandexmaps://maps.yandex.ru/?text=Tverskaya%201%20%26%20more", plan.intents[0].data)
        assertEquals("dgis://2gis.ru/search/Tverskaya%201%20%26%20more", plan.intents[1].data)
        assertEquals("geo:0,0?q=Tverskaya%201%20%26%20more", plan.intents[2].data)
        assertTrue(plan.leavesPanel)
        assertEquals("The map is open with the search \"Tverskaya 1 & more\".", plan.okText)
    }

    @Test fun mapAppSettingChoosesTheOrder() {
        fun datas(app: String): List<String?> =
            launch("open_map", mapOf("query" to "cafe", "app" to app)).intents.map { it.data }
        val yandex = "yandexmaps://maps.yandex.ru/?text=cafe"
        val dgis = "dgis://2gis.ru/search/cafe"
        val geo = "geo:0,0?q=cafe"
        assertEquals(listOf(yandex, geo), datas("yandex"))
        assertEquals(listOf(dgis, geo), datas("2gis"))
        assertEquals(listOf(geo), datas("other"))
        assertEquals(listOf(yandex, dgis, geo), datas("auto"))
        assertEquals(listOf(yandex, dgis, geo), datas("bogus"))
    }

    @Test fun routeToAnAddress() {
        val plan = launch("open_map", mapOf("query" to "Тверская 1", "route" to true))
        assertEquals(3, plan.intents.size)
        assertEquals(
            "yandexmaps://maps.yandex.ru/?rtext=~%D0%A2%D0%B2%D0%B5%D1%80%D1%81%D0%BA%D0%B0%D1%8F%201&rtt=auto",
            plan.intents[0].data,
        )
        assertEquals(
            "dgis://2gis.ru/search/%D0%A2%D0%B2%D0%B5%D1%80%D1%81%D0%BA%D0%B0%D1%8F%201",
            plan.intents[1].data,
        )
        assertTrue(plan.leavesPanel)
        assertEquals(
            "The map is open with a route to \"Тверская 1\". If the app shows only a search, the user taps the route button.",
            plan.okText,
        )
    }

    @Test fun routeFromAnAddress() {
        val plan = launch(
            "open_map",
            mapOf("query" to "Tverskaya 1", "route" to true, "from" to " Arbat  5 ", "app" to "yandex"),
        )
        assertEquals(2, plan.intents.size)
        assertEquals("yandexmaps://maps.yandex.ru/?rtext=Arbat%205~Tverskaya%201&rtt=auto", plan.intents[0].data)
        assertEquals(
            "The map is open with a route from \"Arbat 5\" to \"Tverskaya 1\". " +
                "If the app shows only a search, the user taps the route button.",
            plan.okText,
        )
    }

    @Test fun fromAndStringRouteAreIgnoredWithoutRouteTrue() {
        val plan = launch("open_map", mapOf("query" to "cafe", "route" to "true", "from" to "Arbat 5"))
        assertEquals("yandexmaps://maps.yandex.ru/?text=cafe", plan.intents[0].data)
        assertEquals("The map is open with the search \"cafe\".", plan.okText)
    }

    @Test fun mapEncodesCyrillic() {
        val plan = launch("open_map", mapOf("query" to "Тверская 1"))
        assertEquals(
            "yandexmaps://maps.yandex.ru/?text=%D0%A2%D0%B2%D0%B5%D1%80%D1%81%D0%BA%D0%B0%D1%8F%201",
            plan.intents[0].data,
        )
    }

    @Test fun mapWithoutQueryIsInvalid() {
        assertTrue(MindToolPlans.plan("open_map", emptyMap<String, Any>()) is ToolPlan.Invalid)
        assertTrue(MindToolPlans.plan("open_map", mapOf("query" to "  ")) is ToolPlan.Invalid)
    }

    @Test fun unknownToolIsInvalid() {
        assertTrue(MindToolPlans.plan("web.search", null) is ToolPlan.Invalid)
    }

    @Test fun clockPadsWithZeros() {
        assertEquals("07:05", MindToolPlans.clock(7, 5))
        assertEquals("23:59", MindToolPlans.clock(23, 59))
    }

    @Test fun durationLeavesOutZeroParts() {
        assertEquals("5 min", MindToolPlans.duration(300))
        assertEquals("1 h 5 s", MindToolPlans.duration(3605))
        assertEquals("45 s", MindToolPlans.duration(45))
        assertEquals("24 h", MindToolPlans.duration(86_400))
        assertEquals("1 ч 30 мин", MindToolPlans.duration(5400, "ч", "мин", "с"))
    }

    @Test fun nextAlarmText() {
        assertEquals("No alarm is set.", MindToolPlans.nextAlarmText(null, ZoneOffset.UTC))
        assertEquals(
            "Next alarm: 2026-12-04 07:30.",
            MindToolPlans.nextAlarmText(1_796_369_400_000L, ZoneOffset.UTC),
        )
    }
}

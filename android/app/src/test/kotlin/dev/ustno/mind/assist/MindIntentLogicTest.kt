package dev.ustno.mind.assist

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MindIntentLogicTest {
    @Test
    fun missingIsOkWhenAllPartsAreTrue() {
        val result = mindMissingResult("a", listOf("x" to true, "y" to true))
        assertEquals("a", result.id)
        assertEquals(MindCheckStatus.OK, result.status)
        assertEquals("", result.reason)
    }

    @Test
    fun missingListsTheFalsePartsInOrder() {
        val result = mindMissingResult("a", listOf("x" to false, "y" to true, "z" to false))
        assertEquals(MindCheckStatus.WARN, result.status)
        assertEquals("missing: x, z", result.reason)
    }

    @Test
    fun anyIsOkWhenOnePartIsTrue() {
        val result = mindAnyResult("map", listOf("yandex" to false, "geo" to true))
        assertEquals(MindCheckStatus.OK, result.status)
        assertEquals("", result.reason)
    }

    @Test
    fun anyWarnsWhenNoPartIsTrueAndNamesAll() {
        val result = mindAnyResult("map", listOf("yandex" to false, "2gis" to false, "geo" to false))
        assertEquals(MindCheckStatus.WARN, result.status)
        assertEquals("none of: yandex, 2gis, geo", result.reason)
    }

    @Test
    fun anyOfNothingWarns() {
        assertEquals(MindCheckStatus.WARN, mindAnyResult("map", emptyList()).status)
    }

    @Test
    fun probesUseTheValuesOfTheTools() {
        assertEquals("android.intent.action.SET_ALARM", MindIntentProbes.ALARM.action)
        assertEquals("android.intent.action.SET_TIMER", MindIntentProbes.TIMER.action)
        assertEquals("android.intent.action.SHOW_ALARMS", MindIntentProbes.SHOW_ALARMS.action)
        assertTrue(MindIntentProbes.YANDEX_MAP.data!!.startsWith("yandexmaps://"))
        assertTrue(MindIntentProbes.DGIS_MAP.data!!.startsWith("dgis://"))
        assertTrue(MindIntentProbes.GEO_MAP.data!!.startsWith("geo:"))
        assertEquals("android.intent.action.INSERT", MindIntentProbes.NEW_EVENT.action)
        assertEquals("content://com.android.calendar/events", MindIntentProbes.NEW_EVENT.data)
        assertEquals("android.intent.action.DIAL", MindIntentProbes.DIAL.action)
        assertTrue(MindIntentProbes.DIAL.data!!.startsWith("tel:"))
        assertEquals("android.settings.WIFI_SETTINGS", MindIntentProbes.WIFI_SETTINGS.action)
        assertEquals("android.settings.BLUETOOTH_SETTINGS", MindIntentProbes.BLUETOOTH_SETTINGS.action)
        assertEquals("android.intent.action.VIEW", MindIntentProbes.OPEN_URL.action)
        assertTrue(MindIntentProbes.OPEN_URL.data!!.startsWith("https://"))
        assertEquals("android.intent.action.SEND", MindIntentProbes.SHARE.action)
        assertEquals("text/plain", MindIntentProbes.SHARE.type)
        assertNull(MindIntentProbes.SHARE.data)
    }

    @Test
    fun probesCarryNoExtrasAndNoChooser() {
        val all = listOf(
            MindIntentProbes.ALARM, MindIntentProbes.TIMER, MindIntentProbes.SHOW_ALARMS,
            MindIntentProbes.YANDEX_MAP, MindIntentProbes.DGIS_MAP, MindIntentProbes.GEO_MAP,
            MindIntentProbes.NEW_EVENT, MindIntentProbes.DIAL, MindIntentProbes.WIFI_SETTINGS,
            MindIntentProbes.BLUETOOTH_SETTINGS, MindIntentProbes.OPEN_URL, MindIntentProbes.SHARE
        )
        assertTrue(all.all { it.extras.isEmpty() && !it.chooser })
    }

    @Test
    fun registryAppendsTheExtraChecksAfterTheTrialCheck() {
        val extra = MindCheck("extra") { MindCheckResult("extra", MindCheckStatus.WARN, "missing: x") }
        val results = mindRunChecks(mindSelfChecks(listOf(extra)))
        assertEquals(listOf("self_check", "extra"), results.map { it.id })
        assertEquals(MindCheckStatus.WARN, results[1].status)
    }

    @Test
    fun registryWithoutArgumentsIsUnchanged() {
        assertEquals(listOf("self_check"), mindSelfChecks().map { it.id })
    }
}

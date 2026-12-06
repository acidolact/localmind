package dev.ustno.mind.tools

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MindPlacePlansTest {
    private fun launch(args: Map<String, Any?>?): ToolPlan.Launch = MindPlacePlans.plan("nearby_places", args) as ToolPlan.Launch

    @Test fun handlesOnlyNearbyPlaces() {
        assertTrue(MindPlacePlans.handles("nearby_places"))
        assertTrue(!MindPlacePlans.handles("open_map"))
        assertTrue(!MindPlacePlans.handles("where_am_i"))
    }

    @Test fun automaticTriesYandexThenDgisThenGeo() {
        val plan = launch(mapOf("query" to "pharmacy"))
        assertEquals(
            listOf(
                "yandexmaps://maps.yandex.ru/?text=pharmacy",
                "dgis://2gis.ru/search/pharmacy",
                "geo:0,0?q=pharmacy",
            ),
            plan.intents.map { it.data },
        )
        assertTrue(plan.intents.all { it.action == MindToolPlans.ACTION_VIEW })
        assertTrue(plan.leavesPanel)
    }

    @Test fun theMapSettingPicksTheApps() {
        assertEquals(2, launch(mapOf("query" to "cafe", "app" to "yandex")).intents.size)
        assertTrue(launch(mapOf("query" to "cafe", "app" to "yandex")).intents[0].data!!.startsWith("yandexmaps://"))
        assertTrue(launch(mapOf("query" to "cafe", "app" to "2gis")).intents[0].data!!.startsWith("dgis://"))
        assertEquals(listOf("geo:0,0?q=cafe"), launch(mapOf("query" to "cafe", "app" to "other")).intents.map { it.data })
    }

    @Test fun theQueryIsEncodedAndCleaned() {
        val plan = launch(mapOf("query" to "  24 hour   pharmacy "))
        assertEquals("geo:0,0?q=24%20hour%20pharmacy", plan.intents.last().data)
    }

    @Test fun aMissingQueryIsInvalid() {
        assertTrue(MindPlacePlans.plan("nearby_places", mapOf("query" to " ")) is ToolPlan.Invalid)
        assertTrue(MindPlacePlans.plan("nearby_places", null) is ToolPlan.Invalid)
        assertTrue(MindPlacePlans.plan("nearby_places", mapOf("query" to 5)) is ToolPlan.Invalid)
    }

    @Test fun anotherToolIsInvalid() {
        assertTrue(MindPlacePlans.plan("open_map", mapOf("query" to "cafe")) is ToolPlan.Invalid)
    }

    @Test fun theReplyHasNoPositionAndNoPermissionIsAsked() {
        val plan = launch(mapOf("query" to "cafe"))
        assertTrue(!Regex("\\d+\\.\\d{3,}").containsMatchIn(plan.okText))
        assertTrue(plan.intents.none { it.extras.isNotEmpty() })
    }
}

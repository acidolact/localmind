package dev.ustno.mind.tools

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MindAppPlansTest {
    private val chrome = AppEntry("Chrome", "com.android.chrome", "A")
    private val camera = AppEntry("Camera", "com.cam.one", "B")
    private val camera2 = AppEntry("Camera", "com.cam.two", "C")
    private val clock = AppEntry("Clock", "com.clock", "D")
    private val mail = AppEntry("Почта", "ru.mail", "E")

    @Test fun handlesOnlyAppTools() {
        assertTrue(MindAppPlans.handles("launch_app"))
        assertTrue(MindAppPlans.handles("do_not_disturb"))
        assertTrue(!MindAppPlans.handles("flashlight"))
    }

    @Test fun launchNeedsAName() {
        assertEquals(AppPlan.Launch("Chrome"), MindAppPlans.plan("launch_app", mapOf("name" to " Chrome ")))
        assertTrue(MindAppPlans.plan("launch_app", null) is AppPlan.Invalid)
        assertTrue(MindAppPlans.plan("launch_app", mapOf("name" to "  ")) is AppPlan.Invalid)
        assertTrue(MindAppPlans.plan("launch_app", mapOf("name" to 5)) is AppPlan.Invalid)
        assertTrue(MindAppPlans.plan("launch_app", mapOf("name" to "x".repeat(81))) is AppPlan.Invalid)
    }

    @Test fun dndNeedsAKnownMode() {
        assertEquals(AppPlan.Dnd("off"), MindAppPlans.plan("do_not_disturb", mapOf("mode" to " OFF ")))
        assertEquals(AppPlan.Dnd("priority"), MindAppPlans.plan("do_not_disturb", mapOf("mode" to "priority")))
        assertEquals(AppPlan.Dnd("alarms"), MindAppPlans.plan("do_not_disturb", mapOf("mode" to "alarms")))
        assertEquals(AppPlan.Dnd("total_silence"), MindAppPlans.plan("do_not_disturb", mapOf("mode" to "total_silence")))
        assertTrue(MindAppPlans.plan("do_not_disturb", null) is AppPlan.Invalid)
        assertTrue(MindAppPlans.plan("do_not_disturb", mapOf("mode" to "on")) is AppPlan.Invalid)
    }

    @Test fun unknownTool() {
        assertTrue(MindAppPlans.plan("nope", null) is AppPlan.Invalid)
    }

    @Test fun exactNameWinsOverContains() {
        val apps = listOf(chrome, AppEntry("Chrome Beta", "com.chrome.beta", "F"))
        assertEquals(AppMatch.One(chrome), MindAppPlans.match("chrome", apps))
    }

    @Test fun containsNameWhenNoExact() {
        assertEquals(AppMatch.One(clock), MindAppPlans.match("clo", listOf(chrome, clock)))
        assertEquals(AppMatch.One(mail), MindAppPlans.match("  ПОЧТА ", listOf(chrome, mail)))
    }

    @Test fun noMatchAndManyMatches() {
        assertEquals(AppMatch.None, MindAppPlans.match("zzz", listOf(chrome, clock)))
        assertEquals(AppMatch.None, MindAppPlans.match(" ", listOf(chrome)))
        assertEquals(AppMatch.Many(listOf(chrome, clock)), MindAppPlans.match("c", listOf(chrome, clock, mail)))
        assertEquals(AppMatch.Many(listOf(camera, camera2)), MindAppPlans.match("camera", listOf(camera, camera2)))
    }

    @Test fun onePackageCountsOnce() {
        val twin = AppEntry("Chrome", "com.android.chrome", "Z")
        assertEquals(AppMatch.One(chrome), MindAppPlans.match("chrome", listOf(chrome, twin)))
    }

    @Test fun manyTextListsNamesAndPackagesForEqualNames() {
        assertEquals(
            "Several apps fit: Camera (com.cam.one), Camera (com.cam.two). Ask the user which one to open.",
            MindAppPlans.manyText(listOf(camera, camera2)),
        )
        assertEquals(
            "Several apps fit: Chrome, Clock. Ask the user which one to open.",
            MindAppPlans.manyText(listOf(clock, chrome)),
        )
    }

    @Test fun manyTextCutsLongLists() {
        val apps = (1..7).map { AppEntry("App$it", "p$it", "a") }
        assertEquals(
            "Several apps fit: App1, App2, App3, App4, App5 and 2 more. Ask the user which one to open.",
            MindAppPlans.manyText(apps),
        )
    }

    @Test fun dndTexts() {
        assertEquals("Do Not Disturb is off.", MindAppPlans.dndText("off"))
        assertTrue(MindAppPlans.dndText("total_silence").contains("total silence"))
    }
}

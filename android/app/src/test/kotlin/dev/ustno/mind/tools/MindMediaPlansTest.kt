package dev.ustno.mind.tools

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MindMediaPlansTest {
    @Test fun handlesOnlyMediaControl() {
        assertTrue(MindMediaPlans.handles("media_control"))
        assertTrue(!MindMediaPlans.handles("set_volume"))
        assertTrue(!MindMediaPlans.handles("launch_app"))
    }

    @Test fun fourActionsAreAccepted() {
        for (action in listOf("play", "pause", "next", "previous")) {
            assertEquals(MediaPlan.Key(action), MindMediaPlans.plan("media_control", mapOf("action" to action)))
        }
    }

    @Test fun actionIsTrimmedAndLowercased() {
        assertEquals(MediaPlan.Key("next"), MindMediaPlans.plan("media_control", mapOf("action" to " NEXT ")))
    }

    @Test fun wrongActionIsInvalid() {
        assertTrue(MindMediaPlans.plan("media_control", null) is MediaPlan.Invalid)
        assertTrue(MindMediaPlans.plan("media_control", emptyMap<String, Any>()) is MediaPlan.Invalid)
        assertTrue(MindMediaPlans.plan("media_control", mapOf("action" to "stop")) is MediaPlan.Invalid)
        assertTrue(MindMediaPlans.plan("media_control", mapOf("action" to 1)) is MediaPlan.Invalid)
        assertTrue(MindMediaPlans.plan("media_control", mapOf("action" to "")) is MediaPlan.Invalid)
    }

    @Test fun unknownToolIsInvalid() {
        assertTrue(MindMediaPlans.plan("nope", mapOf("action" to "play")) is MediaPlan.Invalid)
    }
}

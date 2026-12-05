package dev.ustno.mind.tools

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MindDevicePlansTest {
    @Test fun handlesOnlyDeviceTools() {
        assertTrue(MindDevicePlans.handles("flashlight"))
        assertTrue(MindDevicePlans.handles("set_volume"))
        assertTrue(!MindDevicePlans.handles("set_alarm"))
    }

    @Test fun torchNeedsABoolean() {
        assertEquals(DevicePlan.Torch(true), MindDevicePlans.plan("flashlight", mapOf("on" to true)))
        assertEquals(DevicePlan.Torch(false), MindDevicePlans.plan("flashlight", mapOf("on" to false)))
        assertTrue(MindDevicePlans.plan("flashlight", mapOf("on" to "yes")) is DevicePlan.Invalid)
        assertTrue(MindDevicePlans.plan("flashlight", null) is DevicePlan.Invalid)
    }

    @Test fun volumeByLevelDefaultsToMedia() {
        assertEquals(DevicePlan.Volume("media", 40, null), MindDevicePlans.plan("set_volume", mapOf("level" to 40)))
        assertEquals(DevicePlan.Volume("ring", 0, null), MindDevicePlans.plan("set_volume", mapOf("level" to 0.0, "stream" to " Ring ")))
    }

    @Test fun volumeByDirection() {
        assertEquals(DevicePlan.Volume("alarm", null, "up"), MindDevicePlans.plan("set_volume", mapOf("direction" to "up", "stream" to "alarm")))
        assertEquals(DevicePlan.Volume("media", null, "down"), MindDevicePlans.plan("set_volume", mapOf("direction" to "DOWN")))
    }

    @Test fun levelWinsOverDirection() {
        assertEquals(DevicePlan.Volume("media", 70, null), MindDevicePlans.plan("set_volume", mapOf("level" to 70, "direction" to "up")))
    }

    @Test fun badVolumeArguments() {
        assertTrue(MindDevicePlans.plan("set_volume", null) is DevicePlan.Invalid)
        assertTrue(MindDevicePlans.plan("set_volume", mapOf("level" to 101)) is DevicePlan.Invalid)
        assertTrue(MindDevicePlans.plan("set_volume", mapOf("level" to -1)) is DevicePlan.Invalid)
        assertTrue(MindDevicePlans.plan("set_volume", mapOf("level" to 5.5)) is DevicePlan.Invalid)
        assertTrue(MindDevicePlans.plan("set_volume", mapOf("level" to "5")) is DevicePlan.Invalid)
        assertTrue(MindDevicePlans.plan("set_volume", mapOf("level" to 5, "stream" to "call")) is DevicePlan.Invalid)
        assertTrue(MindDevicePlans.plan("set_volume", mapOf("direction" to "left")) is DevicePlan.Invalid)
    }

    @Test fun unknownTool() {
        assertTrue(MindDevicePlans.plan("nope", null) is DevicePlan.Invalid)
    }

    @Test fun levelToIndex() {
        assertEquals(8, MindDevicePlans.levelToIndex(50, 15))
        assertEquals(0, MindDevicePlans.levelToIndex(0, 15))
        assertEquals(15, MindDevicePlans.levelToIndex(100, 15))
        assertEquals(1, MindDevicePlans.levelToIndex(1, 15))
        assertEquals(0, MindDevicePlans.levelToIndex(30, 0))
    }

    @Test fun indexToPercent() {
        assertEquals(53, MindDevicePlans.indexToPercent(8, 15))
        assertEquals(100, MindDevicePlans.indexToPercent(15, 15))
        assertEquals(0, MindDevicePlans.indexToPercent(0, 15))
        assertEquals(0, MindDevicePlans.indexToPercent(3, 0))
    }

    @Test fun stepIndex() {
        assertEquals(13, MindDevicePlans.stepIndex(10, 15, true))
        assertEquals(7, MindDevicePlans.stepIndex(10, 15, false))
        assertEquals(15, MindDevicePlans.stepIndex(14, 15, true))
        assertEquals(0, MindDevicePlans.stepIndex(1, 15, false))
        assertEquals(4, MindDevicePlans.stepIndex(3, 5, true))
        assertEquals(0, MindDevicePlans.stepIndex(3, 0, true))
    }
}

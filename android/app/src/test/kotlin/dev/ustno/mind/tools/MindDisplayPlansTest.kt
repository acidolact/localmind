package dev.ustno.mind.tools

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MindDisplayPlansTest {
    @Test fun handlesOnlyDisplayTools() {
        assertTrue(MindDisplayPlans.handles("set_brightness"))
        assertTrue(MindDisplayPlans.handles("set_theme"))
        assertTrue(!MindDisplayPlans.handles("set_volume"))
    }

    @Test fun brightnessByLevel() {
        assertEquals(DisplayPlan.Brightness(40), MindDisplayPlans.plan("set_brightness", mapOf("level" to 40)))
        assertEquals(DisplayPlan.Brightness(0), MindDisplayPlans.plan("set_brightness", mapOf("level" to 0.0)))
        assertEquals(DisplayPlan.Brightness(100), MindDisplayPlans.plan("set_brightness", mapOf("level" to 100L)))
        assertEquals(
            DisplayPlan.Brightness(30),
            MindDisplayPlans.plan("set_brightness", mapOf("level" to 30, "auto" to false)),
        )
    }

    @Test fun brightnessAuto() {
        assertEquals(DisplayPlan.Brightness(null), MindDisplayPlans.plan("set_brightness", mapOf("auto" to true)))
    }

    @Test fun wrongBrightnessArgumentsAreInvalid() {
        assertTrue(MindDisplayPlans.plan("set_brightness", null) is DisplayPlan.Invalid)
        assertTrue(MindDisplayPlans.plan("set_brightness", mapOf("auto" to false)) is DisplayPlan.Invalid)
        assertTrue(MindDisplayPlans.plan("set_brightness", mapOf("auto" to "yes")) is DisplayPlan.Invalid)
        assertTrue(MindDisplayPlans.plan("set_brightness", mapOf("auto" to true, "level" to 10)) is DisplayPlan.Invalid)
        assertTrue(MindDisplayPlans.plan("set_brightness", mapOf("level" to 101)) is DisplayPlan.Invalid)
        assertTrue(MindDisplayPlans.plan("set_brightness", mapOf("level" to -1)) is DisplayPlan.Invalid)
        assertTrue(MindDisplayPlans.plan("set_brightness", mapOf("level" to 5.5)) is DisplayPlan.Invalid)
        assertTrue(MindDisplayPlans.plan("set_brightness", mapOf("level" to "50")) is DisplayPlan.Invalid)
    }

    @Test fun themeKeepsLightAndDark() {
        assertEquals(DisplayPlan.Theme(true), MindDisplayPlans.plan("set_theme", mapOf("mode" to "dark")))
        assertEquals(DisplayPlan.Theme(false), MindDisplayPlans.plan("set_theme", mapOf("mode" to " Light ")))
    }

    @Test fun wrongThemeArgumentsAreInvalid() {
        assertTrue(MindDisplayPlans.plan("set_theme", null) is DisplayPlan.Invalid)
        assertTrue(MindDisplayPlans.plan("set_theme", mapOf("mode" to "auto")) is DisplayPlan.Invalid)
        assertTrue(MindDisplayPlans.plan("set_theme", mapOf("mode" to 1)) is DisplayPlan.Invalid)
        assertTrue(MindDisplayPlans.plan("other", mapOf("mode" to "dark")) is DisplayPlan.Invalid)
    }

    @Test fun levelToValueNeverGivesZero() {
        assertEquals(1, MindDisplayPlans.levelToValue(0))
        assertEquals(3, MindDisplayPlans.levelToValue(1))
        assertEquals(26, MindDisplayPlans.levelToValue(10))
        assertEquals(128, MindDisplayPlans.levelToValue(50))
        assertEquals(255, MindDisplayPlans.levelToValue(100))
    }

    @Test fun valueToPercentStaysInRange() {
        assertEquals(0, MindDisplayPlans.valueToPercent(0))
        assertEquals(0, MindDisplayPlans.valueToPercent(1))
        assertEquals(10, MindDisplayPlans.valueToPercent(26))
        assertEquals(50, MindDisplayPlans.valueToPercent(128))
        assertEquals(100, MindDisplayPlans.valueToPercent(255))
        assertEquals(100, MindDisplayPlans.valueToPercent(300))
    }

    @Test fun textsSayWhatHappened() {
        assertTrue(MindDisplayPlans.brightnessText(40).contains("40%"))
        assertTrue(MindDisplayPlans.themeText(true).contains("dark"))
        assertTrue(MindDisplayPlans.themeText(false).contains("light"))
        assertTrue(MindDisplayPlans.themeText(true).contains("whole phone"))
    }
}

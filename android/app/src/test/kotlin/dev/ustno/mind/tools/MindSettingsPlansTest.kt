package dev.ustno.mind.tools

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MindSettingsPlansTest {
    @Test fun handlesOnlyOpenSettings() {
        assertTrue(MindSettingsPlans.handles("open_settings"))
        assertTrue(!MindSettingsPlans.handles("media_control"))
        assertTrue(!MindSettingsPlans.handles("launch_app"))
    }

    @Test fun bothScreensAreKept() {
        assertEquals(SettingsPlan.Open("wifi"), MindSettingsPlans.plan("open_settings", mapOf("screen" to "wifi")))
        assertEquals(
            SettingsPlan.Open("bluetooth"),
            MindSettingsPlans.plan("open_settings", mapOf("screen" to " Bluetooth ")),
        )
    }

    @Test fun wrongScreenIsInvalid() {
        assertTrue(MindSettingsPlans.plan("open_settings", null) is SettingsPlan.Invalid)
        assertTrue(MindSettingsPlans.plan("open_settings", emptyMap<String, Any>()) is SettingsPlan.Invalid)
        assertTrue(MindSettingsPlans.plan("open_settings", mapOf("screen" to "nfc")) is SettingsPlan.Invalid)
        assertTrue(MindSettingsPlans.plan("open_settings", mapOf("screen" to 1)) is SettingsPlan.Invalid)
        assertTrue(MindSettingsPlans.plan("other", mapOf("screen" to "wifi")) is SettingsPlan.Invalid)
    }

    @Test fun openedTextSaysTheSwitchIsTheUsers() {
        val wifi = MindSettingsPlans.openedText("wifi")
        assertTrue(wifi.contains("Wi-Fi"))
        assertTrue(wifi.contains("Android 10"))
        assertTrue(MindSettingsPlans.openedText("bluetooth").contains("Bluetooth"))
    }
}

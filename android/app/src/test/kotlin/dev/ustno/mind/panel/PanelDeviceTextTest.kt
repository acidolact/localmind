package dev.ustno.mind.panel

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PanelDeviceTextTest {
    private fun call(name: String, args: Map<String, Any?> = emptyMap()) = QuickAskCall(name, null, null, null, args)

    @Test fun kindsOfDeviceTools() {
        assertEquals(DeviceTool.OpenUrl, PanelDeviceText.kind("open_url"))
        assertEquals(DeviceTool.Flashlight, PanelDeviceText.kind("flashlight"))
        assertEquals(DeviceTool.Volume, PanelDeviceText.kind("set_volume"))
        assertNull(PanelDeviceText.kind("set_alarm"))
        assertNull(PanelDeviceText.kind("web.fetch"))
    }

    @Test fun urlsKeepTheirOrder() {
        val args = mapOf("urls" to listOf("https://a.example/x", " https://b.example "))
        assertEquals(listOf("https://a.example/x", "https://b.example"), PanelDeviceText.urls(call("open_url", args)))
    }

    @Test fun badUrlsGiveNull() {
        assertNull(PanelDeviceText.urls(call("open_url")))
        assertNull(PanelDeviceText.urls(call("open_url", mapOf("urls" to listOf("ftp://a.example")))))
        assertNull(PanelDeviceText.urls(call("open_url", mapOf("urls" to emptyList<String>()))))
    }

    @Test fun detailIsOneAddressPerLine() {
        val args = mapOf("urls" to listOf("https://a.example/x", "https://b.example"))
        assertEquals("https://a.example/x\nhttps://b.example", PanelDeviceText.detail(call("open_url", args)))
        assertNull(PanelDeviceText.detail(call("open_url")))
        assertNull(PanelDeviceText.detail(call("flashlight", mapOf("on" to true))))
    }

    @Test fun torchNeedsABoolean() {
        assertEquals(true, PanelDeviceText.torch(call("flashlight", mapOf("on" to true))))
        assertEquals(false, PanelDeviceText.torch(call("flashlight", mapOf("on" to false))))
        assertNull(PanelDeviceText.torch(call("flashlight")))
        assertNull(PanelDeviceText.torch(call("flashlight", mapOf("on" to "yes"))))
    }

    @Test fun volumeByLevelUsesMediaByDefault() {
        val volume = PanelDeviceText.volume(call("set_volume", mapOf("level" to 30)))
        assertEquals("media", volume?.stream)
        assertEquals(30, volume?.level)
        assertNull(volume?.direction)
    }

    @Test fun volumeByDirectionOfAStream() {
        val volume = PanelDeviceText.volume(call("set_volume", mapOf("direction" to "down", "stream" to "ring")))
        assertEquals("ring", volume?.stream)
        assertNull(volume?.level)
        assertEquals("down", volume?.direction)
    }

    @Test fun badVolumeGivesNull() {
        assertNull(PanelDeviceText.volume(call("set_volume")))
        assertNull(PanelDeviceText.volume(call("set_volume", mapOf("level" to 150))))
        assertNull(PanelDeviceText.volume(call("set_volume", mapOf("level" to 10, "stream" to "radio"))))
    }
}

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
        assertEquals(DeviceTool.LaunchApp, PanelDeviceText.kind("launch_app"))
        assertEquals(DeviceTool.DoNotDisturb, PanelDeviceText.kind("do_not_disturb"))
        assertEquals(DeviceTool.Media, PanelDeviceText.kind("media_control"))
        assertEquals(DeviceTool.OpenSettings, PanelDeviceText.kind("open_settings"))
        assertEquals(DeviceTool.WhereAmI, PanelDeviceText.kind("where_am_i"))
        assertEquals(DeviceTool.Places, PanelDeviceText.kind("nearby_places"))
        assertEquals(DeviceTool.Share, PanelDeviceText.kind("share"))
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

    @Test fun appNameIsTrimmed() {
        assertEquals("Camera", PanelDeviceText.appName(call("launch_app", mapOf("name" to "  Camera "))))
    }

    @Test fun badAppNameGivesNull() {
        assertNull(PanelDeviceText.appName(call("launch_app")))
        assertNull(PanelDeviceText.appName(call("launch_app", mapOf("name" to "  "))))
        assertNull(PanelDeviceText.appName(call("launch_app", mapOf("name" to "a".repeat(81)))))
        assertNull(PanelDeviceText.appName(call("flashlight", mapOf("name" to "Camera"))))
    }

    @Test fun dndModeIsNormalized() {
        assertEquals("priority", PanelDeviceText.dndMode(call("do_not_disturb", mapOf("mode" to " Priority "))))
        assertEquals("off", PanelDeviceText.dndMode(call("do_not_disturb", mapOf("mode" to "off"))))
        assertEquals("alarms", PanelDeviceText.dndMode(call("do_not_disturb", mapOf("mode" to "alarms"))))
        assertEquals("total_silence", PanelDeviceText.dndMode(call("do_not_disturb", mapOf("mode" to "total_silence"))))
    }

    @Test fun badDndModeGivesNull() {
        assertNull(PanelDeviceText.dndMode(call("do_not_disturb")))
        assertNull(PanelDeviceText.dndMode(call("do_not_disturb", mapOf("mode" to "party"))))
        assertNull(PanelDeviceText.dndMode(call("launch_app", mapOf("mode" to "off"))))
    }

    @Test fun mediaActionIsNormalized() {
        assertEquals("play", PanelDeviceText.mediaAction(call("media_control", mapOf("action" to "Play"))))
        assertEquals("pause", PanelDeviceText.mediaAction(call("media_control", mapOf("action" to "pause"))))
        assertEquals("next", PanelDeviceText.mediaAction(call("media_control", mapOf("action" to " next "))))
        assertEquals("previous", PanelDeviceText.mediaAction(call("media_control", mapOf("action" to "previous"))))
    }

    @Test fun badMediaActionGivesNull() {
        assertNull(PanelDeviceText.mediaAction(call("media_control")))
        assertNull(PanelDeviceText.mediaAction(call("media_control", mapOf("action" to "stop"))))
        assertNull(PanelDeviceText.mediaAction(call("set_volume", mapOf("action" to "play"))))
    }

    @Test fun settingsScreenIsNormalized() {
        assertEquals("wifi", PanelDeviceText.settingsScreen(call("open_settings", mapOf("screen" to " WiFi "))))
        assertEquals("bluetooth", PanelDeviceText.settingsScreen(call("open_settings", mapOf("screen" to "bluetooth"))))
    }

    @Test fun badSettingsScreenGivesNull() {
        assertNull(PanelDeviceText.settingsScreen(call("open_settings")))
        assertNull(PanelDeviceText.settingsScreen(call("open_settings", mapOf("screen" to "nfc"))))
        assertNull(PanelDeviceText.settingsScreen(call("launch_app", mapOf("screen" to "wifi"))))
    }

    @Test fun whereAmINameIsFixed() {
        assertEquals("where_am_i", PanelDeviceText.WHERE_AM_I)
    }

    @Test fun placeQueryIsCleaned() {
        assertEquals("24 hour pharmacy", PanelDeviceText.placeQuery(call("nearby_places", mapOf("query" to "  24 hour   pharmacy "))))
        assertEquals("кафе", PanelDeviceText.placeQuery(call("nearby_places", mapOf("query" to "кафе"))))
        assertEquals("a+b", PanelDeviceText.placeQuery(call("nearby_places", mapOf("query" to "a+b"))))
    }

    @Test fun badPlaceCallGivesNull() {
        assertNull(PanelDeviceText.placeQuery(call("nearby_places")))
        assertNull(PanelDeviceText.placeQuery(call("nearby_places", mapOf("query" to "   "))))
        assertNull(PanelDeviceText.placeQuery(call("open_map", mapOf("query" to "cafe"))))
    }

    @Test fun shareTextIsTrimmedAndKeepsLines() {
        assertEquals("a\nb", PanelDeviceText.shareText(call("share", mapOf("text" to "  a\nb  "))))
    }

    @Test fun badShareCallGivesNull() {
        assertNull(PanelDeviceText.shareText(call("share")))
        assertNull(PanelDeviceText.shareText(call("share", mapOf("text" to "   "))))
        assertNull(PanelDeviceText.shareText(call("share", mapOf("text" to 5))))
        assertNull(PanelDeviceText.shareText(call("share", mapOf("text" to "x".repeat(4001)))))
        assertNull(PanelDeviceText.shareText(call("open_url", mapOf("text" to "hi"))))
        assertNull(PanelDeviceText.detail(call("share")))
    }

    @Test fun shareDetailIsTheText() {
        assertEquals("hello", PanelDeviceText.detail(call("share", mapOf("text" to "hello", "title" to "Hi"))))
    }

    @Test fun longShareTextIsCut() {
        val exact = "x".repeat(500)
        assertEquals(exact, PanelDeviceText.detail(call("share", mapOf("text" to exact))))
        val cut = PanelDeviceText.detail(call("share", mapOf("text" to "x".repeat(501))))
        assertEquals("x".repeat(500) + "…", cut)
        assertEquals(500 + 1, cut!!.length)
    }

    @Test fun shownCutsByCodePoints() {
        val text = "😀".repeat(501)
        val shown = PanelDeviceText.shown(text)
        assertEquals("😀".repeat(500) + "…", shown)
    }
}

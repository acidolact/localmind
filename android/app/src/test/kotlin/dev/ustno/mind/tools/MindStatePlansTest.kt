package dev.ustno.mind.tools

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MindStatePlansTest {
    private val gb = 1_073_741_824L

    private val snapshot = StateSnapshot(
        battery = BatteryInfo(80, true, "USB", false),
        storage = SpaceInfo(10 * gb, 100 * gb),
        ram = MemoryState(2 * gb, 8 * gb, false),
        network = NetworkState(true, "wifi", true),
        wifi = true,
        bluetooth = false,
    )

    @Test fun handlesOnlyDeviceState() {
        assertTrue(MindStatePlans.handles("device_state"))
        assertTrue(!MindStatePlans.handles("open_settings"))
    }

    @Test fun planKeepsKindsAndDefaultsToAll() {
        assertEquals(StatePlan.Read("all"), MindStatePlans.plan("device_state", null))
        assertEquals(StatePlan.Read("all"), MindStatePlans.plan("device_state", emptyMap<String, Any>()))
        assertEquals(StatePlan.Read("all"), MindStatePlans.plan("device_state", mapOf("what" to "  ")))
        assertEquals(StatePlan.Read("battery"), MindStatePlans.plan("device_state", mapOf("what" to " Battery ")))
        assertEquals(StatePlan.Read("ram"), MindStatePlans.plan("device_state", mapOf("what" to "ram")))
    }

    @Test fun wrongArgumentsAreInvalid() {
        assertTrue(MindStatePlans.plan("device_state", mapOf("what" to "nfc")) is StatePlan.Invalid)
        assertTrue(MindStatePlans.plan("device_state", mapOf("what" to 1)) is StatePlan.Invalid)
        assertTrue(MindStatePlans.plan("other", mapOf("what" to "all")) is StatePlan.Invalid)
    }

    @Test fun percentFollowsLevelAndScale() {
        assertEquals(50, MindStatePlans.percent(50, 100))
        assertEquals(25, MindStatePlans.percent(1, 4))
        assertEquals(-1, MindStatePlans.percent(-1, 100))
        assertEquals(-1, MindStatePlans.percent(10, 0))
        assertEquals(100, MindStatePlans.percent(150, 100))
    }

    @Test fun batteryTexts() {
        assertEquals("Battery: 80%, charging (USB).", MindStatePlans.batteryText(snapshot.battery))
        assertEquals(
            "Battery: 15%, not charging, power saver on.",
            MindStatePlans.batteryText(BatteryInfo(15, false, "", true)),
        )
        assertEquals("Battery: 99%, charging.", MindStatePlans.batteryText(BatteryInfo(99, true, "", false)))
        assertEquals("Battery: unknown.", MindStatePlans.batteryText(null))
        assertEquals("Battery: unknown.", MindStatePlans.batteryText(BatteryInfo(-1, false, "", false)))
    }

    @Test fun memoryAndStorageTexts() {
        assertEquals("Storage: 10.0 GB free of 100.0 GB.", MindStatePlans.storageText(snapshot.storage))
        assertEquals("Memory (RAM): 2.0 GB free of 8.0 GB.", MindStatePlans.ramText(snapshot.ram))
        assertEquals(
            "Memory (RAM): 2.0 GB free of 8.0 GB, the system reports low memory.",
            MindStatePlans.ramText(MemoryState(2 * gb, 8 * gb, true)),
        )
        assertEquals("Storage: unknown.", MindStatePlans.storageText(null))
        assertEquals("Memory (RAM): unknown.", MindStatePlans.ramText(null))
    }

    @Test fun networkAndSwitchTexts() {
        assertEquals("Network: connected via Wi-Fi.", MindStatePlans.networkText(snapshot.network))
        assertEquals(
            "Network: connected via mobile data, but the system has not confirmed that the internet works.",
            MindStatePlans.networkText(NetworkState(true, "mobile", false)),
        )
        assertEquals("Network: no internet connection.", MindStatePlans.networkText(NetworkState(false, "other", false)))
        assertEquals("Network: unknown.", MindStatePlans.networkText(null))
        assertEquals("Wi-Fi: on.", MindStatePlans.switchText("Wi-Fi", true))
        assertEquals("Bluetooth: off.", MindStatePlans.switchText("Bluetooth", false))
        assertEquals("Bluetooth: unknown.", MindStatePlans.switchText("Bluetooth", null))
    }

    @Test fun textHasOneLineForAKindAndAlwaysTheNote() {
        val battery = MindStatePlans.text("battery", snapshot).split("\n")
        assertEquals(2, battery.size)
        assertEquals("Battery: 80%, charging (USB).", battery[0])
        assertTrue(battery[1].startsWith("This is private"))
        val all = MindStatePlans.text("all", snapshot).split("\n")
        assertEquals(7, all.size)
        assertEquals("Bluetooth: off.", all[5])
        assertTrue(all[6].startsWith("This is private"))
    }
}

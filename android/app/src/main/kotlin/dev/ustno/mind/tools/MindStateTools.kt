package dev.ustno.mind.tools

import android.app.ActivityManager
import android.bluetooth.BluetoothManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.wifi.WifiManager
import android.os.BatteryManager
import android.os.Environment
import android.os.PowerManager
import android.os.StatFs
import dev.ustno.mind.assist.MindReport
import java.util.Locale

/** What a call of `device_state` turns into. */
sealed interface StatePlan {
    /** Read [what]: one of the kinds of [MindStatePlans], or `all`. */
    data class Read(val what: String) : StatePlan

    /** The arguments are wrong; [text] tells the model what to fix. */
    data class Invalid(val text: String) : StatePlan
}

/** The battery. [percent] is -1 when unknown; [source] is `AC`, `USB`, `wireless` or empty. */
data class BatteryInfo(val percent: Int, val charging: Boolean, val source: String, val powerSave: Boolean)

/** Free and total bytes of the storage for files. */
data class SpaceInfo(val freeBytes: Long, val totalBytes: Long)

/** The working memory (RAM). [low] is the system's own low-memory flag. */
data class MemoryState(val availBytes: Long, val totalBytes: Long, val low: Boolean)

/** The active network. [kind] is `wifi`, `mobile`, `ethernet`, `vpn` or `other`; [validated] is the system's check. */
data class NetworkState(val connected: Boolean, val kind: String, val validated: Boolean)

/** Everything one call may read; a part is null when it was not read or the phone did not give it. */
data class StateSnapshot(
    val battery: BatteryInfo?,
    val storage: SpaceInfo?,
    val ram: MemoryState?,
    val network: NetworkState?,
    val wifi: Boolean?,
    val bluetooth: Boolean?,
)

/**
 * Pure logic of the tool `device_state` (T56a): the argument check and the texts. No Android classes. The texts go
 * to the model, so they are English. The answer is private: the last line says so.
 */
object MindStatePlans {
    const val DEVICE_STATE = "device_state"

    const val ALL = "all"
    const val BATTERY = "battery"
    const val STORAGE = "storage"
    const val RAM = "ram"
    const val NETWORK = "network"
    const val WIFI = "wifi"
    const val BLUETOOTH = "bluetooth"

    private val KINDS = setOf(ALL, BATTERY, STORAGE, RAM, NETWORK, WIFI, BLUETOOTH)
    private const val BAD_WHAT = "what must be one of: all, battery, storage, ram, network, wifi, bluetooth."
    private const val PRIVATE = "This is private: do not put it into web searches or other tools unless the user asks."
    private const val BYTES_PER_GB = 1_073_741_824.0

    fun handles(tool: String): Boolean = tool == DEVICE_STATE

    /** A missing or blank `what` means `all`. */
    fun plan(tool: String, args: Map<*, *>?): StatePlan {
        if (tool != DEVICE_STATE) return StatePlan.Invalid("Unknown tool: $tool")
        val raw = args?.get("what") ?: return StatePlan.Read(ALL)
        val what = (raw as? String)?.trim()?.lowercase(Locale.ROOT) ?: return StatePlan.Invalid(BAD_WHAT)
        if (what.isEmpty()) return StatePlan.Read(ALL)
        if (what !in KINDS) return StatePlan.Invalid(BAD_WHAT)
        return StatePlan.Read(what)
    }

    /** The battery level in percent from the level and the scale of the system broadcast; -1 when unknown. */
    fun percent(level: Int, scale: Int): Int {
        if (level < 0 || scale <= 0) return -1
        return (level * 100 / scale).coerceIn(0, 100)
    }

    /** The reply text for [what]: one line per kind, then the privacy line. */
    fun text(what: String, state: StateSnapshot): String {
        val lines = when (what) {
            BATTERY -> listOf(batteryText(state.battery))
            STORAGE -> listOf(storageText(state.storage))
            RAM -> listOf(ramText(state.ram))
            NETWORK -> listOf(networkText(state.network))
            WIFI -> listOf(switchText("Wi-Fi", state.wifi))
            BLUETOOTH -> listOf(switchText("Bluetooth", state.bluetooth))
            else -> listOf(
                batteryText(state.battery),
                storageText(state.storage),
                ramText(state.ram),
                networkText(state.network),
                switchText("Wi-Fi", state.wifi),
                switchText("Bluetooth", state.bluetooth),
            )
        }
        return lines.joinToString("\n") + "\n" + PRIVATE
    }

    fun batteryText(battery: BatteryInfo?): String {
        if (battery == null || battery.percent < 0) return "Battery: unknown."
        val charge = when {
            !battery.charging -> "not charging"
            battery.source.isEmpty() -> "charging"
            else -> "charging (${battery.source})"
        }
        val saver = if (battery.powerSave) ", power saver on" else ""
        return "Battery: ${battery.percent}%, $charge$saver."
    }

    fun storageText(space: SpaceInfo?): String {
        if (space == null) return "Storage: unknown."
        return "Storage: ${gb(space.freeBytes)} free of ${gb(space.totalBytes)}."
    }

    fun ramText(memory: MemoryState?): String {
        if (memory == null) return "Memory (RAM): unknown."
        val low = if (memory.low) ", the system reports low memory" else ""
        return "Memory (RAM): ${gb(memory.availBytes)} free of ${gb(memory.totalBytes)}$low."
    }

    fun networkText(network: NetworkState?): String {
        if (network == null) return "Network: unknown."
        if (!network.connected) return "Network: no internet connection."
        val name = when (network.kind) {
            "wifi" -> "Wi-Fi"
            "mobile" -> "mobile data"
            "ethernet" -> "Ethernet"
            "vpn" -> "VPN"
            else -> "another network"
        }
        val unchecked = if (network.validated) "" else ", but the system has not confirmed that the internet works"
        return "Network: connected via $name$unchecked."
    }

    fun switchText(name: String, on: Boolean?): String = when (on) {
        null -> "$name: unknown."
        true -> "$name: on."
        false -> "$name: off."
    }

    private fun gb(bytes: Long): String = String.format(Locale.ROOT, "%.1f GB", bytes / BYTES_PER_GB)
}

/**
 * Runs the tool `device_state` for [MindAndroidTools] (T56a). It only reads: the battery (sticky system broadcast),
 * memory and storage, the active network, and whether Wi-Fi and Bluetooth are on. It changes nothing and needs only
 * the normal permissions `ACCESS_NETWORK_STATE` and `ACCESS_WIFI_STATE`, so nothing is asked. A part the phone
 * refuses to give is reported as unknown. The reply is the same map as in [MindAndroidTools.execute]: `ok`, `text`,
 * `code`. The report gets the tool name and the outcome only, never the values. Main thread only.
 */
object MindStateTools {
    fun run(app: Context, tool: String, args: Map<*, *>?): Map<String, Any?> {
        val reply = when (val plan = MindStatePlans.plan(tool, args)) {
            is StatePlan.Invalid -> answer(false, plan.text, "bad_args")
            is StatePlan.Read -> answer(true, MindStatePlans.text(plan.what, read(app, plan.what)), null)
        }
        MindReport.add("tool $tool ok=${reply["ok"]} code=${reply["code"]}")
        return reply
    }

    private fun answer(ok: Boolean, text: String, code: String?): Map<String, Any?> =
        mapOf("ok" to ok, "text" to text, "code" to code)

    private fun wants(what: String, kind: String): Boolean = what == MindStatePlans.ALL || what == kind

    private fun read(app: Context, what: String): StateSnapshot = StateSnapshot(
        battery = if (wants(what, MindStatePlans.BATTERY)) battery(app) else null,
        storage = if (wants(what, MindStatePlans.STORAGE)) storage() else null,
        ram = if (wants(what, MindStatePlans.RAM)) ram(app) else null,
        network = if (wants(what, MindStatePlans.NETWORK)) network(app) else null,
        wifi = if (wants(what, MindStatePlans.WIFI)) wifi(app) else null,
        bluetooth = if (wants(what, MindStatePlans.BLUETOOTH)) bluetooth(app) else null,
    )

    private fun battery(app: Context): BatteryInfo? {
        return try {
            val intent = app.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED)) ?: return null
            val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
            val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, -1)
            val status = intent.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
            val plugged = intent.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0)
            val source = when {
                (plugged and BatteryManager.BATTERY_PLUGGED_AC) != 0 -> "AC"
                (plugged and BatteryManager.BATTERY_PLUGGED_USB) != 0 -> "USB"
                (plugged and BatteryManager.BATTERY_PLUGGED_WIRELESS) != 0 -> "wireless"
                else -> ""
            }
            BatteryInfo(
                percent = MindStatePlans.percent(level, scale),
                charging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
                    status == BatteryManager.BATTERY_STATUS_FULL,
                source = source,
                powerSave = app.getSystemService(PowerManager::class.java)?.isPowerSaveMode ?: false,
            )
        } catch (e: RuntimeException) {
            null
        }
    }

    private fun storage(): SpaceInfo? {
        return try {
            val stat = StatFs(Environment.getDataDirectory().path)
            SpaceInfo(stat.availableBytes, stat.totalBytes)
        } catch (e: RuntimeException) {
            null
        }
    }

    private fun ram(app: Context): MemoryState? {
        return try {
            val manager = app.getSystemService(ActivityManager::class.java) ?: return null
            val info = ActivityManager.MemoryInfo()
            manager.getMemoryInfo(info)
            MemoryState(info.availMem, info.totalMem, info.lowMemory)
        } catch (e: RuntimeException) {
            null
        }
    }

    private fun network(app: Context): NetworkState? {
        return try {
            val manager = app.getSystemService(ConnectivityManager::class.java) ?: return null
            val active = manager.activeNetwork ?: return NetworkState(false, "other", false)
            val caps = manager.getNetworkCapabilities(active) ?: return NetworkState(false, "other", false)
            val kind = when {
                caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "wifi"
                caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "mobile"
                caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> "ethernet"
                caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN) -> "vpn"
                else -> "other"
            }
            NetworkState(
                connected = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET),
                kind = kind,
                validated = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED),
            )
        } catch (e: RuntimeException) {
            null
        }
    }

    private fun wifi(app: Context): Boolean? {
        return try {
            app.getSystemService(WifiManager::class.java)?.isWifiEnabled
        } catch (e: RuntimeException) {
            null
        }
    }

    /** `BluetoothAdapter.isEnabled` needs no permission for an app that targets Android 12 or newer. */
    private fun bluetooth(app: Context): Boolean? {
        return try {
            app.getSystemService(BluetoothManager::class.java)?.adapter?.isEnabled
        } catch (e: RuntimeException) {
            null
        }
    }
}

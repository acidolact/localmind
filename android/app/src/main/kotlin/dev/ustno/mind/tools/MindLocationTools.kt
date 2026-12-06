package dev.ustno.mind.tools

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.location.Geocoder
import android.location.LocationManager
import android.os.Handler
import android.os.Looper
import dev.ustno.mind.assist.MindReport
import dev.ustno.mind.panel.MindContactsActivity
import java.io.IOException
import java.util.Locale
import java.util.concurrent.atomic.AtomicBoolean

/** One known position of the phone. It never leaves the phone: only the address text is given to the model. */
data class LocationFix(val latitude: Double, val longitude: Double, val timeMillis: Long)

/** The parts of an address; any part may be empty. */
data class AddressParts(
    val street: String,
    val house: String,
    val district: String,
    val city: String,
    val region: String,
    val country: String,
)

/** Pure logic of the tool `where_am_i` (T34g1). No Android classes. The texts go to the model, so they are English. */
object MindLocationPlans {
    const val WHERE_AM_I = "where_am_i"

    /** A position older than this is called old in the reply. */
    const val OLD_AFTER_MILLIS = 10 * 60 * 1000L

    fun handles(tool: String): Boolean = tool == WHERE_AM_I

    /** The fix with the latest time; null when there are none. */
    fun newest(fixes: List<LocationFix>): LocationFix? = fixes.maxByOrNull { it.timeMillis }

    /**
     * The reply text for [parts]: street with house, district, city, region, country; empty and repeated parts are
     * left out. Null when no part is left. [ageMillis] is how old the position is.
     */
    fun addressText(parts: AddressParts, ageMillis: Long): String? {
        val street = listOf(parts.street, parts.house).map { it.trim() }.filter { it.isNotEmpty() }.joinToString(" ")
        val items = listOf(street, parts.district, parts.city, parts.region, parts.country)
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .distinct()
        if (items.isEmpty()) return null
        val age = if (ageMillis > OLD_AFTER_MILLIS) " The position is about ${ageMillis / 60_000} minutes old." else ""
        return "The user is near: ${items.joinToString(", ")}.$age " +
            "This is private: do not put it into web searches or other tools unless the user asks."
    }
}

/**
 * Runs the tool `where_am_i` for [MindAndroidTools] (T34g1): the newest known position of the phone turned into a
 * street address by the system geocoder. The person has already said yes in the panel. The location permission is
 * asked when the tool is first called, never at start. Coordinates stay in this object: the reply has the address
 * text only, and neither coordinates nor addresses are logged: the report gets the tool name and the outcome only.
 * The reply is the same map as in [MindAndroidTools.execute]: `ok`, `text`, `code`; it comes through [done] on the
 * main thread, because the address lookup runs on a worker thread. Main thread only.
 */
object MindLocationTools {
    private const val LOOKUP_MILLIS = 8_000L
    private const val NEED_LOCATION =
        "Location access is not allowed yet. The phone is asking the user now. " +
            "Tell the user to allow it and ask again."
    private const val NO_FIX =
        "The phone has no known position (location may be off, or the app may not see it right now). " +
            "Tell the user to turn location on and try again."
    private const val NO_ADDRESS = "The phone could not turn its position into an address. Tell the user."

    fun runAsync(app: Context, tool: String, done: (Map<String, Any?>) -> Unit) {
        if (!MindLocationPlans.handles(tool)) {
            finish(tool, answer(false, "Unknown tool: $tool", "bad_args"), done)
            return
        }
        if (!hasAccess(app)) {
            askPermission(app)
            finish(tool, answer(false, NEED_LOCATION, "need_permission"), done)
            return
        }
        val fix = lastFix(app)
        if (fix == null) {
            finish(tool, answer(false, NO_FIX, "failed"), done)
            return
        }
        lookup(app, tool, fix, done)
    }

    private fun answer(ok: Boolean, text: String, code: String?): Map<String, Any?> =
        mapOf("ok" to ok, "text" to text, "code" to code)

    private fun finish(tool: String, reply: Map<String, Any?>, done: (Map<String, Any?>) -> Unit) {
        MindReport.add("tool $tool ok=${reply["ok"]} code=${reply["code"]}")
        done(reply)
    }

    private fun hasAccess(app: Context): Boolean =
        app.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
            app.checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED

    /** The newest last known position of any provider; null when there is none. A provider that refuses is skipped. */
    @SuppressLint("MissingPermission")
    private fun lastFix(app: Context): LocationFix? {
        val manager = app.getSystemService(LocationManager::class.java) ?: return null
        val providers = listOf(
            LocationManager.GPS_PROVIDER,
            LocationManager.NETWORK_PROVIDER,
            LocationManager.PASSIVE_PROVIDER,
        )
        val fixes = providers.mapNotNull { provider ->
            try {
                manager.getLastKnownLocation(provider)
            } catch (e: RuntimeException) {
                null
            }
        }.map { LocationFix(it.latitude, it.longitude, it.time) }
        return MindLocationPlans.newest(fixes)
    }

    /** The geocoder may need the network and may hang, so it runs on a worker thread and the reply waits at most 8 s. */
    private fun lookup(app: Context, tool: String, fix: LocationFix, done: (Map<String, Any?>) -> Unit) {
        val main = Handler(Looper.getMainLooper())
        val replied = AtomicBoolean(false)
        val deliver: (Map<String, Any?>) -> Unit = { reply ->
            main.post { if (replied.compareAndSet(false, true)) finish(tool, reply, done) }
        }
        main.postDelayed({ deliver(answer(false, NO_ADDRESS, "failed")) }, LOOKUP_MILLIS)
        Thread {
            val parts = address(app, fix)
            val text = parts?.let { MindLocationPlans.addressText(it, System.currentTimeMillis() - fix.timeMillis) }
            deliver(if (text == null) answer(false, NO_ADDRESS, "failed") else answer(true, text, null))
        }.start()
    }

    private fun address(app: Context, fix: LocationFix): AddressParts? {
        if (!Geocoder.isPresent()) return null
        return try {
            @Suppress("DEPRECATION")
            val found = Geocoder(app, Locale.getDefault()).getFromLocation(fix.latitude, fix.longitude, 1)
            val first = found?.firstOrNull() ?: return null
            AddressParts(
                street = first.thoroughfare.orEmpty(),
                house = first.subThoroughfare.orEmpty(),
                district = first.subLocality.orEmpty(),
                city = first.locality.orEmpty(),
                region = first.adminArea.orEmpty(),
                country = first.countryName.orEmpty(),
            )
        } catch (e: IOException) {
            null
        } catch (e: RuntimeException) {
            null
        }
    }

    /**
     * Opens the see-through screen that asks for the location. From the panel the panel closes (it would cover the
     * system question) and the screen brings it back; from the app the screen only closes.
     */
    private fun askPermission(app: Context) {
        val intent = Intent(app, MindContactsActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            .putExtra(MindContactsActivity.EXTRA_PERMISSION, Manifest.permission.ACCESS_FINE_LOCATION)
        try {
            if (MindToolLauncher.startInPanel(intent.putExtra(MindContactsActivity.EXTRA_PANEL, true))) {
                MindToolLauncher.closePanel()
                return
            }
        } catch (e: RuntimeException) {
            // The assistant window may be gone already: start from the app as below.
        }
        try {
            app.startActivity(intent.putExtra(MindContactsActivity.EXTRA_PANEL, false))
        } catch (e: RuntimeException) {
            // The question cannot be shown; the reply already tells the person to allow the access.
        }
    }
}

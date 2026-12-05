package dev.ustno.mind.messages

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.os.Build
import android.provider.Settings
import dev.ustno.mind.assist.MindReport
import io.flutter.plugin.common.BinaryMessenger
import io.flutter.plugin.common.MethodChannel
import java.io.File

/**
 * The "Messages" block of the assistant settings: whether notification access is on, a button to the system page,
 * and the values of the notification journal (on or off, days to keep). The journal itself is T32g: here only the
 * values are kept, and [clearJournal] deletes the file the journal will use. No message text passes through here.
 */
object MindMessageSettings {
    const val CHANNEL = "dev.ustno.mind/messages_settings"
    const val JOURNAL_FILE = "mind_message_journal.json"
    const val DEFAULT_DAYS = 7
    val DAY_CHOICES = listOf(1, 3, 7, 30)
    private const val PREFS = "mind_messages_prefs"
    private const val KEY_JOURNAL = "journal_on"
    private const val KEY_DAYS = "journal_days"

    /** [days] when it is one of [DAY_CHOICES], else [DEFAULT_DAYS]. */
    fun daysFrom(days: Int?): Int = if (days != null && days in DAY_CHOICES) days else DEFAULT_DAYS

    /** Android 13+ keeps the access switch grey for apps outside the store until "Allow restricted settings". */
    fun restrictedHint(sdk: Int): Boolean = sdk >= 33

    /** Whether the owner turned the journal on; off by default. */
    fun journalOn(context: Context): Boolean = prefs(context).getBoolean(KEY_JOURNAL, false)

    /** Days to keep journal records. */
    fun journalDays(context: Context): Int = daysFrom(prefs(context).getInt(KEY_DAYS, DEFAULT_DAYS))

    /** Deletes the journal file, if there is one. */
    fun clearJournal(context: Context) {
        runCatching { File(context.noBackupFilesDir, JOURNAL_FILE).delete() }
    }

    /** Listens on the engine of [messenger]. Safe to call again for the same engine: the handler is replaced. */
    fun attach(messenger: BinaryMessenger, context: Context) {
        val app = context.applicationContext
        MethodChannel(messenger, CHANNEL).setMethodCallHandler { call, result ->
            when (call.method) {
                "state" -> result.success(
                    mapOf(
                        "allowed" to MindNotes.isAllowed(app),
                        "connected" to MindNotes.isConnected(),
                        "restricted" to restrictedHint(Build.VERSION.SDK_INT),
                        "journalOn" to journalOn(app),
                        "journalDays" to journalDays(app),
                    )
                )
                "openAccess" -> result.success(openAccess(app))
                "setJournal" -> {
                    val on = call.argument<Boolean>("on") == true
                    prefs(app).edit().putBoolean(KEY_JOURNAL, on).apply()
                    if (!on) clearJournal(app)
                    result.success(null)
                }
                "setDays" -> {
                    prefs(app).edit().putInt(KEY_DAYS, daysFrom(call.argument<Int>("days"))).apply()
                    result.success(null)
                }
                "clearJournal" -> {
                    clearJournal(app)
                    result.success(null)
                }
                else -> result.notImplemented()
            }
        }
    }

    /** Opens the access page of Mind, or the list of all apps when that page is missing; false if neither opens. */
    private fun openAccess(context: Context): Boolean {
        val pages = ArrayList<Intent>()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            pages.add(
                Intent(Settings.ACTION_NOTIFICATION_LISTENER_DETAIL_SETTINGS).putExtra(
                    Settings.EXTRA_NOTIFICATION_LISTENER_COMPONENT_NAME,
                    MindNotes.component(context).flattenToString()
                )
            )
        }
        pages.add(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
        for (page in pages) {
            try {
                context.startActivity(page.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                MindReport.add("notes access page opened")
                return true
            } catch (_: ActivityNotFoundException) {
                // Try the next page.
            } catch (_: SecurityException) {
                // Try the next page.
            }
        }
        MindReport.add("notes access page: none opened")
        return false
    }

    private fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
}

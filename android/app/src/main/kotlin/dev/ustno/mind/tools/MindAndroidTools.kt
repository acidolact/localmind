package dev.ustno.mind.tools

import android.Manifest
import android.app.AlarmManager
import android.content.ActivityNotFoundException
import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.CalendarContract
import dev.ustno.mind.assist.MindReport
import dev.ustno.mind.panel.PanelHolder
import dev.ustno.mind.panel.UndoAction
import io.flutter.plugin.common.BinaryMessenger
import io.flutter.plugin.common.MethodChannel
import java.time.ZoneId
import pro.momin.localmind.R

/**
 * How an activity is started for a phone tool. While the assistant panel is on screen `MindSession` binds itself
 * here, so the intent starts from the assistant window (`startAssistantActivity`); otherwise the app starts it.
 * Main thread only.
 */
object MindToolLauncher {
    private var owner: Any? = null
    private var starter: ((Intent) -> Unit)? = null
    private var closer: (() -> Unit)? = null

    fun bind(owner: Any, start: (Intent) -> Unit, close: () -> Unit) {
        this.owner = owner
        starter = start
        closer = close
    }

    /** Forgets the binding of [owner]; a binding of a newer owner stays. */
    fun unbind(owner: Any) {
        if (this.owner !== owner) return
        this.owner = null
        starter = null
        closer = null
    }

    internal fun startInPanel(intent: Intent): Boolean {
        val start = starter ?: return false
        start(intent)
        return true
    }

    internal fun closePanel() {
        closer?.invoke()
    }
}

/**
 * Runs the phone tools of the assistant (alarm, timer, map) for the Dart side over `dev.ustno.mind/android_tools`.
 * The person has already said yes in the panel (or the tool only reads). The reply is a map: `ok` (Boolean), `text`
 * (for the model, English), `code` (null, `bad_args`, `no_app` or `failed`). Alarm, timer and question texts are
 * never logged: the report gets the tool name and the outcome only. Main thread only.
 */
object MindAndroidTools {
    const val CHANNEL = "dev.ustno.mind/android_tools"

    private const val REFUSED = "The phone refused to start the action. Tell the user."
    private const val NO_CALENDAR = "The phone does not give the calendar. Tell the user."
    private const val ASKING_ACCESS =
        "Calendar access is not allowed yet. The phone is asking the user now. " +
            "Tell the user to allow it and ask again."
    private const val NO_ACCESS_SCREEN =
        "Calendar access is not allowed. Tell the user to allow Calendar for this app in the phone settings."

    private enum class Started { Yes, NoApp, Failed }

    /** Listens on the engine of [messenger]. Safe to call again for the same engine: the handler is replaced. */
    fun attach(messenger: BinaryMessenger, context: Context) {
        val app = context.applicationContext
        MethodChannel(messenger, CHANNEL).setMethodCallHandler { call, result ->
            if (call.method != "run") {
                result.notImplemented()
            } else {
                val tool = call.argument<String>("tool") ?: ""
                val args = call.argument<Map<*, *>>("args")
                // Mind: where_am_i (T34g1) answers later, after the address lookup.
                if (MindLocationPlans.handles(tool)) {
                    MindLocationTools.runAsync(app, tool) { reply -> result.success(reply) }
                } else {
                    result.success(execute(app, tool, args))
                }
            }
        }
    }

    fun execute(app: Context, tool: String, args: Map<*, *>?): Map<String, Any?> {
        // Mind: the contact tools (T30) have their own plans and report lines.
        if (MindContactPlans.handles(tool)) return MindContactTools.run(app, tool, args)
        // Mind: the message tools (T32) read the notifications and send replies; own plans and report lines.
        if (MindMessagePlans.handles(tool)) return MindMessageTools.run(app, tool, args)
        // Mind: read_sms (T32h) reads the SMS inbox; own plans and report lines.
        if (MindSmsPlans.handles(tool)) return MindSmsTools.run(app, tool, args)
        // Mind: flashlight and set_volume (T34a) have their own plans and report lines.
        if (MindDevicePlans.handles(tool)) return MindDeviceTools.run(app, tool, args)
        // Mind: launch_app and do_not_disturb (T34b) have their own plans and report lines.
        if (MindAppPlans.handles(tool)) return MindAppTools.run(app, tool, args)
        // Mind: media_control (T34c) has its own plan and report line.
        if (MindMediaPlans.handles(tool)) return MindMediaTools.run(app, tool, args)
        // Mind: open_settings (T34f) opens the Wi-Fi or Bluetooth settings screen; own plan and report line.
        if (MindSettingsPlans.handles(tool)) return MindSettingsTools.run(app, tool, args)
        // Mind: device_state (T56a) reads the battery, memory, network, Wi-Fi and Bluetooth; own plan and report line.
        if (MindStatePlans.handles(tool)) return MindStateTools.run(app, tool, args)
        // Mind: app_usage (T56a2) lists the apps by foreground time (Usage access); own plan and report line.
        if (MindUsagePlans.handles(tool)) return MindUsageTools.run(app, tool, args)
        // Mind: set_brightness and set_theme (T56b) change the brightness (WRITE_SETTINGS) and the theme of Mind; own plans and report lines.
        if (MindDisplayPlans.handles(tool)) return MindDisplayTools.run(app, tool, args)
        // Mind: open_url (T51c) opens each address with ACTION_VIEW; own plans and report lines.
        if (MindUrlPlans.handles(tool)) return MindUrlTools.run(app, tool, args)
        // Mind: share (T54c) opens the system share sheet; own plan and report line.
        if (MindSharePlans.handles(tool)) return MindShareTools.run(app, tool, args)
        // Mind: clipboard_read and clipboard_write (T56c) read and set the clipboard text; own plans and report lines.
        if (MindClipboardPlans.handles(tool)) return MindClipboardTools.run(app, tool, args)
        // Mind: find_file (T56d) looks for a file by name in the folder the person picked; own plan and report line.
        if (MindFilePlans.handles(tool)) return MindFileTools.run(app, tool, args)
        // Mind: nearby_places (T34g2) opens a map search near the user; own plan and report line.
        if (MindPlacePlans.handles(tool)) return MindPlaceTools.run(app, tool, args)
        // Mind: set_reminder, list_reminders and cancel_reminder (T53b) use exact alarms; own plans and report lines.
        if (MindReminderPlans.handles(tool)) return MindReminderTools.run(app, tool, args)
        // Mind: remember_note, list_notes and delete_note (T53c) keep notes in private preferences; own plans and report lines.
        if (MindNotePlans.handles(tool)) return MindNoteTools.run(app, tool, args)
        val reply = when (val plan = MindToolPlans.plan(tool, args)) {
            is ToolPlan.Invalid -> answer(false, plan.text, "bad_args")
            ToolPlan.NextAlarm -> nextAlarm(app)
            is ToolPlan.Launch -> launch(app, plan)
            is ToolPlan.ReadCalendar -> readCalendar(app, plan)
        }
        MindReport.add("tool $tool ok=${reply["ok"]} code=${reply["code"]}")
        // Mind (T64d): the summary line after set_alarm and set_timer.
        if (reply["ok"] == true) showSummary(app, tool, args)
        return reply
    }

    /**
     * Mind (T64d): the summary line of a set alarm or timer. The alarm gets "Undo" only when a clock app can take
     * ACTION_DISMISS_ALARM and the alarm does not repeat; the timer has no undo (a timer is dismissed only by a link
     * that the clock app does not give back).
     */
    private fun showSummary(app: Context, tool: String, args: Map<*, *>?) {
        if (tool != MindToolPlans.SET_ALARM && tool != MindToolPlans.SET_TIMER) return
        val plan = MindToolPlans.plan(tool, args) as? ToolPlan.Launch ?: return
        val spec = plan.intents.firstOrNull() ?: return
        val time = MindToolSummaries.alarmTime(spec)
        if (time != null) {
            val dismiss = MindToolSummaries.dismissAlarmIntent(spec)
            val undo = if (dismiss != null && app.packageManager.resolveActivity(toIntent(dismiss), 0) != null) {
                UndoAction { done -> done(dismissAlarm(app, dismiss)) }
            } else {
                null
            }
            PanelHolder.summaryShown(app.getString(R.string.mind_summary_alarm, time), undo)
            return
        }
        val seconds = MindToolSummaries.timerSeconds(spec) ?: return
        val length = MindToolPlans.duration(
            seconds,
            app.getString(R.string.mind_unit_hour),
            app.getString(R.string.mind_unit_minute),
            app.getString(R.string.mind_unit_second),
        )
        PanelHolder.summaryShown(app.getString(R.string.mind_summary_timer, length), null)
    }

    /** Mind (T64d): sends [dismiss] to the clock app. True when the app took it; the dismissal itself is not checked. */
    private fun dismissAlarm(app: Context, dismiss: IntentSpec): Boolean {
        val plan = ToolPlan.Launch(intents = listOf(dismiss), okText = "", noAppText = "", leavesPanel = false)
        return launch(app, plan)["ok"] == true
    }

    private fun answer(ok: Boolean, text: String, code: String?): Map<String, Any?> =
        mapOf("ok" to ok, "text" to text, "code" to code)

    private fun nextAlarm(app: Context): Map<String, Any?> {
        val manager = app.getSystemService(AlarmManager::class.java)
            ?: return answer(false, "The phone does not give the next alarm.", "failed")
        val millis = try {
            manager.nextAlarmClock?.triggerTime
        } catch (e: SecurityException) {
            return answer(false, "The phone does not give the next alarm.", "failed")
        }
        return answer(true, MindToolPlans.nextAlarmText(millis, ZoneId.systemDefault()), null)
    }

    private fun readCalendar(app: Context, plan: ToolPlan.ReadCalendar): Map<String, Any?> {
        if (app.checkSelfPermission(Manifest.permission.READ_CALENDAR) != PackageManager.PERMISSION_GRANTED) {
            return askCalendarAccess(app)
        }
        val events = try {
            queryEvents(app, plan)
        } catch (e: RuntimeException) {
            // Includes SecurityException when the permission was taken back meanwhile.
            return answer(false, NO_CALENDAR, "failed")
        }
        return answer(true, MindCalendarPlans.eventsText(events, ZoneId.systemDefault(), plan.first, plan.days), null)
    }

    /** The panel closes, the system question shows, the panel comes back; the person asks again. */
    private fun askCalendarAccess(app: Context): Map<String, Any?> {
        val intent = Intent(app, MindCalendarAccessActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (start(app, intent) != Started.Yes) return answer(false, NO_ACCESS_SCREEN, "no_permission")
        MindToolLauncher.closePanel()
        return answer(false, ASKING_ACCESS, "no_permission")
    }

    /** At most [MindCalendarPlans.MAX_EVENTS] plus one event, so the text can say that more exist. */
    private fun queryEvents(app: Context, plan: ToolPlan.ReadCalendar): List<CalendarEvent> {
        val uri = CalendarContract.Instances.CONTENT_BY_DAY_URI.buildUpon()
        ContentUris.appendId(uri, MindCalendarPlans.julianDay(plan.first).toLong())
        ContentUris.appendId(uri, MindCalendarPlans.julianDay(plan.first.plusDays(plan.days - 1L)).toLong())
        val projection = arrayOf(
            CalendarContract.Instances.TITLE,
            CalendarContract.Instances.BEGIN,
            CalendarContract.Instances.END,
            CalendarContract.Instances.ALL_DAY,
            CalendarContract.Instances.EVENT_LOCATION,
        )
        val events = mutableListOf<CalendarEvent>()
        app.contentResolver.query(uri.build(), projection, null, null, CalendarContract.Instances.BEGIN + " ASC")
            ?.use { cursor ->
                while (events.size <= MindCalendarPlans.MAX_EVENTS && cursor.moveToNext()) {
                    events.add(
                        CalendarEvent(
                            title = cursor.getString(0).orEmpty(),
                            beginMillis = cursor.getLong(1),
                            endMillis = cursor.getLong(2),
                            allDay = cursor.getInt(3) != 0,
                            location = cursor.getString(4).orEmpty(),
                        ),
                    )
                }
            }
        return events
    }

    // Mind: internal, the contact tools (T30) start the dialer the same way.
    internal fun launch(app: Context, plan: ToolPlan.Launch): Map<String, Any?> {
        var noApp = false
        for (spec in plan.intents) {
            when (start(app, toIntent(spec))) {
                Started.Yes -> {
                    if (plan.leavesPanel) MindToolLauncher.closePanel()
                    return answer(true, plan.okText, null)
                }
                Started.NoApp -> noApp = true
                Started.Failed -> return answer(false, REFUSED, "failed")
            }
        }
        return if (noApp) {
            answer(false, plan.noAppText, "no_app")
        } else {
            answer(false, REFUSED, "failed")
        }
    }

    private fun start(app: Context, intent: Intent): Started {
        try {
            if (MindToolLauncher.startInPanel(intent)) return Started.Yes
        } catch (e: ActivityNotFoundException) {
            return Started.NoApp
        } catch (e: RuntimeException) {
            // The assistant window may be gone already: start from the app as below.
        }
        return try {
            app.startActivity(intent)
            Started.Yes
        } catch (e: ActivityNotFoundException) {
            Started.NoApp
        } catch (e: RuntimeException) {
            Started.Failed
        }
    }

    private fun toIntent(spec: IntentSpec): Intent {
        val intent = Intent(spec.action)
        // Mind: setType would drop the data, so both go together (T54c).
        val mimeType = spec.type
        val dataText = spec.data
        if (dataText != null && mimeType != null) {
            intent.setDataAndType(Uri.parse(dataText), mimeType)
        } else if (dataText != null) {
            intent.data = Uri.parse(dataText)
        } else if (mimeType != null) {
            intent.type = mimeType
        }
        for ((key, value) in spec.extras) {
            when (value) {
                is Int -> intent.putExtra(key, value)
                is Boolean -> intent.putExtra(key, value)
                is Long -> intent.putExtra(key, value)
                is String -> intent.putExtra(key, value)
                is List<*> -> intent.putIntegerArrayListExtra(key, ArrayList(value.filterIsInstance<Int>()))
            }
        }
        // Mind: the system chooser wraps the intent (T54c).
        if (spec.chooser) return Intent.createChooser(intent, null).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
}

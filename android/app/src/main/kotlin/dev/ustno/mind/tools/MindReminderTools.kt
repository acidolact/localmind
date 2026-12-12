package dev.ustno.mind.tools

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.annotation.RequiresApi
import androidx.core.app.NotificationCompat
import dev.ustno.mind.assist.MindReport
import dev.ustno.mind.panel.MindContactsActivity
import dev.ustno.mind.panel.PanelHolder
import dev.ustno.mind.panel.UndoAction
import java.time.ZoneId
import pro.momin.localmind.MainActivity
import pro.momin.localmind.R

/**
 * Runs the tools `set_reminder`, `list_reminders` and `cancel_reminder` for [MindAndroidTools] (T53b). A reminder is
 * an exact alarm (`AlarmManager.setExactAndAllowWhileIdle`) that wakes [MindReminderReceiver]; the list lives in
 * [MindReminderPrefs]. The person has already said yes in the panel (or the tool only reads). The reply is the same
 * map as in [MindAndroidTools.execute]: `ok`, `text`, `code`. Reminder texts are never logged: the report gets the
 * tool name and the outcome only. Main thread only.
 */
object MindReminderTools {
    internal const val EXTRA_ID = "mind_reminder_id"
    private const val CHANNEL_ID = "mind_reminders"
    private const val NOTIFICATION_TAG = "mind_reminder"

    private const val REFUSED = "The phone refused to set the reminder. Tell the user."
    private const val ASKING_ACCESS =
        "Exact alarms are not allowed yet. The phone shows the setting now. " +
            "Tell the user to allow Alarms and reminders for this app and ask again."
    private const val NEED_NOTIFICATIONS =
        "Notifications are not allowed yet, so a reminder could not be shown. The phone is asking the user now. " +
            "Tell the user to allow notifications and ask again. The reminder was not set."
    private const val NO_ACCESS_SCREEN =
        "Exact alarms are not allowed. Tell the user to allow Alarms and reminders for this app in the phone settings."

    fun run(app: Context, tool: String, args: Map<*, *>?): Map<String, Any?> {
        val zone = ZoneId.systemDefault()
        val now = System.currentTimeMillis()
        val reply = when (val plan = MindReminderPlans.plan(tool, args, now, zone)) {
            is ReminderPlan.Invalid -> answer(false, plan.text, "bad_args")
            ReminderPlan.ShowAll -> {
                val pending = MindReminderStore.pending(MindReminderPrefs.load(app), now)
                answer(true, MindReminderPlans.listText(pending, zone), null)
            }
            is ReminderPlan.Create -> create(app, plan, now, zone)
            is ReminderPlan.Cancel -> cancel(app, plan.id)
        }
        MindReport.add("tool $tool ok=${reply["ok"]} code=${reply["code"]}")
        return reply
    }

    private fun answer(ok: Boolean, text: String, code: String?): Map<String, Any?> =
        mapOf("ok" to ok, "text" to text, "code" to code)

    private fun create(app: Context, plan: ReminderPlan.Create, now: Long, zone: ZoneId): Map<String, Any?> {
        // Mind (T53g): from Android 13 the notification needs its own permission; without it nothing is set.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            app.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            askNotificationPermission(app)
            return answer(false, NEED_NOTIFICATIONS, "need_permission")
        }
        val kept = MindReminderStore.pending(MindReminderPrefs.load(app), now)
        val added = MindReminderStore.add(kept, plan.atMillis, plan.text)
            ?: return answer(false, MindReminderPlans.fullText(), "failed")
        val manager = app.getSystemService(AlarmManager::class.java) ?: return answer(false, REFUSED, "failed")
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !manager.canScheduleExactAlarms()) {
            return askExactAccess(app)
        }
        val reminder = added.last()
        if (!schedule(app, manager, reminder)) return answer(false, REFUSED, "failed")
        MindReminderPrefs.save(app, added)
        // Mind (T64b): the summary line "Reminder set for 18:00 · Undo"; the text of the reminder is not in it.
        PanelHolder.summaryShown(
            app.getString(R.string.mind_summary_reminder, MindToolSummaries.timeLabel(reminder.atMillis, now, zone)),
            UndoAction { done -> done(undoReminder(app, reminder)) },
        )
        return answer(true, MindReminderPlans.createdText(reminder, zone), null)
    }

    /** Mind (T64b): takes back the reminder just set: the alarm is cancelled and it leaves the list. False when it is gone. */
    private fun undoReminder(app: Context, reminder: Reminder): Boolean {
        val rest = MindToolSummaries.withoutReminder(MindReminderPrefs.load(app), reminder) ?: return false
        app.getSystemService(AlarmManager::class.java)?.cancel(alarmIntent(app, reminder.id))
        MindReminderPrefs.save(app, rest)
        return true
    }

    private fun cancel(app: Context, id: Long): Map<String, Any?> {
        val list = MindReminderPrefs.load(app)
        val found = list.firstOrNull { it.id == id }
        val rest = MindReminderStore.remove(list, id)
        if (found == null || rest == null) return answer(false, MindReminderPlans.notFoundText(id), "bad_args")
        app.getSystemService(AlarmManager::class.java)?.cancel(alarmIntent(app, id))
        MindReminderPrefs.save(app, rest)
        return answer(true, MindReminderPlans.cancelledText(found), null)
    }

    /**
     * Opens the see-through screen that asks for the notifications (as in [MindLocationTools]). From the panel the
     * panel closes and the screen brings it back; from the app the screen only closes.
     */
    private fun askNotificationPermission(app: Context) {
        val intent = Intent(app, MindContactsActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            .putExtra(MindContactsActivity.EXTRA_PERMISSION, Manifest.permission.POST_NOTIFICATIONS)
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
            // The question cannot be shown; the reply already tells the person to allow the notifications.
        }
    }

    /** The panel closes, the system screen with the switch shows; the person allows it and asks again. */
    @RequiresApi(Build.VERSION_CODES.S)
    private fun askExactAccess(app: Context): Map<String, Any?> {
        val intent = Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:" + app.packageName))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        val started = try {
            if (!MindToolLauncher.startInPanel(intent)) app.startActivity(intent)
            true
        } catch (e: RuntimeException) {
            false
        }
        if (!started) return answer(false, NO_ACCESS_SCREEN, "no_permission")
        MindToolLauncher.closePanel()
        return answer(false, ASKING_ACCESS, "no_permission")
    }

    /** The broadcast that wakes [MindReminderReceiver]. It carries the id only, never the text. */
    private fun alarmIntent(app: Context, id: Long): PendingIntent {
        val intent = Intent(app, MindReminderReceiver::class.java)
            .setData(Uri.parse("mind-reminder://$id"))
            .putExtra(EXTRA_ID, id)
        return PendingIntent.getBroadcast(
            app,
            id.toInt(),
            intent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
    }

    /** Sets the exact alarm of [reminder]; false when the phone does not allow it. */
    internal fun schedule(app: Context, manager: AlarmManager, reminder: Reminder): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !manager.canScheduleExactAlarms()) return false
        return try {
            manager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, reminder.atMillis, alarmIntent(app, reminder.id))
            true
        } catch (e: SecurityException) {
            false
        }
    }

    /** Shows the notification of [reminder]; a tap opens the app. */
    internal fun showNotification(app: Context, reminder: Reminder) {
        val manager = app.getSystemService(NotificationManager::class.java) ?: return
        manager.createNotificationChannel(
            NotificationChannel(
                CHANNEL_ID,
                app.getString(R.string.mind_reminder_channel),
                NotificationManager.IMPORTANCE_HIGH,
            ),
        )
        val open = PendingIntent.getActivity(
            app,
            reminder.id.toInt(),
            Intent(app, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val notification = NotificationCompat.Builder(app, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_popup_reminder)
            .setContentTitle(app.getString(R.string.mind_reminder_title))
            .setContentText(reminder.text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(reminder.text))
            .setContentIntent(open)
            .setAutoCancel(true)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .build()
        try {
            manager.notify(NOTIFICATION_TAG, reminder.id.toInt(), notification)
        } catch (e: SecurityException) {
            // The notification permission was taken back: nothing to show.
        }
    }
}

/** The alarm of a reminder went off (T53b): shows the notification and forgets the reminder. */
class MindReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val id = intent.getLongExtra(MindReminderTools.EXTRA_ID, 0L)
        if (id < 1L) return
        val app = context.applicationContext
        val list = MindReminderPrefs.load(app)
        val reminder = list.firstOrNull { it.id == id } ?: return
        MindReminderTools.showNotification(app, reminder)
        MindReminderPrefs.save(app, list.filter { it.id != id })
    }
}

/**
 * The phone started again (T53b): the alarms are gone, so the reminders that are still ahead are set once more.
 * A reminder whose time passed while the phone was off is shown now.
 */
class MindReminderBootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED) return
        val app = context.applicationContext
        val list = MindReminderPrefs.load(app)
        if (list.isEmpty()) return
        val manager = app.getSystemService(AlarmManager::class.java) ?: return
        val now = System.currentTimeMillis()
        for (reminder in list) {
            if (reminder.atMillis <= now) {
                MindReminderTools.showNotification(app, reminder)
            } else {
                MindReminderTools.schedule(app, manager, reminder)
            }
        }
        MindReminderPrefs.save(app, MindReminderStore.pending(list, now))
    }
}

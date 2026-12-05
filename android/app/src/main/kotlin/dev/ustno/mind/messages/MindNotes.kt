package dev.ustno.mind.messages

import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Person
import android.app.RemoteInput
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.provider.Telephony
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import dev.ustno.mind.assist.MindReport

/** What [MindNotes.reply] did. */
enum class ReplyResult { Sent, NoAccess, Gone, NoReplyButton, Failed }

/**
 * The message notifications for the assistant: access state, the messages on screen now, the reply through the
 * reply button of a notification. Message texts and names are private: they are never logged or stored here, the
 * report gets counts and outcomes only. Main thread only.
 */
object MindNotes {
    /** Value of `Settings.Secure.ENABLED_NOTIFICATION_LISTENERS` (a hidden constant), read on Android 8.0 only. */
    private const val ENABLED_LISTENERS = "enabled_notification_listeners"

    @Volatile
    private var listener: NotificationListenerService? = null

    internal fun connected(service: NotificationListenerService) {
        listener = service
        MindReport.add("notes listener connected, messages=${messages(service).size}")
    }

    internal fun disconnected(service: NotificationListenerService) {
        if (listener !== service) return
        listener = null
        MindReport.add("notes listener disconnected")
    }

    fun component(context: Context): ComponentName = ComponentName(context, MindNotificationListener::class.java)

    /** Whether the owner gave Mind notification access in the system settings. */
    fun isAllowed(context: Context): Boolean {
        val component = component(context)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            val manager = context.getSystemService(NotificationManager::class.java) ?: return false
            return manager.isNotificationListenerAccessGranted(component)
        }
        val enabled = Settings.Secure.getString(context.contentResolver, ENABLED_LISTENERS) ?: return false
        return enabled.split(':').any { ComponentName.unflattenFromString(it) == component }
    }

    /** Whether the system has bound the listener, so [messages] and [reply] can work. */
    fun isConnected(): Boolean = listener != null

    /** The message notifications on screen now, newest first; empty without access. */
    fun messages(context: Context): List<MessageNote> {
        val own = context.packageName
        val sms = Telephony.Sms.getDefaultSmsPackage(context)
        return active()
            .filter { it.packageName != own }
            .mapNotNull { MindMessageNotes.parse(fieldsOf(it), sms) }
            .sortedByDescending { it.time }
    }

    /** The message of one posted notification for the journal; null for other notifications and those of Mind. */
    internal fun noteOf(context: Context, sbn: StatusBarNotification): MessageNote? {
        if (sbn.packageName == context.packageName) return null
        return MindMessageNotes.parse(fieldsOf(sbn), Telephony.Sms.getDefaultSmsPackage(context))
    }

    /** Sends [text] through the reply button of the notification [key]. */
    fun reply(context: Context, key: String, text: String): ReplyResult {
        if (listener == null) return ReplyResult.NoAccess
        val sbn = active().firstOrNull { it.key == key } ?: return ReplyResult.Gone
        val action = replyAction(sbn.notification) ?: return ReplyResult.NoReplyButton
        val pending: PendingIntent = action.actionIntent ?: return ReplyResult.NoReplyButton
        val inputs = action.remoteInputs.orEmpty()
        val results = Bundle()
        for (input in inputs) {
            if (input.allowFreeFormInput) results.putCharSequence(input.resultKey, text)
        }
        val intent = Intent()
        RemoteInput.addResultsToIntent(inputs, intent, results)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            RemoteInput.setResultsSource(intent, RemoteInput.SOURCE_FREE_FORM_INPUT)
        }
        return try {
            pending.send(context, 0, intent)
            ReplyResult.Sent
        } catch (e: PendingIntent.CanceledException) {
            ReplyResult.Gone
        } catch (e: RuntimeException) {
            ReplyResult.Failed
        }
    }

    private fun active(): List<StatusBarNotification> {
        val service = listener ?: return emptyList()
        return try {
            service.activeNotifications?.toList().orEmpty()
        } catch (e: RuntimeException) {
            // SecurityException when the access was just taken away.
            emptyList()
        }
    }

    private fun fieldsOf(sbn: StatusBarNotification): NoteFields {
        val notification = sbn.notification
        val extras = notification.extras ?: Bundle.EMPTY
        return NoteFields(
            key = sbn.key,
            pkg = sbn.packageName,
            postTime = sbn.postTime,
            category = notification.category,
            title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString(),
            text = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString(),
            bigText = extras.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString(),
            conversationTitle = extras.getCharSequence(Notification.EXTRA_CONVERSATION_TITLE)?.toString(),
            lines = linesOf(extras),
            isSummary = (notification.flags and Notification.FLAG_GROUP_SUMMARY) != 0,
            isOngoing = sbn.isOngoing,
            canReply = replyAction(notification) != null,
            phoneUri = phoneUriOf(extras),
        )
    }

    /** The messages of a MessagingStyle notification. Each is a Bundle with `text`, `time` and `sender`. */
    @Suppress("DEPRECATION")
    private fun linesOf(extras: Bundle): List<NoteLine> {
        val items = extras.getParcelableArray(Notification.EXTRA_MESSAGES) ?: return emptyList()
        return items.mapNotNull { item ->
            val bundle = item as? Bundle ?: return@mapNotNull null
            val sender = bundle.getCharSequence("sender")?.toString()
            NoteLine(sender, bundle.getCharSequence("text")?.toString(), bundle.getLong("time"))
        }
    }

    /** The first `tel:` address among the people of the notification, or null. */
    @Suppress("DEPRECATION")
    private fun phoneUriOf(extras: Bundle): String? {
        val uris = mutableListOf<String>()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            extras.getParcelableArrayList<Person>(Notification.EXTRA_PEOPLE_LIST)?.forEach { person ->
                person?.uri?.let { uris.add(it) }
            }
        }
        extras.getStringArray(Notification.EXTRA_PEOPLE)?.filterNotNull()?.let { uris.addAll(it) }
        return uris.firstOrNull { it.startsWith("tel:") }
    }

    /** The action with a free text field: the one marked as reply first, then any; the watch actions last. */
    @Suppress("DEPRECATION")
    private fun replyAction(notification: Notification): Notification.Action? {
        val actions = notification.actions.orEmpty().toList() + Notification.WearableExtender(notification).actions
        val typed = actions.filter { action -> action.remoteInputs.orEmpty().any { it.allowFreeFormInput } }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            typed.firstOrNull { it.semanticAction == Notification.Action.SEMANTIC_ACTION_REPLY }?.let { return it }
        }
        return typed.firstOrNull()
    }
}

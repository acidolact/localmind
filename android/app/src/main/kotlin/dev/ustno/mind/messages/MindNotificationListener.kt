package dev.ustno.mind.messages

import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification

/**
 * The system binds this service only after the owner turns on notification access for Mind in the settings. It
 * keeps nothing unless the owner turned the notification journal on: then [onNotificationPosted] adds the message
 * to the journal file. [MindNotes] reads the notifications on screen when the assistant asks.
 */
class MindNotificationListener : NotificationListenerService() {
    override fun onListenerConnected() {
        super.onListenerConnected()
        MindNotes.connected(this)
    }

    override fun onListenerDisconnected() {
        MindNotes.disconnected(this)
        super.onListenerDisconnected()
    }

    override fun onDestroy() {
        MindNotes.disconnected(this)
        super.onDestroy()
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        if (sbn == null) return
        try {
            if (!MindMessageSettings.journalOn(this)) return
            MindNotes.noteOf(this, sbn)?.let { MindMessageJournalStore.record(this, it) }
        } catch (_: RuntimeException) {
            // A bad notification must not stop the service. Nothing is logged: the texts are private.
        }
    }
}

package dev.ustno.mind.messages

import android.service.notification.NotificationListenerService

/**
 * The system binds this service only after the owner turns on notification access for Mind in the settings. It
 * keeps nothing: [MindNotes] reads the notifications on screen when the assistant asks.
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
}

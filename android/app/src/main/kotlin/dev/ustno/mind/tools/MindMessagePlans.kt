package dev.ustno.mind.tools

import dev.ustno.mind.messages.MessageApp
import dev.ustno.mind.messages.MessageNote
import dev.ustno.mind.messages.MindMessageNotes
import dev.ustno.mind.messages.MindReplyPlans

/** What a message tool call turns into. */
sealed interface MessageToolPlan {
    /** Tell the messages from the notifications; [name] and [app] narrow the list (null: no filter). */
    data class Read(val name: String?, val app: MessageApp?) : MessageToolPlan

    /** Send [text] to the chat [chat] (null: only [phone] is known), optionally to the number [phone]. */
    data class Reply(val chat: String?, val app: MessageApp?, val text: String, val phone: String?) : MessageToolPlan

    /** Tell whether notification access works; when it is off, open the phone settings page for it. */
    data object Access : MessageToolPlan

    /** The arguments are wrong; [text] tells the model what to fix. */
    data class Invalid(val text: String) : MessageToolPlan
}

/** Which chat a reply goes to. */
sealed interface ChatChoice {
    /** [note] is the newest notification of the chat; null when only a phone number is known. */
    data class One(val note: MessageNote?) : ChatChoice

    /** No single chat: [text] goes to the model with [code]. */
    data class Say(val text: String, val code: String) : ChatChoice
}

/**
 * Pure logic of the message tools `read_messages`, `reply_message` and `messages_access`: argument checks, the chat
 * choice, texts for the model. No Android classes. The texts go to the model, so they are English. Message texts,
 * names and numbers are private: they are never logged here.
 */
object MindMessagePlans {
    const val READ_MESSAGES = "read_messages"
    const val REPLY_MESSAGE = "reply_message"
    const val MESSAGES_ACCESS = "messages_access"

    /** Values of `Settings.ACTION_NOTIFICATION_LISTENER_DETAIL_SETTINGS` (API 30) and `..._LISTENER_SETTINGS`. */
    const val ACTION_LISTENER_DETAIL = "android.settings.NOTIFICATION_LISTENER_DETAIL_SETTINGS"
    const val ACTION_LISTENER_LIST = "android.settings.ACTION_NOTIFICATION_LISTENER_SETTINGS"

    /** Value of `Settings.EXTRA_NOTIFICATION_LISTENER_COMPONENT_NAME`. */
    const val EXTRA_LISTENER_COMPONENT = "android.provider.extra.NOTIFICATION_LISTENER_COMPONENT_NAME"

    const val NO_ACCESS =
        "Notification access is off, so the messages are not visible. Tell the user to allow it for this app, " +
            "or call messages_access to open the phone settings page."
    const val NOT_CONNECTED =
        "Notification access is on but the phone has not connected it yet. Tell the user to try again in a minute."
    const val ACCESS_OK = "Notification access is on and connected. Messages can be read and answered."
    const val ACCESS_OPENED =
        "Notification access is off. The phone settings page for it is open. Tell the user to switch it on for " +
            "this app there. If the switch is grey, Android needs \"Allow restricted settings\" in the app info " +
            "menu first."
    const val NO_SETTINGS = "The phone has no settings page for notification access. Tell the user."
    const val GONE =
        "The notification is gone, so the reply was not sent. Call read_messages and try again, or tell the user."
    const val NO_BUTTON = "The notification has no reply button, so the reply was not sent. Tell the user."
    const val NO_APP = "No app on this phone can take the reply. Tell the user."
    const val BAD_APP = "app must be one of: sms, telegram, whatsapp, missed_call, other."
    const val BAD_PHONE = "phone must be a phone number with 3 to 15 digits."
    const val NO_TARGET = "chat or phone is required: whom to answer. Ask the user whom."
    const val MAX_NAME = 80
    private const val MAX_SHOWN = 5

    fun handles(tool: String): Boolean = tool == READ_MESSAGES || tool == REPLY_MESSAGE || tool == MESSAGES_ACCESS

    fun plan(tool: String, args: Map<*, *>?): MessageToolPlan = when (tool) {
        READ_MESSAGES -> read(args)
        REPLY_MESSAGE -> reply(args)
        MESSAGES_ACCESS -> MessageToolPlan.Access
        else -> MessageToolPlan.Invalid("Unknown tool: $tool")
    }

    private fun read(args: Map<*, *>?): MessageToolPlan {
        val app = appArg(args)
        if (app.bad) return MessageToolPlan.Invalid(BAD_APP)
        return MessageToolPlan.Read(MindMessageNotes.clean(args?.get("name") as? String, MAX_NAME), app.value)
    }

    private fun reply(args: Map<*, *>?): MessageToolPlan {
        val app = appArg(args)
        if (app.bad) return MessageToolPlan.Invalid(BAD_APP)
        val rawPhone = (args?.get("phone") as? String)?.trim().orEmpty()
        val phone = MindMessageNotes.phone(rawPhone.ifEmpty { null })
        if (rawPhone.isNotEmpty() && phone == null) return MessageToolPlan.Invalid(BAD_PHONE)
        val chat = MindMessageNotes.clean(args?.get("chat") as? String, MAX_NAME)
        if (chat == null && phone == null) return MessageToolPlan.Invalid(NO_TARGET)
        val text = MindReplyPlans.draft(args?.get("text") as? String)
            ?: return MessageToolPlan.Invalid(MindReplyPlans.NO_TEXT)
        return MessageToolPlan.Reply(chat, app.value, text, phone)
    }

    private class AppArg(val value: MessageApp?, val bad: Boolean)

    private fun appArg(args: Map<*, *>?): AppArg {
        val raw = (args?.get("app") as? String)?.trim()?.lowercase(java.util.Locale.ROOT).orEmpty()
        if (raw.isEmpty()) return AppArg(null, false)
        val app = MessageApp.values().firstOrNull { it.id == raw }
        return AppArg(app, app == null)
    }

    /** The text of `read_messages` for the model. */
    fun readText(notes: List<MessageNote>, name: String?, app: MessageApp?, now: Long): String {
        val found = MindMessageNotes.matches(notes, name, app)
        if (found.isEmpty() && notes.isNotEmpty() && (name != null || app != null)) {
            return "No message matches the filter among the ${notes.size} message notifications."
        }
        return MindMessageNotes.summary(found, now)
    }

    /**
     * The chat for a reply to [chat]. Only the chat title is compared, not the sender: a group chat is never chosen
     * because a person in it matches. [phone] (when given) is the fallback when no chat is found.
     */
    fun chooseChat(notes: List<MessageNote>, chat: String?, app: MessageApp?, phone: String?): ChatChoice {
        if (chat == null) return ChatChoice.One(null)
        val titles = notes.map { it.copy(sender = MindMessageNotes.SELF) }
        val found = MindMessageNotes.matches(titles, chat, app)
        if (found.isEmpty()) {
            if (phone != null) return ChatChoice.One(null)
            return ChatChoice.Say(
                "No chat \"$chat\" among the message notifications. Call read_messages to see the chats, " +
                    "or ask the user for the phone number.",
                "no_chat",
            )
        }
        val chats = found.distinctBy { it.app to it.chat }
        if (chats.size > 1) {
            val shown = chats.take(MAX_SHOWN).joinToString("; ") { "${it.chat} (${it.app.id})" }
            return ChatChoice.Say(
                "Several chats match \"$chat\": $shown. Ask the user which one, then call reply_message " +
                    "with that exact chat name and its app.",
                "ambiguous",
            )
        }
        return ChatChoice.One(found.first().let { hit -> notes.first { it.key == hit.key } })
    }

    /** The settings page of Mind's notification access; the list of all apps when the page is missing. */
    fun accessLaunch(component: String): ToolPlan.Launch = ToolPlan.Launch(
        intents = listOf(
            IntentSpec(ACTION_LISTENER_DETAIL, extras = mapOf(EXTRA_LISTENER_COMPONENT to component)),
            IntentSpec(ACTION_LISTENER_LIST),
        ),
        okText = ACCESS_OPENED,
        noAppText = NO_SETTINGS,
        leavesPanel = true,
    )
}

package dev.ustno.mind.messages

import java.net.URLEncoder

/** An intent described without Android classes, so unit tests can read it. [extras] are String extras. */
data class ReplyIntent(
    val action: String,
    val data: String? = null,
    val type: String? = null,
    val pkg: String? = null,
    val extras: Map<String, String> = emptyMap(),
)

/** How a reply the person has approved is sent. The texts go to the model, so they are English. */
sealed interface ReplyPlan {
    /** Send [text] through the reply button of the notification [key]: nothing more to tap. */
    data class Inline(val key: String, val chat: String, val text: String) : ReplyPlan
    /** Open the first of [intents] that an app handles, with [text] ready: the person taps Send there. */
    data class Open(val intents: List<ReplyIntent>, val chat: String, val text: String, val okText: String) : ReplyPlan
    /** No way to send; [text] tells the model why. */
    data class Invalid(val text: String) : ReplyPlan
}

/** Cleans the draft and picks the way to send it: the notification reply, then one-tap links. */
object MindReplyPlans {
    const val MAX_DRAFT = 1000
    const val ACTION_SENDTO = "android.intent.action.SENDTO"
    const val ACTION_SEND = "android.intent.action.SEND"
    const val ACTION_VIEW = "android.intent.action.VIEW"
    /** Value of `Intent.EXTRA_TEXT`. */
    const val EXTRA_TEXT = "android.intent.extra.TEXT"
    /** The message text of `smsto:` that SMS apps read. */
    const val EXTRA_SMS_BODY = "sms_body"
    const val WHATSAPP_LINK = "https://wa.me/"
    const val NO_TEXT = "text is required: write the reply first."
    const val NO_WAY = "This chat has no reply button and no phone number, so the reply cannot be sent. Tell the user."
    private val SPACES = Regex("[ \\t]+")
    private val BLANK_LINES = Regex("\\n{3,}")

    /** The draft without extra spaces and blank lines, at most [MAX_DRAFT] characters; null when empty. */
    fun draft(raw: String?): String? {
        val text = raw?.replace("\r\n", "\n")?.replace(SPACES, " ")?.replace(BLANK_LINES, "\n\n")?.trim()
            ?: return null
        return text.take(MAX_DRAFT).trimEnd().ifEmpty { null }
    }

    /**
     * How to send [rawText] to the chat of [note] (null: no notification, only [rawPhone]). Order: the reply button of
     * the notification; WhatsApp link with the text; share to the messenger app; SMS app with the text (`smsto:`).
     */
    fun plan(note: MessageNote?, rawText: String?, rawPhone: String?): ReplyPlan {
        val text = draft(rawText) ?: return ReplyPlan.Invalid(NO_TEXT)
        if (note != null && note.canReply && note.app != MessageApp.MissedCall) {
            return ReplyPlan.Inline(note.key, note.chat, text)
        }
        val phone = MindMessageNotes.phone(rawPhone) ?: note?.phone
        val chat = note?.chat ?: phone ?: ""
        val app = note?.app
        return when {
            app == MessageApp.WhatsApp && phone != null ->
                ReplyPlan.Open(listOf(whatsApp(phone, text)), chat, text, tapSend("WhatsApp", chat))
            note != null && (app == MessageApp.Telegram || app == MessageApp.WhatsApp || app == MessageApp.Other) ->
                ReplyPlan.Open(listOf(share(note.pkg, text)), chat, text, pickChat(note.app.id))
            phone != null -> ReplyPlan.Open(listOf(sms(phone, text)), chat, text, tapSend("The messages app", chat))
            else -> ReplyPlan.Invalid(NO_WAY)
        }
    }

    /** `smsto:` with the text: the SMS app opens the thread of [phone] with the text typed in. */
    fun sms(phone: String, text: String): ReplyIntent =
        ReplyIntent(ACTION_SENDTO, data = "smsto:$phone", extras = mapOf(EXTRA_SMS_BODY to text))

    /** `https://wa.me/<number>?text=`; a Russian `8XXXXXXXXXX` becomes `7XXXXXXXXXX`, as the link needs the country. */
    fun whatsApp(phone: String, text: String): ReplyIntent {
        var digits = phone.filter { it in '0'..'9' }
        if (digits.length == 11 && digits.startsWith("8")) digits = "7" + digits.substring(1)
        return ReplyIntent(ACTION_VIEW, data = WHATSAPP_LINK + digits + "?text=" + encode(text))
    }

    /** Share [text] to the app [pkg]: the person picks the chat there. */
    fun share(pkg: String, text: String): ReplyIntent =
        ReplyIntent(ACTION_SEND, type = "text/plain", pkg = pkg, extras = mapOf(EXTRA_TEXT to text))

    private fun tapSend(app: String, chat: String) = "$app is open with the reply to $chat. The user taps Send there."
    private fun pickChat(app: String) = "The $app app is open with the reply. The user picks the chat and taps Send."
    private fun encode(text: String): String = URLEncoder.encode(text, "UTF-8").replace("+", "%20")
}

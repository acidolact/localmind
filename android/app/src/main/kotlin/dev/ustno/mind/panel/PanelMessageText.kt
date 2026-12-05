package dev.ustno.mind.panel

import dev.ustno.mind.messages.MessageApp
import dev.ustno.mind.messages.MessageNote
import dev.ustno.mind.messages.MindReplyPlans
import dev.ustno.mind.messages.ReplyPlan
import dev.ustno.mind.tools.ChatChoice
import dev.ustno.mind.tools.MessageToolPlan
import dev.ustno.mind.tools.MindMessagePlans

/** The message tools the panel words itself for (T32e). */
enum class MessageTool { Read, Reply, Access }

/** How a reply leaves: through the notification button at once, in an opened app where the person taps Send, or unknown. */
enum class ReplyWay { Now, Opens, Unknown }

/** What the reply card shows. [text] is private: never log it or print this object. */
data class ReplyCard(val chat: String, val app: MessageApp?, val way: ReplyWay, val text: String)

/** Pure helpers for the wording of message tool steps and the reply card, no Android classes. */
object PanelMessageText {
    fun kind(name: String): MessageTool? = when (name) {
        MindMessagePlans.READ_MESSAGES -> MessageTool.Read
        MindMessagePlans.REPLY_MESSAGE -> MessageTool.Reply
        MindMessagePlans.MESSAGES_ACCESS -> MessageTool.Access
        else -> null
    }

    /**
     * The card of a `reply_message` call, found with the same rules as the sending ([MindMessagePlans.chooseChat],
     * [MindReplyPlans.plan]) over the notifications [notes] on screen now. Null for another tool or arguments that
     * are not valid.
     */
    fun card(call: QuickAskCall, notes: List<MessageNote>): ReplyCard? {
        if (call.name != MindMessagePlans.REPLY_MESSAGE) return null
        val plan = MindMessagePlans.plan(call.name, call.args) as? MessageToolPlan.Reply ?: return null
        val shown = plan.chat ?: plan.phone.orEmpty()
        val choice = MindMessagePlans.chooseChat(notes, plan.chat, plan.app, plan.phone)
        if (choice !is ChatChoice.One) return ReplyCard(shown, plan.app, ReplyWay.Unknown, plan.text)
        val note = choice.note
        val way = when (MindReplyPlans.plan(note, plan.text, plan.phone)) {
            is ReplyPlan.Inline -> ReplyWay.Now
            is ReplyPlan.Open -> ReplyWay.Opens
            is ReplyPlan.Invalid -> ReplyWay.Unknown
        }
        // Without a notification the sending opens the SMS app on the number.
        val app = note?.app ?: if (way == ReplyWay.Opens) MessageApp.Sms else plan.app
        return ReplyCard(note?.chat ?: shown, app, way, plan.text)
    }

    /** `Anna · Telegram`, the way, an empty line, the text; a part that is null or empty is left out. */
    fun lines(card: ReplyCard, appLabel: String?, wayLabel: String?): String {
        val head = listOfNotNull(card.chat.ifEmpty { null }, appLabel).joinToString(" · ")
        val top = listOfNotNull(head.ifEmpty { null }, wayLabel).joinToString("\n")
        return if (top.isEmpty()) card.text else top + "\n\n" + card.text
    }
}

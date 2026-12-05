package dev.ustno.mind.panel

import dev.ustno.mind.messages.MessageApp
import dev.ustno.mind.messages.MessageNote
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PanelMessageTextTest {
    private fun call(name: String, args: Map<String, Any?> = emptyMap()) = QuickAskCall(name, null, null, null, args)

    private fun note(chat: String, app: MessageApp, canReply: Boolean) =
        MessageNote("k1", app, "pkg.one", chat, chat, "hello", 1000L, canReply, null)

    @Test fun kindsOfMessageTools() {
        assertEquals(MessageTool.Read, PanelMessageText.kind("read_messages"))
        assertEquals(MessageTool.Reply, PanelMessageText.kind("reply_message"))
        assertEquals(MessageTool.Access, PanelMessageText.kind("messages_access"))
        assertNull(PanelMessageText.kind("dial"))
    }

    @Test fun replyThroughTheNotificationGoesAtOnce() {
        val card = PanelMessageText.card(
            call("reply_message", mapOf("chat" to "Маша", "text" to "Иду")),
            listOf(note("Маша", MessageApp.Telegram, true)),
        )
        assertEquals(ReplyCard("Маша", MessageApp.Telegram, ReplyWay.Now, "Иду"), card)
    }

    @Test fun replyWithoutButtonOpensTheApp() {
        val card = PanelMessageText.card(
            call("reply_message", mapOf("chat" to "Маша", "text" to "Иду")),
            listOf(note("Маша", MessageApp.Telegram, false)),
        )
        assertEquals(ReplyCard("Маша", MessageApp.Telegram, ReplyWay.Opens, "Иду"), card)
    }

    @Test fun replyToANumberOpensTheSmsApp() {
        val card = PanelMessageText.card(
            call("reply_message", mapOf("phone" to "+7 999 123-45-67", "text" to "Иду")),
            emptyList(),
        )
        assertEquals(ReplyCard("+79991234567", MessageApp.Sms, ReplyWay.Opens, "Иду"), card)
    }

    @Test fun unknownChatHasNoWay() {
        val card = PanelMessageText.card(call("reply_message", mapOf("chat" to "Маша", "text" to "Иду")), emptyList())
        assertEquals(ReplyCard("Маша", null, ReplyWay.Unknown, "Иду"), card)
    }

    @Test fun noCardForOtherToolsOrBadArguments() {
        assertNull(PanelMessageText.card(call("read_messages"), emptyList()))
        assertNull(PanelMessageText.card(call("reply_message", mapOf("chat" to "Маша")), emptyList()))
    }

    @Test fun linesJoinTheParts() {
        val card = ReplyCard("Маша", MessageApp.Telegram, ReplyWay.Now, "Иду")
        assertEquals("Маша · Telegram\nSends right away\n\nИду", PanelMessageText.lines(card, "Telegram", "Sends right away"))
        assertEquals("Маша\n\nИду", PanelMessageText.lines(card, null, null))
        assertEquals("Иду", PanelMessageText.lines(card.copy(chat = ""), null, null))
    }
}

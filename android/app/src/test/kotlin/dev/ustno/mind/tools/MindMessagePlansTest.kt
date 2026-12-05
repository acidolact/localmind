package dev.ustno.mind.tools

import dev.ustno.mind.messages.MessageApp
import dev.ustno.mind.messages.MessageNote
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MindMessagePlansTest {
    private fun note(
        key: String,
        chat: String,
        app: MessageApp = MessageApp.Telegram,
        sender: String = chat,
        time: Long = 1000L,
    ) = MessageNote(key, app, "pkg.$key", chat, sender, "hello", time, true, null)

    @Test fun handlesThreeTools() {
        assertTrue(MindMessagePlans.handles("read_messages"))
        assertTrue(MindMessagePlans.handles("reply_message"))
        assertTrue(MindMessagePlans.handles("messages_access"))
        assertTrue(!MindMessagePlans.handles("dial"))
    }

    @Test fun readTakesNameAndApp() {
        val plan = MindMessagePlans.plan("read_messages", mapOf("name" to "  Маша ", "app" to "Telegram"))
        assertEquals(MessageToolPlan.Read("Маша", MessageApp.Telegram), plan)
        assertEquals(MessageToolPlan.Read(null, null), MindMessagePlans.plan("read_messages", null))
        assertEquals(MessageToolPlan.Read(null, null), MindMessagePlans.plan("read_messages", mapOf("name" to " ")))
    }

    @Test fun readRefusesUnknownApp() {
        assertEquals(
            MessageToolPlan.Invalid(MindMessagePlans.BAD_APP),
            MindMessagePlans.plan("read_messages", mapOf("app" to "viber")),
        )
    }

    @Test fun replyChecksArguments() {
        val ok = MindMessagePlans.plan("reply_message", mapOf("chat" to "Маша", "text" to "  Да,   иду "))
        assertEquals(MessageToolPlan.Reply("Маша", null, "Да, иду", null), ok)
        assertEquals(
            MessageToolPlan.Invalid(MindMessagePlans.NO_TARGET),
            MindMessagePlans.plan("reply_message", mapOf("text" to "hi")),
        )
        assertEquals(
            MessageToolPlan.Invalid(MindMessagePlans.BAD_PHONE),
            MindMessagePlans.plan("reply_message", mapOf("phone" to "12ab", "text" to "hi")),
        )
        assertTrue(MindMessagePlans.plan("reply_message", mapOf("chat" to "Маша")) is MessageToolPlan.Invalid)
        assertTrue(MindMessagePlans.plan("reply_message", mapOf("chat" to "Маша", "text" to " ")) is MessageToolPlan.Invalid)
    }

    @Test fun replyKeepsCleanPhone() {
        val plan = MindMessagePlans.plan("reply_message", mapOf("phone" to "+7 (999) 123-45-67", "text" to "hi"))
        assertEquals(MessageToolPlan.Reply(null, null, "hi", "+79991234567"), plan)
    }

    @Test fun accessAndUnknown() {
        assertEquals(MessageToolPlan.Access, MindMessagePlans.plan("messages_access", null))
        assertEquals(MessageToolPlan.Invalid("Unknown tool: x"), MindMessagePlans.plan("x", null))
    }

    @Test fun chooseChatFindsOneChatByTitle() {
        val notes = listOf(note("a", "Маша"), note("b", "Маша", time = 2000L), note("c", "Иван"))
        val choice = MindMessagePlans.chooseChat(notes, "Маше", null, null) as ChatChoice.One
        assertEquals("b", choice.note?.key)
    }

    @Test fun chooseChatIgnoresSenderInGroups() {
        val notes = listOf(note("g", "Семья", sender = "Маша"))
        val choice = MindMessagePlans.chooseChat(notes, "Маша", null, null)
        assertTrue(choice is ChatChoice.Say)
        assertEquals("no_chat", (choice as ChatChoice.Say).code)
    }

    @Test fun chooseChatFallsBackToPhone() {
        val choice = MindMessagePlans.chooseChat(emptyList(), "Маша", null, "+79991234567")
        assertEquals(ChatChoice.One(null), choice)
        assertEquals(ChatChoice.One(null), MindMessagePlans.chooseChat(emptyList(), null, null, "+79991234567"))
    }

    @Test fun chooseChatAsksWhenTwoAppsMatch() {
        val notes = listOf(note("a", "Маша", MessageApp.Telegram), note("b", "Маша", MessageApp.Sms))
        val choice = MindMessagePlans.chooseChat(notes, "Маша", null, null) as ChatChoice.Say
        assertEquals("ambiguous", choice.code)
        assertTrue(choice.text.contains("Маша (telegram)"))
        assertTrue(choice.text.contains("Маша (sms)"))
        val one = MindMessagePlans.chooseChat(notes, "Маша", MessageApp.Sms, null) as ChatChoice.One
        assertEquals("b", one.note?.key)
    }

    @Test fun readTextFiltersAndSaysWhenNothingMatches() {
        val notes = listOf(note("a", "Маша"), note("c", "Иван"))
        val text = MindMessagePlans.readText(notes, "Иван", null, 1000L)
        assertTrue(text.contains("Иван"))
        assertTrue(!text.contains("Маша"))
        assertTrue(MindMessagePlans.readText(notes, "Петр", null, 1000L).startsWith("No message matches"))
        assertEquals("No messages in the notifications.", MindMessagePlans.readText(emptyList(), null, null, 1000L))
    }

    @Test fun accessLaunchTriesDetailThenList() {
        val launch = MindMessagePlans.accessLaunch("dev.ustno.mind/dev.ustno.mind.messages.X")
        assertEquals(2, launch.intents.size)
        assertEquals(MindMessagePlans.ACTION_LISTENER_DETAIL, launch.intents[0].action)
        assertEquals(
            "dev.ustno.mind/dev.ustno.mind.messages.X",
            launch.intents[0].extras[MindMessagePlans.EXTRA_LISTENER_COMPONENT],
        )
        assertEquals(MindMessagePlans.ACTION_LISTENER_LIST, launch.intents[1].action)
        assertNull(launch.intents[1].data)
        assertTrue(launch.leavesPanel)
    }
}

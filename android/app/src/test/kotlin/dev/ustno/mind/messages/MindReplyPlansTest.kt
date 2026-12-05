package dev.ustno.mind.messages

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MindReplyPlansTest {
    private fun note(app: MessageApp, canReply: Boolean, phone: String? = null, pkg: String = "pkg") =
        MessageNote("key1", app, pkg, "Маша", "Маша", "Ты где?", 100, canReply, phone)

    private fun open(plan: ReplyPlan): ReplyPlan.Open {
        assertTrue("expected Open but was $plan", plan is ReplyPlan.Open)
        return plan as ReplyPlan.Open
    }

    @Test fun replyButtonSendsInline() {
        val plan = MindReplyPlans.plan(note(MessageApp.Telegram, canReply = true), " Буду через  10 минут ", null)
        assertEquals(ReplyPlan.Inline("key1", "Маша", "Буду через 10 минут"), plan)
    }

    @Test fun missedCallRepliesBySms() {
        val plan = open(MindReplyPlans.plan(note(MessageApp.MissedCall, true, "+79991234567"), "Перезвоню", null))
        assertEquals(
            listOf(ReplyIntent("android.intent.action.SENDTO", data = "smsto:+79991234567",
                extras = mapOf("sms_body" to "Перезвоню"))),
            plan.intents,
        )
        assertEquals("Маша", plan.chat)
        assertEquals("Перезвоню", plan.text)
        assertEquals("The messages app is open with the reply to Маша. The user taps Send there.", plan.okText)
    }

    @Test fun smsWithoutButtonUsesThePhone() {
        val plan = open(MindReplyPlans.plan(note(MessageApp.Sms, false, "+71111111111"), "Да", null))
        assertEquals("smsto:+71111111111", plan.intents.single().data)
    }

    @Test fun givenPhoneWins() {
        val plan = open(MindReplyPlans.plan(note(MessageApp.Sms, false, "+71111111111"), "Да", "tel:+7 999 123-45-67"))
        assertEquals("smsto:+79991234567", plan.intents.single().data)
    }

    @Test fun phoneWithoutNotification() {
        val plan = open(MindReplyPlans.plan(null, "Привет", "89991234567"))
        assertEquals("89991234567", plan.chat)
        assertEquals("smsto:89991234567", plan.intents.single().data)
    }

    @Test fun whatsAppLinkWithText() {
        val plan = open(MindReplyPlans.plan(note(MessageApp.WhatsApp, false, "89991234567"), "Да, иду & жду", null))
        val intent = plan.intents.single()
        assertEquals("android.intent.action.VIEW", intent.action)
        assertEquals(
            "https://wa.me/79991234567?text=%D0%94%D0%B0%2C%20%D0%B8%D0%B4%D1%83%20%26%20%D0%B6%D0%B4%D1%83",
            intent.data,
        )
        assertEquals("WhatsApp is open with the reply to Маша. The user taps Send there.", plan.okText)
    }

    @Test fun telegramSharesToItsApp() {
        val plan = open(MindReplyPlans.plan(note(MessageApp.Telegram, false, pkg = "org.telegram.messenger"), "Ок", null))
        assertEquals(
            listOf(ReplyIntent("android.intent.action.SEND", type = "text/plain", pkg = "org.telegram.messenger",
                extras = mapOf("android.intent.extra.TEXT" to "Ок"))),
            plan.intents,
        )
        assertEquals("The telegram app is open with the reply. The user picks the chat and taps Send.", plan.okText)
    }

    @Test fun whatsAppAndOtherWithoutPhoneShare() {
        val whatsApp = open(MindReplyPlans.plan(note(MessageApp.WhatsApp, false, pkg = "com.whatsapp"), "Ок", null))
        assertEquals("com.whatsapp", whatsApp.intents.single().pkg)
        val other = open(MindReplyPlans.plan(note(MessageApp.Other, false, pkg = "com.example.chat"), "Ок", null))
        assertEquals("com.example.chat", other.intents.single().pkg)
    }

    @Test fun noWayAndNoText() {
        assertEquals(ReplyPlan.Invalid(MindReplyPlans.NO_WAY), MindReplyPlans.plan(note(MessageApp.Sms, false), "Да", null))
        assertEquals(ReplyPlan.Invalid(MindReplyPlans.NO_WAY), MindReplyPlans.plan(null, "Да", null))
        assertEquals(ReplyPlan.Invalid(MindReplyPlans.NO_WAY), MindReplyPlans.plan(null, "Да", "12"))
        assertEquals(
            ReplyPlan.Invalid(MindReplyPlans.NO_TEXT),
            MindReplyPlans.plan(note(MessageApp.Telegram, true), "  \n ", null),
        )
    }

    @Test fun draftCleaning() {
        assertEquals("a b\n\nc", MindReplyPlans.draft("a\t\tb\r\n\r\n\r\n\r\nc  "))
        assertEquals(MindReplyPlans.MAX_DRAFT, MindReplyPlans.draft("x".repeat(1200))?.length)
        assertNull(MindReplyPlans.draft(null))
        assertNull(MindReplyPlans.draft(" \t\n"))
    }
}

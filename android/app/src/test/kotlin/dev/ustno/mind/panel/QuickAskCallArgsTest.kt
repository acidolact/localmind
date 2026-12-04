package dev.ustno.mind.panel

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class QuickAskCallArgsTest {
    private fun frame(approval: Any?) = mapOf(
        "requestId" to "3",
        "phase" to "approval",
        "text" to "",
        "approval" to approval,
    )

    @Test fun approvalKeepsTheArguments() {
        val parsed = parseQuickAskFrame(
            frame(mapOf("name" to "set_alarm", "args" to mapOf("hour" to 7, "minute" to 30, "days" to listOf(2, 4)))),
        )
        val call = parsed?.approval
        assertEquals("set_alarm", call?.name)
        assertEquals(7, call?.args?.get("hour"))
        assertEquals(listOf(2, 4), call?.args?.get("days"))
    }

    @Test fun callWithoutArgumentsHasNone() {
        val call = parseQuickAskFrame(frame(mapOf("name" to "web.search", "query" to "q")))?.approval
        assertTrue(call?.args?.isEmpty() == true)
        assertEquals(QuickAskCall("web.search", "q", null, null), call)
    }

    @Test fun argumentsOfAnotherTypeAreIgnored() {
        val call = parseQuickAskFrame(frame(mapOf("name" to "set_alarm", "args" to "x")))?.approval
        assertTrue(call?.args?.isEmpty() == true)
    }
}

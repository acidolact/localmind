package dev.ustno.mind.assist

import org.junit.Assert.assertEquals
import org.junit.Test

class MindAllChecksTest {
    @Test
    fun replyIsParsedByIdStatusAndReason() {
        val reply = listOf(
            mapOf("id" to "lm_studio", "status" to "ok", "reason" to ""),
            mapOf("id" to "web_search", "status" to "warn", "reason" to "no key"),
            mapOf("id" to "mcp_search", "status" to "fail", "reason" to "no answer")
        )
        val results = mindServerReplyResults(reply)
        assertEquals(listOf("lm_studio", "web_search", "mcp_search"), results.map { it.id })
        assertEquals(
            listOf(MindCheckStatus.OK, MindCheckStatus.WARN, MindCheckStatus.FAIL),
            results.map { it.status }
        )
        assertEquals("no key", results[1].reason)
    }

    @Test
    fun unknownStatusIsFailureAndBadEntriesAreDropped() {
        val reply = listOf(
            mapOf("id" to "a", "status" to "weird"),
            mapOf("id" to "has space", "status" to "ok"),
            mapOf("status" to "ok"),
            "text"
        )
        val results = mindServerReplyResults(reply)
        assertEquals(1, results.size)
        assertEquals("a", results[0].id)
        assertEquals(MindCheckStatus.FAIL, results[0].status)
        assertEquals("", results[0].reason)
    }

    @Test
    fun badOrEmptyReplyIsOneWarning() {
        for (reply in listOf<Any?>(null, "x", emptyList<Any>())) {
            val results = mindServerReplyResults(reply)
            assertEquals(1, results.size)
            assertEquals("servers", results[0].id)
            assertEquals(MindCheckStatus.WARN, results[0].status)
        }
    }

    @Test
    fun notCheckedLineHasTheReason() {
        val lines = mindAllCheckLines(emptyList(), mindServersNotChecked("app not running"))
        assertEquals(
            listOf("self-check: ok=0 warn=1 fail=0", "⚠ servers: not checked: app not running"),
            lines
        )
    }

    @Test
    fun linesJoinLocalThenServerWithCounts() {
        val local = listOf(MindCheckResult("a", MindCheckStatus.OK), MindCheckResult("b", MindCheckStatus.FAIL, "no app"))
        val server = listOf(MindCheckResult("lm_studio", MindCheckStatus.OK))
        assertEquals(
            listOf("self-check: ok=2 warn=0 fail=1", "✓ a", "✗ b: no app", "✓ lm_studio"),
            mindAllCheckLines(local, server)
        )
    }
}

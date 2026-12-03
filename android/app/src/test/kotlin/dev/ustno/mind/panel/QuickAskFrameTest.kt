package dev.ustno.mind.panel

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class QuickAskFrameTest {
    @Test fun notAMapIsNull() {
        assertNull(parseQuickAskFrame(null))
        assertNull(parseQuickAskFrame("x"))
    }

    @Test fun missingRequestIdOrPhaseIsNull() {
        assertNull(parseQuickAskFrame(mapOf("phase" to "done")))
        assertNull(parseQuickAskFrame(mapOf("requestId" to "1")))
    }

    @Test fun streamingFrameKeepsTextToolAndSources() {
        val frame = parseQuickAskFrame(
            mapOf(
                "requestId" to "3",
                "conversationId" to null,
                "phase" to "streaming",
                "text" to "hello",
                "model" to "m",
                "vision" to true,
                "sources" to listOf(
                    mapOf("title" to "T", "url" to "https://a.example"),
                    mapOf("title" to "no url"),
                ),
                "tool" to mapOf("name" to "web.search", "query" to "q", "status" to "running"),
            ),
        )!!
        assertEquals("3", frame.requestId)
        assertEquals("streaming", frame.phase)
        assertEquals("hello", frame.text)
        assertEquals("m", frame.model)
        assertTrue(frame.vision)
        assertEquals(listOf(QuickAskSource("T", "https://a.example")), frame.sources)
        assertEquals(QuickAskCall("web.search", "q", null, "running"), frame.tool)
        assertNull(frame.approval)
        assertNull(frame.errorCode)
    }

    @Test fun approvalFrame() {
        val frame = parseQuickAskFrame(
            mapOf(
                "requestId" to "1",
                "phase" to "approval",
                "approval" to mapOf("name" to "web.fetch", "url" to "https://b.example"),
            ),
        )!!
        assertEquals(QuickAskCall("web.fetch", null, "https://b.example", null), frame.approval)
        assertEquals("", frame.text)
    }

    @Test fun errorFrameKeepsOnlyTheCode() {
        val frame = parseQuickAskFrame(
            mapOf(
                "requestId" to "1",
                "phase" to "error",
                "error" to mapOf("code" to "not_sent", "message" to "secret words"),
            ),
        )!!
        assertEquals("not_sent", frame.errorCode)
    }

    @Test fun errorFrameWithoutCodeGetsGenericCode() {
        val frame = parseQuickAskFrame(mapOf("requestId" to "1", "phase" to "error"))!!
        assertEquals("error", frame.errorCode)
    }
}

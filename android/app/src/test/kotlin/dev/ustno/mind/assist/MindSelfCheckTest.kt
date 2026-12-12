package dev.ustno.mind.assist

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MindSelfCheckTest {
    private fun ok(id: String) = MindCheck(id) { MindCheckResult(id, MindCheckStatus.OK) }

    @Test
    fun registryHasTheTrialCheckAndItIsOk() {
        val results = mindRunChecks(mindSelfChecks())
        assertTrue(results.any { it.id == "self_check" && it.status == MindCheckStatus.OK })
    }

    @Test
    fun exceptionBecomesFailureAndOthersStillRun() {
        val boom = MindCheck("boom") { throw IllegalStateException("secret address 10.0.0.1") }
        val results = mindRunChecks(listOf(ok("a"), boom, ok("b")))
        assertEquals(listOf("a", "boom", "b"), results.map { it.id })
        assertEquals(
            listOf(MindCheckStatus.OK, MindCheckStatus.FAIL, MindCheckStatus.OK),
            results.map { it.status }
        )
        assertEquals("exception java.lang.IllegalStateException", results[1].reason)
    }

    @Test
    fun resultIdIsTheIdOfTheCheck() {
        val check = MindCheck("real") { MindCheckResult("other", MindCheckStatus.WARN, "no permission") }
        val result = mindRunChecks(listOf(check)).single()
        assertEquals("real", result.id)
        assertEquals(MindCheckStatus.WARN, result.status)
        assertEquals("no permission", result.reason)
    }

    @Test
    fun emptyListHasOnlyTheHeader() {
        assertEquals(listOf("self-check: ok=0 warn=0 fail=0"), mindCheckSummary(emptyList()))
    }

    @Test
    fun summaryHasCountsMarksAndReasons() {
        val results = listOf(
            MindCheckResult("alarm", MindCheckStatus.OK),
            MindCheckResult("calendar", MindCheckStatus.WARN, "no READ_CALENDAR"),
            MindCheckResult("search", MindCheckStatus.FAIL, "no answer")
        )
        assertEquals(
            listOf(
                "self-check: ok=1 warn=1 fail=1",
                "✓ alarm",
                "⚠ calendar: no READ_CALENDAR",
                "✗ search: no answer"
            ),
            mindCheckSummary(results)
        )
    }

    @Test
    fun reasonIsOneLineAndShort() {
        val long = "x".repeat(200)
        val lines = mindCheckSummary(
            listOf(
                MindCheckResult("a", MindCheckStatus.WARN, "one\ntwo\r\nthree"),
                MindCheckResult("b", MindCheckStatus.FAIL, long)
            )
        )
        assertEquals("⚠ a: one two  three", lines[1])
        assertEquals("✗ b: " + "x".repeat(80) + "...", lines[2])
    }

    @Test
    fun textJoinsLinesWithLineBreak() {
        val text = mindSelfCheckText(listOf(ok("a")))
        assertEquals("self-check: ok=1 warn=0 fail=0\n✓ a", text)
    }
}

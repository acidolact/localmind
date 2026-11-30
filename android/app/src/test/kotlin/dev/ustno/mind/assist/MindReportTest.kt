package dev.ustno.mind.assist

import android.text.InputType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MindReportTest {
    private class Fake(
        val text: String,
        val inputType: Int = InputType.TYPE_CLASS_TEXT,
        val selectionStart: Int = -1,
        val selectionEnd: Int = -1,
        val blocked: Boolean = false,
        val children: List<Fake> = emptyList()
    )

    private fun totals(vararg roots: Fake): MindScreenTotals =
        mindScreenTotals(
            roots.toList(),
            { it.children },
            {
                MindNode(
                    it.text.length,
                    it.inputType,
                    it.selectionStart,
                    it.selectionEnd,
                    it.blocked
                )
            }
        )

    @Test fun countsEveryViewOfEveryWindow() {
        val result = totals(
            Fake("ab", children = listOf(Fake("cde"), Fake("f", blocked = true))),
            Fake("ghij", selectionStart = 3, selectionEnd = 1)
        )
        assertEquals(4, result.nodes)
        assertEquals(10, result.textChars)
        assertEquals(2, result.selectionChars)
        assertEquals(0, result.passwordFields)
        assertTrue(result.blocked)
    }

    @Test fun ignoresACursorAndAMissingSelection() {
        val result = totals(Fake("abc", selectionStart = 2, selectionEnd = 2), Fake("de"))
        assertEquals(0, result.selectionChars)
        assertFalse(result.blocked)
        assertTrue(result.toString().contains("selection=false"))
    }

    @Test fun leavesPasswordFieldsOutOfTheLengths() {
        val variations = listOf(
            InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD,
            InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD,
            InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD,
            InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_VARIATION_PASSWORD,
            // Flags do not change what the field is.
            InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD or
                InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
        )
        val fields = variations.map {
            Fake("secret", inputType = it, selectionStart = 0, selectionEnd = 6)
        }
        val result = totals(Fake("ok", children = fields))
        assertEquals(5, result.passwordFields)
        assertEquals(2, result.textChars)
        assertEquals(0, result.selectionChars)
    }

    @Test fun walksAVeryDeepTree() {
        var root = Fake("a")
        repeat(100_000) { root = Fake("a", children = listOf(root)) }
        assertEquals(100_001, totals(root).nodes)
    }

    @Test fun reportHoldsNoScreenText() {
        MindReport.add("structure ${totals(Fake("Private words"))}")
        val report = MindReport.text(listOf("header=1"))
        assertTrue(report.startsWith("header=1\n"))
        assertTrue(report.contains("textChars=13"))
        assertFalse(report.contains("Private words"))
    }

    @Test fun showsOnlyIdentifiersAmongStringArguments() {
        assertEquals("null", mindDescribe(null))
        assertEquals("true", mindDescribe(true))
        assertEquals("42", mindDescribe(42L))
        assertEquals("power_button", mindDescribe("power_button"))
        assertEquals("text(len=13)", mindDescribe("Private words"))
        assertEquals("text(len=21)", mindDescribe("https://example.com/a"))
        assertEquals("text(len=65)", mindDescribe("a".repeat(65)))
        assertEquals("ArrayList", mindDescribe(arrayListOf("Private words")))
    }

    @Test fun keepsOnlyTheLatestLines() {
        repeat(500) { MindReport.add("line $it") }
        val lines = MindReport.text(emptyList()).lines()
        assertEquals(400, lines.size)
        assertTrue(lines.first().endsWith(" line 100"))
        assertTrue(lines.last().endsWith(" line 499"))
    }
}

package dev.ustno.mind.panel

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MdInlineParserTest {
    private fun p(s: String) = MdInlineParser.parse(s)

    @Test fun emptyText() {
        val r = p("")
        assertEquals("", r.text)
        assertTrue(r.spans.isEmpty())
    }

    @Test fun plainText() {
        val r = p("hello\nworld")
        assertEquals("hello\nworld", r.text)
        assertTrue(r.spans.isEmpty())
    }

    @Test fun boldInTheMiddle() {
        val r = p("a **b** c")
        assertEquals("a b c", r.text)
        assertEquals(listOf(MdInlineSpan(2, 3, MdInlineKind.Bold)), r.spans)
    }

    @Test fun boldCyrillic() {
        val r = p("**да** нет")
        assertEquals("да нет", r.text)
        assertEquals(listOf(MdInlineSpan(0, 2, MdInlineKind.Bold)), r.spans)
    }

    @Test fun italicStar() {
        val r = p("a *b* c")
        assertEquals("a b c", r.text)
        assertEquals(listOf(MdInlineSpan(2, 3, MdInlineKind.Italic)), r.spans)
    }

    @Test fun underscoreInsideWordIsText() {
        val r = p("snake_case_name")
        assertEquals("snake_case_name", r.text)
        assertTrue(r.spans.isEmpty())
    }

    @Test fun underscoreItalicKeepsInnerUnderscore() {
        val r = p("_a_b_")
        assertEquals("a_b", r.text)
        assertEquals(listOf(MdInlineSpan(0, 3, MdInlineKind.Italic)), r.spans)
    }

    @Test fun doubleUnderscoreIsBold() {
        val r = p("__x__")
        assertEquals("x", r.text)
        assertEquals(listOf(MdInlineSpan(0, 1, MdInlineKind.Bold)), r.spans)
    }

    @Test fun strike() {
        val r = p("~~x~~")
        assertEquals("x", r.text)
        assertEquals(listOf(MdInlineSpan(0, 1, MdInlineKind.Strike)), r.spans)
    }

    @Test fun singleTildeIsText() {
        val r = p("~a~")
        assertEquals("~a~", r.text)
        assertTrue(r.spans.isEmpty())
    }

    @Test fun boldItalic() {
        val r = p("***x***")
        assertEquals("x", r.text)
        assertEquals(
            listOf(MdInlineSpan(0, 1, MdInlineKind.Bold), MdInlineSpan(0, 1, MdInlineKind.Italic)),
            r.spans,
        )
    }

    @Test fun codeKeepsMarks() {
        val r = p("a `b*c` d")
        assertEquals("a b*c d", r.text)
        assertEquals(listOf(MdInlineSpan(2, 5, MdInlineKind.Code)), r.spans)
    }

    @Test fun unclosedCodeRunsToTheEnd() {
        val r = p("x `abc")
        assertEquals("x abc", r.text)
        assertEquals(listOf(MdInlineSpan(2, 5, MdInlineKind.Code)), r.spans)
    }

    @Test fun codeInsideBold() {
        val r = p("**a `b` c**")
        assertEquals("a b c", r.text)
        assertEquals(
            listOf(MdInlineSpan(0, 5, MdInlineKind.Bold), MdInlineSpan(2, 3, MdInlineKind.Code)),
            r.spans,
        )
    }

    @Test fun unclosedBoldStylesTheRest() {
        val r = p("a **b c")
        assertEquals("a b c", r.text)
        assertEquals(listOf(MdInlineSpan(2, 5, MdInlineKind.Bold)), r.spans)
    }

    @Test fun trailingBoldMarkIsDropped() {
        val r = p("x**")
        assertEquals("x", r.text)
        assertTrue(r.spans.isEmpty())
    }

    @Test fun starBetweenDigitsIsText() {
        val r = p("2*3")
        assertEquals("2*3", r.text)
        assertTrue(r.spans.isEmpty())
    }

    @Test fun starBeforeSpaceIsText() {
        val r = p("a * b")
        assertEquals("a * b", r.text)
        assertTrue(r.spans.isEmpty())
    }

    @Test fun escapedStarsAreText() {
        val r = p("\\*a\\*")
        assertEquals("*a*", r.text)
        assertTrue(r.spans.isEmpty())
    }

    @Test fun webLink() {
        val r = p("see [docs](https://a.io/x) now")
        assertEquals("see docs now", r.text)
        assertEquals(listOf(MdInlineSpan(4, 8, MdInlineKind.Link, "https://a.io/x")), r.spans)
    }

    @Test fun unsafeLinkIsPlainText() {
        val r = p("[x](javascript:alert(1))")
        assertEquals("x", r.text)
        assertTrue(r.spans.isEmpty())
    }

    @Test fun unclosedLinkShowsItsText() {
        val r = p("[a](http://x")
        assertEquals("a", r.text)
        assertTrue(r.spans.isEmpty())
    }

    @Test fun imageIsLinkWithAlt() {
        val r = p("![alt](https://a.io/i.png)")
        assertEquals("alt", r.text)
        assertEquals(listOf(MdInlineSpan(0, 3, MdInlineKind.Link, "https://a.io/i.png")), r.spans)
    }

    @Test fun bareAddressBecomesLinkWithoutTrailingComma() {
        val r = p("go http://a.io/p, ok")
        assertEquals("go http://a.io/p, ok", r.text)
        assertEquals(listOf(MdInlineSpan(3, 16, MdInlineKind.Link, "http://a.io/p")), r.spans)
    }

    @Test fun angleAddressBecomesLink() {
        val r = p("<https://a.io>")
        assertEquals("https://a.io", r.text)
        assertEquals(listOf(MdInlineSpan(0, 12, MdInlineKind.Link, "https://a.io")), r.spans)
    }
}

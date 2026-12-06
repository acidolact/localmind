package dev.ustno.mind.panel

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MdBlockParserTest {
    private fun p(s: String) = MdInlineParser.parse(s)
    private fun parse(s: String) = MdBlockParser.parse(s)

    @Test fun emptyAndBlank() {
        assertTrue(parse("").isEmpty())
        assertTrue(parse("\n\n  \n").isEmpty())
    }

    @Test fun paragraph() {
        assertEquals(listOf(MdBlock.Paragraph(p("Hello world"))), parse("Hello world"))
    }

    @Test fun twoParagraphs() {
        assertEquals(
            listOf(MdBlock.Paragraph(p("a")), MdBlock.Paragraph(p("b"))),
            parse("a\n\nb"),
        )
    }

    @Test fun linesJoinIntoOneParagraph() {
        assertEquals(listOf(MdBlock.Paragraph(p("a\nb"))), parse("a\nb"))
    }

    @Test fun windowsLineEndings() {
        assertEquals(
            listOf(MdBlock.Paragraph(p("a")), MdBlock.Paragraph(p("b"))),
            parse("a\r\n\r\nb"),
        )
    }

    @Test fun headings() {
        assertEquals(listOf(MdBlock.Heading(1, p("Title"))), parse("# Title"))
        assertEquals(listOf(MdBlock.Heading(3, p("Deep **x**"))), parse("### Deep **x**"))
        val r = parse("### Deep **x**")
        assertEquals("Deep x", (r[0] as MdBlock.Heading).inline.text)
    }

    @Test fun notHeadings() {
        assertEquals(listOf(MdBlock.Paragraph(p("####### x"))), parse("####### x"))
        assertEquals(listOf(MdBlock.Paragraph(p("#hash"))), parse("#hash"))
    }

    @Test fun headingWithoutTextIsSkipped() {
        assertTrue(parse("# **").isEmpty())
    }

    @Test fun headingInterruptsParagraph() {
        assertEquals(
            listOf(MdBlock.Paragraph(p("a")), MdBlock.Heading(1, p("H")), MdBlock.Paragraph(p("b"))),
            parse("a\n# H\nb"),
        )
    }

    @Test fun rules() {
        assertEquals(listOf(MdBlock.Rule), parse("---"))
        assertEquals(listOf(MdBlock.Rule), parse("***"))
        assertEquals(listOf(MdBlock.Rule), parse("___"))
        assertEquals(listOf(MdBlock.Rule), parse("- - -"))
    }

    @Test fun ruleBetweenParagraphs() {
        assertEquals(
            listOf(MdBlock.Paragraph(p("a")), MdBlock.Rule, MdBlock.Paragraph(p("b"))),
            parse("a\n---\nb"),
        )
    }

    @Test fun quote() {
        assertEquals(
            listOf(MdBlock.Quote(listOf(MdBlock.Paragraph(p("a\nb"))))),
            parse("> a\n> b"),
        )
    }

    @Test fun quoteWithHeadingAndText() {
        assertEquals(
            listOf(MdBlock.Quote(listOf(MdBlock.Heading(1, p("H")), MdBlock.Paragraph(p("text"))))),
            parse("> # H\n> text"),
        )
    }

    @Test fun nestedQuote() {
        assertEquals(
            listOf(MdBlock.Quote(listOf(MdBlock.Quote(listOf(MdBlock.Paragraph(p("a"))))))),
            parse(">> a"),
        )
    }

    @Test fun quoteEndsAtBlankLineAndAtPlainLine() {
        assertEquals(
            listOf(MdBlock.Quote(listOf(MdBlock.Paragraph(p("a")))), MdBlock.Paragraph(p("b"))),
            parse("> a\n\nb"),
        )
        assertEquals(
            listOf(MdBlock.Quote(listOf(MdBlock.Paragraph(p("a")))), MdBlock.Paragraph(p("b"))),
            parse("> a\nb"),
        )
    }

    @Test fun codeBlock() {
        assertEquals(
            listOf(MdBlock.CodeBlock("kotlin", "val a = 1\n  x")),
            parse("```kotlin\nval a = 1\n  x\n```"),
        )
    }

    @Test fun unclosedCodeBlockRunsToTheEnd() {
        assertEquals(listOf(MdBlock.CodeBlock("", "abc\ndef")), parse("```\nabc\ndef"))
    }

    @Test fun codeBlockIsNotParsed() {
        assertEquals(listOf(MdBlock.CodeBlock("", "**a**\n# h")), parse("```\n**a**\n# h\n```"))
    }

    @Test fun codeBlockKeepsBlankLines() {
        assertEquals(listOf(MdBlock.CodeBlock("", "a\n\nb")), parse("```\na\n\nb\n```"))
    }

    @Test fun emptyCodeBlock() {
        assertEquals(listOf(MdBlock.CodeBlock("", "")), parse("```\n```"))
    }

    @Test fun codeBlockThenParagraph() {
        assertEquals(
            listOf(MdBlock.CodeBlock("", "a"), MdBlock.Paragraph(p("b"))),
            parse("```\na\n```\nb"),
        )
    }

    @Test fun fenceInterruptsParagraph() {
        assertEquals(
            listOf(MdBlock.Paragraph(p("a")), MdBlock.CodeBlock("", "x")),
            parse("a\n```\nx\n```"),
        )
    }

    @Test fun bareMarkOnLastLineIsHidden() {
        assertTrue(parse("#").isEmpty())
        assertTrue(parse(">").isEmpty())
        assertTrue(parse("-").isEmpty())
        assertTrue(parse("1.").isEmpty())
        assertTrue(parse("|").isEmpty())
        assertTrue(parse("**").isEmpty())
        assertTrue(parse("`").isEmpty())
        assertTrue(parse("``").isEmpty())
    }

    @Test fun bareMarkAfterBlocksIsHidden() {
        assertEquals(listOf(MdBlock.Paragraph(p("text"))), parse("text\n#"))
        assertEquals(listOf(MdBlock.Paragraph(p("text"))), parse("text\n>"))
        assertEquals(listOf(MdBlock.Paragraph(p("a"))), parse("a\n\n##"))
        assertEquals(listOf(MdBlock.Heading(1, p("Title"))), parse("# Title\n#"))
    }

    @Test fun unclosedBoldStylesTheRest() {
        val r = parse("**abc")
        assertEquals(1, r.size)
        val inline = (r[0] as MdBlock.Paragraph).inline
        assertEquals("abc", inline.text)
        assertEquals(listOf(MdInlineSpan(0, 3, MdInlineKind.Bold)), inline.spans)
    }

    @Test fun everyPrefixOfADocumentParses() {
        val doc = "# Title\n\nSome **bold** and `code`\n\n> quote\n> more\n\n```kotlin\nval a = 1\n```\n\n---\n" +
            "end [link](https://a.b/c) and ~~gone~~\n"
        for (n in 0..doc.length) {
            parse(doc.substring(0, n))
        }
        val full = parse(doc)
        assertEquals(6, full.size)
        assertEquals(MdBlock.Heading(1, p("Title")), full[0])
        assertEquals(MdBlock.Rule, full[4])
    }
}

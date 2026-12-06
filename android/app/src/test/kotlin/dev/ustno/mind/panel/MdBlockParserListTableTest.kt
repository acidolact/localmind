package dev.ustno.mind.panel

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MdBlockParserListTableTest {
    private fun p(s: String) = MdInlineParser.parse(s)
    private fun parse(s: String) = MdBlockParser.parse(s)
    private fun item(depth: Int, s: String, number: Int? = null, checked: Boolean? = null) =
        MdBlock.Item(depth, number, checked, p(s))

    @Test fun bulletList() {
        assertEquals(
            listOf(MdBlock.ListBlock(listOf(item(0, "a"), item(0, "b"), item(0, "c"), item(0, "d")))),
            parse("- a\n- b\n* c\n+ d"),
        )
    }

    @Test fun numberedList() {
        assertEquals(
            listOf(MdBlock.ListBlock(listOf(item(0, "a", 1), item(0, "b", 2), item(0, "c", 10)))),
            parse("1. a\n2) b\n10. c"),
        )
    }

    @Test fun nestedList() {
        assertEquals(
            listOf(MdBlock.ListBlock(listOf(item(0, "a"), item(1, "b"), item(2, "c"), item(0, "d")))),
            parse("- a\n  - b\n    - c\n- d"),
        )
    }

    @Test fun tabIndentIsFourSpaces() {
        assertEquals(
            listOf(MdBlock.ListBlock(listOf(item(0, "a"), item(1, "b")))),
            parse("- a\n\t- b"),
        )
    }

    @Test fun taskItems() {
        assertEquals(
            listOf(
                MdBlock.ListBlock(
                    listOf(item(0, "a", null, false), item(0, "b", null, true), item(0, "c", null, true)),
                ),
            ),
            parse("- [ ] a\n- [x] b\n- [X] c"),
        )
        assertEquals(
            listOf(MdBlock.ListBlock(listOf(item(0, "", null, false)))),
            parse("- [ ]"),
        )
    }

    @Test fun continuationLine() {
        assertEquals(
            listOf(MdBlock.ListBlock(listOf(item(0, "a\nmore"), item(0, "b")))),
            parse("- a\n  more\n- b"),
        )
    }

    @Test fun blankLineBetweenItemsKeepsOneList() {
        assertEquals(
            listOf(MdBlock.ListBlock(listOf(item(0, "a"), item(0, "b")))),
            parse("- a\n\n- b"),
        )
    }

    @Test fun listEndsAtBlankLineAndAtPlainLine() {
        assertEquals(
            listOf(MdBlock.ListBlock(listOf(item(0, "a"))), MdBlock.Paragraph(p("b"))),
            parse("- a\n\nb"),
        )
        assertEquals(
            listOf(MdBlock.ListBlock(listOf(item(0, "a"))), MdBlock.Paragraph(p("b"))),
            parse("- a\nb"),
        )
    }

    @Test fun listEndsAtRule() {
        assertEquals(
            listOf(MdBlock.ListBlock(listOf(item(0, "a"))), MdBlock.Rule),
            parse("- a\n---"),
        )
    }

    @Test fun listInterruptsParagraph() {
        assertEquals(
            listOf(MdBlock.Paragraph(p("intro")), MdBlock.ListBlock(listOf(item(0, "a")))),
            parse("intro\n- a"),
        )
    }

    @Test fun notLists() {
        assertEquals(listOf(MdBlock.Paragraph(p("**a** b"))), parse("**a** b"))
        assertEquals(listOf(MdBlock.Paragraph(p("*a* b"))), parse("*a* b"))
        assertEquals(listOf(MdBlock.Paragraph(p("1.5 apples"))), parse("1.5 apples"))
    }

    @Test fun listInsideQuote() {
        assertEquals(
            listOf(MdBlock.Quote(listOf(MdBlock.ListBlock(listOf(item(0, "a"), item(0, "b")))))),
            parse("> - a\n> - b"),
        )
    }

    @Test fun bareMarkAfterListIsHidden() {
        assertEquals(listOf(MdBlock.ListBlock(listOf(item(0, "a")))), parse("- a\n-"))
        assertEquals(listOf(MdBlock.ListBlock(listOf(item(0, "a")))), parse("- a\n  -"))
        assertEquals(listOf(MdBlock.ListBlock(listOf(item(0, "a")))), parse("- a\n1."))
    }

    @Test fun table() {
        assertEquals(
            listOf(
                MdBlock.Table(
                    listOf(MdAlign.Left, MdAlign.Center),
                    listOf(p("a"), p("b")),
                    listOf(listOf(p("1"), p("2")), listOf(p("3"), p("4"))),
                ),
            ),
            parse("| a | b |\n|---|:-:|\n| 1 | 2 |\n| 3 | 4 |"),
        )
    }

    @Test fun tableWithoutOuterPipesAndRightAlign() {
        assertEquals(
            listOf(
                MdBlock.Table(
                    listOf(MdAlign.Left, MdAlign.Right),
                    listOf(p("a"), p("b")),
                    listOf(listOf(p("1"), p("2"))),
                ),
            ),
            parse("a | b\n--- | ---:\n1 | 2"),
        )
    }

    @Test fun shortRowIsPaddedAndLongRowIsCut() {
        assertEquals(
            listOf(
                MdBlock.Table(
                    listOf(MdAlign.Left, MdAlign.Left),
                    listOf(p("a"), p("b")),
                    listOf(listOf(p("1"), p("")), listOf(p("1"), p("2"))),
                ),
            ),
            parse("| a | b |\n|---|---|\n| 1 |\n| 1 | 2 | 3 |"),
        )
    }

    @Test fun escapedPipeStaysInCell() {
        assertEquals(
            listOf(
                MdBlock.Table(
                    listOf(MdAlign.Left, MdAlign.Left),
                    listOf(p("a|b"), p("c")),
                    emptyList(),
                ),
            ),
            parse("| a\\|b | c |\n|---|---|"),
        )
    }

    @Test fun tableEndsAtBlankLine() {
        assertEquals(
            listOf(
                MdBlock.Table(listOf(MdAlign.Left), listOf(p("a")), listOf(listOf(p("1")))),
                MdBlock.Paragraph(p("text")),
            ),
            parse("| a |\n|---|\n| 1 |\n\ntext"),
        )
    }

    @Test fun tableInterruptsParagraph() {
        assertEquals(
            listOf(
                MdBlock.Paragraph(p("intro")),
                MdBlock.Table(
                    listOf(MdAlign.Left, MdAlign.Left),
                    listOf(p("a"), p("b")),
                    listOf(listOf(p("1"), p("2"))),
                ),
            ),
            parse("intro\n| a | b |\n|---|---|\n| 1 | 2 |"),
        )
    }

    @Test fun tableInsideQuote() {
        assertEquals(
            listOf(
                MdBlock.Quote(
                    listOf(MdBlock.Table(listOf(MdAlign.Left), listOf(p("a")), listOf(listOf(p("1"))))),
                ),
            ),
            parse("> | a |\n> |---|\n> | 1 |"),
        )
    }

    @Test fun halfReceivedTableIsHidden() {
        assertTrue(parse("| a | b |").isEmpty())
        assertTrue(parse("| a | b |\n|").isEmpty())
        assertEquals(listOf(MdBlock.Paragraph(p("text"))), parse("text\n\n| a | b |"))
    }

    @Test fun separatorInProgressShowsHeaderOnly() {
        assertEquals(
            listOf(MdBlock.Table(listOf(MdAlign.Left, MdAlign.Left), listOf(p("a"), p("b")), emptyList())),
            parse("| a | b |\n|--"),
        )
    }

    @Test fun bareMarkAfterTableRowsIsHidden() {
        assertEquals(
            listOf(MdBlock.Table(listOf(MdAlign.Left), listOf(p("a")), listOf(listOf(p("1"))))),
            parse("| a |\n|---|\n| 1 |\n|"),
        )
    }

    @Test fun everyPrefixOfAListAndTableDocumentParses() {
        val doc = "# T\n\n- a\n  - b\n1. c\n\n| h | i |\n|---|--:|\n| 1 | 2 |\n\n> - q\n\nend\n"
        for (n in 0..doc.length) {
            parse(doc.substring(0, n))
        }
        val full = parse(doc)
        assertEquals(5, full.size)
        assertEquals(3, (full[1] as MdBlock.ListBlock).items.size)
        assertEquals(MdAlign.Right, (full[2] as MdBlock.Table).aligns[1])
    }
}

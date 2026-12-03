package dev.ustno.mind.panel

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PanelAnswerLogicTest {
    @Test fun boldInTheMiddle() {
        val md = PanelAnswerLogic.markdown("a **b** c")
        assertEquals("a b c", md.text)
        assertEquals(listOf(MdSpan(2, 3, MdKind.Bold)), md.spans)
    }

    @Test fun bulletsBecomeDots() {
        val md = PanelAnswerLogic.markdown("- one\n* two")
        assertEquals("• one\n• two", md.text)
        assertTrue(md.spans.isEmpty())
    }

    @Test fun headingIsBold() {
        val md = PanelAnswerLogic.markdown("# Title\ntext")
        assertEquals("Title\ntext", md.text)
        assertEquals(listOf(MdSpan(0, 5, MdKind.Bold)), md.spans)
    }

    @Test fun fencedBlockIsMonospaceWithoutFences() {
        val md = PanelAnswerLogic.markdown("```\ncode\n```\nok")
        assertEquals("code\nok", md.text)
        assertEquals(listOf(MdSpan(0, 4, MdKind.Code)), md.spans)
    }

    @Test fun inlineCode() {
        val md = PanelAnswerLogic.markdown("use `x` now")
        assertEquals("use x now", md.text)
        assertEquals(listOf(MdSpan(4, 5, MdKind.Code)), md.spans)
    }

    @Test fun unclosedMarksStayAsTyped() {
        val md = PanelAnswerLogic.markdown("**abc")
        assertEquals("**abc", md.text)
        assertTrue(md.spans.isEmpty())
    }

    @Test fun boldAtLineStartIsNotABullet() {
        val md = PanelAnswerLogic.markdown("**bold** x")
        assertEquals("bold x", md.text)
        assertEquals(listOf(MdSpan(0, 4, MdKind.Bold)), md.spans)
    }

    @Test fun toolWording() {
        assertEquals(ToolKind.Search, PanelAnswerLogic.toolKind("web.search"))
        assertEquals(ToolKind.Fetch, PanelAnswerLogic.toolKind("web.fetch"))
        assertEquals(ToolKind.Other, PanelAnswerLogic.toolKind("mcp.x"))
    }

    @Test fun detailPrefersQueryThenUrl() {
        assertEquals("q", PanelAnswerLogic.detail(QuickAskCall("web.search", "q", "https://a.b", null)))
        assertEquals("https://a.b", PanelAnswerLogic.detail(QuickAskCall("web.fetch", null, "https://a.b", null)))
        assertEquals("", PanelAnswerLogic.detail(QuickAskCall("x", " ", null, null)))
    }

    @Test fun stepIsShownOnlyWhileRunning() {
        assertTrue(PanelAnswerLogic.toolVisible(QuickAskCall("web.search", "q", null, "running")))
        assertTrue(PanelAnswerLogic.toolVisible(QuickAskCall("web.search", "q", null, null)))
        assertFalse(PanelAnswerLogic.toolVisible(QuickAskCall("web.search", "q", null, "done")))
    }

    @Test fun onlyWebAddressesOpen() {
        assertTrue(PanelAnswerLogic.isOpenable("https://example.org"))
        assertTrue(PanelAnswerLogic.isOpenable(" HTTP://example.org"))
        assertFalse(PanelAnswerLogic.isOpenable("intent://x"))
        assertFalse(PanelAnswerLogic.isOpenable("file:///sdcard/a"))
    }
}

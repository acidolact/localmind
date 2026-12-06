package dev.ustno.mind.panel

import org.junit.Assert.assertEquals
import org.junit.Test

class MdRenderLogicTest {
    private fun inline(t: String) = MdInline(t, emptyList())
    private fun para(t: String) = MdBlock.Paragraph(inline(t))
    private fun item(depth: Int = 0, number: Int? = null, checked: Boolean? = null) =
        MdBlock.Item(depth, number, checked, inline("x"))

    @Test fun prefixes() {
        assertEquals("• ", MdRenderLogic.prefix(item()))
        assertEquals("3. ", MdRenderLogic.prefix(item(number = 3)))
        assertEquals("☐ ", MdRenderLogic.prefix(item(checked = false)))
        assertEquals("☑ ", MdRenderLogic.prefix(item(checked = true)))
    }

    @Test fun indentGrowsWithDepth() {
        assertEquals(8, MdRenderLogic.indentDp(0))
        assertEquals(24, MdRenderLogic.indentDp(1))
        assertEquals(8, MdRenderLogic.indentDp(-1))
    }

    @Test fun headingScales() {
        assertEquals(1.5f, MdRenderLogic.headingScale(1), 0f)
        assertEquals(1.3f, MdRenderLogic.headingScale(2), 0f)
        assertEquals(1.15f, MdRenderLogic.headingScale(3), 0f)
        assertEquals(1f, MdRenderLogic.headingScale(6), 0f)
    }

    @Test fun firstChangeEqualLists() {
        assertEquals(-1, MdRenderLogic.firstChange(listOf(para("a")), listOf(para("a"))))
        assertEquals(-1, MdRenderLogic.firstChange(emptyList(), emptyList()))
    }

    @Test fun firstChangeLastBlockGrows() {
        assertEquals(1, MdRenderLogic.firstChange(listOf(para("a"), para("b")), listOf(para("a"), para("bc"))))
    }

    @Test fun firstChangeBlockAppended() {
        assertEquals(1, MdRenderLogic.firstChange(listOf(para("a")), listOf(para("a"), para("b"))))
    }

    @Test fun firstChangeBlockRemoved() {
        assertEquals(1, MdRenderLogic.firstChange(listOf(para("a"), para("b")), listOf(para("a"))))
    }

    @Test fun firstChangeFirstBlock() {
        assertEquals(0, MdRenderLogic.firstChange(listOf(para("a")), listOf(para("z"), para("b"))))
    }

    @Test fun tableTextRows() {
        val text = MdRenderLogic.tableText(listOf(inline("A"), inline("B")), listOf(listOf(inline("1"), inline("2"))))
        assertEquals("A | B\n1 | 2", text)
    }

    @Test fun gravityByAlign() {
        assertEquals(android.view.Gravity.START, MdRenderLogic.gravity(MdAlign.Left))
        assertEquals(android.view.Gravity.CENTER_HORIZONTAL, MdRenderLogic.gravity(MdAlign.Center))
        assertEquals(android.view.Gravity.END, MdRenderLogic.gravity(MdAlign.Right))
    }

    @Test fun withAlphaKeepsRgb() {
        assertEquals(0x55112233, MdRenderLogic.withAlpha(0xFF112233.toInt(), 0x55))
        assertEquals(0xFF112233.toInt(), MdRenderLogic.withAlpha(0x00112233, 300))
    }
}

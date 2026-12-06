package dev.ustno.mind.panel

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MdLinkCopyTest {
    private fun range(start: Int, end: Int, url: String) = MdRenderLogic.LinkRange(start, end, url)

    @Test fun findsLinkInsideItsRange() {
        val links = listOf(range(4, 9, "https://a.example/x"))
        assertEquals("https://a.example/x", MdRenderLogic.linkAt(links, 6))
    }

    @Test fun endsAreIncluded() {
        val links = listOf(range(4, 9, "https://a.example"))
        assertEquals("https://a.example", MdRenderLogic.linkAt(links, 4))
        assertEquals("https://a.example", MdRenderLogic.linkAt(links, 9))
    }

    @Test fun outsideIsNull() {
        val links = listOf(range(4, 9, "https://a.example"))
        assertNull(MdRenderLogic.linkAt(links, 3))
        assertNull(MdRenderLogic.linkAt(links, 10))
        assertNull(MdRenderLogic.linkAt(emptyList(), 0))
    }

    @Test fun picksTheRightOfTwoLinks() {
        val links = listOf(range(0, 3, "https://one.example"), range(5, 8, "http://two.example"))
        assertEquals("http://two.example", MdRenderLogic.linkAt(links, 6))
    }

    @Test fun otherSchemesAreNotCopied() {
        val links = listOf(range(0, 5, "javascript:alert(1)"))
        assertNull(MdRenderLogic.linkAt(links, 2))
    }

    @Test fun addressIsTrimmed() {
        val links = listOf(range(0, 5, " https://a.example "))
        assertEquals("https://a.example", MdRenderLogic.linkAt(links, 2))
    }
}

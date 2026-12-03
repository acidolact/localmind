package dev.ustno.mind.panel

import org.junit.Assert.assertEquals
import org.junit.Test

class PanelSourceLabelTest {
    @Test fun hostWithoutWww() {
        assertEquals("example.com", PanelAnswerLogic.sourceHost("https://www.example.com/a?b=1"))
    }

    @Test fun badAddressHasNoHost() {
        assertEquals("", PanelAnswerLogic.sourceHost("https://a b"))
    }

    @Test fun titleThenHost() {
        assertEquals("News · example.com", PanelAnswerLogic.sourceLabel("News", "https://example.com/x"))
    }

    @Test fun titleThatIsTheHostIsNotRepeated() {
        assertEquals("example.com", PanelAnswerLogic.sourceLabel("example.com", "https://www.example.com/x"))
    }

    @Test fun emptyTitleGivesHost() {
        assertEquals("example.com", PanelAnswerLogic.sourceLabel(" ", "https://example.com/x"))
    }

    @Test fun noHostGivesTitleOrAddress() {
        assertEquals("T", PanelAnswerLogic.sourceLabel("T", "https://a b"))
        assertEquals("https://a b", PanelAnswerLogic.sourceLabel("", "https://a b"))
    }
}

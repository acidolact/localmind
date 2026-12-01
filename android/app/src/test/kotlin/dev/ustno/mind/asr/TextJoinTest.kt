package dev.ustno.mind.asr

import org.junit.Assert.assertEquals
import org.junit.Test

class TextJoinTest {
    @Test fun joinsWithSingleSpaceInOrder() {
        assertEquals("раз два три", TextJoin.join(listOf("раз", "два", "три")))
    }

    @Test fun trimsPartsAndSkipsBlank() {
        assertEquals("Привет мир.", TextJoin.join(listOf("  Привет ", "", "   ", "мир.  ")))
    }

    @Test fun emptyListGivesEmptyText() {
        assertEquals("", TextJoin.join(emptyList()))
    }

    @Test fun appendToEmptyReturnsPart() {
        assertEquals("текст", TextJoin.append("", " текст "))
    }

    @Test fun appendBlankKeepsCurrent() {
        assertEquals("текст", TextJoin.append("текст", "  "))
    }

    @Test fun appendAddsOneSpace() {
        assertEquals("a b", TextJoin.append("a ", "b"))
    }

    @Test fun orderIsKeptNotSorted() {
        assertEquals("б а", TextJoin.join(listOf("б", "а")))
    }
}

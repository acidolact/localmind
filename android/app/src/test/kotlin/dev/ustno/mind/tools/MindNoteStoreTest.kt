package dev.ustno.mind.tools

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class MindNoteStoreTest {
    @Test fun emptyInputGivesEmptyList() {
        assertEquals(emptyList<Note>(), MindNoteStore.decode(null))
        assertEquals(emptyList<Note>(), MindNoteStore.decode(""))
        assertEquals("", MindNoteStore.encode(emptyList()))
    }

    @Test fun encodeAndDecodeAreInverse() {
        val list = listOf(Note(1L, 1000L, "Milk"), Note(5L, 2000L, "Tea"))
        assertEquals(list, MindNoteStore.decode(MindNoteStore.encode(list)))
    }

    @Test fun specialCharactersSurvive() {
        val text = "a\\b\tc\nd\re \\n end\\"
        val list = listOf(Note(1L, 1000L, text))
        assertEquals(list, MindNoteStore.decode(MindNoteStore.encode(list)))
    }

    @Test fun brokenLinesAreSkipped() {
        val raw = "1\t10\tgood\nnonsense\nx\t10\tbad id\n2\ty\tbad time\n0\t10\tzero id\n3\t30\tfine"
        assertEquals(
            listOf(Note(1L, 10L, "good"), Note(3L, 30L, "fine")),
            MindNoteStore.decode(raw),
        )
    }

    @Test fun addGivesTheNextId() {
        val first = MindNoteStore.add(emptyList(), 100L, "a")
        assertEquals(listOf(Note(1L, 100L, "a")), first)
        val second = MindNoteStore.add(listOf(Note(7L, 1L, "x")), 200L, "b")
        assertEquals(Note(8L, 200L, "b"), second!!.last())
    }

    @Test fun addToFullListIsNull() {
        val full = (1..MindNoteStore.MAX_NOTES).map { Note(it.toLong(), 1L, "t") }
        assertNull(MindNoteStore.add(full, 5L, "one more"))
        assertNotNull(MindNoteStore.add(full.drop(1), 5L, "fits"))
    }

    @Test fun removeDropsOnlyThatId() {
        val list = listOf(Note(1L, 1L, "a"), Note(2L, 2L, "b"))
        assertEquals(listOf(Note(2L, 2L, "b")), MindNoteStore.remove(list, 1L))
        assertNull(MindNoteStore.remove(list, 9L))
    }
}

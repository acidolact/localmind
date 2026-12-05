package dev.ustno.mind.messages

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MindMessageJournalTest {
    private val day = 86_400_000L
    private val now = 10 * day

    private fun note(
        key: String = "k1",
        chat: String = "Anna",
        sender: String = "Anna",
        text: String = "hi",
        time: Long = now,
        app: MessageApp = MessageApp.Telegram,
    ) = MessageNote(key, app, "pkg", chat, sender, text, time, true, null)

    @Test fun addKeepsANewRecord() {
        val list = MindMessageJournal.add(emptyList(), note(), now, 7)
        assertEquals(1, list.size)
        assertEquals("telegram", list[0].app)
        assertEquals("hi", list[0].text)
    }

    @Test fun samePostedAgainIsNotRecordedTwice() {
        val once = MindMessageJournal.add(emptyList(), note(), now, 7)
        val twice = MindMessageJournal.add(once, note(), now, 7)
        assertEquals(1, twice.size)
    }

    @Test fun newTextInTheSameChatIsRecorded() {
        val once = MindMessageJournal.add(emptyList(), note(), now, 7)
        val twice = MindMessageJournal.add(once, note(text = "again"), now, 7)
        assertEquals(2, twice.size)
    }

    @Test fun oldRecordsAreDropped() {
        val old = MindMessageJournal.entryOf(note(key = "old", time = now - 2 * day))
        val fresh = MindMessageJournal.entryOf(note(key = "new", time = now - day / 2))
        val kept = MindMessageJournal.prune(listOf(old, fresh), now, 1)
        assertEquals(listOf("new"), kept.map { it.key })
    }

    @Test fun longerRetentionKeepsOlderRecords() {
        val old = MindMessageJournal.entryOf(note(key = "old", time = now - 2 * day))
        assertEquals(1, MindMessageJournal.prune(listOf(old), now, 3).size)
    }

    @Test fun numberOfRecordsIsLimitedAndTheNewestStay() {
        var list = emptyList<JournalEntry>()
        for (i in 1..(MindMessageJournal.MAX_ENTRIES + 5)) {
            list = MindMessageJournal.add(list, note(key = "k$i", text = "t$i", time = now - 1000L + i), now, 7)
        }
        assertEquals(MindMessageJournal.MAX_ENTRIES, list.size)
        assertEquals("k${MindMessageJournal.MAX_ENTRIES + 5}", list.last().key)
        assertFalse(list.any { it.key == "k1" })
    }

    @Test fun goneSkipsWhatIsOnScreen() {
        val entries = listOf(
            MindMessageJournal.entryOf(note(key = "a", text = "on screen")),
            MindMessageJournal.entryOf(note(key = "b", text = "swiped")),
        )
        val gone = MindMessageJournal.gone(entries, listOf(note(key = "a", text = "on screen")), now, 7)
        assertEquals(listOf("b"), gone.map { it.key })
    }

    @Test fun sectionWritesSwipedLines() {
        val gone = listOf(
            MindMessageJournal.entryOf(note(text = "call me", time = now - 120 * 60_000L)),
            MindMessageJournal.entryOf(note(key = "g", chat = "Team", sender = "Bob", text = "ok", time = now - 60_000L)),
        )
        val text = MindMessageJournal.section(gone, null, null, now)
        assertTrue(text.startsWith("Swiped messages from the notification journal"))
        assertTrue(text.contains("[telegram] Anna, 2 h ago, swiped: call me"))
        assertTrue(text.contains("[telegram] Team, from Bob, 1 min ago, swiped: ok"))
    }

    @Test fun sectionFiltersByNameAndApp() {
        val gone = listOf(
            MindMessageJournal.entryOf(note(text = "one")),
            MindMessageJournal.entryOf(note(key = "w", chat = "Petr", sender = "Petr", text = "two", app = MessageApp.WhatsApp)),
        )
        val byName = MindMessageJournal.section(gone, "Anna", null, now)
        assertTrue(byName.contains("swiped: one"))
        assertFalse(byName.contains("swiped: two"))
        val byApp = MindMessageJournal.section(gone, null, MessageApp.WhatsApp, now)
        assertTrue(byApp.contains("swiped: two"))
        assertFalse(byApp.contains("swiped: one"))
        assertEquals("", MindMessageJournal.section(gone, "Nobody", null, now))
    }

    @Test fun withJournalJoinsOrKeepsTheBase() {
        assertEquals("base", MindMessageJournal.withJournal("base", ""))
        assertEquals("base\n\nmore", MindMessageJournal.withJournal("base", "more"))
    }
}

package dev.ustno.mind.assist

import dev.ustno.mind.panel.ScreenInfo
import dev.ustno.mind.panel.ScreenLabel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MindScreenInfoTest {
    private fun read(text: String, selected: String = "", blocked: Boolean = false) = ScreenRead(
        text = text,
        selected = selected,
        nodes = 3,
        hidden = 0,
        passwordFields = 0,
        blocked = blocked,
        truncated = false,
        textChars = text.length,
    )

    private fun snapshot(read: ScreenRead) = ScreenSnapshot(
        packageName = "com.example.notes",
        title = "Title",
        url = "https://example.com/a",
        read = read,
        focused = true,
    )

    @Test fun textMakesTheLabelReadyWithTheFileSize() {
        val shot = snapshot(read("Hello world"))
        val info = mindScreenInfo(shot, assistDisabled = false)
        assertEquals(ScreenLabel.Ready, info.label)
        assertEquals(mindScreenFileText(shot).length, info.chars)
        assertTrue(info.chars > "Hello world".length)
    }

    @Test fun emptyAndBlockedMeansTheAppForbidsIt() {
        assertEquals(
            ScreenInfo(ScreenLabel.Blocked),
            mindScreenInfo(snapshot(read("", blocked = true)), assistDisabled = false),
        )
    }

    @Test fun emptyAndNotBlockedMeansNoData() {
        assertEquals(
            ScreenInfo(ScreenLabel.None),
            mindScreenInfo(snapshot(read("  ")), assistDisabled = false),
        )
    }

    @Test fun noSnapshotIsNoDataOrDisabled() {
        assertEquals(ScreenInfo(ScreenLabel.None), mindScreenInfo(null, assistDisabled = false))
        assertEquals(ScreenInfo(ScreenLabel.Disabled), mindScreenInfo(null, assistDisabled = true))
    }

    @Test fun dataBeatsTheDisabledFlag() {
        assertEquals(
            ScreenLabel.Ready,
            mindScreenInfo(snapshot(read("Hello")), assistDisabled = true).label,
        )
    }

    @Test fun hasShotIsCarriedInEveryCase() {
        assertEquals(false, mindScreenInfo(null, assistDisabled = false).shot)
        assertEquals(true, mindScreenInfo(null, assistDisabled = false, hasShot = true).shot)
        assertEquals(true, mindScreenInfo(null, assistDisabled = true, hasShot = true).shot)
        assertEquals(true, mindScreenInfo(snapshot(read("Hello")), assistDisabled = false, hasShot = true).shot)
        assertEquals(
            ScreenInfo(ScreenLabel.Blocked, shot = true),
            mindScreenInfo(snapshot(read("", blocked = true)), assistDisabled = false, hasShot = true),
        )
    }

    @Test fun noteNameIsOneLineWithoutSquareBrackets() {
        assertEquals("(My) notes", mindScreenNoteName("  [My]\n notes ", "pkg"))
        assertEquals("a".repeat(60), mindScreenNoteName("a".repeat(100), "pkg"))
        assertEquals("com.example.notes", mindScreenNoteName("   ", "com.example.notes"))
    }
}

package dev.ustno.mind.assist

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class MindScreenStoreTest {
    @get:Rule val folder = TemporaryFolder()

    private fun snap(pkg: String, focused: Boolean = true): ScreenSnapshot =
        ScreenSnapshot(pkg, "", "", ScreenRead("t", "", 1, 0, 0, false, false, 1), focused)

    @Test fun keepsWhatArrivedAndDropsItWhenAFreshPanelOpens() {
        val store = MindScreenStore()
        store.beginShow(wasVisible = false)
        val first = snap("a")
        store.put(first)
        assertSame(first, store.current())
        store.beginShow(wasVisible = false)
        assertNull(store.current())
        assertNull(store.forAsk())
    }

    @Test fun aSecondPressKeepsTheOldScreenOnlyForTheQuestion() {
        val store = MindScreenStore()
        store.beginShow(wasVisible = false)
        val first = snap("a")
        store.put(first)
        store.beginShow(wasVisible = true)
        assertNull(store.current())
        assertSame(first, store.forAsk())
        val second = snap("b")
        store.put(second)
        assertSame(second, store.current())
        assertSame(second, store.forAsk())
    }

    @Test fun aFocusedWindowIsNotReplacedByAnotherOne() {
        val store = MindScreenStore()
        store.beginShow(wasVisible = false)
        val focused = snap("main")
        store.put(focused)
        store.put(snap("other", focused = false))
        assertSame(focused, store.current())
        val unfocused = MindScreenStore()
        unfocused.beginShow(wasVisible = false)
        unfocused.put(snap("other", focused = false))
        val main = snap("main")
        unfocused.put(main)
        assertSame(main, unfocused.current())
    }

    @Test fun clearForgetsEverything() {
        val store = MindScreenStore()
        store.beginShow(wasVisible = false)
        store.put(snap("a"))
        store.beginShow(wasVisible = true)
        store.clear()
        assertNull(store.current())
        assertNull(store.forAsk())
    }

    @Test fun writesTheFileAndSweepsOldOnes() {
        val dir = File(folder.root, MindScreenFiles.DIR)
        val file = MindScreenFiles.write(dir, "hello", 1_000_000_000_000L)
        assertNotNull(file)
        assertEquals("hello", file!!.readText())
        assertTrue(file.name.startsWith("screen-") && file.name.endsWith(".txt"))
        file.setLastModified(1_000L)
        val fresh = File(dir, "screen-new.txt")
        fresh.writeText("x")
        fresh.setLastModified(1_000_000L)
        MindScreenFiles.sweep(dir, 1_000_000L + MindScreenFiles.KEEP_MS - 1)
        assertTrue(!file.exists())
        assertTrue(fresh.exists())
    }

    @Test fun writesTheShotBytesAndTheSweepRemovesIt() {
        val dir = File(folder.root, MindScreenFiles.DIR)
        val bytes = byteArrayOf(1, 2, 3, 4)
        val file = MindScreenFiles.writeShot(dir, bytes, 1_000_000_000_000L)
        assertNotNull(file)
        assertTrue(file!!.name.startsWith("shot-") && file.name.endsWith(".jpg"))
        assertEquals(bytes.toList(), file.readBytes().toList())
        file.setLastModified(1_000L)
        MindScreenFiles.sweep(dir, 1_000L + MindScreenFiles.KEEP_MS + 1)
        assertTrue(!file.exists())
    }

    @Test fun theSweepOnHideKeepsAFreshShotAndRemovesAnOldOne() {
        val dir = File(folder.root, MindScreenFiles.DIR)
        val fresh = MindScreenFiles.writeShot(dir, byteArrayOf(1), 1_000_000_000_000L)
        val old = MindScreenFiles.writeShot(dir, byteArrayOf(2), 1_000_000_000_001L)
        assertNotNull(fresh)
        assertNotNull(old)
        fresh!!.setLastModified(1_000_000L)
        old!!.setLastModified(1_000L)
        val now = 1_000_000L + MindScreenFiles.HIDE_KEEP_MS - 1
        MindScreenFiles.sweep(dir, now, MindScreenFiles.HIDE_KEEP_MS)
        assertTrue(fresh.exists())
        assertTrue(!old.exists())
        assertTrue(MindScreenFiles.HIDE_KEEP_MS < MindScreenFiles.KEEP_MS)
    }
}

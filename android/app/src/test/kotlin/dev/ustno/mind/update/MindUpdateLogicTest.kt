package dev.ustno.mind.update

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class MindUpdateLogicTest {
    @get:Rule
    val tmp = TemporaryFolder()

    private fun folder(): File = File(tmp.root, "mind_update").also { it.mkdirs() }

    private fun apk(dir: File, name: String = "Mind-1001.apk", bytes: Int = 10): File =
        File(dir, name).also { it.writeBytes(ByteArray(bytes)) }

    @Test
    fun goodFileIsAccepted() {
        val dir = folder()
        val file = apk(dir)
        assertNull(mindUpdateCheckFile(dir, file.path, 10L))
    }

    @Test
    fun emptyOrNullPathIsBadPath() {
        val dir = folder()
        assertEquals("badPath", mindUpdateCheckFile(dir, null, 10L))
        assertEquals("badPath", mindUpdateCheckFile(dir, "", 10L))
    }

    @Test
    fun dotDotOutOfFolderIsBadPath() {
        val dir = folder()
        apk(tmp.root, "Mind-1.apk")
        assertEquals("badPath", mindUpdateCheckFile(dir, dir.path + "/../Mind-1.apk", 10L))
    }

    @Test
    fun otherFolderIsBadPath() {
        val dir = folder()
        val other = File(tmp.root, "other").also { it.mkdirs() }
        val file = apk(other)
        assertEquals("badPath", mindUpdateCheckFile(dir, file.path, 10L))
    }

    @Test
    fun siblingFolderWithSamePrefixIsBadPath() {
        val dir = folder()
        val sibling = File(tmp.root, "mind_update2").also { it.mkdirs() }
        val file = apk(sibling)
        assertEquals("badPath", mindUpdateCheckFile(dir, file.path, 10L))
    }

    @Test
    fun folderItselfIsBadPath() {
        val dir = folder()
        assertEquals("badPath", mindUpdateCheckFile(dir, dir.path, 10L))
    }

    @Test
    fun notApkIsBadPath() {
        val dir = folder()
        val file = apk(dir, "Mind-1001.apk.part")
        assertEquals("badPath", mindUpdateCheckFile(dir, file.path, 10L))
    }

    @Test
    fun missingFileIsMissing() {
        val dir = folder()
        assertEquals("missing", mindUpdateCheckFile(dir, File(dir, "Mind-5.apk").path, 10L))
    }

    @Test
    fun wrongOrBadSizeIsBadSize() {
        val dir = folder()
        val file = apk(dir)
        assertEquals("badSize", mindUpdateCheckFile(dir, file.path, 11L))
        assertEquals("badSize", mindUpdateCheckFile(dir, file.path, 0L))
        assertEquals("badSize", mindUpdateCheckFile(dir, file.path, null))
    }

    @Test
    fun packageMustMatch() {
        assertTrue(mindUpdatePackageOk("dev.ustno.mind", "dev.ustno.mind"))
        assertFalse(mindUpdatePackageOk("dev.other", "dev.ustno.mind"))
        assertFalse(mindUpdatePackageOk(null, "dev.ustno.mind"))
    }
}

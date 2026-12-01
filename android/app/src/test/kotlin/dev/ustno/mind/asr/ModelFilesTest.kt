package dev.ustno.mind.asr

import java.io.File
import java.io.ByteArrayInputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class ModelFilesTest {
    @get:Rule
    val tmp = TemporaryFolder()

    private val abc = "abc".toByteArray()
    private val abcSha = "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad"
    private val spec = ModelFile("a.bin", 3L, abcSha, "https://example.invalid/a.bin")

    private fun files(root: File = File(tmp.root, "mind-asr")) = ModelFiles(root, listOf(spec))

    @Test
    fun sha256KnownVector() {
        assertEquals(abcSha, ModelFiles.sha256(ByteArrayInputStream(abc)))
    }

    @Test
    fun emptyFolderIsNotReady() {
        val mf = files()
        assertFalse(mf.isReady())
        assertEquals(listOf(spec), mf.missing())
        assertEquals(3L, mf.missingBytes())
    }

    @Test
    fun installGoodFile() {
        val mf = files()
        val src = tmp.newFile("dl.bin").apply { writeBytes(abc) }
        assertEquals(InstallResult.OK, mf.install(spec, src))
        assertFalse(src.exists())
        assertTrue(mf.isReady())
        assertEquals(0L, mf.missingBytes())
        assertTrue(mf.matches(spec, mf.fileFor(spec)))
    }

    @Test
    fun installWrongSizeDeletesSource() {
        val mf = files()
        val src = tmp.newFile("dl.bin").apply { writeBytes("abcd".toByteArray()) }
        assertEquals(InstallResult.BAD_SIZE, mf.install(spec, src))
        assertFalse(src.exists())
        assertFalse(mf.isReady())
    }

    @Test
    fun installWrongHashDeletesSource() {
        val mf = files()
        val src = tmp.newFile("dl.bin").apply { writeBytes("abd".toByteArray()) }
        assertEquals(InstallResult.BAD_HASH, mf.install(spec, src))
        assertFalse(src.exists())
        assertFalse(mf.isReady())
    }

    @Test
    fun installMissingSource() {
        assertEquals(InstallResult.MISSING, files().install(spec, File(tmp.root, "none.bin")))
    }

    @Test
    fun installReplacesBrokenOldFile() {
        val root = tmp.newFolder("mind-asr")
        File(root, "a.bin").writeBytes("zz".toByteArray())
        val mf = files(root)
        assertFalse(mf.isReady())
        val src = tmp.newFile("dl.bin").apply { writeBytes(abc) }
        assertEquals(InstallResult.OK, mf.install(spec, src))
        assertTrue(mf.isReady())
    }

    @Test
    fun cleanupRemovesTmpAndWrongSize() {
        val root = tmp.newFolder("mind-asr")
        File(root, "a.bin").writeBytes("zz".toByteArray())
        File(root, "a.bin.tmp").writeBytes(abc)
        File(root, "other.txt").writeBytes(abc)
        assertEquals(2, files(root).cleanup())
        assertTrue(File(root, "other.txt").exists())
    }

    @Test
    fun cleanupKeepsGoodFile() {
        val root = tmp.newFolder("mind-asr")
        File(root, "a.bin").writeBytes(abc)
        assertEquals(0, files(root).cleanup())
        assertTrue(files(root).isReady())
    }

    @Test
    fun deleteAllRemovesFiles() {
        val root = tmp.newFolder("mind-asr")
        File(root, "a.bin").writeBytes(abc)
        val mf = files(root)
        mf.deleteAll()
        assertFalse(mf.isReady())
    }
}

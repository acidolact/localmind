package dev.ustno.mind.asr

import android.app.DownloadManager
import org.junit.Assert.assertEquals
import org.junit.Test

class DownloadLogicTest {
    private val a = ModelFile("a.bin", 100L, "x", "https://example.invalid/a.bin")
    private val b = ModelFile("b.bin", 300L, "y", "https://example.invalid/b.bin")

    @Test
    fun networkTypes() {
        assertEquals(2, DownloadLogic.networkTypes(true))
        assertEquals(3, DownloadLogic.networkTypes(false))
    }

    @Test
    fun statusMapping() {
        assertEquals(FileStatus.PENDING, DownloadLogic.statusOf(DownloadManager.STATUS_PENDING, 0))
        assertEquals(FileStatus.RUNNING, DownloadLogic.statusOf(DownloadManager.STATUS_RUNNING, 0))
        assertEquals(
            FileStatus.WAITING_NETWORK,
            DownloadLogic.statusOf(DownloadManager.STATUS_PAUSED, DownloadManager.PAUSED_QUEUED_FOR_WIFI),
        )
        assertEquals(
            FileStatus.WAITING_NETWORK,
            DownloadLogic.statusOf(DownloadManager.STATUS_PAUSED, DownloadManager.PAUSED_WAITING_FOR_NETWORK),
        )
        assertEquals(
            FileStatus.RUNNING,
            DownloadLogic.statusOf(DownloadManager.STATUS_PAUSED, DownloadManager.PAUSED_WAITING_TO_RETRY),
        )
        assertEquals(FileStatus.SUCCESSFUL, DownloadLogic.statusOf(DownloadManager.STATUS_SUCCESSFUL, 0))
        assertEquals(FileStatus.FAILED, DownloadLogic.statusOf(DownloadManager.STATUS_FAILED, 1000))
    }

    @Test
    fun phases() {
        assertEquals(DownloadPhase.IDLE, DownloadLogic.phase(emptyList()))
        assertEquals(
            DownloadPhase.SUCCESS,
            DownloadLogic.phase(listOf(FileStatus.SUCCESSFUL, FileStatus.SUCCESSFUL)),
        )
        assertEquals(
            DownloadPhase.FAILED,
            DownloadLogic.phase(listOf(FileStatus.RUNNING, FileStatus.FAILED)),
        )
        assertEquals(
            DownloadPhase.FAILED,
            DownloadLogic.phase(listOf(FileStatus.SUCCESSFUL, FileStatus.GONE)),
        )
        assertEquals(
            DownloadPhase.RUNNING,
            DownloadLogic.phase(listOf(FileStatus.WAITING_NETWORK, FileStatus.RUNNING)),
        )
        assertEquals(
            DownloadPhase.RUNNING,
            DownloadLogic.phase(listOf(FileStatus.SUCCESSFUL, FileStatus.PENDING)),
        )
        assertEquals(
            DownloadPhase.WAITING_NETWORK,
            DownloadLogic.phase(listOf(FileStatus.SUCCESSFUL, FileStatus.WAITING_NETWORK)),
        )
    }

    @Test
    fun totalDownloadedClampsEachFile() {
        val done = mapOf("a.bin" to 150L, "b.bin" to 100L, "zzz" to 999L)
        assertEquals(200L, DownloadLogic.totalDownloaded(listOf(a, b), done))
        assertEquals(0L, DownloadLogic.totalDownloaded(listOf(a, b), mapOf("a.bin" to -5L)))
    }

    @Test
    fun percent() {
        assertEquals(0, DownloadLogic.percent(10L, 0L))
        assertEquals(25, DownloadLogic.percent(100L, 400L))
        assertEquals(100, DownloadLogic.percent(500L, 400L))
        assertEquals(0, DownloadLogic.percent(-1L, 400L))
    }

    @Test
    fun idsRoundTrip() {
        val ids = mapOf("encoder.int8.onnx" to 12L, "tokens.txt" to 34L)
        assertEquals(ids, DownloadLogic.decodeIds(DownloadLogic.encodeIds(ids)))
    }

    @Test
    fun decodeIgnoresBrokenEntries() {
        val raw = setOf("a.bin=7", "noequals", "=5", "b.bin=abc")
        assertEquals(mapOf("a.bin" to 7L), DownloadLogic.decodeIds(raw))
    }

    @Test
    fun stagingSubPath() {
        assertEquals("mind-asr-dl/a.bin", DownloadLogic.stagingSubPath(a))
    }
}

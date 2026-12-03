package dev.ustno.mind.assist

import android.app.ApplicationExitInfo
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class MindReportFileTest {
    @get:Rule
    val folder = TemporaryFolder()

    @Before
    fun fresh() = MindReport.clearMemory()

    private fun lineOf(text: String): List<String> = text.split("\n")

    @Test
    fun aLineSurvivesTheDeathOfTheProcess() {
        val file = File(folder.root, "report.log")
        MindReport.attach(file, "start one")
        MindReport.add("panel shown")
        MindReport.clearMemory() // the process died
        MindReport.attach(file, "start two")
        val text = MindReport.text(emptyList())
        assertTrue(text.contains("panel shown"))
        assertTrue(text.indexOf("start one") < text.indexOf("panel shown"))
        assertTrue(text.indexOf("panel shown") < text.indexOf("start two"))
    }

    @Test
    fun linesBeforeAttachStayAfterTheMarker() {
        MindReport.add("early line")
        MindReport.attach(File(folder.root, "report.log"), "start")
        val text = MindReport.text(emptyList())
        assertTrue(text.indexOf("start") < text.indexOf("early line"))
    }

    @Test
    fun theReportKeepsOnlyTheLastFourHundredLines() {
        val file = File(folder.root, "report.log")
        MindReport.attach(file, "start one")
        for (i in 0 until 450) MindReport.add("l$i")
        MindReport.clearMemory()
        MindReport.attach(file, "start two")
        val rows = lineOf(MindReport.text(emptyList()))
        assertEquals(400, rows.size)
        assertTrue(rows.any { it.endsWith(" l449") })
        assertFalse(rows.any { it.endsWith(" l0") })
    }

    @Test
    fun aLongFileIsWrittenAgainFromMemory() {
        val file = File(folder.root, "report.log")
        MindReport.attach(file, "start")
        val wide = "x".repeat(1000)
        for (i in 0 until 300) MindReport.add("w$i $wide")
        assertEquals(lineOf(MindReport.text(emptyList())).size, file.readLines().size)
    }

    @Test
    fun aNewLineInsideATextDoesNotSplitTheLine() {
        MindReport.add("one\ntwo")
        assertEquals(1, lineOf(MindReport.text(emptyList())).size)
    }

    @Test
    fun aFailureLineHasTheTypeAndThePlaceButNotTheMessage() {
        val line = mindFailureLine("onShow", IllegalStateException("secret question text"))
        assertTrue(line.contains("place=onShow"))
        assertTrue(line.contains("type=java.lang.IllegalStateException"))
        assertFalse(line.contains("secret"))
    }

    @Test
    fun aFailureLineNamesTheCause() {
        val line = mindFailureLine("x", RuntimeException("a", IllegalArgumentException("b")))
        assertTrue(line.contains("cause=java.lang.IllegalArgumentException"))
    }

    @Test
    fun exitReasonsHaveNames() {
        assertEquals("ANR", mindExitReasonName(ApplicationExitInfo.REASON_ANR))
        assertEquals("CRASH", mindExitReasonName(ApplicationExitInfo.REASON_CRASH))
        assertEquals("CRASH_NATIVE", mindExitReasonName(ApplicationExitInfo.REASON_CRASH_NATIVE))
        assertEquals("reason99", mindExitReasonName(99))
    }

    @Test
    fun anExitLineHasNumbersOnly() {
        assertEquals(
            "previous exit: pid=7 reason=ANR status=0 importance=100 ts=123",
            mindExitLine(7, ApplicationExitInfo.REASON_ANR, 0, 100, 123L),
        )
    }
}

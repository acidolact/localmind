package dev.ustno.mind.assist

import org.junit.Assert.assertEquals
import org.junit.Test

class MindEngineProbeTest {
    @Test
    fun pingFlagsReadOnlyTheTwoBooleans() {
        val reply = mapOf("ready" to true, "hasServer" to true, "hasModel" to false, "secret" to "x")
        assertEquals("hasServer=true hasModel=false", mindEnginePingFlags(reply))
    }

    @Test
    fun pingFlagsOfAnythingElseAreFalse() {
        assertEquals("hasServer=false hasModel=false", mindEnginePingFlags(null))
        assertEquals("hasServer=false hasModel=false", mindEnginePingFlags("text"))
    }

    @Test
    fun lineWithAnswer() {
        assertEquals(
            "engine: ready in 840 ms via=pong hasServer=true hasModel=false uiWasOpen=false",
            mindEngineLine(false, 840L, "pong", "hasServer=true hasModel=false", 30_000L)
        )
    }

    @Test
    fun lineWithReadyHasNoFlags() {
        assertEquals(
            "engine: ready in 12 ms via=ready uiWasOpen=true",
            mindEngineLine(true, 12L, "ready", null, 30_000L)
        )
    }

    @Test
    fun lineWithoutAnswer() {
        assertEquals(
            "engine: no answer in 30 s uiWasOpen=true",
            mindEngineLine(true, null, null, null, 30_000L)
        )
    }
}

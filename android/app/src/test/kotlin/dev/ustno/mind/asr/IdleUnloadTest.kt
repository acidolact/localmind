package dev.ustno.mind.asr

import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class IdleUnloadTest {
    @Test fun trimLevelsDecideUnload() {
        assertFalse(IdleUnload.shouldUnloadOnTrim(5))
        assertFalse(IdleUnload.shouldUnloadOnTrim(10))
        assertTrue(IdleUnload.shouldUnloadOnTrim(15))
        assertFalse(IdleUnload.shouldUnloadOnTrim(20))
        assertTrue(IdleUnload.shouldUnloadOnTrim(40))
        assertTrue(IdleUnload.shouldUnloadOnTrim(60))
        assertTrue(IdleUnload.shouldUnloadOnTrim(80))
    }

    @Test fun threadSchedulerRunsTheTask() {
        val latch = CountDownLatch(1)
        ThreadScheduler().schedule(10) { latch.countDown() }
        assertTrue(latch.await(2, TimeUnit.SECONDS))
    }

    @Test fun threadSchedulerSkipsCancelledTask() {
        val latch = CountDownLatch(1)
        val task = ThreadScheduler().schedule(300) { latch.countDown() }
        task.cancel()
        assertFalse(latch.await(700, TimeUnit.MILLISECONDS))
    }
}

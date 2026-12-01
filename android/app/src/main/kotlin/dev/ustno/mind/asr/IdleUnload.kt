package dev.ustno.mind.asr

import java.util.concurrent.ScheduledThreadPoolExecutor
import java.util.concurrent.ThreadFactory
import java.util.concurrent.TimeUnit

/** A delayed job that can be cancelled. */
interface ScheduledTask {
    fun cancel()
}

/** Runs a job once after a delay, on a thread of its own. */
interface Scheduler {
    fun schedule(delayMs: Long, task: () -> Unit): ScheduledTask
}

/** [Scheduler] on one daemon thread. */
class ThreadScheduler : Scheduler {
    private val executor = ScheduledThreadPoolExecutor(
        1,
        ThreadFactory { r -> Thread(r, "mind-asr-timer").also { it.isDaemon = true } },
    ).also { it.setRemoveOnCancelPolicy(true) }

    override fun schedule(delayMs: Long, task: () -> Unit): ScheduledTask {
        val future = executor.schedule(Runnable { task() }, delayMs, TimeUnit.MILLISECONDS)
        return object : ScheduledTask {
            override fun cancel() {
                future.cancel(false)
            }
        }
    }
}

/** When the speech model leaves memory. Pure numbers, no Android classes. */
object IdleUnload {
    /** The model stays loaded this long after the last session. */
    const val DEFAULT_MS = 180_000L

    /**
     * [level] comes from ComponentCallbacks2.onTrimMemory. Unload at 15 (RUNNING_CRITICAL) and from 40
     * (BACKGROUND, MODERATE, COMPLETE). 5, 10 and 20 (UI_HIDDEN) keep the model.
     */
    fun shouldUnloadOnTrim(level: Int): Boolean = level == 15 || level >= 40
}

package dev.ustno.mind.assist

import android.app.ActivityManager
import android.app.ApplicationExitInfo
import android.content.Context
import android.os.Build

/** The name of an [ApplicationExitInfo] reason (Android 11 and later). Unknown numbers are shown as `reasonN`. */
fun mindExitReasonName(reason: Int): String = when (reason) {
    ApplicationExitInfo.REASON_ANR -> "ANR"
    ApplicationExitInfo.REASON_CRASH -> "CRASH"
    ApplicationExitInfo.REASON_CRASH_NATIVE -> "CRASH_NATIVE"
    ApplicationExitInfo.REASON_DEPENDENCY_DIED -> "DEPENDENCY_DIED"
    ApplicationExitInfo.REASON_EXCESSIVE_RESOURCE_USAGE -> "EXCESSIVE_RESOURCE_USAGE"
    ApplicationExitInfo.REASON_EXIT_SELF -> "EXIT_SELF"
    ApplicationExitInfo.REASON_INITIALIZATION_FAILURE -> "INITIALIZATION_FAILURE"
    ApplicationExitInfo.REASON_LOW_MEMORY -> "LOW_MEMORY"
    ApplicationExitInfo.REASON_OTHER -> "OTHER"
    ApplicationExitInfo.REASON_PERMISSION_CHANGE -> "PERMISSION_CHANGE"
    ApplicationExitInfo.REASON_SIGNALED -> "SIGNALED"
    ApplicationExitInfo.REASON_UNKNOWN -> "UNKNOWN"
    ApplicationExitInfo.REASON_USER_REQUESTED -> "USER_REQUESTED"
    ApplicationExitInfo.REASON_USER_STOPPED -> "USER_STOPPED"
    else -> "reason$reason"
}

/** One report line about a process that ended. Numbers only, no description text of the system. */
fun mindExitLine(pid: Int, reason: Int, status: Int, importance: Int, timestamp: Long): String =
    "previous exit: pid=$pid reason=${mindExitReasonName(reason)} status=$status " +
        "importance=$importance ts=$timestamp"

/**
 * Why the last processes of the app ended (a crash, an ANR, a native crash, a kill for memory): the system
 * keeps this, so it explains a death that left no line in the report. Newest first. Empty before Android 11.
 */
fun mindExitLines(context: Context): List<String> {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return emptyList()
    return try {
        val manager = context.getSystemService(ActivityManager::class.java) ?: return emptyList()
        manager.getHistoricalProcessExitReasons(null, 0, EXIT_COUNT).map { info ->
            mindExitLine(info.pid, info.reason, info.status, info.importance, info.timestamp)
        }
    } catch (e: RuntimeException) {
        listOf("previous exit: unreadable(${e.javaClass.simpleName})")
    }
}

private const val EXIT_COUNT = 5

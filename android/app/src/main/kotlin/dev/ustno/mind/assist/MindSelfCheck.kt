package dev.ustno.mind.assist

/** Result of one self-check: ok, a warning (something is missing), or a failure. */
enum class MindCheckStatus { OK, WARN, FAIL }

/** The result of one tool check. [reason] is short, one line, and holds no user data, addresses or keys. */
class MindCheckResult(val id: String, val status: MindCheckStatus, val reason: String = "")

/** One check of one tool. [run] must not change the phone state and must not send anything out. */
class MindCheck(val id: String, val run: () -> MindCheckResult)

private const val MAX_REASON = 80

/**
 * The registry. Later tasks add their checks to this list. Checks that need a Context are built by the caller
 * and passed as [extra] (for example `mindIntentChecks(context)`).
 */
fun mindSelfChecks(extra: List<MindCheck> = emptyList()): List<MindCheck> = listOf(
    MindCheck("self_check") { MindCheckResult("self_check", MindCheckStatus.OK) }
) + extra

/**
 * Runs every check one after another. An exception inside a check becomes a failure of that tool
 * (only the class name of the exception is kept), the other checks still run.
 * The id of a result is always the id of its check.
 */
fun mindRunChecks(checks: List<MindCheck>): List<MindCheckResult> = checks.map { check ->
    try {
        val result = check.run()
        MindCheckResult(check.id, result.status, result.reason)
    } catch (e: Exception) {
        MindCheckResult(check.id, MindCheckStatus.FAIL, "exception ${e.javaClass.name}")
    }
}

private fun mindCheckMark(status: MindCheckStatus): String = when (status) {
    MindCheckStatus.OK -> "✓"
    MindCheckStatus.WARN -> "⚠"
    MindCheckStatus.FAIL -> "✗"
}

private fun mindCheckReason(reason: String): String {
    val one = reason.replace('\n', ' ').replace('\r', ' ').trim()
    return if (one.length > MAX_REASON) one.take(MAX_REASON) + "..." else one
}

/**
 * The summary as lines: a header with the counts, then one line per tool,
 * "mark id" for ok and "mark id: reason" otherwise (ok with a reason keeps the reason).
 */
fun mindCheckSummary(results: List<MindCheckResult>): List<String> {
    val ok = results.count { it.status == MindCheckStatus.OK }
    val warn = results.count { it.status == MindCheckStatus.WARN }
    val fail = results.count { it.status == MindCheckStatus.FAIL }
    val head = "self-check: ok=$ok warn=$warn fail=$fail"
    val rows = results.map {
        val reason = mindCheckReason(it.reason)
        val tail = if (reason.isEmpty()) "" else ": $reason"
        "${mindCheckMark(it.status)} ${it.id}$tail"
    }
    return listOf(head) + rows
}

/** Runs the registry and returns the summary text, lines joined with a line break. */
fun mindSelfCheckText(checks: List<MindCheck> = mindSelfChecks()): String =
    mindCheckSummary(mindRunChecks(checks)).joinToString("\n")

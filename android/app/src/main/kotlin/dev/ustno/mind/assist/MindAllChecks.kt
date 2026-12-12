package dev.ustno.mind.assist

import android.content.Context
import android.os.Handler
import android.os.Looper
import com.ryanheise.audioservice.AudioServicePlugin
import io.flutter.embedding.engine.FlutterEngineCache
import io.flutter.plugin.common.MethodChannel

private val CHECK_ID = Regex("[A-Za-z0-9_.-]{1,64}")

/** The one line that stands for the server checks when they could not be run. */
fun mindServersNotChecked(reason: String): List<MindCheckResult> =
    listOf(MindCheckResult("servers", MindCheckStatus.WARN, "not checked: $reason"))

/**
 * Turns the Dart reply of `serverChecks` (a list of maps id/status/reason) into results.
 * Entries with a wrong shape or an id that is not identifier-like are dropped; an unknown status counts as a failure.
 * A reply that is not a list, or holds no usable entry, becomes one warning line.
 */
fun mindServerReplyResults(reply: Any?): List<MindCheckResult> {
    val list = reply as? List<*> ?: return mindServersNotChecked("bad reply")
    val results = list.mapNotNull { item ->
        val map = item as? Map<*, *> ?: return@mapNotNull null
        val id = map["id"] as? String ?: return@mapNotNull null
        if (!CHECK_ID.matches(id)) return@mapNotNull null
        val status = when (map["status"]) {
            "ok" -> MindCheckStatus.OK
            "warn" -> MindCheckStatus.WARN
            else -> MindCheckStatus.FAIL
        }
        MindCheckResult(id, status, map["reason"] as? String ?: "")
    }
    return if (results.isEmpty()) mindServersNotChecked("no server checks in reply") else results
}

/** Report lines of a full run: the counts header, then one line per tool (local checks first, then servers). */
fun mindAllCheckLines(local: List<MindCheckResult>, server: List<MindCheckResult>): List<String> =
    mindCheckSummary(local + server)

/**
 * "Check everything": the checks of T62b and T62c run on a background thread, then the server checks are asked
 * from Dart on the channel dev.ustno.mind/quick_ask. Dart is asked only when the shared engine already exists;
 * this never starts the engine. The result lines go to [MindReport], so the screen, the share text and the
 * report file all show them. Call [start] from the main thread; [onDone] runs on the main thread.
 */
object MindAllChecks {
    const val SERVER_LIMIT_MS = 20_000L
    private val main = Handler(Looper.getMainLooper())
    private var running = false

    /** Returns false if a run is already going. */
    fun start(context: Context, onDone: () -> Unit): Boolean {
        if (running) return false
        running = true
        val app = context.applicationContext
        MindReport.add("self-check: start")
        Thread(Runnable {
            val local = try {
                mindRunChecks(mindSelfChecks(mindIntentChecks(app) + mindServiceChecks(app)))
            } catch (e: Exception) {
                listOf(MindCheckResult("local_checks", MindCheckStatus.FAIL, "exception ${e.javaClass.name}"))
            }
            main.post { askServers(local, onDone) }
        }, "mind-all-checks").start()
        return true
    }

    private fun askServers(local: List<MindCheckResult>, onDone: () -> Unit) {
        val engine = FlutterEngineCache.getInstance().get(AudioServicePlugin.getFlutterEngineId())
        if (engine == null) {
            finish(local, mindServersNotChecked("app not running"), onDone)
            return
        }
        var finished = false
        lateinit var timeout: Runnable

        fun done(server: List<MindCheckResult>) {
            if (finished) return
            finished = true
            main.removeCallbacks(timeout)
            finish(local, server, onDone)
        }

        timeout = Runnable { done(mindServersNotChecked("no answer in ${SERVER_LIMIT_MS / 1000} s")) }
        main.postDelayed(timeout, SERVER_LIMIT_MS)
        try {
            val channel = MethodChannel(engine.dartExecutor.binaryMessenger, MindEngineProbe.CHANNEL)
            channel.invokeMethod("serverChecks", null, object : MethodChannel.Result {
                override fun success(result: Any?) = done(mindServerReplyResults(result))
                override fun error(errorCode: String, errorMessage: String?, errorDetails: Any?) =
                    done(mindServersNotChecked("channel error"))
                override fun notImplemented() = done(mindServersNotChecked("not supported"))
            })
        } catch (e: RuntimeException) {
            done(mindServersNotChecked("channel ${e.javaClass.simpleName}"))
        }
    }

    private fun finish(local: List<MindCheckResult>, server: List<MindCheckResult>, onDone: () -> Unit) {
        mindAllCheckLines(local, server).forEach { MindReport.add(it) }
        running = false
        onDone()
    }
}

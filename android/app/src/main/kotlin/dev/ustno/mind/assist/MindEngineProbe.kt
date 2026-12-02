package dev.ustno.mind.assist

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import com.ryanheise.audioservice.AudioServicePlugin
import io.flutter.embedding.engine.FlutterEngineCache
import io.flutter.plugin.common.MethodChannel

/** Flags from the Dart `ping` reply. Only two booleans are read, nothing else is shown. */
fun mindEnginePingFlags(reply: Any?): String {
    val map = reply as? Map<*, *>
    return "hasServer=${map?.get("hasServer") == true} hasModel=${map?.get("hasModel") == true}"
}

/**
 * One report line of the engine probe. [answerMs] null means no answer within [limitMs];
 * [via] is "ready" or "pong"; [flags] is null when Dart did not report any.
 */
fun mindEngineLine(uiWasOpen: Boolean, answerMs: Long?, via: String?, flags: String?, limitMs: Long): String =
    if (answerMs == null) {
        "engine: no answer in ${limitMs / 1000} s uiWasOpen=$uiWasOpen"
    } else {
        listOfNotNull("engine: ready in $answerMs ms via=$via", flags, "uiWasOpen=$uiWasOpen").joinToString(" ")
    }

/**
 * Starts (or reuses) the shared Flutter engine without any screen and measures how long Dart needs to answer
 * on the channel dev.ustno.mind/quick_ask. Call [start] from the main thread. Only numbers and states go to
 * the report, never content.
 */
object MindEngineProbe {
    const val CHANNEL = "dev.ustno.mind/quick_ask"
    const val LIMIT_MS = 30_000L
    const val PING_EVERY_MS = 500L
    private val main = Handler(Looper.getMainLooper())
    private var running = false

    /** Returns false if a probe is already running or the engine could not be created. */
    fun start(context: Context, onDone: () -> Unit): Boolean {
        if (running) return false
        running = true
        val uiWasOpen = FlutterEngineCache.getInstance().get(AudioServicePlugin.getFlutterEngineId()) != null
        MindReport.add("engine: start uiWasOpen=$uiWasOpen")
        val began = SystemClock.elapsedRealtime()
        val engine = try {
            AudioServicePlugin.getFlutterEngine(context.applicationContext)
        } catch (e: RuntimeException) {
            MindReport.add("engine: could not start ${e.javaClass.simpleName}")
            running = false
            return false
        }
        val channel = MethodChannel(engine.dartExecutor.binaryMessenger, CHANNEL)
        var finished = false
        lateinit var tick: Runnable
        lateinit var timeout: Runnable

        fun finish(via: String?, flags: String?) {
            if (finished) return
            finished = true
            main.removeCallbacks(tick)
            main.removeCallbacks(timeout)
            channel.setMethodCallHandler(null)
            val ms = if (via == null) null else SystemClock.elapsedRealtime() - began
            MindReport.add(mindEngineLine(uiWasOpen, ms, via, flags, LIMIT_MS))
            running = false
            onDone()
        }

        tick = Runnable {
            if (!finished) {
                channel.invokeMethod("ping", null, object : MethodChannel.Result {
                    override fun success(result: Any?) = finish("pong", mindEnginePingFlags(result))
                    override fun error(errorCode: String, errorMessage: String?, errorDetails: Any?) = Unit
                    override fun notImplemented() = Unit
                })
                main.postDelayed(tick, PING_EVERY_MS)
            }
        }
        timeout = Runnable { finish(null, null) }
        // Registered before Dart can answer: Dart sends `ready` as soon as it starts.
        channel.setMethodCallHandler { call, result ->
            if (call.method == "ready") {
                result.success(null)
                finish("ready", null)
            } else {
                result.notImplemented()
            }
        }
        main.postDelayed(timeout, LIMIT_MS)
        main.post(tick)
        return true
    }
}

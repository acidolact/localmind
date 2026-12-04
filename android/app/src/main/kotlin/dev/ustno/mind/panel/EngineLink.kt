package dev.ustno.mind.panel

import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.Looper
import com.ryanheise.audioservice.AudioServicePlugin
import dev.ustno.mind.assist.MindEngineProbe
import dev.ustno.mind.tools.MindAndroidTools
import io.flutter.plugin.common.MethodChannel
import pro.momin.localmind.MainActivity

/** [QuickAskLink] on the shared Flutter engine (the same one as [MindEngineProbe]). Main thread only. */
class EngineLink(context: Context) : QuickAskLink {
    private val app = context.applicationContext
    private var channel: MethodChannel? = null

    override fun start(listener: QuickAskLink.Listener): Boolean {
        val engine = try {
            AudioServicePlugin.getFlutterEngine(app)
        } catch (e: RuntimeException) {
            return false
        }
        // Mind: the phone tools (alarm, timer, map) answer on this engine too (T28).
        MindAndroidTools.attach(engine.dartExecutor.binaryMessenger, app)
        val made = MethodChannel(engine.dartExecutor.binaryMessenger, MindEngineProbe.CHANNEL)
        made.setMethodCallHandler { call, result ->
            when (call.method) {
                "ready" -> {
                    result.success(null)
                    listener.onReady()
                }
                "state" -> {
                    result.success(null)
                    listener.onState(call.arguments)
                }
                else -> result.notImplemented()
            }
        }
        channel = made
        return true
    }

    override fun invoke(method: String, args: Map<String, Any?>?, onReply: ((Any?) -> Unit)?) {
        val target = channel
        if (target == null) {
            onReply?.invoke(null)
            return
        }
        target.invokeMethod(method, args, object : MethodChannel.Result {
            override fun success(result: Any?) {
                onReply?.invoke(result)
            }

            override fun error(errorCode: String, errorMessage: String?, errorDetails: Any?) {
                onReply?.invoke(null)
            }

            override fun notImplemented() {
                onReply?.invoke(null)
            }
        })
    }

    override fun openChat() {
        val intent = Intent(app, MainActivity::class.java)
            .setAction(Intent.ACTION_MAIN)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        try {
            app.startActivity(intent)
        } catch (e: RuntimeException) {
            // The system refused to open the app: nothing else to do, the panel closes anyway.
        }
    }
}

/** [QuickAskTimer] on the main looper. */
class MainTimer : QuickAskTimer {
    private val main = Handler(Looper.getMainLooper())

    override fun after(delayMs: Long, block: () -> Unit): () -> Unit {
        val task = Runnable { block() }
        main.postDelayed(task, delayMs)
        return { main.removeCallbacks(task) }
    }
}

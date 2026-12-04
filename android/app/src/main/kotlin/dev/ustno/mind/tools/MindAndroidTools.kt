package dev.ustno.mind.tools

import android.app.AlarmManager
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import dev.ustno.mind.assist.MindReport
import io.flutter.plugin.common.BinaryMessenger
import io.flutter.plugin.common.MethodChannel
import java.time.ZoneId

/**
 * How an activity is started for a phone tool. While the assistant panel is on screen `MindSession` binds itself
 * here, so the intent starts from the assistant window (`startAssistantActivity`); otherwise the app starts it.
 * Main thread only.
 */
object MindToolLauncher {
    private var owner: Any? = null
    private var starter: ((Intent) -> Unit)? = null
    private var closer: (() -> Unit)? = null

    fun bind(owner: Any, start: (Intent) -> Unit, close: () -> Unit) {
        this.owner = owner
        starter = start
        closer = close
    }

    /** Forgets the binding of [owner]; a binding of a newer owner stays. */
    fun unbind(owner: Any) {
        if (this.owner !== owner) return
        this.owner = null
        starter = null
        closer = null
    }

    internal fun startInPanel(intent: Intent): Boolean {
        val start = starter ?: return false
        start(intent)
        return true
    }

    internal fun closePanel() {
        closer?.invoke()
    }
}

/**
 * Runs the phone tools of the assistant (alarm, timer, map) for the Dart side over `dev.ustno.mind/android_tools`.
 * The person has already said yes in the panel (or the tool only reads). The reply is a map: `ok` (Boolean), `text`
 * (for the model, English), `code` (null, `bad_args`, `no_app` or `failed`). Alarm, timer and question texts are
 * never logged: the report gets the tool name and the outcome only. Main thread only.
 */
object MindAndroidTools {
    const val CHANNEL = "dev.ustno.mind/android_tools"

    private const val REFUSED = "The phone refused to start the action. Tell the user."

    private enum class Started { Yes, NoApp, Failed }

    /** Listens on the engine of [messenger]. Safe to call again for the same engine: the handler is replaced. */
    fun attach(messenger: BinaryMessenger, context: Context) {
        val app = context.applicationContext
        MethodChannel(messenger, CHANNEL).setMethodCallHandler { call, result ->
            if (call.method != "run") {
                result.notImplemented()
            } else {
                val tool = call.argument<String>("tool") ?: ""
                val args = call.argument<Map<*, *>>("args")
                result.success(execute(app, tool, args))
            }
        }
    }

    fun execute(app: Context, tool: String, args: Map<*, *>?): Map<String, Any?> {
        val reply = when (val plan = MindToolPlans.plan(tool, args)) {
            is ToolPlan.Invalid -> answer(false, plan.text, "bad_args")
            ToolPlan.NextAlarm -> nextAlarm(app)
            is ToolPlan.Launch -> launch(app, plan)
        }
        MindReport.add("tool $tool ok=${reply["ok"]} code=${reply["code"]}")
        return reply
    }

    private fun answer(ok: Boolean, text: String, code: String?): Map<String, Any?> =
        mapOf("ok" to ok, "text" to text, "code" to code)

    private fun nextAlarm(app: Context): Map<String, Any?> {
        val manager = app.getSystemService(AlarmManager::class.java)
            ?: return answer(false, "The phone does not give the next alarm.", "failed")
        val millis = try {
            manager.nextAlarmClock?.triggerTime
        } catch (e: SecurityException) {
            return answer(false, "The phone does not give the next alarm.", "failed")
        }
        return answer(true, MindToolPlans.nextAlarmText(millis, ZoneId.systemDefault()), null)
    }

    private fun launch(app: Context, plan: ToolPlan.Launch): Map<String, Any?> {
        var noApp = false
        for (spec in plan.intents) {
            when (start(app, toIntent(spec))) {
                Started.Yes -> {
                    if (plan.leavesPanel) MindToolLauncher.closePanel()
                    return answer(true, plan.okText, null)
                }
                Started.NoApp -> noApp = true
                Started.Failed -> return answer(false, REFUSED, "failed")
            }
        }
        return if (noApp) {
            answer(false, plan.noAppText, "no_app")
        } else {
            answer(false, REFUSED, "failed")
        }
    }

    private fun start(app: Context, intent: Intent): Started {
        try {
            if (MindToolLauncher.startInPanel(intent)) return Started.Yes
        } catch (e: ActivityNotFoundException) {
            return Started.NoApp
        } catch (e: RuntimeException) {
            // The assistant window may be gone already: start from the app as below.
        }
        return try {
            app.startActivity(intent)
            Started.Yes
        } catch (e: ActivityNotFoundException) {
            Started.NoApp
        } catch (e: RuntimeException) {
            Started.Failed
        }
    }

    private fun toIntent(spec: IntentSpec): Intent {
        val intent = Intent(spec.action)
        spec.data?.let { intent.data = Uri.parse(it) }
        for ((key, value) in spec.extras) {
            when (value) {
                is Int -> intent.putExtra(key, value)
                is Boolean -> intent.putExtra(key, value)
                is String -> intent.putExtra(key, value)
                is List<*> -> intent.putIntegerArrayListExtra(key, ArrayList(value.filterIsInstance<Int>()))
            }
        }
        return intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
}

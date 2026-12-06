package dev.ustno.mind.tools

import android.content.Context
import dev.ustno.mind.assist.MindReport

/**
 * Runs the tool `share` for [MindAndroidTools] (T54c). The person has already said yes in the panel and has seen the
 * text. The system share sheet starts through [MindAndroidTools.launch]; the person picks the app there. The text is
 * never logged: the report gets the tool name and the outcome only. Main thread only.
 */
object MindShareTools {
    private const val REFUSED = "The phone refused to start the action. Tell the user."

    /** The reply is the same map as in [MindAndroidTools.execute]: `ok`, `text`, `code`. */
    fun run(app: Context, tool: String, args: Map<*, *>?): Map<String, Any?> {
        val reply = when (val plan = MindSharePlans.plan(tool, args)) {
            is ToolPlan.Launch -> MindAndroidTools.launch(app, plan)
            is ToolPlan.Invalid -> mapOf("ok" to false, "text" to plan.text, "code" to "bad_args")
            else -> mapOf("ok" to false, "text" to REFUSED, "code" to "failed")
        }
        MindReport.add("tool $tool ok=${reply["ok"]} code=${reply["code"]}")
        return reply
    }
}

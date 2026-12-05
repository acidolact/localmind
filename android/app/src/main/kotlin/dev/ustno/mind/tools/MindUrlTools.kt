package dev.ustno.mind.tools

import android.content.Context
import dev.ustno.mind.assist.MindReport

/**
 * Runs the tool `open_url` for [MindAndroidTools] (T51c). The person has already said yes once for the whole set in
 * the panel. Every address starts as `ACTION_VIEW` through [MindAndroidTools.launch]; the panel closes after the last
 * one. Addresses are never logged: the report gets the tool name and the outcome only. Main thread only.
 */
object MindUrlTools {
    /** The reply is the same map as in [MindAndroidTools.execute]: `ok`, `text`, `code`. */
    fun run(app: Context, tool: String, args: Map<*, *>?): Map<String, Any?> {
        val reply = when (val plan = MindUrlPlans.plan(tool, args)) {
            is UrlPlan.Invalid -> mapOf("ok" to false, "text" to plan.text, "code" to "bad_args")
            is UrlPlan.Open -> open(app, plan.urls)
        }
        MindReport.add("tool $tool ok=${reply["ok"]} code=${reply["code"]}")
        return reply
    }

    private fun open(app: Context, urls: List<String>): Map<String, Any?> {
        var opened = 0
        var lastOpened = false
        var firstFailure: Map<String, Any?>? = null
        for ((index, url) in urls.withIndex()) {
            val last = index == urls.lastIndex
            val result = MindAndroidTools.launch(app, MindUrlPlans.launch(url, last))
            val ok = result["ok"] == true
            if (ok) opened++ else if (firstFailure == null) firstFailure = result
            if (last) lastOpened = ok
        }
        // The last address failed after others opened: the panel did not close by itself.
        if (opened > 0 && !lastOpened) MindToolLauncher.closePanel()
        val failure = firstFailure
        return if (opened == 0 && failure != null) {
            failure
        } else {
            mapOf("ok" to true, "text" to MindUrlPlans.openedText(opened, urls.size), "code" to null)
        }
    }
}

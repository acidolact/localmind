package dev.ustno.mind.tools

import android.content.Context
import dev.ustno.mind.assist.MindReport
import java.net.URLEncoder

/**
 * Pure logic of the tool `nearby_places` (T34g2): the argument check and the map intents. No Android classes. The
 * position of the phone is never read here: the map app finds it itself, so the model and this app never see it.
 * The texts go to the model, so they are English.
 */
object MindPlacePlans {
    const val NEARBY_PLACES = "nearby_places"

    private const val MAX_QUERY = 200
    private const val MAX_APP = 20
    private val WHITESPACE = Regex("\\s+")

    fun handles(tool: String): Boolean = tool == NEARBY_PLACES

    /** A [ToolPlan.Launch] with the map search, or [ToolPlan.Invalid]. [args]: `query` and `app` (the map setting). */
    fun plan(tool: String, args: Map<*, *>?): ToolPlan {
        if (tool != NEARBY_PLACES) return ToolPlan.Invalid("Unknown tool: $tool")
        val query = textArg(args, "query", MAX_QUERY)
            ?: return ToolPlan.Invalid("query is required: the kind of place to find, for example pharmacy. Ask the user.")
        val encoded = URLEncoder.encode(query, "UTF-8").replace("+", "%20")
        val yandex = IntentSpec(MindToolPlans.ACTION_VIEW, MindToolPlans.YANDEX_MAPS + encoded)
        val dgis = IntentSpec(MindToolPlans.ACTION_VIEW, MindToolPlans.DGIS_SEARCH + encoded)
        val geo = IntentSpec(MindToolPlans.ACTION_VIEW, MindToolPlans.GEO + encoded)
        val intents = when (textArg(args, "app", MAX_APP)) {
            MindToolPlans.APP_YANDEX -> listOf(yandex, geo)
            MindToolPlans.APP_2GIS -> listOf(dgis, geo)
            MindToolPlans.APP_OTHER -> listOf(geo)
            else -> listOf(yandex, dgis, geo)
        }
        return ToolPlan.Launch(
            intents = intents,
            okText = "The map is open with the search \"$query\" near the user. " +
                "The map app finds the position itself; you do not know it. Tell the user to look at the map.",
            noAppText = "No map app was found on this phone. Tell the user.",
            leavesPanel = true,
        )
    }

    private fun textArg(args: Map<*, *>?, key: String, max: Int): String? {
        val raw = args?.get(key) as? String ?: return null
        return raw.trim().replace(WHITESPACE, " ").take(max).ifEmpty { null }
    }
}

/**
 * Runs the tool `nearby_places` for [MindAndroidTools] (T34g2). It only opens the map app, so no permission is
 * asked. The person has already said yes in the panel. The reply is the same map as in [MindAndroidTools.execute]:
 * `ok`, `text`, `code`. The report gets the tool name and the outcome only, never the query.
 */
object MindPlaceTools {
    fun run(app: Context, tool: String, args: Map<*, *>?): Map<String, Any?> {
        val reply = when (val plan = MindPlacePlans.plan(tool, args)) {
            is ToolPlan.Launch -> MindAndroidTools.launch(app, plan)
            is ToolPlan.Invalid -> mapOf("ok" to false, "text" to plan.text, "code" to "bad_args")
            else -> mapOf("ok" to false, "text" to "The action failed.", "code" to "failed")
        }
        MindReport.add("tool $tool ok=${reply["ok"]} code=${reply["code"]}")
        return reply
    }
}

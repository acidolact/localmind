package dev.ustno.mind.tools

/**
 * Pure logic of the tool `share` (T54c): argument checks again (Dart checked them already) and the intent that opens
 * the system share sheet. No Android classes. The texts go to the model, so they are English. The text and the title
 * are never put into a reply text.
 */
object MindSharePlans {
    const val SHARE = "share"
    const val MAX_TEXT = 4000
    const val MAX_TITLE = 100

    /** Value of `Intent.ACTION_SEND`. */
    const val ACTION_SEND = "android.intent.action.SEND"

    /** Value of `Intent.EXTRA_TEXT`. */
    const val EXTRA_TEXT = "android.intent.extra.TEXT"

    /** Value of `Intent.EXTRA_SUBJECT`. */
    const val EXTRA_SUBJECT = "android.intent.extra.SUBJECT"

    private const val NO_APP = "No app on the phone can take shared text. Tell the user."
    private const val OK = "Opened the share sheet. The user picks the app."

    private val WHITESPACE = Regex("\\s+")

    fun handles(tool: String): Boolean = tool == SHARE

    /** A [ToolPlan.Launch] with one chooser intent, or a [ToolPlan.Invalid]. */
    fun plan(tool: String, args: Map<*, *>?): ToolPlan {
        if (tool != SHARE) return ToolPlan.Invalid("Unknown tool: $tool")
        val text = (args?.get("text") as? String)?.trim().orEmpty()
        if (text.isEmpty()) {
            return ToolPlan.Invalid("text is required: the words to share. Ask the user what to share.")
        }
        if (text.codePointCount(0, text.length) > MAX_TEXT) {
            return ToolPlan.Invalid("text is too long: at most 4000 characters. Make it shorter.")
        }
        val rawTitle = args?.get("title")
        var title = ""
        if (rawTitle != null) {
            if (rawTitle !is String) return ToolPlan.Invalid("title must be a string.")
            title = rawTitle.trim().replace(WHITESPACE, " ")
            if (title.codePointCount(0, title.length) > MAX_TITLE) {
                return ToolPlan.Invalid("title is too long: at most 100 characters. Make it shorter.")
            }
        }
        val extras = linkedMapOf<String, Any>(EXTRA_TEXT to text)
        if (title.isNotEmpty()) extras[EXTRA_SUBJECT] = title
        return ToolPlan.Launch(
            intents = listOf(IntentSpec(action = ACTION_SEND, extras = extras, type = "text/plain", chooser = true)),
            okText = OK,
            noAppText = NO_APP,
            leavesPanel = true,
        )
    }
}

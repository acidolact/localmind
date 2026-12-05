package dev.ustno.mind.tools

/** What an `open_url` call turns into. */
sealed interface UrlPlan {
    /** Open every address of [urls] in the browser, in this order. */
    data class Open(val urls: List<String>) : UrlPlan

    /** The arguments are wrong; [text] tells the model what to fix. It never holds an address. */
    data class Invalid(val text: String) : UrlPlan
}

/**
 * Pure logic of the tool `open_url` (T51c): argument checks again (Dart checked them already) and the intent of one
 * address. No Android classes. The texts go to the model, so they are English. Addresses are never put into a text.
 */
object MindUrlPlans {
    const val OPEN_URL = "open_url"
    const val MAX_URLS = 5
    const val MAX_LENGTH = 2000

    private const val NO_APP = "No app on the phone can open web links. Tell the user."

    /** http or https, a host (name, IPv4 or `[IPv6]`) with an optional port, no login, then anything without spaces. */
    private val ADDRESS = Regex(
        """https?://(?:[^/?#@\s:\[\]]+|\[[0-9A-Fa-f:.]+\])(?::[0-9]*)?(?:[/?#]\S*)?""",
        RegexOption.IGNORE_CASE,
    )

    fun handles(tool: String): Boolean = tool == OPEN_URL

    fun plan(tool: String, args: Map<*, *>?): UrlPlan {
        if (tool != OPEN_URL) return UrlPlan.Invalid("Unknown tool: $tool")
        val raw = args?.get("urls") as? List<*>
        if (raw == null || raw.isEmpty()) {
            return UrlPlan.Invalid(
                "urls is required: a list of 1 to 5 web addresses. Ask the user which pages to open.",
            )
        }
        if (raw.size > MAX_URLS) {
            return UrlPlan.Invalid(
                "urls may hold at most 5 addresses, got ${raw.size}. Ask the user which of them to open.",
            )
        }
        val urls = LinkedHashSet<String>()
        for ((index, item) in raw.withIndex()) {
            val url = (item as? String)?.trim().orEmpty()
            if (!isOpenable(url)) {
                return UrlPlan.Invalid(
                    "urls item ${index + 1} is not a valid address: each one must be a full http or https link " +
                        "without spaces, up to 2000 characters, with a host and without a login in it.",
                )
            }
            urls.add(url)
        }
        return UrlPlan.Open(urls.toList())
    }

    /** Whether [url] (already trimmed) is a plain http or https address. */
    fun isOpenable(url: String): Boolean =
        url.isNotEmpty() && url.length <= MAX_LENGTH && url.none { it.isWhitespace() } && ADDRESS.matches(url)

    /** Opens [url] with a viewer; [last] is true for the final address: the panel closes once it is open. */
    fun launch(url: String, last: Boolean): ToolPlan.Launch = ToolPlan.Launch(
        intents = listOf(IntentSpec(action = MindToolPlans.ACTION_VIEW, data = url)),
        okText = "Opened the page.",
        noAppText = NO_APP,
        leavesPanel = last,
    )

    /** The reply text when [opened] of [total] addresses started. */
    fun openedText(opened: Int, total: Int): String =
        if (opened == total) {
            if (total == 1) "Opened the page in the browser." else "Opened all $total pages in the browser."
        } else {
            "Opened $opened of $total pages in the browser; the rest could not be opened. Tell the user."
        }
}

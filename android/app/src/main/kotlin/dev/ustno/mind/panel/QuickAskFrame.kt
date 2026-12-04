package dev.ustno.mind.panel

/** A tool call or a pending request in a `state` frame. Parsed for T9b2; the panel does not show it yet. */
data class QuickAskCall(
    val name: String,
    val query: String?,
    val url: String?,
    val status: String?,
    /** Checked arguments of a phone tool (alarm, timer, map); empty for web calls. */
    val args: Map<String, Any?> = emptyMap(),
)

/** One source of the answer. */
data class QuickAskSource(val title: String, val url: String)

/**
 * One `state` frame from Dart (see `_frame` in `lib/mind/quick_ask_controller.dart`). [phase] is one of
 * waiting, streaming, approval, done, stopped, error, elsewhere. [text] is the full answer so far.
 * [errorCode] is set only for the phase `error`. The error message is not kept: it may hold content.
 */
data class QuickAskFrame(
    val requestId: String,
    val phase: String,
    val text: String,
    val model: String,
    val vision: Boolean,
    val sources: List<QuickAskSource>,
    val tool: QuickAskCall?,
    val approval: QuickAskCall?,
    val errorCode: String?,
    /** The answer is being read aloud (Dart side). */
    val speaking: Boolean = false,
)

private fun callOf(raw: Any?): QuickAskCall? {
    val map = raw as? Map<*, *> ?: return null
    val name = map["name"] as? String ?: return null
    val args = (map["args"] as? Map<*, *>)?.entries?.associate { it.key.toString() to it.value }.orEmpty()
    return QuickAskCall(name, map["query"] as? String, map["url"] as? String, map["status"] as? String, args)
}

/** Reads the argument of the `state` call. Returns null when it is not a frame with a request id and a phase. */
fun parseQuickAskFrame(raw: Any?): QuickAskFrame? {
    val map = raw as? Map<*, *> ?: return null
    val requestId = map["requestId"] as? String ?: return null
    val phase = map["phase"] as? String ?: return null
    val sources = ((map["sources"] as? List<*>) ?: emptyList<Any?>()).mapNotNull { item ->
        val entry = item as? Map<*, *> ?: return@mapNotNull null
        val url = entry["url"] as? String ?: return@mapNotNull null
        QuickAskSource(entry["title"] as? String ?: "", url)
    }
    val error = map["error"] as? Map<*, *>
    return QuickAskFrame(
        requestId = requestId,
        phase = phase,
        text = map["text"] as? String ?: "",
        model = map["model"] as? String ?: "",
        vision = map["vision"] == true,
        sources = sources,
        tool = callOf(map["tool"]),
        approval = callOf(map["approval"]),
        errorCode = if (phase == "error") (error?.get("code") as? String ?: "error") else null,
        speaking = map["speaking"] == true,
    )
}

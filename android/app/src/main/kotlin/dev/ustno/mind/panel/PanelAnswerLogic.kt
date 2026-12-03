package dev.ustno.mind.panel

/** Kinds of markup in the answer text. */
enum class MdKind { Bold, Code }

/** [start] to [end] (end not included) of [MdText.text] has [kind]. */
data class MdSpan(val start: Int, val end: Int, val kind: MdKind)

/** The answer without markup characters, plus where bold and monospace go. */
data class MdText(val text: String, val spans: List<MdSpan>)

/** What a tool call is, for the wording. */
enum class ToolKind { Search, Fetch, Other }

/** Pure helpers of the answer view, no Android classes, so unit tests can run them. */
object PanelAnswerLogic {
    private val BULLET = Regex("^[-*+]\\s+(.*)$")
    private val HEADING = Regex("^#{1,6}\\s+(.*)$")

    /**
     * Simple Markdown: `**bold**`, `` `code` ``, lines starting with `-`, `*` or `+` (become a bullet), `#` headings
     * (bold) and fenced code blocks. Unclosed marks stay as typed, so a half-written answer is readable.
     */
    fun markdown(source: String): MdText {
        val out = StringBuilder()
        val spans = ArrayList<MdSpan>()
        var fenced = false
        var first = true
        for (raw in source.split("\n")) {
            val line = raw.trimEnd('\r')
            val trimmed = line.trimStart()
            if (trimmed.startsWith("```")) {
                fenced = !fenced
                continue
            }
            if (!first) out.append('\n')
            first = false
            val start = out.length
            if (fenced) {
                out.append(line)
                if (line.isNotEmpty()) spans.add(MdSpan(start, out.length, MdKind.Code))
                continue
            }
            val bullet = BULLET.matchEntire(trimmed)
            val heading = HEADING.matchEntire(trimmed)
            if (bullet != null) {
                out.append("• ")
                inline(bullet.groupValues[1], out, spans)
            } else if (heading != null) {
                inline(heading.groupValues[1], out, spans)
                if (out.length > start) spans.add(MdSpan(start, out.length, MdKind.Bold))
            } else {
                inline(line, out, spans)
            }
        }
        return MdText(out.toString(), spans)
    }

    private fun inline(text: String, out: StringBuilder, spans: MutableList<MdSpan>) {
        var i = 0
        while (i < text.length) {
            if (text.startsWith("**", i)) {
                val end = text.indexOf("**", i + 2)
                if (end > i + 2) {
                    val from = out.length
                    out.append(text, i + 2, end)
                    spans.add(MdSpan(from, out.length, MdKind.Bold))
                    i = end + 2
                    continue
                }
            }
            if (text[i] == '`') {
                val end = text.indexOf('`', i + 1)
                if (end > i + 1) {
                    val from = out.length
                    out.append(text, i + 1, end)
                    spans.add(MdSpan(from, out.length, MdKind.Code))
                    i = end + 1
                    continue
                }
            }
            out.append(text[i])
            i++
        }
    }

    fun toolKind(name: String): ToolKind = when (name) {
        "web.search" -> ToolKind.Search
        "web.fetch" -> ToolKind.Fetch
        else -> ToolKind.Other
    }

    /** The query, else the address, else empty. Shown in full. */
    fun detail(call: QuickAskCall): String =
        call.query?.takeIf { it.isNotBlank() } ?: call.url?.takeIf { it.isNotBlank() } ?: ""

    /** The step line is shown while the tool runs (or has no status). */
    fun toolVisible(call: QuickAskCall): Boolean = call.status == null || call.status == "running"

    /** The host of a web address without a leading "www.", or empty when there is none. */
    fun sourceHost(url: String): String {
        val host: String? = try {
            java.net.URI(url.trim()).host
        } catch (e: java.net.URISyntaxException) {
            null
        }
        return (host ?: "").removePrefix("www.")
    }

    /** `Title · host`; only the host when the title is empty or the same; the address when there is no host. */
    fun sourceLabel(title: String, url: String): String {
        val host = sourceHost(url)
        val name = title.trim()
        return when {
            name.isEmpty() -> host.ifEmpty { url }
            host.isEmpty() || name.equals(host, ignoreCase = true) -> name
            else -> "$name · $host"
        }
    }

    /** Only web addresses are opened from a source. */
    fun isOpenable(url: String): Boolean {
        val lower = url.trim().lowercase()
        return lower.startsWith("https://") || lower.startsWith("http://")
    }
}

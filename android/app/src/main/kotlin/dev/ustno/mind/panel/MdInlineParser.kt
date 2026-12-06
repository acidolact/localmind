package dev.ustno.mind.panel

/**
 * Inline Markdown of one text, pure Kotlin: bold, italic, strike, code, links, automatic links, escapes.
 * A half-received text is safe: an unclosed mark styles the rest of the text and the mark itself is hidden.
 * Links are kept only for http and https addresses.
 */
object MdInlineParser {
    private const val ESCAPABLE = "\\`*_{}[]()#+-.!|~<>"

    fun parse(src: String): MdInline {
        val out = StringBuilder()
        val spans = ArrayList<MdInlineSpan>()
        scan(src, out, spans)
        spans.sortWith(compareBy<MdInlineSpan>({ it.start }, { it.end }, { it.kind.ordinal }))
        return MdInline(out.toString(), spans)
    }

    private fun add(spans: MutableList<MdInlineSpan>, from: Int, out: StringBuilder, kind: MdInlineKind, url: String? = null) {
        if (out.length > from) spans.add(MdInlineSpan(from, out.length, kind, url))
    }

    private fun scan(s: String, out: StringBuilder, spans: MutableList<MdInlineSpan>) {
        var i = 0
        while (i < s.length) {
            val c = s[i]
            if (c == '\\' && i + 1 < s.length && ESCAPABLE.indexOf(s[i + 1]) >= 0) {
                out.append(s[i + 1])
                i += 2
                continue
            }
            if (c == '`') {
                i = code(s, i, out, spans)
                continue
            }
            if (c == '!' && i + 1 < s.length && s[i + 1] == '[') {
                i++
                continue
            }
            if (c == '[') {
                val next = link(s, i, out, spans)
                if (next > i) {
                    i = next
                    continue
                }
            }
            if (c == '<' || s.startsWith("http", i)) {
                val next = autolink(s, i, out, spans)
                if (next > i) {
                    i = next
                    continue
                }
            }
            val mark = markAt(s, i)
            if (mark != null) {
                val next = emphasis(s, i, mark, out, spans)
                if (next > i) {
                    i = next
                    continue
                }
            }
            out.append(c)
            i++
        }
    }

    private fun code(s: String, i: Int, out: StringBuilder, spans: MutableList<MdInlineSpan>): Int {
        var n = 0
        while (i + n < s.length && s[i + n] == '`') n++
        val end = s.indexOf("`".repeat(n), i + n)
        val from = out.length
        val stop = if (end < 0) s.length else end
        out.append(s.substring(i + n, stop).trim())
        add(spans, from, out, MdInlineKind.Code)
        return if (end < 0) s.length else end + n
    }

    private fun link(s: String, i: Int, out: StringBuilder, spans: MutableList<MdInlineSpan>): Int {
        val close = s.indexOf(']', i + 1)
        if (close < 0 || close + 1 >= s.length || s[close + 1] != '(') return i
        var depth = 0
        var end = -1
        var j = close + 2
        while (j < s.length) {
            if (s[j] == '(') depth++
            if (s[j] == ')') {
                if (depth == 0) {
                    end = j
                    break
                }
                depth--
            }
            j++
        }
        val from = out.length
        scan(s.substring(i + 1, close), out, spans)
        if (end < 0) return s.length
        val url = s.substring(close + 2, end).trim().substringBefore(' ')
        if (PanelAnswerLogic.isOpenable(url)) add(spans, from, out, MdInlineKind.Link, url)
        return end + 1
    }

    private fun autolink(s: String, i: Int, out: StringBuilder, spans: MutableList<MdInlineSpan>): Int {
        val angle = s[i] == '<'
        if (!angle && i > 0 && s[i - 1].isLetterOrDigit()) return i
        val first = if (angle) i + 1 else i
        var e = first
        while (e < s.length && !s[e].isWhitespace() && s[e] != '<' && !(angle && s[e] == '>')) e++
        if (angle && (e >= s.length || s[e] != '>')) return i
        var url = s.substring(first, e)
        if (!angle) {
            while (url.isNotEmpty() &&
                (".,;:!?\"'*_~".indexOf(url.last()) >= 0 ||
                    (url.last() == ')' && url.count { it == ')' } > url.count { it == '(' }))
            ) {
                url = url.dropLast(1)
            }
        }
        if (!PanelAnswerLogic.isOpenable(url) || url.substringAfter("//", "").isEmpty()) return i
        val from = out.length
        out.append(url)
        add(spans, from, out, MdInlineKind.Link, url)
        return if (angle) e + 1 else i + url.length
    }

    private fun markAt(s: String, i: Int): String? = when {
        s.startsWith("***", i) -> "***"
        s.startsWith("**", i) -> "**"
        s.startsWith("__", i) -> "__"
        s.startsWith("~~", i) -> "~~"
        s[i] == '*' -> "*"
        s[i] == '_' -> "_"
        else -> null
    }

    /** Returns the index after the closing mark, or [i] when the mark opens nothing. */
    private fun emphasis(s: String, i: Int, mark: String, out: StringBuilder, spans: MutableList<MdInlineSpan>): Int {
        val bodyStart = i + mark.length
        if (bodyStart >= s.length) return if (mark.length >= 2) s.length else i
        if (s[bodyStart].isWhitespace()) return i
        val afterWord = i > 0 && s[i - 1].isLetterOrDigit()
        if (mark[0] == '_' && afterWord) return i
        val close = findClose(s, bodyStart, mark)
        if (close < 0 && afterWord) return i
        val end = if (close < 0) s.length else close
        val from = out.length
        scan(s.substring(bodyStart, end), out, spans)
        when (mark) {
            "***" -> {
                add(spans, from, out, MdInlineKind.Bold)
                add(spans, from, out, MdInlineKind.Italic)
            }
            "**", "__" -> add(spans, from, out, MdInlineKind.Bold)
            "~~" -> add(spans, from, out, MdInlineKind.Strike)
            else -> add(spans, from, out, MdInlineKind.Italic)
        }
        return if (close < 0) s.length else close + mark.length
    }

    private fun findClose(s: String, from: Int, mark: String): Int {
        val ch = mark[0]
        var j = from
        while (j < s.length) {
            val c = s[j]
            if (c == '\\') {
                j += 2
                continue
            }
            if (c == '`') {
                val e = s.indexOf('`', j + 1)
                if (e > 0) {
                    j = e + 1
                    continue
                }
            }
            if (c == ch) {
                var run = 0
                while (j + run < s.length && s[j + run] == ch) run++
                val fits = if (mark.length == 1) run == 1 else run >= mark.length
                if (fits) {
                    val at = j + run - mark.length
                    val afterMark = at + mark.length
                    val wordAfter = ch == '_' && afterMark < s.length && s[afterMark].isLetterOrDigit()
                    if (at > from && !s[at - 1].isWhitespace() && !wordAfter) return at
                }
                j += run
                continue
            }
            j++
        }
        return -1
    }
}

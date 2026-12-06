package dev.ustno.mind.panel

/**
 * Block Markdown parser, pure Kotlin. A half-received answer is safe: an unclosed fence runs to the end, a last line
 * that is only a bare mark (`#`, `>`, `-`, `1.`, `|`) is not shown, inline marks are handled by [MdInlineParser].
 * Lists and tables are added by the next task (T52b3): until then their lines are plain paragraph text.
 */
object MdBlockParser {
    private val HEADING = Regex("^ {0,3}(#{1,6})\\s+(.*)$")
    private val RULE = Regex("^ {0,3}(?:(?:-\\s*){3,}|(?:\\*\\s*){3,}|(?:_\\s*){3,})$")
    private val QUOTE = Regex("^ {0,3}>\\s?(.*)$")
    private val BARE_MARK = Regex("^\\s*(#{1,6}|[-*+_~]{1,2}|>+|\\d{1,9}[.)]|\\|)\\s*$")

    fun parse(source: String): List<MdBlock> =
        blocks(source.replace("\r\n", "\n").replace('\r', '\n').replace("\t", "    ").split("\n"))

    private fun blocks(lines: List<String>): List<MdBlock> {
        val out = ArrayList<MdBlock>()
        var i = 0
        while (i < lines.size) {
            val line = lines[i].trimEnd()
            val t = line.trimStart()
            if (line.isEmpty()) {
                i++
                continue
            }
            if (t.startsWith("```")) {
                i = fence(lines, i, out)
                continue
            }
            if (i == lines.lastIndex && BARE_MARK.matches(t)) break
            if (RULE.matches(line)) {
                out.add(MdBlock.Rule)
                i++
                continue
            }
            val h = HEADING.matchEntire(line)
            if (h != null) {
                val text = MdInlineParser.parse(h.groupValues[2].trim())
                if (text.text.isNotBlank()) out.add(MdBlock.Heading(h.groupValues[1].length, text))
                i++
                continue
            }
            if (QUOTE.matches(line)) {
                i = quote(lines, i, out)
                continue
            }
            // T52b3: list and table branches go here
            i = paragraph(lines, i, out)
        }
        return out
    }

    private fun isBlockStart(lines: List<String>, i: Int): Boolean {
        val l = lines[i].trimEnd()
        // T52b3: list and table checks are added to this condition
        return l.isEmpty() || l.trimStart().startsWith("```") || HEADING.matches(l) || RULE.matches(l) ||
            QUOTE.matches(l)
    }

    private fun fence(lines: List<String>, start: Int, out: MutableList<MdBlock>): Int {
        val language = lines[start].trim().trimStart('`').trim().substringBefore(' ')
        val body = ArrayList<String>()
        var j = start + 1
        while (j < lines.size) {
            val t = lines[j].trim()
            if (t.startsWith("```") && t.trimStart('`').isEmpty()) break
            body.add(lines[j].trimEnd())
            j++
        }
        out.add(MdBlock.CodeBlock(language, body.joinToString("\n")))
        return j + 1
    }

    private fun quote(lines: List<String>, start: Int, out: MutableList<MdBlock>): Int {
        val inner = ArrayList<String>()
        var j = start
        while (j < lines.size) {
            val m = QUOTE.matchEntire(lines[j].trimEnd()) ?: break
            inner.add(m.groupValues[1])
            j++
        }
        val children = blocks(inner)
        if (children.isNotEmpty()) out.add(MdBlock.Quote(children))
        return j
    }

    private fun paragraph(lines: List<String>, start: Int, out: MutableList<MdBlock>): Int {
        val parts = ArrayList<String>()
        var j = start
        while (j < lines.size && (j == start || !isBlockStart(lines, j))) {
            if (j != start && j == lines.lastIndex && BARE_MARK.matches(lines[j].trim())) break
            parts.add(lines[j].trim())
            j++
        }
        val text = MdInlineParser.parse(parts.joinToString("\n"))
        if (text.text.isNotBlank()) out.add(MdBlock.Paragraph(text))
        return j
    }
}

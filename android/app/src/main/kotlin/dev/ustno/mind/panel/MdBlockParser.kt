package dev.ustno.mind.panel

/**
 * Block Markdown parser, pure Kotlin. A half-received answer is safe: an unclosed fence runs to the end, a last line
 * that is only a bare mark (`#`, `>`, `-`, `1.`, `|`) is not shown, inline marks are handled by [MdInlineParser].
 * Lists (bullets, numbers, tasks, nesting by indent) and pipe tables are parsed here; a table whose header or
 * separator is still arriving is not shown.
 */
object MdBlockParser {
    private val HEADING = Regex("^ {0,3}(#{1,6})\\s+(.*)$")
    private val RULE = Regex("^ {0,3}(?:(?:-\\s*){3,}|(?:\\*\\s*){3,}|(?:_\\s*){3,})$")
    private val QUOTE = Regex("^ {0,3}>\\s?(.*)$")
    private val BARE_MARK = Regex("^\\s*(#{1,6}|[-*+_~]{1,2}|>+|\\d{1,9}[.)]|\\|)\\s*$")
    private val ITEM = Regex("^(\\s*)([-*+]|\\d{1,9}[.)])\\s+(.*)$")
    private val SEPARATOR = Regex("^\\s*\\|?\\s*:?-+:?\\s*(\\|\\s*:?-+:?\\s*)*\\|?\\s*$")
    private val TASK = Regex("^\\[([ xX])\\](?:\\s+(.*))?$", RegexOption.DOT_MATCHES_ALL)

    private class RawItem(val depth: Int, val number: Int?, val text: StringBuilder)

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
            if (t.startsWith("|") && !isTable(lines, i) &&
                (i == lines.lastIndex || (i == lines.lastIndex - 1 && BARE_MARK.matches(lines[i + 1].trim())))
            ) {
                break
            }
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
            if (ITEM.matches(line)) {
                i = list(lines, i, out)
                continue
            }
            if (isTable(lines, i)) {
                i = table(lines, i, out)
                continue
            }
            i = paragraph(lines, i, out)
        }
        return out
    }

    private fun isBlockStart(lines: List<String>, i: Int): Boolean {
        val l = lines[i].trimEnd()
        return l.isEmpty() || l.trimStart().startsWith("```") || HEADING.matches(l) || RULE.matches(l) ||
            QUOTE.matches(l) || ITEM.matches(l) || isTable(lines, i)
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

    private fun isTable(lines: List<String>, i: Int): Boolean =
        i + 1 < lines.size && lines[i].contains('|') && lines[i + 1].contains('|') &&
            SEPARATOR.matches(lines[i + 1].trimEnd())

    private fun list(lines: List<String>, start: Int, out: MutableList<MdBlock>): Int {
        val items = ArrayList<RawItem>()
        val stack = ArrayList<Int>()
        var j = start
        while (j < lines.size) {
            val line = lines[j].trimEnd()
            if (line.isEmpty()) {
                if (j + 1 < lines.size && ITEM.matches(lines[j + 1].trimEnd())) {
                    j++
                    continue
                }
                break
            }
            if (j == lines.lastIndex && BARE_MARK.matches(line.trim())) break
            val m = ITEM.matchEntire(line)
            if (m != null && !RULE.matches(line)) {
                val indent = m.groupValues[1].length
                while (stack.isNotEmpty() && indent < stack.last()) stack.removeAt(stack.lastIndex)
                if (stack.isEmpty() || indent > stack.last()) stack.add(indent)
                val mark = m.groupValues[2]
                val number = if (mark[0].isDigit()) mark.dropLast(1).toInt() else null
                items.add(RawItem(stack.lastIndex, number, StringBuilder(m.groupValues[3].trim())))
            } else if (line.startsWith("  ") && !isBlockStart(lines, j)) {
                items.last().text.append('\n').append(line.trim())
            } else {
                break
            }
            j++
        }
        out.add(
            MdBlock.ListBlock(
                items.map { r ->
                    var text = r.text.toString()
                    var checked: Boolean? = null
                    val task = TASK.matchEntire(text)
                    if (task != null) {
                        checked = task.groupValues[1] != " "
                        text = task.groupValues[2]
                    }
                    MdBlock.Item(r.depth, r.number, checked, MdInlineParser.parse(text))
                },
            ),
        )
        return j
    }

    private fun cells(line: String): List<String> {
        var t = line.trim()
        if (t.startsWith("|")) t = t.substring(1)
        if (t.endsWith("|") && !t.endsWith("\\|")) t = t.substring(0, t.length - 1)
        val result = ArrayList<String>()
        val cur = StringBuilder()
        var i = 0
        while (i < t.length) {
            if (t[i] == '\\' && i + 1 < t.length && t[i + 1] == '|') {
                cur.append('|')
                i += 2
                continue
            }
            if (t[i] == '|') {
                result.add(cur.toString().trim())
                cur.setLength(0)
            } else {
                cur.append(t[i])
            }
            i++
        }
        result.add(cur.toString().trim())
        return result
    }

    private fun table(lines: List<String>, start: Int, out: MutableList<MdBlock>): Int {
        val head = cells(lines[start])
        val n = head.size
        val sep = cells(lines[start + 1])
        val aligns = (0 until n).map { k ->
            val c = sep.getOrElse(k) { "" }
            when {
                c.startsWith(":") && c.endsWith(":") -> MdAlign.Center
                c.endsWith(":") -> MdAlign.Right
                else -> MdAlign.Left
            }
        }
        val rows = ArrayList<List<MdInline>>()
        var j = start + 2
        while (j < lines.size && lines[j].isNotBlank() && lines[j].contains('|')) {
            if (j == lines.lastIndex && BARE_MARK.matches(lines[j].trim())) break
            val c = cells(lines[j])
            rows.add((0 until n).map { k -> MdInlineParser.parse(c.getOrElse(k) { "" }) })
            j++
        }
        out.add(MdBlock.Table(aligns, head.map { MdInlineParser.parse(it) }, rows))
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

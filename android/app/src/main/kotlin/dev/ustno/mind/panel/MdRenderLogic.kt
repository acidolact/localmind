package dev.ustno.mind.panel

/** Pure helpers of [MdView]: list prefixes, indents, heading sizes, what changed between two answers. */
object MdRenderLogic {
    /** Text put before a list item: a task box, a number or a bullet. */
    fun prefix(item: MdBlock.Item): String = when {
        item.checked != null -> if (item.checked) "☑ " else "☐ "
        item.number != null -> "${item.number}. "
        else -> "• "
    }

    /** Left margin of a list item in dp. */
    fun indentDp(depth: Int): Int = 8 + 16 * depth.coerceAtLeast(0)

    /** Text size factor of a heading; levels 4 to 6 are only bold. */
    fun headingScale(level: Int): Float = when (level) {
        1 -> 1.5f
        2 -> 1.3f
        3 -> 1.15f
        else -> 1f
    }

    /** Index of the first block that differs; -1 when the lists are equal. Blocks before it need no redraw. */
    fun firstChange(old: List<MdBlock>, new: List<MdBlock>): Int {
        val n = minOf(old.size, new.size)
        for (i in 0 until n) if (old[i] != new[i]) return i
        return if (old.size == new.size) -1 else n
    }

    /** Plain text of a table, shown until the real table view exists: one line per row, cells split by ` | `. */
    fun tableText(header: List<MdInline>, rows: List<List<MdInline>>): String =
        (listOf(header) + rows).joinToString("\n") { row -> row.joinToString(" | ") { it.text } }

    /** Gravity of a table column. */
    fun gravity(align: MdAlign): Int = when (align) {
        MdAlign.Left -> android.view.Gravity.START
        MdAlign.Center -> android.view.Gravity.CENTER_HORIZONTAL
        MdAlign.Right -> android.view.Gravity.END
    }

    /** [color] with its alpha replaced by [alpha] (0 to 255). */
    fun withAlpha(color: Int, alpha: Int): Int = (color and 0x00FFFFFF) or (alpha.coerceIn(0, 255) shl 24)

    /** A link in a text: characters [start] to [end] (end excluded by the span, included by [linkAt]) and its address. */
    data class LinkRange(val start: Int, val end: Int, val url: String)

    /** Address of the first http or https link that covers [offset] (ends included, as `LinkMovementMethod` does); null when none. */
    fun linkAt(links: List<LinkRange>, offset: Int): String? =
        links.firstOrNull { offset in it.start..it.end && PanelAnswerLogic.isOpenable(it.url) }?.url?.trim()
}

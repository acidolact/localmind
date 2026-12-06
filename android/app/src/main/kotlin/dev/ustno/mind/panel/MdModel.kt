package dev.ustno.mind.panel

enum class MdInlineKind { Bold, Italic, Strike, Code, Link }

enum class MdAlign { Left, Center, Right }

/** [start] to [end] (end not included) of [MdInline.text] has [kind]; [url] is set for Link only. */
data class MdInlineSpan(val start: Int, val end: Int, val kind: MdInlineKind, val url: String? = null)

/** Text without markup characters; spans are sorted by start, end, kind. */
data class MdInline(val text: String, val spans: List<MdInlineSpan>)

sealed class MdBlock {
    data class Paragraph(val inline: MdInline) : MdBlock()
    data class Heading(val level: Int, val inline: MdInline) : MdBlock()

    /** [depth] starts at 0; [number] is set for numbered items; [checked] is set for `[ ]` and `[x]` items. */
    data class Item(val depth: Int, val number: Int?, val checked: Boolean?, val inline: MdInline)
    data class ListBlock(val items: List<Item>) : MdBlock()
    data class Quote(val blocks: List<MdBlock>) : MdBlock()
    data class CodeBlock(val language: String, val text: String) : MdBlock()
    data class Table(val aligns: List<MdAlign>, val header: List<MdInline>, val rows: List<List<MdInline>>) : MdBlock()
    object Rule : MdBlock()
}

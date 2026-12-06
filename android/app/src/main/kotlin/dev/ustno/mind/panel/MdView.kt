package dev.ustno.mind.panel

import android.content.Context
import android.graphics.Typeface
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.TextPaint
import android.text.method.LinkMovementMethod
import android.text.style.BackgroundColorSpan
import android.text.style.ClickableSpan
import android.text.style.LeadingMarginSpan
import android.text.style.RelativeSizeSpan
import android.text.style.StrikethroughSpan
import android.text.style.StyleSpan
import android.text.style.TypefaceSpan
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.LinearLayout
import android.widget.TextView

/**
 * Markdown blocks as views (T52c1): paragraph, heading, list, quote, rule; code and table scroll sideways
 * (MdBlockViews, T52c2). One child view per block. [show] keeps the views of blocks that did not change, so a streaming
 * answer does not blink and a selection in earlier blocks stays. Links open only through [show]'s `onLink`.
 */
class MdView(context: Context) : LinearLayout(context) {
    private var shown: List<MdBlock> = emptyList()
    private var shownPalette: BodyColors? = null
    private var shownColor = 0

    init {
        orientation = LinearLayout.VERTICAL
    }

    /** Drops every view; the next [show] draws all blocks again. */
    fun reset() {
        removeAllViews()
        shown = emptyList()
    }

    fun show(blocks: List<MdBlock>, palette: BodyColors, textColor: Int, onLink: (String) -> Unit) {
        if (palette !== shownPalette || textColor != shownColor) {
            reset()
            shownPalette = palette
            shownColor = textColor
        }
        val from = MdRenderLogic.firstChange(shown, blocks)
        if (from < 0) return
        removeViews(from, childCount - from)
        for (i in from until blocks.size) {
            val params = LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT)
            if (i > 0) params.topMargin = dp(8)
            addView(blockView(blocks[i], palette, textColor, onLink), params)
        }
        shown = blocks
    }

    private fun blockView(block: MdBlock, p: BodyColors, color: Int, onLink: (String) -> Unit): View = when (block) {
        is MdBlock.Paragraph -> textView(color, 1f).also {
            it.text = SpannableStringBuilder(block.inline.text).also { sb -> inline(sb, block.inline, 0, p, onLink) }
        }
        is MdBlock.Heading -> textView(color, 1f).also {
            val sb = SpannableStringBuilder(block.inline.text)
            inline(sb, block.inline, 0, p, onLink)
            if (sb.isNotEmpty()) {
                sb.setSpan(StyleSpan(Typeface.BOLD), 0, sb.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                sb.setSpan(RelativeSizeSpan(MdRenderLogic.headingScale(block.level)), 0, sb.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            }
            it.text = sb
        }
        is MdBlock.ListBlock -> textView(color, 1f).also { it.text = listText(block, it, p, onLink) }
        is MdBlock.Quote -> LinearLayout(context).also { row ->
            val bar = View(context)
            bar.setBackgroundColor(p.accent)
            row.addView(bar, LinearLayout.LayoutParams(dp(3), MATCH_PARENT))
            val inner = MdView(context)
            inner.show(block.blocks, p, color, onLink)
            row.addView(inner, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { marginStart = dp(8) })
        }
        is MdBlock.CodeBlock -> MdBlockViews.code(context, block, p, color)
        is MdBlock.Table -> MdBlockViews.table(context, block, p, color) { spanned(it, p, onLink) }
        MdBlock.Rule -> LinearLayout(context).also { box ->
            box.setPadding(0, dp(4), 0, dp(4))
            val line = View(context)
            line.setBackgroundColor(p.sub)
            box.addView(line, LinearLayout.LayoutParams(MATCH_PARENT, dp(1)))
        }
    }

    private fun textView(color: Int, size: Float): TextView = TextView(context).apply {
        textSize = 16f * size
        setTextColor(color)
        setTextIsSelectable(true)
        movementMethod = LinkMovementMethod.getInstance() // after setTextIsSelectable, which sets its own method
    }

    private fun listText(list: MdBlock.ListBlock, view: TextView, p: BodyColors, onLink: (String) -> Unit): SpannableStringBuilder {
        val sb = SpannableStringBuilder()
        for ((n, item) in list.items.withIndex()) {
            if (n > 0) sb.append('\n')
            val start = sb.length
            val prefix = MdRenderLogic.prefix(item)
            sb.append(prefix).append(item.inline.text)
            inline(sb, item.inline, start + prefix.length, p, onLink)
            val first = dp(MdRenderLogic.indentDp(item.depth))
            val rest = first + Math.ceil(view.paint.measureText(prefix).toDouble()).toInt()
            sb.setSpan(LeadingMarginSpan.Standard(first, rest), start, sb.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        }
        return sb
    }

    /** Puts the spans of [inline] on [sb]; the text of [inline] starts at [at] in [sb]. */
    private fun inline(sb: SpannableStringBuilder, inline: MdInline, at: Int, p: BodyColors, onLink: (String) -> Unit) {
        for (s in inline.spans) {
            if (s.start < 0 || s.end > inline.text.length || s.start >= s.end) continue
            val from = at + s.start
            val to = at + s.end
            val flag = Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
            when (s.kind) {
                MdInlineKind.Bold -> sb.setSpan(StyleSpan(Typeface.BOLD), from, to, flag)
                MdInlineKind.Italic -> sb.setSpan(StyleSpan(Typeface.ITALIC), from, to, flag)
                MdInlineKind.Strike -> sb.setSpan(StrikethroughSpan(), from, to, flag)
                MdInlineKind.Code -> {
                    sb.setSpan(TypefaceSpan("monospace"), from, to, flag)
                    sb.setSpan(BackgroundColorSpan(p.card), from, to, flag)
                }
                MdInlineKind.Link -> {
                    val url = s.url ?: continue
                    sb.setSpan(
                        object : ClickableSpan() {
                            override fun onClick(widget: View) = onLink(url)

                            override fun updateDrawState(ds: TextPaint) {
                                ds.color = p.accent
                                ds.isUnderlineText = true
                            }
                        },
                        from,
                        to,
                        flag,
                    )
                }
            }
        }
    }

    /** Text of [md] with its spans, for table cells. */
    private fun spanned(md: MdInline, p: BodyColors, onLink: (String) -> Unit): SpannableStringBuilder {
        val sb = SpannableStringBuilder(md.text)
        inline(sb, md, 0, p, onLink)
        return sb
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()
}

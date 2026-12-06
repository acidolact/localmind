package dev.ustno.mind.panel

import android.content.Context
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.text.method.LinkMovementMethod
import android.view.View
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.TableLayout
import android.widget.TableRow
import android.widget.TextView

/** Views of the two blocks that scroll sideways (T52c2): code block and table. Colors come from the panel palette. */
object MdBlockViews {
    /** Code: rounded card, language label on top when given, monospace text without wrapping, scrolls sideways. */
    fun code(context: Context, block: MdBlock.CodeBlock, p: BodyColors, color: Int): View {
        val box = LinearLayout(context)
        box.orientation = LinearLayout.VERTICAL
        box.background = shape(context, p.card, 0)
        box.setPadding(dp(context, 10), dp(context, 8), dp(context, 10), dp(context, 8))
        if (block.language.isNotBlank()) {
            val label = TextView(context)
            label.textSize = 11f
            label.setTextColor(p.sub)
            label.text = block.language
            box.addView(label)
        }
        val body = TextView(context)
        body.typeface = Typeface.MONOSPACE
        body.textSize = 13f
        body.setTextColor(color)
        body.setHorizontallyScrolling(true)
        body.setTextIsSelectable(true)
        body.text = block.text
        val scroll = HorizontalScrollView(context)
        scroll.addView(body)
        box.addView(scroll)
        return box
    }

    /** Table: header bold on a card, thin borders, columns aligned by the table, scrolls sideways. [spanned] makes cell text. */
    fun table(
        context: Context,
        block: MdBlock.Table,
        p: BodyColors,
        color: Int,
        spanned: (MdInline) -> CharSequence,
        arm: (TextView) -> Unit = {},
    ): View {
        val grid = TableLayout(context)
        val border = MdRenderLogic.withAlpha(p.sub, 0x66)
        val rows = listOf(block.header) + block.rows
        for ((r, cells) in rows.withIndex()) {
            val row = TableRow(context)
            for (k in block.header.indices) {
                val cell = TextView(context)
                cell.textSize = 14f
                cell.setTextColor(color)
                cell.minWidth = dp(context, 48)
                cell.setPadding(dp(context, 8), dp(context, 6), dp(context, 8), dp(context, 6))
                cell.gravity = MdRenderLogic.gravity(block.aligns.getOrNull(k) ?: MdAlign.Left)
                if (r == 0) cell.typeface = Typeface.DEFAULT_BOLD
                cell.background = shape(context, if (r == 0) p.card else 0, border)
                cell.setTextIsSelectable(true)
                cell.movementMethod = LinkMovementMethod.getInstance() // after setTextIsSelectable, which sets its own method
                arm(cell)
                cell.text = spanned(cells.getOrNull(k) ?: MdInline("", emptyList()))
                row.addView(cell, TableRow.LayoutParams(WRAP_CONTENT, WRAP_CONTENT))
            }
            grid.addView(row)
        }
        val scroll = HorizontalScrollView(context)
        scroll.addView(grid)
        return scroll
    }

    /** Rectangle with [fill] (0 means none) and a 1dp stroke of [stroke] (0 means none); corners 8dp when no stroke. */
    private fun shape(context: Context, fill: Int, stroke: Int): GradientDrawable {
        val d = GradientDrawable()
        d.setColor(fill)
        if (stroke != 0) d.setStroke(dp(context, 1), stroke) else d.cornerRadius = dp(context, 8).toFloat()
        return d
    }

    private fun dp(context: Context, value: Int): Int = (value * context.resources.displayMetrics.density).toInt()
}

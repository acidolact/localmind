package dev.ustno.mind.panel

import kotlin.math.roundToInt

/**
 * Facts about the soft keyboard and the panel, for the diagnostics report. Numbers and words only: never the
 * text or the content of a field. [imeVisible] is null below Android 11, where it cannot be read.
 */
data class PanelKeyboardFacts(
    val imeVisible: Boolean?,
    val imeHeightPx: Int,
    val panelPaddingBottomPx: Int,
    val softInputMode: Int?,
    val fieldFocused: Boolean,
    val fieldShown: Boolean,
    val density: Float,
)

private fun toDp(px: Int, density: Float): Int = if (density <= 0f) px else (px / density).roundToInt()

/** The window resize mode out of `softInputMode` (the adjust bits 0xf0), as a word. */
fun panelAdjustName(mode: Int?): String = when (mode?.and(0xf0)) {
    null -> "n/a"
    0x00 -> "unspecified"
    0x10 -> "resize"
    0x20 -> "pan"
    0x30 -> "nothing"
    else -> "other"
}

/** One report line about the keyboard and the panel after a window insets change. */
fun panelKeyboardLine(facts: PanelKeyboardFacts): String {
    val ime = when (facts.imeVisible) {
        null -> "n/a"
        true -> "visible"
        false -> "hidden"
    }
    return "keyboard ime=$ime imeHeightDp=${toDp(facts.imeHeightPx, facts.density)} " +
        "panelPaddingBottomDp=${toDp(facts.panelPaddingBottomPx, facts.density)} " +
        "windowAdjust=${panelAdjustName(facts.softInputMode)} " +
        "fieldFocused=${facts.fieldFocused} fieldShown=${facts.fieldShown}"
}

/** One report line about the panel's request to show the keyboard. */
fun panelKeyboardRequestLine(fieldFocused: Boolean, fieldShown: Boolean, accepted: Boolean): String =
    "keyboard requested fieldFocused=$fieldFocused fieldShown=$fieldShown accepted=$accepted"

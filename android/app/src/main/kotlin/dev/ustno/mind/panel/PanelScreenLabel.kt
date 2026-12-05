package dev.ustno.mind.panel

/** What the "Screen" label can offer: [Ready] there is text; [None] nothing yet; [Blocked] the app forbids it; [Disabled] switched off in the system settings. */
enum class ScreenLabel { Ready, None, Blocked, Disabled }

/** [chars] is the size of the text that would go (only for [ScreenLabel.Ready]). */
data class ScreenInfo(val label: ScreenLabel, val chars: Int = 0)

/** The screen collector tells the panel what the "Screen" label can offer now. */
data class ScreenInfoChanged(val info: ScreenInfo) : PanelEvent

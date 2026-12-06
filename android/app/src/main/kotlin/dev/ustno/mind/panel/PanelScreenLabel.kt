package dev.ustno.mind.panel

/** What the "Screen" label can offer: [Ready] there is text; [None] nothing yet; [Blocked] the app forbids it; [Disabled] switched off in the system settings. */
enum class ScreenLabel { Ready, None, Blocked, Disabled }

/** [chars] is the size of the text that would go (only for [ScreenLabel.Ready]). [shot]: a screenshot is held. */
data class ScreenInfo(
    val label: ScreenLabel,
    val chars: Int = 0,
    val shot: Boolean = false,
    // Mind (T13c-b4): the person already allowed the screenshot (read from the preferences by the holder).
    val shotConsent: Boolean = false,
)

/** The screen collector tells the panel what the "Screen" label can offer now. */
data class ScreenInfoChanged(val info: ScreenInfo) : PanelEvent

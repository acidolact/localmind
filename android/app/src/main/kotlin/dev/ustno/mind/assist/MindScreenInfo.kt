package dev.ustno.mind.assist

import dev.ustno.mind.panel.ScreenInfo
import dev.ustno.mind.panel.ScreenLabel

private const val NOTE_NAME_LIMIT = 60

/**
 * What the "Screen" label of the panel offers for [snapshot]. [assistDisabled]: the person switched the screen
 * text off in the system settings. Numbers only, no text.
 */
fun mindScreenInfo(snapshot: ScreenSnapshot?, assistDisabled: Boolean): ScreenInfo {
    if (snapshot != null) {
        val empty = snapshot.read.text.isBlank() && snapshot.read.selected.isBlank()
        if (!empty) return ScreenInfo(ScreenLabel.Ready, mindScreenFileText(snapshot).length)
        if (snapshot.read.blocked) return ScreenInfo(ScreenLabel.Blocked)
    }
    return ScreenInfo(if (assistDisabled) ScreenLabel.Disabled else ScreenLabel.None)
}

/**
 * The app name for the note of the chat: one line, at most 60 characters, no square brackets (the note is put
 * in brackets). The name comes from another app, so it is data. Falls back to the package name.
 */
fun mindScreenNoteName(label: String, packageName: String): String {
    val clean = mindOneLine(label, NOTE_NAME_LIMIT).replace('[', '(').replace(']', ')')
    return clean.ifEmpty { mindOneLine(packageName, NOTE_NAME_LIMIT) }
}

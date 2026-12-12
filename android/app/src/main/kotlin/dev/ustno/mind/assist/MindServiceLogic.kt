package dev.ustno.mind.assist

import dev.ustno.mind.tools.MindNoteStore

/**
 * Pure part of the self-check group "Mind services" (T62c): names of the stored settings and the turning of
 * simple facts into check results. No Android classes, so unit tests can read it. Only counts and yes/no answers
 * are used, never note texts, file names or addresses.
 */
object MindServiceProbes {
    /** Private preferences of the file search (`MindFileTools.PREFS`) and the key of the folder address. */
    const val FILES_PREFS = "mind_files"
    const val FILES_KEY_TREE = "tree_uri"

    /** Private preferences of the panel (`PanelHolder`) and the key of the screenshot consent. */
    const val PANEL_PREFS = "mind_panel_prefs"
    const val PANEL_KEY_SHOT_CONSENT = "mind_shot_consent"

    /** Value of `Settings.Secure.ASSISTANT` (a hidden constant): the flattened name of the assistant component. */
    const val ASSISTANT_SETTING = "assistant"
}

/** The parts of the message check: without access only the access; with access the binding of the listener. */
fun mindMessagesParts(allowed: Boolean, connected: Boolean): List<Pair<String, Boolean>> =
    if (!allowed) listOf("notification access" to false) else listOf("listener connected" to connected)

/** The parts of the file search check: without a folder only the folder; with one, whether Android still allows it. */
fun mindFolderParts(hasFolder: Boolean, allowed: Boolean): List<Pair<String, Boolean>> =
    if (!hasFolder) listOf("folder" to false) else listOf("folder access" to allowed)

/** OK while there is room for one more note; a warning "notes full: n of max" when the list is full. */
fun mindNotesResult(id: String, count: Int): MindCheckResult {
    if (count < MindNoteStore.MAX_NOTES) return MindCheckResult(id, MindCheckStatus.OK)
    return MindCheckResult(id, MindCheckStatus.WARN, "notes full: $count of ${MindNoteStore.MAX_NOTES}")
}

/** Whether the value of the setting `assistant` names a component of the package [packageName]. */
fun mindAssistantSettingHeld(value: String?, packageName: String): Boolean =
    value != null && packageName.isNotEmpty() && value.startsWith("$packageName/")

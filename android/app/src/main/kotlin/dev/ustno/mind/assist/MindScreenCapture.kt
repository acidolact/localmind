package dev.ustno.mind.assist

import android.annotation.TargetApi
import android.app.assist.AssistContent
import android.app.assist.AssistStructure
import android.os.Build
import android.service.voice.VoiceInteractionSession.AssistState
import android.view.View

private const val NODE_TEXT_LIMIT = 20_000
private const val TITLE_LIMIT = 200

/** True when the view carries the HTML attribute `type="password"`. The browser may not fill it in. */
private fun htmlPassword(node: AssistStructure.ViewNode): Boolean =
    node.htmlInfo?.attributes?.any {
        it.first.equals("type", ignoreCase = true) && it.second.equals("password", ignoreCase = true)
    } ?: false

private fun screenNode(node: AssistStructure.ViewNode): ScreenNode = ScreenNode(
    text = node.text?.toString()?.take(NODE_TEXT_LIMIT),
    hint = node.hint,
    idName = node.idEntry,
    inputType = node.inputType,
    visible = node.visibility == View.VISIBLE && node.alpha > 0f,
    blocked = node.isAssistBlocked,
    selectionStart = node.textSelectionStart,
    selectionEnd = node.textSelectionEnd,
    htmlPassword = htmlPassword(node)
)

/**
 * Reads the assist data of one activity into memory. Null when there is no structure or it is of [ownPackage].
 * The text is not logged. A structure that fails to load throws; the caller catches it.
 */
@TargetApi(Build.VERSION_CODES.Q)
fun mindCaptureScreen(state: AssistState, ownPackage: String): ScreenSnapshot? {
    val structure = state.assistStructure ?: return null
    val pkg = structure.activityComponent?.packageName ?: return null
    if (pkg == ownPackage) return null
    val windows = List(structure.windowNodeCount) { structure.getWindowNodeAt(it) }
    val read = mindReadScreen(
        windows.map { it.rootViewNode },
        { node -> List(node.childCount) { node.getChildAt(it) } },
        { node -> screenNode(node) }
    )
    val title = windows.firstOrNull()?.title?.toString().orEmpty()
    return ScreenSnapshot(
        packageName = pkg,
        title = mindOneLine(title, TITLE_LIMIT),
        url = mindCleanUrl(state.assistContent?.webUri?.toString()),
        read = read,
        focused = state.isFocused
    )
}

/** What the app handed over besides the views, as yes/no and counts. No address, no text. */
fun mindContentFacts(content: AssistContent?): String =
    "content clipItems=${content?.clipData?.itemCount ?: 0} " +
        "structuredData=${content?.structuredData != null} " +
        "intentAction=${mindDescribe(content?.intent?.action)} " +
        "appProvidedUri=${content?.isAppProvidedWebUri ?: false}"

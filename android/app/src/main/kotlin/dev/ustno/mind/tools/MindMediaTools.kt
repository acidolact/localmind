package dev.ustno.mind.tools

import android.content.Context
import android.media.AudioManager
import android.view.KeyEvent
import dev.ustno.mind.assist.MindReport
import java.util.Locale

/** What a call of `media_control` turns into. */
sealed interface MediaPlan {
    /** Send the media key for [action]: `play`, `pause`, `next` or `previous`. */
    data class Key(val action: String) : MediaPlan

    /** The arguments are wrong; [text] tells the model what to fix. */
    data class Invalid(val text: String) : MediaPlan
}

/**
 * Pure logic of the tool `media_control` (T34c): the argument check. No Android classes. The texts go to the model,
 * so they are English.
 */
object MindMediaPlans {
    const val MEDIA_CONTROL = "media_control"

    const val PLAY = "play"
    const val PAUSE = "pause"
    const val NEXT = "next"
    const val PREVIOUS = "previous"

    private val ACTIONS = setOf(PLAY, PAUSE, NEXT, PREVIOUS)

    fun handles(tool: String): Boolean = tool == MEDIA_CONTROL

    fun plan(tool: String, args: Map<*, *>?): MediaPlan {
        if (tool != MEDIA_CONTROL) return MediaPlan.Invalid("Unknown tool: $tool")
        val action = (args?.get("action") as? String)?.trim()?.lowercase(Locale.ROOT).orEmpty()
        if (action !in ACTIONS) {
            return MediaPlan.Invalid("action must be play, pause, next or previous. Ask the user what to do with the music.")
        }
        return MediaPlan.Key(action)
    }
}

/**
 * Runs the tool `media_control` for [MindAndroidTools] (T34c). No permission is needed: the media key goes through
 * `AudioManager.dispatchMediaKeyEvent` to the app that played last. The phone does not say whether a player reacted,
 * so the reply only says that the key was sent. The person has already said yes in the panel. The reply is the same
 * map as in [MindAndroidTools.execute]: `ok`, `text`, `code`. The report gets the tool name and the outcome only.
 */
object MindMediaTools {
    private const val NO_AUDIO = "The phone does not give the media control. Tell the user."
    private const val FAILED = "The phone did not let the app send the media key. Tell the user."
    private const val SENT =
        " The key was sent to the music app. The phone does not say whether a player reacted: if nothing happened, " +
            "tell the user that no music app answered."

    fun run(app: Context, tool: String, args: Map<*, *>?): Map<String, Any?> {
        val reply = when (val plan = MindMediaPlans.plan(tool, args)) {
            is MediaPlan.Invalid -> answer(false, plan.text, "bad_args")
            is MediaPlan.Key -> press(app, plan.action)
        }
        MindReport.add("tool $tool ok=${reply["ok"]} code=${reply["code"]}")
        return reply
    }

    private fun answer(ok: Boolean, text: String, code: String?): Map<String, Any?> =
        mapOf("ok" to ok, "text" to text, "code" to code)

    private fun press(app: Context, action: String): Map<String, Any?> {
        val audio = app.getSystemService(AudioManager::class.java) ?: return answer(false, NO_AUDIO, "failed")
        val keyCode = when (action) {
            MindMediaPlans.PLAY -> KeyEvent.KEYCODE_MEDIA_PLAY
            MindMediaPlans.PAUSE -> KeyEvent.KEYCODE_MEDIA_PAUSE
            MindMediaPlans.NEXT -> KeyEvent.KEYCODE_MEDIA_NEXT
            else -> KeyEvent.KEYCODE_MEDIA_PREVIOUS
        }
        return try {
            audio.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, keyCode))
            audio.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_UP, keyCode))
            val done = when (action) {
                MindMediaPlans.PLAY -> "Play"
                MindMediaPlans.PAUSE -> "Pause"
                MindMediaPlans.NEXT -> "Next track"
                else -> "Previous track"
            }
            answer(true, "$done:$SENT", null)
        } catch (e: RuntimeException) {
            answer(false, FAILED, "failed")
        }
    }
}

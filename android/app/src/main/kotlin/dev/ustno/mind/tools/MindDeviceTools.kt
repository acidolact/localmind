package dev.ustno.mind.tools

import android.content.Context
import android.hardware.camera2.CameraAccessException
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import dev.ustno.mind.assist.MindReport
import dev.ustno.mind.panel.PanelHolder
import dev.ustno.mind.panel.UndoAction
import java.util.Locale
import pro.momin.localmind.R

/** What a device tool call (flashlight, volume) turns into. */
sealed interface DevicePlan {
    /** Turn the flashlight on or off. */
    data class Torch(val on: Boolean) : DevicePlan

    /** Set a volume: to [level] percent, or one step [direction] (`up` or `down`) from the current one. */
    data class Volume(val stream: String, val level: Int?, val direction: String?) : DevicePlan

    /** The arguments are wrong; [text] tells the model what to fix. */
    data class Invalid(val text: String) : DevicePlan
}

/**
 * Pure logic of the tools `flashlight` and `set_volume` (T34a): argument checks and volume arithmetic. No Android
 * classes. The texts go to the model, so they are English.
 */
object MindDevicePlans {
    const val FLASHLIGHT = "flashlight"
    const val SET_VOLUME = "set_volume"

    const val STREAM_MEDIA = "media"
    const val STREAM_RING = "ring"
    const val STREAM_ALARM = "alarm"
    const val UP = "up"
    const val DOWN = "down"

    private val STREAMS = setOf(STREAM_MEDIA, STREAM_RING, STREAM_ALARM)

    fun handles(tool: String): Boolean = tool == FLASHLIGHT || tool == SET_VOLUME

    fun plan(tool: String, args: Map<*, *>?): DevicePlan = when (tool) {
        FLASHLIGHT -> torch(args)
        SET_VOLUME -> volume(args)
        else -> DevicePlan.Invalid("Unknown tool: $tool")
    }

    private fun torch(args: Map<*, *>?): DevicePlan {
        val on = args?.get("on") as? Boolean
            ?: return DevicePlan.Invalid("on must be true or false. Ask the user whether to turn the flashlight on or off.")
        return DevicePlan.Torch(on)
    }

    private fun volume(args: Map<*, *>?): DevicePlan {
        val stream = (args?.get("stream") as? String)?.trim()?.lowercase(Locale.ROOT).orEmpty().ifEmpty { STREAM_MEDIA }
        if (stream !in STREAMS) return DevicePlan.Invalid("stream must be media, ring or alarm.")
        val rawLevel = args?.get("level")
        if (rawLevel != null) {
            val level = whole(rawLevel)
            if (level == null || level !in 0..100) {
                return DevicePlan.Invalid("level must be a whole number from 0 to 100 (percent).")
            }
            return DevicePlan.Volume(stream, level, null)
        }
        val direction = (args?.get("direction") as? String)?.trim()?.lowercase(Locale.ROOT)
        if (direction == UP || direction == DOWN) return DevicePlan.Volume(stream, null, direction)
        return DevicePlan.Invalid("Pass level (0 to 100) or direction (up or down). Ask the user how loud it should be.")
    }

    /** A whole number from a number; null when it is not a number or has a fraction. */
    private fun whole(value: Any?): Int? {
        val number = value as? Number ?: return null
        val int = number.toInt()
        return if (number.toDouble() == int.toDouble()) int else null
    }

    /** The system volume index for [percent] when the stream has [max] steps; a loud-enough percent never gives 0. */
    fun levelToIndex(percent: Int, max: Int): Int {
        if (max <= 0) return 0
        val index = (percent * max + 50) / 100
        return if (percent > 0 && index == 0) 1 else index.coerceIn(0, max)
    }

    /** The percent of a volume [index] of [max] steps. */
    fun indexToPercent(index: Int, max: Int): Int =
        if (max <= 0) 0 else ((index * 100 + max / 2) / max).coerceIn(0, 100)

    /** The index one step up or down from [current]; a step is a fifth of the range, at least 1. */
    fun stepIndex(current: Int, max: Int, up: Boolean): Int {
        if (max <= 0) return 0
        val step = maxOf(1, (max + 4) / 5)
        return (if (up) current + step else current - step).coerceIn(0, max)
    }
}

/**
 * Runs the tools `flashlight` and `set_volume` for [MindAndroidTools] (T34a). No permission is needed: the torch is
 * set through `CameraManager.setTorchMode`, the volume through `AudioManager`. The person has already said yes in
 * the panel. The reply is the same map as in [MindAndroidTools.execute]: `ok`, `text`, `code`. The report gets the
 * tool name and the outcome only. Main thread only.
 */
object MindDeviceTools {
    private const val NO_TORCH = "This phone has no flashlight the app can use. Tell the user."
    private const val TORCH_FAILED =
        "The phone refused to switch the flashlight (the camera may be in use). Tell the user."
    private const val NO_AUDIO = "The phone does not give the volume control. Tell the user."
    private const val VOLUME_FAILED =
        "The phone did not let the app change this volume (Do Not Disturb can block it). Tell the user."

    fun run(app: Context, tool: String, args: Map<*, *>?): Map<String, Any?> {
        val reply = when (val plan = MindDevicePlans.plan(tool, args)) {
            is DevicePlan.Invalid -> answer(false, plan.text, "bad_args")
            is DevicePlan.Torch -> torch(app, plan.on)
            is DevicePlan.Volume -> volume(app, plan)
        }
        MindReport.add("tool $tool ok=${reply["ok"]} code=${reply["code"]}")
        return reply
    }

    private fun answer(ok: Boolean, text: String, code: String?): Map<String, Any?> =
        mapOf("ok" to ok, "text" to text, "code" to code)

    private fun torch(app: Context, on: Boolean): Map<String, Any?> {
        val manager = app.getSystemService(CameraManager::class.java) ?: return answer(false, NO_TORCH, "no_app")
        return try {
            val id = manager.cameraIdList.firstOrNull { id ->
                val characteristics = manager.getCameraCharacteristics(id)
                characteristics.get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true &&
                    characteristics.get(CameraCharacteristics.LENS_FACING) == CameraCharacteristics.LENS_FACING_BACK
            } ?: return answer(false, NO_TORCH, "no_app")
            manager.setTorchMode(id, on)
            // Mind (T64c): the summary line "Flashlight on · Undo"; undo sets the opposite state.
            PanelHolder.summaryShown(
                app.getString(if (on) R.string.mind_summary_torch_on else R.string.mind_summary_torch_off),
                UndoAction { done -> done(undoTorch(app, id, MindToolSummaries.torchUndoTarget(on))) },
            )
            answer(true, if (on) "The flashlight is on." else "The flashlight is off.", null)
        } catch (e: CameraAccessException) {
            answer(false, TORCH_FAILED, "failed")
        } catch (e: RuntimeException) {
            answer(false, TORCH_FAILED, "failed")
        }
    }

    /** Mind (T64c): sets the torch of camera [id] to [on] again. False when the phone refuses. */
    private fun undoTorch(app: Context, id: String, on: Boolean): Boolean {
        val manager = app.getSystemService(CameraManager::class.java) ?: return false
        return try {
            manager.setTorchMode(id, on)
            true
        } catch (e: CameraAccessException) {
            false
        } catch (e: RuntimeException) {
            false
        }
    }

    /** Mind (T64c): puts the volume index [index] back on [stream]. False when the phone refuses. */
    private fun undoVolume(app: Context, stream: Int, index: Int): Boolean {
        val audio = app.getSystemService(AudioManager::class.java) ?: return false
        return try {
            audio.setStreamVolume(stream, index, AudioManager.FLAG_SHOW_UI)
            true
        } catch (e: RuntimeException) {
            false
        }
    }

    private fun volume(app: Context, plan: DevicePlan.Volume): Map<String, Any?> {
        val audio = app.getSystemService(AudioManager::class.java) ?: return answer(false, NO_AUDIO, "failed")
        val stream = when (plan.stream) {
            MindDevicePlans.STREAM_RING -> AudioManager.STREAM_RING
            MindDevicePlans.STREAM_ALARM -> AudioManager.STREAM_ALARM
            else -> AudioManager.STREAM_MUSIC
        }
        return try {
            val max = audio.getStreamMaxVolume(stream)
            // Mind (T64c): the volume before the change, for the undo.
            val before = MindToolSummaries.volumeUndoIndex(audio.getStreamVolume(stream), max)
            val target = if (plan.level != null) {
                MindDevicePlans.levelToIndex(plan.level, max)
            } else {
                MindDevicePlans.stepIndex(audio.getStreamVolume(stream), max, plan.direction == MindDevicePlans.UP)
            }
            audio.setStreamVolume(stream, target, AudioManager.FLAG_SHOW_UI)
            val percent = MindDevicePlans.indexToPercent(audio.getStreamVolume(stream), max)
            // Mind (T64c): the summary line "Volume 50% · Undo"; undo puts the old index back.
            PanelHolder.summaryShown(
                app.getString(R.string.mind_summary_volume, percent),
                UndoAction { done -> done(undoVolume(app, stream, before)) },
            )
            answer(true, "The ${plan.stream} volume is now $percent%.", null)
        } catch (e: RuntimeException) {
            // Includes SecurityException: lowering the ring volume to 0 needs Do Not Disturb access.
            answer(false, VOLUME_FAILED, "failed")
        }
    }
}

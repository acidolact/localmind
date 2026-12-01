package dev.ustno.mind.panel

import dev.ustno.mind.asr.DictationError

/** The one message line of the body. The view maps each value to a string resource. */
enum class BodyMessage {
    None, Recognizing, Waiting, Locked, NeedsMic, NeedsModel, ErrorLoad, ErrorRecognition, ErrorGeneric
}

/** What the body shows in one phase. */
data class BodyPlan(
    /** The text heard so far (or "Speak…"). */
    val heard: Boolean,
    /** The edit field. */
    val edit: Boolean,
    /** The wave and the timer. */
    val wave: Boolean,
    /** The question in a card (after sending). */
    val question: Boolean,
    /** The answer text. */
    val answer: Boolean,
    /** The row of labels. */
    val chips: Boolean,
    val message: BodyMessage,
)

/** Decisions of the body with no Android classes, so unit tests can run them. */
object PanelBodyLogic {
    const val BARS = 22
    const val MIN_SCALE = 0.12f

    fun planFor(phase: Phase, errorCode: String, hasAnswer: Boolean): BodyPlan = when (phase) {
        Phase.Idle -> BodyPlan(false, false, false, false, false, false, BodyMessage.None)
        Phase.Locked -> BodyPlan(false, false, false, false, false, false, BodyMessage.Locked)
        Phase.NeedsMic -> BodyPlan(false, false, false, false, false, false, BodyMessage.NeedsMic)
        Phase.NeedsModel -> BodyPlan(false, false, false, false, false, false, BodyMessage.NeedsModel)
        Phase.Recording -> BodyPlan(true, false, true, false, false, true, BodyMessage.None)
        Phase.Finishing -> BodyPlan(true, false, false, false, false, true, BodyMessage.Recognizing)
        Phase.Editing -> BodyPlan(false, true, false, false, false, true, BodyMessage.None)
        Phase.Sending -> BodyPlan(
            false, false, false, true, hasAnswer, false,
            if (hasAnswer) BodyMessage.None else BodyMessage.Waiting,
        )
        Phase.Answer -> BodyPlan(false, false, false, true, true, false, BodyMessage.None)
        Phase.Error -> BodyPlan(false, false, false, true, false, false, errorMessage(errorCode))
    }

    fun errorMessage(code: String): BodyMessage = when (code) {
        DictationError.MODEL_LOAD_FAILED -> BodyMessage.ErrorLoad
        DictationError.RECOGNITION_FAILED -> BodyMessage.ErrorRecognition
        else -> BodyMessage.ErrorGeneric
    }

    /** Height of a wave bar as a share of its full height, from an input level 0..1. */
    fun barScale(level: Float): Float {
        val clean = if (level.isNaN()) 0f else level.coerceIn(0f, 1f)
        return MIN_SCALE + (1f - MIN_SCALE) * clean
    }

    /** Moves every level one place to the left and puts [level] last. Changes [levels] itself. */
    fun pushLevel(levels: FloatArray, level: Float) {
        if (levels.isEmpty()) return
        System.arraycopy(levels, 1, levels, 0, levels.size - 1)
        levels[levels.size - 1] = if (level.isNaN()) 0f else level.coerceIn(0f, 1f)
    }

    /** Whole seconds between two readings of the same clock, never negative. */
    fun elapsedSeconds(startMs: Long, nowMs: Long): Int = (maxOf(0L, nowMs - startMs) / 1000L).toInt()

    /** `m:ss`. */
    fun clock(seconds: Int): String {
        val total = maxOf(0, seconds)
        return "${total / 60}:${(total % 60).toString().padStart(2, '0')}"
    }
}

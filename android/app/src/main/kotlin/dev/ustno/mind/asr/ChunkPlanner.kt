package dev.ustno.mind.asr

/** Why a chunk of audio was cut. */
enum class CutReason {
    /** After 15 s: middle of a pause of 0.4 s or more. */
    PAUSE,

    /** Live cut: pause of 0.8 s after 3 s of speech. Not the end of the recording. */
    LIVE_PAUSE,

    /** No pause by 23 s: middle of the quietest window of the last 5 s. */
    WINDOW,

    /** Long stretch without speech. The chunk has no speech and must be skipped. */
    SILENCE,

    /** End of the recording: whatever is left. */
    END,
}

/** Half-open range of frames [startFrame, endFrame) counted from the start of the recording. */
data class AudioChunk(
    val startFrame: Int,
    val endFrame: Int,
    val hasSpeech: Boolean,
    val reason: CutReason,
)

/** Thresholds in milliseconds. One frame is one Silero window (512 samples at 16 kHz = 32 ms). */
data class ChunkConfig(
    val sampleRate: Int = 16000,
    val samplesPerFrame: Int = 512,
    val speechThreshold: Float = 0.5f,
    val minPauseMs: Int = 400,
    val softCutAfterMs: Int = 15000,
    val windowCutAfterMs: Int = 23000,
    val windowSearchMs: Int = 5000,
    val windowWidthMs: Int = 320,
    val hardLimitMs: Int = 25000,
    val livePauseMs: Int = 800,
    val liveMinSpeechMs: Int = 3000,
    val minChunkSpeechMs: Int = 160,
    val maxTotalMs: Int = 180000,
) {
    init {
        require(sampleRate > 0 && samplesPerFrame > 0)
    }

    val frameMs: Int = samplesPerFrame * 1000 / sampleRate

    init {
        require(frameMs > 0)
        require(softCutAfterMs < windowCutAfterMs)
        require(windowCutAfterMs < hardLimitMs)
        require(windowWidthMs <= windowSearchMs)
        require(windowSearchMs <= windowCutAfterMs)
        require(windowWidthMs >= 2 * frameMs)
        require(minPauseMs >= 2 * frameMs)
    }

    /** Whole frames in the given time (rounded down). */
    fun frames(ms: Int): Int = ms / frameMs

    /** Index of the first sample of the frame. */
    fun sampleOf(frame: Int): Int = frame * samplesPerFrame
}

/**
 * Decides where to cut a recording into chunks for recognition. Pure logic, no Android, no model.
 * Feed one speech probability (0..1) per frame to [push]; it returns a chunk when a cut is due.
 * Audio after the cut stays in the next chunk. Call [finish] at the end of the recording.
 */
class ChunkPlanner(private val config: ChunkConfig = ChunkConfig()) {
    private val probs = ArrayList<Float>()
    private var chunkStart = 0
    private var speechFrames = 0
    private var trailingPause = 0

    private val minPauseFrames = config.frames(config.minPauseMs)
    private val softCutFrames = config.frames(config.softCutAfterMs)
    private val windowCutFrames = config.frames(config.windowCutAfterMs)
    private val windowSearchFrames = config.frames(config.windowSearchMs)
    private val windowWidthFrames = config.frames(config.windowWidthMs)
    private val livePauseFrames = config.frames(config.livePauseMs)
    private val liveMinSpeechFrames = config.frames(config.liveMinSpeechMs)
    private val minChunkSpeechFrames = config.frames(config.minChunkSpeechMs)
    private val maxTotalFrames = config.frames(config.maxTotalMs)

    /** Frames received since the start of the recording. */
    var totalFrames = 0
        private set

    /** True when the 3 minute limit is reached: the caller must stop recording and call [finish]. */
    val limitReached: Boolean
        get() = totalFrames >= maxTotalFrames

    /** Adds one frame. Returns the finished chunk if a cut is due now, otherwise null. */
    fun push(speechProbability: Float): AudioChunk? {
        val isSpeech = speechProbability >= config.speechThreshold
        probs.add(speechProbability)
        totalFrames++
        if (isSpeech) {
            speechFrames++
            trailingPause = 0
        } else {
            trailingPause++
        }
        val length = probs.size
        if (length >= softCutFrames && trailingPause >= minPauseFrames) {
            if (speechFrames < minChunkSpeechFrames) {
                return cut(length, CutReason.SILENCE)
            }
            return cut(length - trailingPause + trailingPause / 2, CutReason.PAUSE)
        }
        if (length >= windowCutFrames) {
            return cut(quietestWindowCenter(length), CutReason.WINDOW)
        }
        if (speechFrames >= liveMinSpeechFrames && trailingPause >= livePauseFrames) {
            return cut(length - trailingPause + trailingPause / 2, CutReason.LIVE_PAUSE)
        }
        return null
    }

    /** Returns everything not yet cut as the last chunk, or null if nothing is left. */
    fun finish(): AudioChunk? {
        if (probs.isEmpty()) return null
        return cut(probs.size, CutReason.END)
    }

    private fun quietestWindowCenter(length: Int): Int {
        val first = maxOf(0, length - windowSearchFrames)
        var bestStart = first
        var bestSum = Float.MAX_VALUE
        var start = first
        while (start + windowWidthFrames <= length) {
            var sum = 0f
            for (i in start until start + windowWidthFrames) {
                sum += probs[i]
            }
            if (sum < bestSum) {
                bestSum = sum
                bestStart = start
            }
            start++
        }
        return bestStart + windowWidthFrames / 2
    }

    private fun cut(position: Int, reason: CutReason): AudioChunk {
        var speech = 0
        for (i in 0 until position) {
            if (probs[i] >= config.speechThreshold) speech++
        }
        val chunk = AudioChunk(
            startFrame = chunkStart,
            endFrame = chunkStart + position,
            hasSpeech = speech >= minChunkSpeechFrames,
            reason = reason,
        )
        val rest = ArrayList(probs.subList(position, probs.size))
        probs.clear()
        probs.addAll(rest)
        chunkStart += position
        speechFrames = 0
        trailingPause = 0
        for (p in probs) {
            if (p >= config.speechThreshold) {
                speechFrames++
                trailingPause = 0
            } else {
                trailingPause++
            }
        }
        return chunk
    }
}

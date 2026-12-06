package dev.ustno.mind.asr

import java.util.concurrent.Executor

/** Source of audio frames (the real one wraps [AudioCapture]). Frames go to the callbacks given at creation. */
interface FrameSource {
    fun start()

    /** Stops the source. Must be safe to call from the source's own callback thread. */
    fun stop()
}

/**
 * Dictation engine: records, scores frames for speech, cuts with [ChunkPlanner], recognizes chunks one at a
 * time on [worker] (must be a single-thread executor, so the order is kept), joins the texts.
 *
 * - The model loads on [worker] ([warmUp]) while the recording already runs; chunks wait in the queue.
 * - The 3 minute limit comes from [ChunkPlanner.limitReached]: recording stops, the text so far stays; the
 *   listener gets [DictationError.LIMIT_REACHED]; [stop] then returns the final text.
 * - Every listener call and every `onDone` goes through [deliver] (the panel passes a main thread post).
 * - Audio lives only in memory, is dropped at the end of a session. Audio and text are never logged.
 */
class GigaDictation(
    private val modelReady: () -> Boolean,
    private val openScorer: () -> SpeechScorer,
    private val openCapture: (
        onFrame: (FloatArray) -> Unit,
        onLevel: (Float) -> Unit,
        onError: (String) -> Unit,
    ) -> FrameSource,
    private val transcriber: Transcriber,
    private val warmUp: () -> Unit,
    private val worker: Executor,
    private val deliver: (() -> Unit) -> Unit = { it() },
    private val scheduler: Scheduler? = null,
    private val idleUnloadMs: Long = IdleUnload.DEFAULT_MS,
    private val config: ChunkConfig = ChunkConfig(),
) : Dictation {
    private enum class State { IDLE, RECORDING, DRAINING, DONE }

    private val lock = Any()
    private var state = State.IDLE
    private var session = 0
    private var listener: Dictation.Listener? = null
    private var planner: ChunkPlanner? = null
    private var scorer: SpeechScorer? = null
    private var capture: FrameSource? = null
    private var frames = ArrayList<FloatArray>()
    private var text = ""
    private var stopCallback: ((String) -> Unit)? = null
    private var loadFailed = false
    private var idleTask: ScheduledTask? = null
    private var idleToken = 0

    override fun start(listener: Dictation.Listener) {
        var source: FrameSource? = null
        synchronized(lock) {
            if (state == State.RECORDING) return
            val orphan = stopCallback
            if (orphan != null) {
                val partial = text
                deliver { orphan(partial) }
            }
            resetSession()
            if (!modelReady()) {
                fail(listener, DictationError.MODEL_MISSING)
                return
            }
            val newScorer: SpeechScorer = try {
                openScorer()
            } catch (e: ModelNotReadyException) {
                fail(listener, DictationError.MODEL_MISSING)
                return
            } catch (e: Throwable) {
                fail(listener, DictationError.MODEL_LOAD_FAILED)
                return
            }
            session++
            disarmIdle()
            val gen = session
            this.listener = listener
            planner = ChunkPlanner(config)
            scorer = newScorer
            frames = ArrayList()
            text = ""
            loadFailed = false
            state = State.RECORDING
            worker.execute { warm(gen) }
            val opened: FrameSource = try {
                openCapture(
                    { frame -> onFrame(gen, frame) },
                    { level -> onLevel(gen, level) },
                    // Mind: the capture code goes on (mic_busy, mic_silenced) (T58e).
                    { code -> onCaptureError(gen, code) },
                )
            } catch (e: Throwable) {
                resetSession()
                fail(listener, DictationError.MIC_UNAVAILABLE)
                return
            }
            capture = opened
            source = opened
        }
        source?.start()
    }

    override fun stop(onDone: (String) -> Unit) {
        var toStop: FrameSource? = null
        var gen = 0
        synchronized(lock) {
            when (state) {
                State.IDLE -> {
                    deliver { onDone("") }
                    return
                }
                State.DONE -> {
                    val result = text
                    resetSession()
                    deliver { onDone(result) }
                    return
                }
                State.DRAINING -> {
                    stopCallback = onDone
                    return
                }
                State.RECORDING -> {
                    stopCallback = onDone
                    toStop = capture
                    gen = session
                }
            }
        }
        toStop?.stop()
        synchronized(lock) {
            if (state == State.RECORDING && session == gen) finishRecording(gen)
        }
    }

    override fun cancel() {
        var toStop: FrameSource? = null
        synchronized(lock) {
            toStop = capture
            resetSession()
        }
        toStop?.stop()
    }

    // ---- everything below runs under [lock] unless stated otherwise ----

    private fun onFrame(gen: Int, frame: FloatArray) {
        var toStop: FrameSource? = null
        synchronized(lock) {
            if (gen != session || state != State.RECORDING) return
            val activePlanner = planner ?: return
            val activeScorer = scorer ?: return
            frames.add(frame)
            val probability = try {
                activeScorer.score(frame)
            } catch (e: Throwable) {
                1f
            }
            val chunk = activePlanner.push(probability)
            if (chunk != null) enqueue(gen, chunk)
            if (activePlanner.limitReached) {
                toStop = capture
                val active = listener
                finishRecording(gen)
                if (active != null) deliver { active.onError(DictationError.LIMIT_REACHED) }
            }
        }
        toStop?.stop()
    }

    private fun onLevel(gen: Int, level: Float) {
        synchronized(lock) {
            if (gen != session || state != State.RECORDING) return
            val active = listener ?: return
            deliver { active.onLevel(level) }
        }
    }

    private fun onCaptureError(gen: Int, captureCode: String) {
        synchronized(lock) {
            if (gen != session || state != State.RECORDING) return
            val active = listener ?: return
            val orphan = stopCallback
            resetSession()
            val code = DictationError.fromCapture(captureCode)
            deliver { active.onError(code) }
            if (orphan != null) deliver { orphan("") }
        }
    }

    /** Cuts the audio of [chunk] and queues it for recognition. Chunks without speech are skipped. */
    private fun enqueue(gen: Int, chunk: AudioChunk) {
        if (!chunk.hasSpeech) return
        val perFrame = config.samplesPerFrame
        val samples = FloatArray((chunk.endFrame - chunk.startFrame) * perFrame)
        for (i in chunk.startFrame until chunk.endFrame) {
            frames[i].copyInto(samples, (i - chunk.startFrame) * perFrame)
        }
        worker.execute { recognize(gen, samples) }
    }

    /** Stops taking audio, queues the rest, and queues the marker that ends the session after all chunks. */
    private fun finishRecording(gen: Int) {
        state = State.DRAINING
        capture = null
        val last = planner?.finish()
        if (last != null) enqueue(gen, last)
        closeScorer()
        worker.execute { complete(gen) }
    }

    /** Runs on [worker]. */
    private fun warm(gen: Int) {
        try {
            warmUp()
        } catch (e: ModelNotReadyException) {
            warmFailed(gen, DictationError.MODEL_MISSING)
        } catch (e: Throwable) {
            warmFailed(gen, DictationError.MODEL_LOAD_FAILED)
        }
    }

    private fun warmFailed(gen: Int, code: String) {
        synchronized(lock) {
            if (gen != session || (state != State.RECORDING && state != State.DRAINING)) return
            loadFailed = true
            val active = listener ?: return
            deliver { active.onError(code) }
        }
    }

    /** Runs on [worker]. */
    private fun recognize(gen: Int, samples: FloatArray) {
        synchronized(lock) {
            if (gen != session || loadFailed) return
        }
        val part = try {
            transcriber.transcribe(samples)
        } catch (e: Throwable) {
            synchronized(lock) {
                if (gen != session) return
                val active = listener ?: return
                deliver { active.onError(DictationError.RECOGNITION_FAILED) }
            }
            return
        }
        synchronized(lock) {
            if (gen != session || (state != State.RECORDING && state != State.DRAINING)) return
            if (part.isBlank()) return
            text = TextJoin.append(text, part)
            val active = listener ?: return
            val sofar = text
            deliver { active.onText(sofar) }
        }
    }

    /** Runs on [worker], after every chunk of the session. */
    private fun complete(gen: Int) {
        synchronized(lock) {
            if (gen != session || state != State.DRAINING) return
            state = State.DONE
            frames = ArrayList()
            planner = null
            val callback = stopCallback
            if (callback == null) {
                armIdle()
                return
            }
            val result = text
            resetSession()
            deliver { callback(result) }
        }
    }

    private fun fail(target: Dictation.Listener, code: String) {
        deliver { target.onError(code) }
    }

    private fun closeScorer() {
        val old = scorer
        scorer = null
        if (old != null) {
            try {
                old.close()
            } catch (e: Throwable) {
                // The scorer is already unusable; nothing else to do.
            }
        }
    }

    /** Drops everything of the current session (also its normal end). The caller stops [capture] itself. */
    private fun resetSession() {
        session++
        closeScorer()
        capture = null
        planner = null
        listener = null
        frames = ArrayList()
        text = ""
        stopCallback = null
        loadFailed = false
        state = State.IDLE
        armIdle()
    }

    /**
     * Frees the model now ([Transcriber.close]) unless a session is running. Safe from any thread. The close
     * runs on [worker], so it never overlaps a recognition; a later start loads the model again.
     */
    fun unloadModel() {
        synchronized(lock) {
            if (!isQuiet()) return
            disarmIdle()
            worker.execute { closeModel() }
        }
    }

    private fun isQuiet(): Boolean = state == State.IDLE || state == State.DONE

    private fun armIdle() {
        disarmIdle()
        val timer = scheduler ?: return
        val token = idleToken
        idleTask = timer.schedule(idleUnloadMs) { onIdle(token) }
    }

    private fun disarmIdle() {
        idleToken++
        idleTask?.cancel()
        idleTask = null
    }

    /** Runs on the timer thread. */
    private fun onIdle(token: Int) {
        synchronized(lock) {
            if (token != idleToken || !isQuiet()) return
            idleTask = null
            worker.execute { closeModel() }
        }
    }

    /** Runs on [worker]. */
    private fun closeModel() {
        try {
            transcriber.close()
        } catch (e: Throwable) {
            // Nothing else to free.
        }
    }
}

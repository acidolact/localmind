package dev.ustno.mind.assist

import android.graphics.Bitmap
import java.io.ByteArrayOutputStream
import kotlin.math.roundToInt

/** Limits of the screenshot that may go to a model: the long side and the size of the JPEG. */
object ShotLimits {
    const val LONG_SIDE = 1568
    const val MAX_BYTES = 700_000

    /** JPEG qualities tried in this order; the first result that fits is kept. */
    val QUALITIES = listOf(85, 70, 55, 40)
}

class ShotSize(val width: Int, val height: Int)

/** A screenshot as a JPEG, in memory only. [bytes] is private: never log it. */
class Shot(val bytes: ByteArray, val width: Int, val height: Int, val quality: Int) {
    /** Numbers only, no picture: safe for the report. */
    fun facts(): String = "screenshot kept bytes=${bytes.size} size=${width}x$height quality=$quality"
}

class ShotBytes(val quality: Int, val bytes: ByteArray)

/** The size after scaling the long side down to [limit]. A smaller picture is not enlarged. Sides are at least 1. */
fun mindShotSize(width: Int, height: Int, limit: Int = ShotLimits.LONG_SIDE): ShotSize {
    val w = maxOf(1, width)
    val h = maxOf(1, height)
    val long = maxOf(w, h)
    if (long <= limit) return ShotSize(w, h)
    val scale = limit.toDouble() / long
    return ShotSize(maxOf(1, (w * scale).roundToInt()), maxOf(1, (h * scale).roundToInt()))
}

/**
 * Tries [ShotLimits.QUALITIES] in order and returns the first JPEG of at most [maxBytes]. A null from [encode] ends
 * the search with null (the encoder failed). Null too when even the last quality is too big.
 */
fun mindPickQuality(encode: (Int) -> ByteArray?, maxBytes: Int = ShotLimits.MAX_BYTES): ShotBytes? {
    for (quality in ShotLimits.QUALITIES) {
        val bytes = encode(quality) ?: return null
        if (bytes.size <= maxBytes) return ShotBytes(quality, bytes)
    }
    return null
}

/**
 * Scales [source] and writes it as a JPEG within the limits. Never recycles [source] (the system owns it).
 * Null when the picture cannot be copied or encoded or does not fit. A failure may also throw; the caller catches it.
 */
fun mindShotFromBitmap(source: Bitmap): Shot? {
    val base = if (source.config == Bitmap.Config.HARDWARE) {
        source.copy(Bitmap.Config.ARGB_8888, false) ?: return null
    } else {
        source
    }
    val size = mindShotSize(base.width, base.height)
    val scaled = if (size.width == base.width && size.height == base.height) {
        base
    } else {
        Bitmap.createScaledBitmap(base, size.width, size.height, true)
    }
    try {
        val picked = mindPickQuality(encode = { quality ->
            val out = ByteArrayOutputStream()
            if (scaled.compress(Bitmap.CompressFormat.JPEG, quality, out)) out.toByteArray() else null
        }) ?: return null
        return Shot(picked.bytes, scaled.width, scaled.height, picked.quality)
    } finally {
        if (scaled !== base) scaled.recycle()
        if (base !== source) base.recycle()
    }
}

/**
 * The screenshot of the app the person was in, kept in memory only. Main thread only. Works like
 * [MindScreenStore]: [fresh] is the one of the current show, [previous] the one of the show before it (a second
 * press while the panel is open), kept so a question already being sent can still use it.
 */
class MindShotStore {
    private var fresh: Shot? = null
    private var previous: Shot? = null

    /** A new show starts. When the panel was not open the old picture is dropped. */
    fun beginShow(wasVisible: Boolean) {
        previous = if (wasVisible) fresh ?: previous else null
        fresh = null
    }

    fun put(shot: Shot) {
        fresh = shot
    }

    /** The picture of this show, for the label. */
    fun current(): Shot? = fresh

    /** The picture a question may use: this show's, else the one before. */
    fun forAsk(): Shot? = fresh ?: previous

    fun clear() {
        fresh = null
        previous = null
    }

    companion object {
        /** The one store of the process. */
        val shared = MindShotStore()
    }
}

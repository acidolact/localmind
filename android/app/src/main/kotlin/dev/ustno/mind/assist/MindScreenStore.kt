package dev.ustno.mind.assist

import android.content.Context
import java.io.File
import java.io.IOException
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * The screen of the app the person was in, kept in memory only. Main thread only. [fresh] is what arrived for
 * the current show; [previous] is what the show before it (a second press while the panel is open) had, kept
 * so a question already being sent can still use it.
 */
class MindScreenStore {
    private var fresh: ScreenSnapshot? = null
    private var previous: ScreenSnapshot? = null

    /** A new show starts. When the panel was not open the old screen is dropped. */
    fun beginShow(wasVisible: Boolean) {
        previous = if (wasVisible) fresh ?: previous else null
        fresh = null
    }

    /** The data of one activity arrived; a focused one is not replaced by one that is not focused. */
    fun put(snapshot: ScreenSnapshot) {
        val old = fresh
        if (old != null && old.focused && !snapshot.focused) return
        fresh = snapshot
    }

    /** The screen of this show, for the label. */
    fun current(): ScreenSnapshot? = fresh

    /** The screen a question may use: this show's, else the one before. */
    fun forAsk(): ScreenSnapshot? = fresh ?: previous

    fun clear() {
        fresh = null
        previous = null
    }

    companion object {
        /** The one store of the process. */
        val shared = MindScreenStore()
    }
}

/** The files the "Screen" label attaches. They live in the cache and are swept by age. */
object MindScreenFiles {
    const val DIR = "mind-context"

    /** The chat copies the file when the question is sent; ten minutes is far more than it needs. */
    const val KEEP_MS = 10 * 60 * 1000L

    fun dir(context: Context): File = File(context.cacheDir, DIR)

    /** Writes [text] to `screen-<date>-<time>.txt` in [dir]. Null when the file cannot be written. */
    fun write(dir: File, text: String, nowMs: Long): File? = try {
        dir.mkdirs()
        val name = SimpleDateFormat("yyyyMMdd-HHmmss", Locale.ROOT).format(Date(nowMs))
        val file = File(dir, "screen-$name.txt")
        file.writeText(text)
        file
    } catch (e: IOException) {
        null
    }

    /** Mind (T13c-b3): writes [bytes] to `shot-<date>-<time>-<ms>.jpg` in [dir]. Null when the file cannot be written. */
    fun writeShot(dir: File, bytes: ByteArray, nowMs: Long): File? = try {
        dir.mkdirs()
        val name = SimpleDateFormat("yyyyMMdd-HHmmss-SSS", Locale.ROOT).format(Date(nowMs))
        val file = File(dir, "shot-$name.jpg")
        file.writeBytes(bytes)
        file
    } catch (e: IOException) {
        null
    }

    /** Mind (T13c-sweep): on closing the panel only files older than this go; a question just sent is still read by Dart. */
    const val HIDE_KEEP_MS = 2 * 60 * 1000L

    /** Deletes the files older than [keepMs] (by default [KEEP_MS]). */
    fun sweep(dir: File, nowMs: Long, keepMs: Long = KEEP_MS) {
        val files = dir.listFiles() ?: return
        for (file in files) {
            if (nowMs - file.lastModified() > keepMs) file.delete()
        }
    }
}

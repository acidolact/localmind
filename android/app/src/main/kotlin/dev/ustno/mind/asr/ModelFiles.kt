package dev.ustno.mind.asr

import java.io.File
import java.io.IOException
import java.io.InputStream
import java.security.MessageDigest

/** Result of moving a downloaded file into the model folder. */
enum class InstallResult { OK, MISSING, BAD_SIZE, BAD_HASH, IO_ERROR }

/**
 * Model files inside [root] (the caller passes filesDir/mind-asr). Plain java.io, no Android classes.
 * [specs] is a parameter only so tests can use small fake files.
 */
class ModelFiles(
    private val root: File,
    private val specs: List<ModelFile> = ModelCatalog.files,
) {
    fun fileFor(spec: ModelFile): File = File(root, spec.name)

    /** Files that are absent or have the wrong size. Cheap: sizes only, no hashing. */
    fun missing(): List<ModelFile> = specs.filter { spec ->
        val f = fileFor(spec)
        !f.isFile || f.length() != spec.size
    }

    /** True when every file is present with the exact size. Check this before loading into native code. */
    fun isReady(): Boolean = missing().isEmpty()

    /** Bytes still to download, by the sizes in the catalog. */
    fun missingBytes(): Long = missing().sumOf { it.size }

    /** Size and SHA-256 of any file against a spec. */
    fun matches(spec: ModelFile, file: File): Boolean =
        file.isFile && file.length() == spec.size && sha256(file).equals(spec.sha256, ignoreCase = true)

    /**
     * Checks a downloaded file (size, then SHA-256) and moves it to the model folder.
     * A file that fails the check is deleted. On success the source file is removed.
     */
    fun install(spec: ModelFile, downloaded: File): InstallResult {
        if (!downloaded.isFile) return InstallResult.MISSING
        if (downloaded.length() != spec.size) {
            downloaded.delete()
            return InstallResult.BAD_SIZE
        }
        if (!sha256(downloaded).equals(spec.sha256, ignoreCase = true)) {
            downloaded.delete()
            return InstallResult.BAD_HASH
        }
        val target = fileFor(spec)
        val tmp = File(root, spec.name + TMP_SUFFIX)
        return try {
            if (!root.isDirectory && !root.mkdirs()) return InstallResult.IO_ERROR
            tmp.delete()
            target.delete()
            if (!downloaded.renameTo(tmp)) {
                downloaded.copyTo(tmp, overwrite = true)
                downloaded.delete()
            }
            if (tmp.length() != spec.size || !tmp.renameTo(target)) {
                tmp.delete()
                InstallResult.IO_ERROR
            } else {
                InstallResult.OK
            }
        } catch (e: IOException) {
            tmp.delete()
            InstallResult.IO_ERROR
        }
    }

    /** Deletes leftover .tmp files and files with the wrong size. Returns how many were deleted. */
    fun cleanup(): Int {
        var deleted = 0
        val present = root.listFiles() ?: return 0
        for (f in present) {
            val spec = specs.firstOrNull { it.name == f.name }
            val bad = f.name.endsWith(TMP_SUFFIX) || (spec != null && f.length() != spec.size)
            if (bad && f.delete()) deleted++
        }
        return deleted
    }

    /** Deletes every model file (the "remove model" action). */
    fun deleteAll() {
        for (spec in specs) fileFor(spec).delete()
        cleanup()
    }

    companion object {
        const val TMP_SUFFIX = ".tmp"

        fun sha256(file: File): String = file.inputStream().use { sha256(it) }

        fun sha256(stream: InputStream): String {
            val digest = MessageDigest.getInstance("SHA-256")
            val buf = ByteArray(256 * 1024)
            while (true) {
                val n = stream.read(buf)
                if (n < 0) break
                digest.update(buf, 0, n)
            }
            return digest.digest().joinToString("") { "%02x".format(it) }
        }
    }
}

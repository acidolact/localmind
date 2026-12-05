package dev.ustno.mind.update

import java.io.File
import java.io.IOException

/** Answers of the `install` method of the channel `dev.ustno.mind/update`; Dart reads them in mind_update_download.dart. */
object MindUpdateCode {
    const val STARTED = "started"
    const val NEED_PERMISSION = "needPermission"
    const val MISSING = "missing"
    const val BAD_PATH = "badPath"
    const val BAD_SIZE = "badSize"
    const val BAD_PACKAGE = "badPackage"
    const val NO_HANDLER = "noHandler"
    const val ERROR = "error"
}

/**
 * Checks the file the app asked to install. Returns null when it is fine, else the code to answer:
 * [MindUpdateCode.BAD_PATH] (outside [dir] after resolving `..` and links, or not `.apk`),
 * [MindUpdateCode.MISSING] (no such file), [MindUpdateCode.BAD_SIZE] (length differs from [size]).
 * No Android classes here, so it runs in a plain unit test.
 */
fun mindUpdateCheckFile(dir: File, path: String?, size: Long?): String? {
    if (path.isNullOrEmpty()) return MindUpdateCode.BAD_PATH
    val folder = try {
        dir.canonicalFile
    } catch (_: IOException) {
        return MindUpdateCode.BAD_PATH
    }
    val file = try {
        File(path).canonicalFile
    } catch (_: IOException) {
        return MindUpdateCode.BAD_PATH
    }
    if (!file.path.startsWith(folder.path + File.separator)) return MindUpdateCode.BAD_PATH
    if (!file.name.endsWith(".apk")) return MindUpdateCode.BAD_PATH
    if (!file.isFile) return MindUpdateCode.MISSING
    if (size == null || size <= 0L || file.length() != size) return MindUpdateCode.BAD_SIZE
    return null
}

/** True when the package name read from the APK is the package of this app. */
fun mindUpdatePackageOk(archivePackage: String?, ownPackage: String): Boolean =
    archivePackage != null && archivePackage == ownPackage

package dev.ustno.mind.update

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import androidx.core.content.FileProvider
import io.flutter.plugin.common.BinaryMessenger
import io.flutter.plugin.common.MethodChannel
import java.io.File

/**
 * Hands a downloaded update APK to the system installer (T16b). The APK is downloaded and checked
 * (size, SHA-256) by Dart; here only the path, size and package are checked again. The signature and
 * "not an older version" are checked by Android itself at install time.
 */
object MindUpdateInstaller {
    const val FOLDER = "mind_update"
    private const val APK_MIME = "application/vnd.android.package-archive"

    /** Returns one of the [MindUpdateCode] values. Blocking: call it off the main thread. */
    @Suppress("DEPRECATION")
    fun install(context: Context, path: String?, size: Long?): String {
        val app = context.applicationContext
        val problem = mindUpdateCheckFile(File(app.cacheDir, FOLDER), path, size)
        if (problem != null) return problem
        return try {
            val file = File(path!!).canonicalFile
            val info = app.packageManager.getPackageArchiveInfo(file.path, 0)
            if (!mindUpdatePackageOk(info?.packageName, app.packageName)) {
                return MindUpdateCode.BAD_PACKAGE
            }
            if (!app.packageManager.canRequestPackageInstalls()) {
                val settings = Intent(
                    Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                    Uri.parse("package:${app.packageName}")
                ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                app.startActivity(settings)
                return MindUpdateCode.NEED_PERMISSION
            }
            val uri = FileProvider.getUriForFile(app, "${app.packageName}.mind_update", file)
            val view = Intent(Intent.ACTION_VIEW)
                .setDataAndType(uri, APK_MIME)
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            app.startActivity(view)
            MindUpdateCode.STARTED
        } catch (_: ActivityNotFoundException) {
            MindUpdateCode.NO_HANDLER
        } catch (_: Exception) {
            MindUpdateCode.ERROR
        }
    }
}

/** Channel of the update installer (T16b). Method `install`, arguments `{path: String, size: Int}`, answer a String code. */
object MindUpdateChannel {
    const val CHANNEL = "dev.ustno.mind/update"

    /** Listens on the engine of [messenger]. Safe to call again for the same engine: the handler is replaced. */
    fun attach(messenger: BinaryMessenger, context: Context) {
        val app = context.applicationContext
        MethodChannel(messenger, CHANNEL).setMethodCallHandler { call, result ->
            if (call.method != "install") {
                result.notImplemented()
                return@setMethodCallHandler
            }
            val path = call.argument<String>("path")
            val size = call.argument<Number>("size")?.toLong()
            // Reading the APK manifest of a big file takes time: not on the main thread.
            Thread {
                val code = try {
                    MindUpdateInstaller.install(app, path, size)
                } catch (_: Exception) {
                    MindUpdateCode.ERROR
                }
                Handler(Looper.getMainLooper()).post { result.success(code) }
            }.start()
        }
    }
}

/** Own subclass so the manifest entry does not clash with the providers of plugins (T16b). */
class MindUpdateFileProvider : FileProvider()

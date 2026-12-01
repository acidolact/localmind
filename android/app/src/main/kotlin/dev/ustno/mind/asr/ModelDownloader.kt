package dev.ustno.mind.asr

import android.app.DownloadManager
import android.content.Context
import android.net.Uri
import java.io.File

/** Progress for the UI. Poll it (for example once a second) while the download runs. */
data class DownloadSnapshot(val phase: DownloadPhase, val downloadedBytes: Long, val totalBytes: Long) {
    val percent: Int get() = DownloadLogic.percent(downloadedBytes, totalBytes)
}

enum class StartResult { STARTED, ALREADY_READY, NO_STORAGE }

enum class InstallOutcome { READY, NOT_FINISHED, FAILED, NOT_STARTED }

/**
 * Downloads the missing model files with the system DownloadManager (it survives process death and
 * network loss), then checks size and SHA-256 and moves them into filesDir/mind-asr through
 * [ModelFiles.install]. Only the user's button should call [start]. Nothing is logged.
 *
 * The id of every running download is kept in SharedPreferences, so a new instance continues the same download.
 */
class ModelDownloader(
    context: Context,
    private val files: ModelFiles = ModelFiles(File(context.filesDir, ModelCatalog.DIR_NAME)),
) {
    private val app = context.applicationContext
    private val dm = app.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
    private val prefs = app.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    private class Row(val status: FileStatus, val downloaded: Long)

    /**
     * Enqueues every missing file that is not already downloading. [wifiOnly] applies to new
     * downloads only; to change it for a running download call [cancel] first.
     */
    @Synchronized
    fun start(wifiOnly: Boolean, title: String, description: String): StartResult {
        files.cleanup()
        val need = files.missing()
        val tracked = tracked().toMutableMap()
        if (need.isEmpty()) {
            for (id in tracked.values) dm.remove(id)
            save(emptyMap())
            return StartResult.ALREADY_READY
        }
        val dir = stagingDir() ?: return StartResult.NO_STORAGE
        for (name in tracked.keys.toList()) {
            if (need.none { it.name == name }) tracked.remove(name)?.let { dm.remove(it) }
        }
        for (spec in need) {
            val old = tracked[spec.name]
            if (old != null) {
                val status = peek(old)?.status
                if (status != null && status != FileStatus.FAILED) continue
                dm.remove(old)
            }
            File(dir, spec.name).delete()
            val request = DownloadManager.Request(Uri.parse(spec.url))
                .setTitle(title + " (" + spec.name + ")")
                .setDescription(description)
                .setAllowedNetworkTypes(DownloadLogic.networkTypes(wifiOnly))
                .setAllowedOverRoaming(false)
                .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE)
                .setDestinationInExternalFilesDir(app, null, DownloadLogic.stagingSubPath(spec))
            tracked[spec.name] = dm.enqueue(request)
        }
        save(tracked)
        return StartResult.STARTED
    }

    /** Cheap, safe on the main thread. */
    @Synchronized
    fun poll(): DownloadSnapshot {
        val tracked = tracked()
        if (tracked.isEmpty()) return DownloadSnapshot(DownloadPhase.IDLE, 0L, 0L)
        val statuses = ArrayList<FileStatus>()
        val done = HashMap<String, Long>()
        for ((name, id) in tracked) {
            val row = peek(id)
            statuses.add(row?.status ?: FileStatus.GONE)
            done[name] = row?.downloaded ?: 0L
        }
        val specs = tracked.keys.mapNotNull { ModelCatalog.byName(it) }
        return DownloadSnapshot(
            DownloadLogic.phase(statuses),
            DownloadLogic.totalDownloaded(specs, done),
            specs.sumOf { it.size },
        )
    }

    /**
     * Checks (SHA-256 of 240 MB, so call it on a background thread) and installs every finished
     * file. Failed or corrupt files are deleted and give [InstallOutcome.FAILED]; call [start] again.
     */
    @Synchronized
    fun installFinished(): InstallOutcome {
        val tracked = tracked().toMutableMap()
        if (tracked.isEmpty()) return if (files.isReady()) InstallOutcome.READY else InstallOutcome.NOT_STARTED
        val dir = stagingDir()
        var failed = false
        var pending = false
        for ((name, id) in tracked.toList()) {
            val spec = ModelCatalog.byName(name)
            val status = peek(id)?.status
            if (spec == null) {
                dm.remove(id)
                tracked.remove(name)
            } else if (status == FileStatus.SUCCESSFUL && dir != null) {
                if (files.install(spec, File(dir, name)) != InstallResult.OK) failed = true
                dm.remove(id)
                tracked.remove(name)
            } else if (status == null || status == FileStatus.FAILED) {
                failed = true
                dm.remove(id)
                tracked.remove(name)
                if (dir != null) File(dir, name).delete()
            } else {
                pending = true
            }
        }
        save(tracked)
        return when {
            failed -> InstallOutcome.FAILED
            pending -> InstallOutcome.NOT_FINISHED
            files.isReady() -> InstallOutcome.READY
            else -> InstallOutcome.NOT_STARTED
        }
    }

    /** Stops everything and deletes the partial files. Installed files stay. */
    @Synchronized
    fun cancel() {
        for (id in tracked().values) dm.remove(id)
        save(emptyMap())
        stagingDir()?.listFiles()?.forEach { it.delete() }
    }

    private fun stagingDir(): File? {
        val base = app.getExternalFilesDir(null) ?: return null
        val dir = File(base, DownloadLogic.STAGING_DIR)
        dir.mkdirs()
        return if (dir.isDirectory) dir else null
    }

    private fun peek(id: Long): Row? {
        dm.query(DownloadManager.Query().setFilterById(id))?.use { c ->
            if (!c.moveToFirst()) return null
            val status = c.getInt(c.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS))
            val reason = c.getInt(c.getColumnIndexOrThrow(DownloadManager.COLUMN_REASON))
            val done = c.getLong(c.getColumnIndexOrThrow(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR))
            return Row(DownloadLogic.statusOf(status, reason), done.coerceAtLeast(0L))
        }
        return null
    }

    private fun tracked(): Map<String, Long> {
        val raw = prefs.getStringSet(KEY_IDS, null) ?: return emptyMap()
        return DownloadLogic.decodeIds(raw)
    }

    private fun save(ids: Map<String, Long>) {
        val edit = prefs.edit()
        if (ids.isEmpty()) edit.remove(KEY_IDS) else edit.putStringSet(KEY_IDS, DownloadLogic.encodeIds(ids))
        edit.apply()
    }

    private companion object {
        const val PREFS = "mind_asr_download"
        const val KEY_IDS = "ids"
    }
}

package dev.ustno.mind.asr

import android.app.DownloadManager

/** State of one file in the system DownloadManager, reduced to what Mind needs. */
enum class FileStatus { PENDING, RUNNING, WAITING_NETWORK, SUCCESSFUL, FAILED, GONE }

/** State of the whole model download. */
enum class DownloadPhase { IDLE, RUNNING, WAITING_NETWORK, FAILED, SUCCESS }

/** Pure helpers for [ModelDownloader]: no DownloadManager calls, only its integer constants. */
object DownloadLogic {
    /** Folder inside getExternalFilesDir(null) where DownloadManager writes before the check. */
    const val STAGING_DIR = "mind-asr-dl"

    fun stagingSubPath(spec: ModelFile): String = STAGING_DIR + "/" + spec.name

    /** Network types for Request.setAllowedNetworkTypes. */
    fun networkTypes(wifiOnly: Boolean): Int =
        if (wifiOnly) {
            DownloadManager.Request.NETWORK_WIFI
        } else {
            DownloadManager.Request.NETWORK_WIFI or DownloadManager.Request.NETWORK_MOBILE
        }

    fun statusOf(dmStatus: Int, reason: Int): FileStatus = when (dmStatus) {
        DownloadManager.STATUS_PENDING -> FileStatus.PENDING
        DownloadManager.STATUS_RUNNING -> FileStatus.RUNNING
        DownloadManager.STATUS_PAUSED ->
            if (reason == DownloadManager.PAUSED_WAITING_FOR_NETWORK ||
                reason == DownloadManager.PAUSED_QUEUED_FOR_WIFI
            ) {
                FileStatus.WAITING_NETWORK
            } else {
                FileStatus.RUNNING
            }
        DownloadManager.STATUS_SUCCESSFUL -> FileStatus.SUCCESSFUL
        else -> FileStatus.FAILED
    }

    fun phase(statuses: List<FileStatus>): DownloadPhase = when {
        statuses.isEmpty() -> DownloadPhase.IDLE
        statuses.any { it == FileStatus.FAILED || it == FileStatus.GONE } -> DownloadPhase.FAILED
        statuses.all { it == FileStatus.SUCCESSFUL } -> DownloadPhase.SUCCESS
        statuses.any { it == FileStatus.PENDING || it == FileStatus.RUNNING } -> DownloadPhase.RUNNING
        else -> DownloadPhase.WAITING_NETWORK
    }

    /** Bytes downloaded over [specs]; each file is clamped to its catalog size. */
    fun totalDownloaded(specs: List<ModelFile>, perName: Map<String, Long>): Long =
        specs.sumOf { (perName[it.name] ?: 0L).coerceIn(0L, it.size) }

    fun percent(downloaded: Long, total: Long): Int =
        if (total <= 0L) 0 else (downloaded * 100L / total).coerceIn(0L, 100L).toInt()

    /** File name to DownloadManager id, stored as "name=id" strings. */
    fun encodeIds(ids: Map<String, Long>): Set<String> = ids.map { (name, id) -> "$name=$id" }.toSet()

    fun decodeIds(raw: Set<String>): Map<String, Long> {
        val out = LinkedHashMap<String, Long>()
        for (item in raw) {
            val at = item.lastIndexOf('=')
            if (at <= 0) continue
            val id = item.substring(at + 1).toLongOrNull() ?: continue
            out[item.substring(0, at)] = id
        }
        return out
    }
}

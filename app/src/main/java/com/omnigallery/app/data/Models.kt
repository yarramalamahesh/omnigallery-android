package com.omnigallery.app.data

import android.net.Uri

data class MediaItem(
    val id: Long,
    val uri: Uri,
    val name: String,
    val mimeType: String,
    val isVideo: Boolean,
    val dateTakenMs: Long,
    val dateAddedSec: Long,
    val sizeBytes: Long,
    val width: Int,
    val height: Int,
    val durationMs: Long,
    val bucketId: Long,
    val bucketName: String,
    val relativePath: String,
) {
    val isGif: Boolean get() = mimeType == "image/gif"
    val isScreenshot: Boolean
        get() = bucketName.contains("Screenshot", ignoreCase = true) ||
            relativePath.contains("Screenshot", ignoreCase = true)
    val isDownload: Boolean
        get() = bucketName.contains("Download", ignoreCase = true) ||
            relativePath.contains("Download", ignoreCase = true)
}

data class Album(
    val bucketId: Long,
    val name: String,
    val cover: MediaItem?,
    val count: Int,
)

fun formatBytes(bytes: Long): String {
    if (bytes < 1024) return "$bytes B"
    val kb = bytes / 1024.0
    if (kb < 1024) return "%.1f KB".format(kb)
    val mb = kb / 1024.0
    if (mb < 1024) return "%.1f MB".format(mb)
    return "%.2f GB".format(mb / 1024.0)
}

fun formatDuration(ms: Long): String {
    val totalSec = (ms / 1000).toInt()
    val h = totalSec / 3600
    val m = (totalSec % 3600) / 60
    val s = totalSec % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%d:%02d".format(m, s)
}

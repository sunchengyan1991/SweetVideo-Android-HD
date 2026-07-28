package cn.yebing.sweetvideo.android.model

import androidx.compose.runtime.Immutable
import java.util.Locale

@Immutable
data class VideoItem(
    val uri: String,
    val title: String,
    val durationMs: Long = 0,
    val width: Int = 0,
    val height: Int = 0,
    val sizeBytes: Long = 0,
    val folderId: String = HOME_FOLDER_ID,
    val folder: String = "首页",
    val subtitleUri: String? = null,
    val positionMs: Long = 0,
    val lastPlayedAt: Long = 0,
    val sourceType: VideoSourceType = VideoSourceType.LOCAL,
    val remoteFileId: Long? = null,
    val remotePath: String? = null,
    val thumbnailUrl: String? = null,
    val playbackUri: String? = null
) {
    val progress: Float
        get() = if (durationMs > 0) {
            (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
        } else {
            0f
        }

    val durationText: String
        get() = formatDuration(durationMs)

    val resolutionTag: String?
        get() = when {
            width >= 7680 || height >= 4320 -> "8K Ultra HD"
            width >= 3840 || height >= 2160 -> "4K Ultra HD"
            width >= 2560 || height >= 1440 -> "2K"
            width >= 1920 || height >= 1080 -> "1080P"
            width > 0 && height > 0 -> "${height}P"
            else -> null
        }

    val sizeText: String
        get() = when {
            sizeBytes >= 1024L * 1024L * 1024L ->
                String.format(Locale.getDefault(), "%.1f GB", sizeBytes / 1073741824.0)
            sizeBytes >= 1024L * 1024L ->
                String.format(Locale.getDefault(), "%.0f MB", sizeBytes / 1048576.0)
            sizeBytes > 0 -> "${sizeBytes / 1024} KB"
            else -> "未知大小"
        }
}

enum class VideoSourceType {
    LOCAL,
    BAIDU_NETDISK
}

fun formatDuration(durationMs: Long): String {
    if (durationMs <= 0) return "--:--"
    val totalSeconds = durationMs / 1000
    val hours = totalSeconds / 3600
    val minutes = (totalSeconds % 3600) / 60
    val seconds = totalSeconds % 60
    return if (hours > 0) {
        "%02d:%02d:%02d".format(hours, minutes, seconds)
    } else {
        "%02d:%02d".format(minutes, seconds)
    }
}

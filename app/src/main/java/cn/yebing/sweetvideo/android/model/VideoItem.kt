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
    val remoteAccountId: String? = null,
    val remotePath: String? = null,
    val thumbnailUrl: String? = null,
    val thumbnailSourceUri: String? = null,
    val resolutionHint: String? = null,
    val playbackUri: String? = null,
    val requestHeaders: Map<String, String> = emptyMap(),
    val playbackRequestId: Long = 0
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
        get() = normalizeResolutionTag(resolutionHint)
            ?: resolutionTagFor(width, height)
            ?: if (sourceType != VideoSourceType.LOCAL && !isAudioItem) {
                normalizeResolutionTag(title)
            } else {
                null
            }

    val isAudioItem: Boolean
        get() = sequenceOf(title, remotePath, uri)
            .filterNotNull()
            .map { it.substringBefore('?').substringAfterLast('.', "").lowercase(Locale.ROOT) }
            .any { it in AUDIO_EXTENSIONS }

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

fun normalizeResolutionTag(value: String?): String? {
    val cleanValue = value?.trim()?.takeIf(String::isNotBlank) ?: return null
    RESOLUTION_PAIR_PATTERN.find(cleanValue)?.let { match ->
        val width = match.groupValues[1].toIntOrNull() ?: 0
        val height = match.groupValues[2].toIntOrNull() ?: 0
        resolutionTagFor(width, height)?.let { return it }
    }
    val normalized = cleanValue.uppercase(Locale.ROOT)
    return when {
        "8K" in normalized -> "8K Ultra HD"
        "4K" in normalized || "2160P" in normalized -> "4K Ultra HD"
        "2K" in normalized || "1440P" in normalized -> "2K"
        else -> RESOLUTION_HEIGHT_PATTERN.find(normalized)
            ?.groupValues
            ?.getOrNull(1)
            ?.toIntOrNull()
            ?.takeIf { it in 144..4320 }
            ?.let { height ->
                when {
                    height >= 4320 -> "8K Ultra HD"
                    height >= 2160 -> "4K Ultra HD"
                    height >= 1440 -> "2K"
                    height >= 1080 -> "1080P"
                    else -> "${height}P"
                }
            }
    }
}

fun resolutionTagFor(width: Int, height: Int): String? {
    if (width <= 0 || height <= 0) return null
    val longEdge = maxOf(width, height)
    val shortEdge = minOf(width, height)
    return when {
        longEdge >= 7680 || shortEdge >= 4320 -> "8K Ultra HD"
        longEdge >= 3840 || shortEdge >= 2160 -> "4K Ultra HD"
        longEdge >= 2560 || shortEdge >= 1440 -> "2K"
        longEdge >= 1920 || shortEdge >= 1080 -> "1080P"
        else -> "${shortEdge}P"
    }
}

private val RESOLUTION_PAIR_PATTERN = Regex("""(\d{2,5})\s*[xX×*]\s*(\d{2,5})""")
private val RESOLUTION_HEIGHT_PATTERN = Regex("""(?:^|[^\d])(\d{3,4})\s*P(?:[^\d]|$)""")
private val AUDIO_EXTENSIONS = setOf(
    "mp3", "m4a", "aac", "flac", "wav", "ogg", "oga", "opus",
    "amr", "3ga", "ac3", "ec3"
)

enum class VideoSourceType {
    LOCAL,
    BAIDU_NETDISK,
    ALIYUN_WEBDAV,
    QUARK_TV
}

val VideoSourceType.isWebDav: Boolean
    get() = this == VideoSourceType.ALIYUN_WEBDAV || this == VideoSourceType.QUARK_TV

val VideoSourceType.cloudLabel: String
    get() = when (this) {
        VideoSourceType.BAIDU_NETDISK -> "百度网盘"
        VideoSourceType.ALIYUN_WEBDAV -> "阿里云盘"
        VideoSourceType.QUARK_TV -> "夸克网盘"
        VideoSourceType.LOCAL -> "本地"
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

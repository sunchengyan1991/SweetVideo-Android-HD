package cn.yebing.sweetvideo.android.cloud.baidu

data class BaiduSession(
    val accessToken: String,
    val expiresAt: Long
) {
    val isUsable: Boolean
        get() = accessToken.isNotBlank() && expiresAt > System.currentTimeMillis() + 60_000
}

data class BaiduCloudFile(
    val fsId: Long,
    val path: String,
    val name: String,
    val isDirectory: Boolean,
    val sizeBytes: Long = 0,
    val durationMs: Long = 0,
    val width: Int = 0,
    val height: Int = 0,
    val thumbnailUrl: String? = null,
    val resolutionHint: String? = null
) {
    val stableUri: String
        get() = "baidupan://file/$fsId"

    val isVideo: Boolean
        get() {
            if (isDirectory) return false
            return name.substringAfterLast('.', "").lowercase() in VIDEO_EXTENSIONS
        }

    val isAudio: Boolean
        get() {
            if (isDirectory) return false
            return name.substringAfterLast('.', "").lowercase() in AUDIO_EXTENSIONS
        }

    val isPlayableMedia: Boolean
        get() = isVideo || isAudio

    private companion object {
        val VIDEO_EXTENSIONS = setOf(
            "mp4", "mkv", "webm", "avi", "mov", "m4v", "ts", "m2ts",
            "flv", "wmv", "rmvb", "3gp", "mpg", "mpeg", "vob", "ogv"
        )
        val AUDIO_EXTENSIONS = setOf(
            "mp3", "m4a", "aac", "flac", "wav", "ogg", "oga", "opus",
            "amr", "3ga", "ac3", "ec3"
        )
    }
}

data class BaiduFilePage(
    val files: List<BaiduCloudFile>,
    val hasMore: Boolean
)

data class BaiduVideoMetadata(
    val fsId: Long,
    val durationMs: Long = 0,
    val width: Int = 0,
    val height: Int = 0,
    val thumbnailUrl: String? = null,
    val resolutionHint: String? = null,
    val probeUrl: String? = null
)

data class BaiduImportRequest(
    val files: List<BaiduCloudFile>,
    val directoryRoots: List<String> = emptyList()
)

class BaiduApiException(
    val errno: Int,
    override val message: String
) : Exception(message)

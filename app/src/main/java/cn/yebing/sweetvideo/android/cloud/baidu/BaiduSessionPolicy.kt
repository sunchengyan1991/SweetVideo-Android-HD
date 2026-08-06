package cn.yebing.sweetvideo.android.cloud.baidu

internal fun shouldClearBaiduSession(
    failedAccessToken: String,
    currentAccessToken: String?
): Boolean = failedAccessToken.isNotBlank() && failedAccessToken == currentAccessToken

internal fun isBaiduAuthorizationFailure(errno: Int, httpCode: Int): Boolean =
    errno in setOf(6, 110, 111, -6) || httpCode == 401 || httpCode == 403

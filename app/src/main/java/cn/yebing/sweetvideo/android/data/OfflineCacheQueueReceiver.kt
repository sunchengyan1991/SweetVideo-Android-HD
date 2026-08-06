package cn.yebing.sweetvideo.android.data

import android.app.DownloadManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import cn.yebing.sweetvideo.android.cloud.baidu.BaiduNetdiskClient
import cn.yebing.sweetvideo.android.cloud.baidu.BaiduSessionStore
import cn.yebing.sweetvideo.android.cloud.webdav.WebDavClient
import cn.yebing.sweetvideo.android.cloud.webdav.WebDavSessionStore
import cn.yebing.sweetvideo.android.cloud.aliyun.EmbeddedOpenListManager
import cn.yebing.sweetvideo.android.model.VideoSourceType
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Advances the persistent application queue after a system download completes and repairs it
 * after a device restart. Completed offline files remain available even if Baidu authorization
 * has been cleared; authorization is only needed when a new queued transfer acquires a slot.
 */
class OfflineCacheQueueReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action !in SUPPORTED_ACTIONS) return
        val pendingResult = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                val client = BaiduNetdiskClient(BaiduSessionStore(context.applicationContext))
                val webDavClient = WebDavClient()
                val webDavStore = WebDavSessionStore(context.applicationContext)
                val embeddedOpenList = EmbeddedOpenListManager(context.applicationContext)
                OfflineCacheManager(
                    context = context.applicationContext,
                    resolveDownload = { identity ->
                        when (identity.sourceType) {
                            VideoSourceType.BAIDU_NETDISK -> CloudDownloadLocation(
                                url = client.resolvePlaybackUrl(
                                    requireNotNull(identity.remoteFileId)
                                ),
                                requestHeaders = mapOf(
                                    "User-Agent" to BaiduNetdiskClient.USER_AGENT
                                ),
                                sourceLabel = "百度网盘"
                            )
                            VideoSourceType.ALIYUN_WEBDAV -> {
                                val embedded = identity.remoteAccountId ==
                                    EmbeddedOpenListManager.ACCOUNT_ID
                                val account = if (embedded) {
                                    embeddedOpenList.ensureStarted()
                                } else {
                                    webDavStore.find(identity.remoteAccountId)
                                        ?: error("阿里云盘连接信息已失效")
                                }
                                val path = requireNotNull(identity.remotePath)
                                if (embedded) {
                                    val location = webDavClient.resolveDownloadLocation(
                                        account,
                                        path
                                    )
                                    CloudDownloadLocation(
                                        url = location.url,
                                        requestHeaders = location.requestHeaders +
                                            ("User-Agent" to WebDavClient.USER_AGENT),
                                        sourceLabel = "阿里云盘"
                                    )
                                } else {
                                    CloudDownloadLocation(
                                        url = webDavClient.playbackUrl(account, path),
                                        requestHeaders = account.requestHeaders +
                                            ("User-Agent" to WebDavClient.USER_AGENT),
                                        sourceLabel = "阿里云盘"
                                    )
                                }
                            }
                            VideoSourceType.LOCAL -> error("本地文件无需网盘缓存")
                        }
                    }
                ).reconcileNow()
            } finally {
                pendingResult.finish()
            }
        }
    }

    private companion object {
        val SUPPORTED_ACTIONS = setOf(
            DownloadManager.ACTION_DOWNLOAD_COMPLETE,
            Intent.ACTION_BOOT_COMPLETED
        )
    }
}

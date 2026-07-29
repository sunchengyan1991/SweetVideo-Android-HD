package cn.yebing.sweetvideo.android.data

import android.app.DownloadManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import cn.yebing.sweetvideo.android.cloud.baidu.BaiduNetdiskClient
import cn.yebing.sweetvideo.android.cloud.baidu.BaiduSessionStore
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
                OfflineCacheManager(
                    context = context.applicationContext,
                    resolveDownloadUrl = client::resolvePlaybackUrl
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

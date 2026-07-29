package cn.yebing.sweetvideo.android.data

internal object OfflineCacheQueuePolicy {
    fun <T> selectNext(
        tasks: Collection<T>,
        maxConcurrent: Int,
        activeCount: Int,
        isEligible: (T) -> Boolean,
        createdAt: (T) -> Long
    ): List<T> {
        val slots = (maxConcurrent - activeCount).coerceAtLeast(0)
        if (slots == 0) return emptyList()
        return tasks.asSequence()
            .filter(isEligible)
            .sortedBy(createdAt)
            .take(slots)
            .toList()
    }
}

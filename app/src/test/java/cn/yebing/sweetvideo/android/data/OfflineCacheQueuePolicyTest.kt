package cn.yebing.sweetvideo.android.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class OfflineCacheQueuePolicyTest {
    @Test
    fun eightyTasksNeverExceedConfiguredConcurrencyAndAllDrain() {
        data class Task(val id: Int, val createdAt: Long)

        val queued = (0 until 80).map { Task(it, it.toLong()) }.toMutableList()
        val active = mutableListOf<Task>()
        val completed = mutableListOf<Task>()

        while (queued.isNotEmpty() || active.isNotEmpty()) {
            val next = OfflineCacheQueuePolicy.selectNext(
                tasks = queued,
                maxConcurrent = 3,
                activeCount = active.size,
                isEligible = { true },
                createdAt = Task::createdAt
            )
            queued.removeAll(next.toSet())
            active += next
            assertTrue(active.size <= 3)
            if (active.isNotEmpty()) completed += active.removeAt(0)
        }

        assertEquals(80, completed.size)
        assertEquals((0 until 80).toList(), completed.map(Task::id))
    }

    @Test
    fun occupiedSlotsOnlyDispatchAvailableCapacity() {
        val next = OfflineCacheQueuePolicy.selectNext(
            tasks = (0 until 20).toList(),
            maxConcurrent = 5,
            activeCount = 3,
            isEligible = { it % 2 == 0 },
            createdAt = Int::toLong
        )

        assertEquals(listOf(0, 2), next)
    }

    @Test
    fun zeroAvailableSlotsDispatchNothing() {
        val next = OfflineCacheQueuePolicy.selectNext(
            tasks = (0 until 60).toList(),
            maxConcurrent = 3,
            activeCount = 3,
            isEligible = { true },
            createdAt = Int::toLong
        )

        assertTrue(next.isEmpty())
    }
}

package dev.floxy.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TrafficHistoryTest {
    @Test
    fun usesElapsedTimeAndKeepsMeasurementsInOrder() {
        val history = TrafficHistory()
        assertTrue(history.sample(Traffic(100, 60), 1_000).isEmpty())
        assertEquals(listOf(Traffic(400, 100)), history.sample(Traffic(900, 260), 3_000))
        assertEquals(listOf(Traffic(400, 100), Traffic()), history.sample(Traffic(900, 260), 5_000))
    }

    @Test
    fun resetsAfterMissingOrResetCounters() {
        val history = TrafficHistory()
        history.sample(Traffic(100, 100), 1_000)
        history.sample(Traffic(200, 200), 2_000)
        assertTrue(history.sample(null, 3_000).isEmpty())
        assertTrue(history.sample(Traffic(300, 300), 4_000).isEmpty())
        assertTrue(history.sample(Traffic(20, 20), 5_000).isEmpty())
        assertEquals(listOf(Traffic(10, 20)), history.sample(Traffic(30, 40), 6_000))
    }

    @Test
    fun keepsOnlyTheMostRecentRates() {
        val history = TrafficHistory()
        val count = TRAFFIC_HISTORY_SIZE + 4
        var latest = emptyList<Traffic>()
        for (index in 0..count) {
            val bytes = index.toLong() * (index + 1) / 2
            latest = history.sample(Traffic(bytes, bytes), index * 1_000L)
        }
        assertEquals(TRAFFIC_HISTORY_SIZE, latest.size)
        assertEquals(Traffic(5, 5), latest.first())
        assertEquals(Traffic(count.toLong(), count.toLong()), latest.last())
    }
}

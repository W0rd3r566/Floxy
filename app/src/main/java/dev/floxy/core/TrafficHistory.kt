package dev.floxy.core

internal const val TRAFFIC_HISTORY_SIZE = 24

internal class TrafficHistory {
    private var previous: Traffic? = null
    private var previousTimeMs = 0L
    private var rates: List<Traffic> = emptyList()

    fun sample(traffic: Traffic?, timeMs: Long): List<Traffic> {
        val baseline = previous
        val duration = timeMs - previousTimeMs
        previous = traffic
        previousTimeMs = timeMs
        if (traffic == null || baseline == null || duration <= 0 ||
            traffic.received < baseline.received || traffic.sent < baseline.sent
        ) {
            rates = emptyList()
        } else {
            val perSecond = 1_000.0 / duration
            val rate = Traffic(
                received = ((traffic.received - baseline.received) * perSecond).toLong(),
                sent = ((traffic.sent - baseline.sent) * perSecond).toLong(),
            )
            rates = rates.takeLast(TRAFFIC_HISTORY_SIZE - 1) + rate
        }
        return rates
    }
}

package dev.floxy.core

import java.io.File

internal data class TunnelStart(
    val outbound: String,
    val fileDescriptor: Int,
    val metricsSocket: File,
    val underlyingDns: String,
    val protectSocket: (Int) -> Boolean,
)

internal data class Traffic(val received: Long = 0, val sent: Long = 0)

internal interface TunnelEngine {
    suspend fun start(config: TunnelStart)
    suspend fun stop()
    suspend fun traffic(): Traffic?
}

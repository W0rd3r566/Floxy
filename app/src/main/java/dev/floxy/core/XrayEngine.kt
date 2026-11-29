package dev.floxy.core

import android.net.LocalSocket
import android.net.LocalSocketAddress
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import libXray.DialerController
import libXray.LibXray
import org.json.JSONArray
import org.json.JSONObject

internal class XrayEngine : TunnelEngine {
    private val engineLock = Mutex()
    @Volatile private var protect: ((Int) -> Boolean)? = null
    private var metricsSocket: File? = null
    private var registered = false

    private val controller = DialerController { fd -> protect?.invoke(fd.toInt()) ?: true }

    override suspend fun start(config: TunnelStart) = withContext(Dispatchers.IO) {
        engineLock.withLock {
            check(metricsSocket == null)
            protect = config.protectSocket
            try {
                if (!registered) {
                    LibXray.registerDialerController(controller)
                    registered = true
                }
                config.metricsSocket.delete()
                LibXray.setDNS(controller, config.underlyingDns)
                invoke("runXray", obj("xrayJson" to xrayConfig(config).toString()))
                metricsSocket = config.metricsSocket
            } catch (error: Exception) {
                config.metricsSocket.delete()
                clearDns()
                throw error
            }
        }
    }

    override suspend fun stop(): Unit = withContext(Dispatchers.IO) {
        engineLock.withLock {
            val socket = metricsSocket ?: return@withLock
            try {
                invoke("stopXray")
            } finally {
                clearDns()
                socket.delete()
                metricsSocket = null
            }
        }
    }

    private fun clearDns() {
        protect = null
        LibXray.resetDNS()
    }

    override suspend fun traffic(): Traffic? = withContext(Dispatchers.IO) {
        engineLock.withLock {
            val file = metricsSocket ?: return@withLock null
            runCatching {
                LocalSocket().use { socket ->
                    socket.connect(LocalSocketAddress(file.absolutePath, LocalSocketAddress.Namespace.FILESYSTEM))
                    socket.soTimeout = 1_000
                    socket.outputStream.write(
                        "GET /debug/vars HTTP/1.0\r\nHost: localhost\r\nConnection: close\r\n\r\n"
                            .toByteArray(Charsets.US_ASCII),
                    )
                    val reader = socket.inputStream.bufferedReader()
                    check(reader.readLine().orEmpty().contains(" 200 "))
                    while (reader.readLine()?.isNotEmpty() == true) {
                        // Skip HTTP headers before the JSON body.
                    }
                    trafficFromMetrics(JSONObject(reader.readText()))
                }
            }.getOrNull()
        }
    }

    suspend fun convert(text: String): JSONArray = withContext(Dispatchers.Default) {
        invoke("convertShareLinksToXrayJson", obj("text" to text)).getJSONArray("outbounds")
    }

    suspend fun latency(outbound: String): Long? = withContext(Dispatchers.IO) {
        engineLock.withLock {
            if (metricsSocket != null) throw EngineBusy()
            val configs = JSONArray().put(obj("xrayJson" to xrayConfig(outbound).toString()))
            val result = invoke("pingBatch", obj("configs" to configs, "timeout" to 6, "url" to LATENCY_URL))
                .getJSONArray("results").getJSONObject(0)
            result.optLong("delay").takeIf { result.optBoolean("success") }
        }
    }

    private fun invoke(method: String, payload: JSONObject = JSONObject()): JSONObject {
        val request = obj("apiVersion" to LibXray.LibXrayAPIVersion, "method" to method, "payload" to payload)
        val response = JSONObject(LibXray.invoke(request.toString()))
        if (!response.optBoolean("success")) throw XrayRequestFailed()
        return response.getJSONObject("data")
    }
}

internal class XrayRequestFailed : Exception()
internal class EngineBusy : Exception()

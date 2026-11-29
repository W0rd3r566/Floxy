package dev.floxy.core

import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.InputStream
import org.json.JSONObject

private const val MAX_BODY_BYTES = 256 * 1024
private const val MAX_LINE_BYTES = 8 * 1024

internal fun readMetricsResponse(input: InputStream): Traffic? {
    val source = DataInputStream(input.buffered())
    check(source.readAsciiLine().split(' ', limit = 3).getOrNull(1) == "200")
    val headers = mutableMapOf<String, String>()
    repeat(32) {
        val line = source.readAsciiLine()
        if (line.isEmpty()) {
            val body = if (headers["transfer-encoding"].equals("chunked", ignoreCase = true)) {
                source.readChunks()
            } else {
                source.readBytesBounded(checkNotNull(headers["content-length"]).toInt())
            }
            return trafficFromMetrics(JSONObject(body.toString(Charsets.UTF_8)))
        }
        val colon = line.indexOf(':')
        check(colon > 0)
        headers[line.substring(0, colon).lowercase()] = line.substring(colon + 1).trim()
    }
    error("Too many metrics headers")
}

private fun DataInputStream.readChunks(): ByteArray {
    val body = ByteArrayOutputStream()
    while (true) {
        val size = readAsciiLine().substringBefore(';').trim().toInt(16)
        if (size == 0) return body.toByteArray()
        check(size in 1..(MAX_BODY_BYTES - body.size()))
        body.write(readBytesBounded(size))
        check(readAsciiLine().isEmpty())
    }
}

private fun DataInputStream.readBytesBounded(size: Int): ByteArray {
    check(size in 0..MAX_BODY_BYTES)
    return ByteArray(size).also { readFully(it) }
}

private fun DataInputStream.readAsciiLine(): String = buildString {
    repeat(MAX_LINE_BYTES) {
        val byte = readUnsignedByte()
        if (byte == '\r'.code) {
            check(readUnsignedByte() == '\n'.code)
            return@buildString
        }
        append(byte.toChar())
    }
    error("Metrics header exceeds the size limit")
}

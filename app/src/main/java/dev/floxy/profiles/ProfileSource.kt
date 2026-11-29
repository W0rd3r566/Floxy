package dev.floxy.profiles

import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import org.json.JSONArray
import org.json.JSONObject

internal const val MAX_PROFILE_SOURCE_BYTES = 2 * 1024 * 1024
internal const val MAX_IMPORTED_PROFILES = 500

internal fun InputStream.readProfileText(): String {
    val output = ByteArrayOutputStream()
    val buffer = ByteArray(16 * 1024)
    var count = read(buffer)
    while (count != -1) {
        if (output.size() + count > MAX_PROFILE_SOURCE_BYTES) throw IOException()
        output.write(buffer, 0, count)
        count = read(buffer)
    }
    return output.toString(Charsets.UTF_8.name())
}

internal fun cleanProfileText(source: String): String = source.trim().trimStart('\uFEFF').trimStart()

internal fun unwrapProfileInput(input: String): String {
    val source = cleanProfileText(input)
    val prefix = "happ://add/"
    val payload = if (source.startsWith(prefix, ignoreCase = true)) {
        val value = source.substring(prefix.length)
        if ("://" in value) value else {
            runCatching { decodeUrlPart(value) }
                .getOrElse { throw UnsupportedProfile() }
        }
    } else {
        source
    }
    if (payload.startsWith("happ://crypt", ignoreCase = true)) throw EncryptedHappLink()
    return payload
}

internal class EncryptedHappLink : Exception()

private val schemeAliases = mapOf(
    "socks5" to "socks",
    "shadowsocks" to "ss",
)

internal fun normalizeProfileSource(input: String): String {
    val text = cleanProfileText(input)
    val source = if (text.startsWith("[") || text.startsWith("{") || "://" in text) {
        text
    } else {
        val decoded = decodeBase64Text(text)?.let(::cleanProfileText)
        decoded?.takeIf { it.startsWith("[") || it.startsWith("{") || "://" in it } ?: text
    }
    if (source.startsWith("[")) {
        val document = JSONArray(source)
        val outbounds = JSONArray()
        for (index in 0 until minOf(document.length(), MAX_IMPORTED_PROFILES)) {
            val entry = document.optJSONObject(index) ?: continue
            val nodes = entry.optJSONArray("outbounds")
            if (nodes == null) {
                if (entry.has("protocol")) outbounds.put(entry)
            } else {
                for (position in 0 until minOf(nodes.length(), MAX_IMPORTED_PROFILES - outbounds.length())) {
                    nodes.optJSONObject(position)?.let { outbounds.put(it) }
                }
            }
            if (outbounds.length() >= MAX_IMPORTED_PROFILES) break
        }
        return JSONObject().put("outbounds", outbounds).toString()
    }

    if (source.startsWith("{")) return source
    return source.lineSequence().joinToString("\n") { line ->
        val value = line.trim()
        val scheme = value.substringBefore("://", "").lowercase()
        val canonical = schemeAliases[scheme] ?: scheme
        when (canonical) {
            "socks" -> normalizeSocksLink(canonical + value.substring(scheme.length))
            "vmess" -> normalizeVmessLink(canonical + value.substring(scheme.length))
            "vless", "ss", "trojan", "hysteria2", "hy2" -> canonical + value.substring(scheme.length)
            else -> value
        }
    }
}

package dev.floxy.profiles

import java.net.URI
import java.net.URLDecoder
import java.net.URLEncoder
import kotlin.io.encoding.Base64
import org.json.JSONObject

internal fun decodeBase64Text(value: String): String? = runCatching {
    val normalized = value.filterNot(Char::isWhitespace).replace('-', '+').replace('_', '/')
    Base64.withPadding(Base64.PaddingOption.PRESENT_OPTIONAL).decode(normalized).toString(Charsets.UTF_8)
}.getOrNull()

internal fun decodeUrlPart(value: String): String =
    URLDecoder.decode(value.replace("+", "%2B"), Charsets.UTF_8.name())

internal fun normalizeSocksLink(link: String): String = runCatching {
    val userInfo = URI(link).rawUserInfo ?: return link
    val separator = userInfo.indexOf(':')
    if (separator < 0) return link
    val username = decodeUrlPart(userInfo.substring(0, separator))
    val password = decodeUrlPart(userInfo.substring(separator + 1))
    if (':' in username) return link
    val credentials = Base64.UrlSafe.withPadding(Base64.PaddingOption.ABSENT)
        .encode("$username:$password".toByteArray(Charsets.UTF_8))
    "socks://$credentials@" + link.substringAfter("://").substring(userInfo.length + 1)
}.getOrDefault(link)

internal fun normalizeVmessLink(link: String): String = runCatching {
    val encoded = link.substringAfter("://")
    if ('@' in encoded) return link
    val profile = JSONObject(decodeBase64Text(encoded) ?: return link)
    if (profile.optString("aid").ifBlank { "0" }.toIntOrNull() != 0) return link

    val server = profile.getString("add")
    val port = profile.getString("port").toInt()
    if (port !in 1..65_535) return link
    val id = profile.getString("id")
    val network = profile.optString("net").ifBlank { "tcp" }
    val header = profile.optString("type")
    val path = profile.optString("path")
    val settings = linkedMapOf(
        "type" to network,
        "encryption" to profile.optString("scy").ifBlank { "auto" },
        "security" to profile.optString("tls").ifBlank { "none" },
        "headerType" to header,
        "host" to profile.optString("host"),
        "sni" to profile.optString("sni"),
        "fp" to profile.optString("fp"),
        "alpn" to profile.optString("alpn"),
    )
    if (network == "grpc") {
        settings["serviceName"] = path
        settings["mode"] = header
    } else {
        settings["path"] = path
    }
    val query = settings.entries.filter { it.value.isNotBlank() }.joinToString("&") { (name, value) ->
        "$name=${URLEncoder.encode(value, Charsets.UTF_8.name())}"
    }
    val uri = URI("vmess", id, server, port, null, null, profile.optString("ps").ifBlank { "VMess" })
    "vmess://${uri.rawAuthority}?$query#${uri.toASCIIString().substringAfter('#')}"
}.getOrDefault(link)

package dev.floxy.updates

import dev.floxy.BuildConfig
import java.io.IOException
import java.net.URI
import javax.net.ssl.HttpsURLConnection
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject

internal sealed interface ReleaseCheck {
    data object Idle : ReleaseCheck
    data object Checking : ReleaseCheck
    data object Current : ReleaseCheck
    data object NoRelease : ReleaseCheck
    data object Error : ReleaseCheck
    data class Available(val tag: String, val url: String) : ReleaseCheck
}

internal suspend fun latestRelease(abis: List<String>): ReleaseCheck = withContext(Dispatchers.IO) {
    val connection = URI("https://api.github.com/repos/W0rd3r566/Floxy/releases/latest")
        .toURL().openConnection() as HttpsURLConnection
    connection.instanceFollowRedirects = false
    connection.connectTimeout = 8_000
    connection.readTimeout = 8_000
    connection.setRequestProperty("Accept", "application/vnd.github+json")
    connection.setRequestProperty("User-Agent", "Floxy/${BuildConfig.VERSION_NAME}")
    try {
        when (connection.responseCode) {
            404 -> ReleaseCheck.NoRelease
            200 -> {
                val buffer = ByteArray(512 * 1024)
                val size = connection.inputStream.use { input ->
                    var bytes = 0
                    var read = input.read(buffer, bytes, buffer.size - bytes)
                    while (read > 0) {
                        bytes += read
                        if (bytes == buffer.size) throw IOException("Release metadata too large")
                        read = input.read(buffer, bytes, buffer.size - bytes)
                    }
                    bytes
                }
                evaluateRelease(JSONObject(String(buffer, 0, size, Charsets.UTF_8)), BuildConfig.VERSION_NAME, abis)
            }
            else -> ReleaseCheck.Error
        }
    } finally {
        connection.disconnect()
    }
}

internal fun evaluateRelease(release: JSONObject, current: String, abis: List<String>): ReleaseCheck {
    val tag = release.optString("tag_name")
    if (!tag.startsWith("v") || release.optBoolean("draft") || release.optBoolean("prerelease")) {
        return ReleaseCheck.NoRelease
    }
    val candidate = Version.parse(tag.removePrefix("v")) ?: return ReleaseCheck.Error
    val installed = Version.parse(current) ?: return ReleaseCheck.Error
    if (candidate <= installed) return ReleaseCheck.Current

    val assets = release.optJSONArray("assets") ?: return ReleaseCheck.Error
    val published = (0 until assets.length()).mapNotNull { assets.optJSONObject(it)?.optString("name") }.toSet()
    if ("update.json" !in published) return ReleaseCheck.NoRelease
    val abi = abis.firstOrNull { "Floxy-$tag-$it.apk" in published } ?: return ReleaseCheck.Error
    val url = "https://github.com/W0rd3r566/Floxy/releases/download/$tag/Floxy-$tag-$abi.apk"
    return ReleaseCheck.Available(tag, url)
}

private data class Version(val major: Int, val minor: Int, val patch: Int) : Comparable<Version> {
    override fun compareTo(other: Version): Int = compareValuesBy(this, other, Version::major, Version::minor, Version::patch)

    companion object {
        private val pattern = Regex("""(0|[1-9]\d*)\.(0|[1-9]\d*)\.(0|[1-9]\d*)""")
        fun parse(value: String): Version? {
            val components = pattern.matchEntire(value)?.groupValues ?: return null
            val major = components[1].toIntOrNull() ?: return null
            val minor = components[2].toIntOrNull() ?: return null
            val patch = components[3].toIntOrNull() ?: return null
            return Version(major, minor, patch)
        }
    }
}

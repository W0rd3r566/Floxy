package dev.floxy.profiles

import dev.floxy.core.XrayEngine
import dev.floxy.core.XrayRequestFailed
import dev.floxy.data.Profile
import dev.floxy.data.ProfileStore
import dev.floxy.data.SecretStore
import dev.floxy.data.Subscription
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.net.Proxy
import java.net.URI
import java.security.MessageDigest
import java.util.concurrent.TimeUnit
import javax.net.ssl.HttpsURLConnection
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

internal class ProfileRepository(
    private val store: ProfileStore,
    private val secrets: SecretStore,
    private val xray: XrayEngine,
) {
    val profiles = store.observeProfiles()
    val subscriptions = store.observeSubscriptions()
    private val subscriptionLock = Mutex()

    suspend fun import(input: String): List<Profile> = withContext(Dispatchers.IO) {
        val source = input.trim()
        if (source.isEmpty() || source.toByteArray().size > MAX_SOURCE_BYTES) throw UnsupportedProfile()
        if (source.startsWith("https://", ignoreCase = true) && source.none(Char::isWhitespace)) {
            subscriptionLock.withLock {
                val url = subscriptionUri(source)
                val id = fingerprint(url.toASCIIString())
                val profiles = parse(download(url), id)
                store.saveSubscription(
                    Subscription(id, url.host, secrets.seal(url.toASCIIString()), System.currentTimeMillis()),
                    profiles,
                )
                profiles
            }
        } else {
            parse(source, null).also { store.saveProfiles(it) }
        }
    }

    suspend fun refresh(id: String) = withContext(Dispatchers.IO) {
        subscriptionLock.withLock {
            store.subscription(id)?.let { refreshLocked(it) }
        }
    }

    suspend fun refreshStale(): Boolean = withContext(Dispatchers.IO) {
        var shouldRetry = false
        for (entry in store.staleSubscriptions(System.currentTimeMillis() - REFRESH_INTERVAL)) {
            try {
                subscriptionLock.withLock {
                    val current = store.subscription(entry.id) ?: return@withLock
                    if (System.currentTimeMillis() - current.updatedAt >= REFRESH_INTERVAL) refreshLocked(current)
                }
            } catch (_: IOException) {
                shouldRetry = true
            } catch (_: UnsupportedProfile) {
                // Preserve the last valid list. The next scheduled refresh can pick up a fixed feed.
            }
        }
        shouldRetry
    }

    private suspend fun refreshLocked(subscription: Subscription) {
        val uri = subscriptionUri(secrets.open(subscription.encryptedUrl))
        val profiles = parse(download(uri), subscription.id)
        store.refreshSubscription(subscription.id, System.currentTimeMillis(), profiles)
    }

    suspend fun profile(id: String): Profile? = store.profile(id)
    suspend fun outbound(profile: Profile): String = withContext(Dispatchers.IO) {
        secrets.open(profile.encryptedOutbound)
    }
    suspend fun forget(id: String) = store.removeProfile(id)
    suspend fun forgetSubscription(id: String) = store.removeSubscription(id)

    private suspend fun parse(source: String, subscriptionId: String?): List<Profile> {
        val outbounds = try {
            xray.convert(source)
        } catch (_: XrayRequestFailed) {
            throw UnsupportedProfile()
        }
        val profiles = buildList {
            for (position in 0 until minOf(outbounds.length(), MAX_PROFILES)) {
                val outbound = outbounds.getJSONObject(position)
                val protocol = outbound.optString("protocol")
                if (protocol !in PROTOCOLS) continue
                val tag = outbound.remove("tag") as? String
                if (outbound.optJSONObject("streamSettings")?.optJSONObject("sockopt")
                        ?.optString("dialerProxy").orEmpty().isNotEmpty()
                ) continue
                val id = fingerprint("${subscriptionId.orEmpty()}\n${canonical(outbound)}")
                add(Profile(
                    id = id,
                    name = tag?.filterNot(Char::isISOControl)?.trim()?.take(100)
                        ?.takeIf { it.isNotBlank() && "://" !in it } ?: protocolLabel(protocol),
                    protocol = protocol,
                    encryptedOutbound = secrets.seal(outbound.toString()),
                    subscriptionId = subscriptionId,
                    position = position,
                ))
            }
        }.distinctBy(Profile::id)
        if (profiles.isEmpty()) throw UnsupportedProfile()
        return profiles
    }

    private fun download(start: URI): String {
        var url = start
        repeat(6) {
            val connection = url.toURL().openConnection(Proxy.NO_PROXY) as HttpsURLConnection
            connection.instanceFollowRedirects = false
            connection.connectTimeout = 10_000
            connection.readTimeout = 15_000
            connection.setRequestProperty("Accept", "text/plain, application/json, */*")
            connection.setRequestProperty("User-Agent", "Floxy/0.1.0 (Android)")
            try {
                val code = connection.responseCode
                if (code in REDIRECT_CODES) {
                    val location = connection.getHeaderField("Location") ?: throw IOException()
                    url = subscriptionUri(url.resolve(location).toASCIIString())
                } else {
                    if (code !in 200..299 || connection.contentLengthLong > MAX_SOURCE_BYTES) throw IOException()
                    return connection.inputStream.use { input ->
                        val output = ByteArrayOutputStream()
                        val buffer = ByteArray(16 * 1024)
                        var count = input.read(buffer)
                        while (count >= 0) {
                            if (output.size() + count > MAX_SOURCE_BYTES) throw IOException()
                            output.write(buffer, 0, count)
                            count = input.read(buffer)
                        }
                        output.toString(Charsets.UTF_8.name())
                    }
                }
            } finally {
                connection.disconnect()
            }
        }
        throw IOException()
    }

    private fun subscriptionUri(value: String): URI {
        val uri = runCatching { URI(value) }.getOrElse { throw UnsupportedProfile() }
        if (!uri.scheme.equals("https", true) || uri.host.isNullOrBlank() ||
            uri.rawUserInfo != null || uri.rawFragment != null
        ) throw UnsupportedProfile()
        return uri
    }

    private companion object {
        const val MAX_SOURCE_BYTES = 2 * 1024 * 1024
        const val MAX_PROFILES = 500
        val REFRESH_INTERVAL = TimeUnit.HOURS.toMillis(6)
        val PROTOCOLS = setOf("vless", "vmess", "trojan", "shadowsocks", "socks", "hysteria")
        val REDIRECT_CODES = setOf(301, 302, 303, 307, 308)

        fun fingerprint(value: String): String = MessageDigest.getInstance("SHA-256")
            .digest(value.toByteArray()).joinToString("") { "%02x".format(it) }

        fun canonical(value: Any): String = when (value) {
            is JSONObject -> value.keys().asSequence().sorted().joinToString(",", "{", "}") {
                JSONObject.quote(it) + ":" + canonical(value.get(it))
            }
            is JSONArray -> (0 until value.length()).joinToString(",", "[", "]") {
                canonical(value.get(it))
            }
            is String -> JSONObject.quote(value)
            else -> value.toString()
        }
    }
}

internal fun protocolLabel(protocol: String): String = when (protocol) {
    "vless" -> "VLESS"
    "vmess" -> "VMess"
    "trojan" -> "Trojan"
    "shadowsocks" -> "Shadowsocks"
    "socks" -> "SOCKS"
    "hysteria" -> "Hysteria 2"
    else -> protocol
}

internal class UnsupportedProfile : Exception()

package dev.floxy.profiles

import java.util.Base64
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class ProfileSourceTest {
    @Test
    fun stripsBomAndNormalizesCommonAliasesWithoutChangingCredentials() {
        val source = " \uFEFF\n SOCKS5://user:p%40ss@localhost:1080#Name\n shadowsocks://opaque@localhost:8388 "
        val lines = normalizeProfileSource(source).lines()
        val credentials = lines.first().substringAfter("socks://").substringBefore('@')
        assertEquals("user:p@ss", decodeBase64Text(credentials))
        assertEquals("@localhost:1080#Name", lines.first().substring(lines.first().indexOf('@')))
        assertEquals("ss://opaque@localhost:8388", lines.last())
    }

    @Test
    fun unwrapsClearHappLinksAndIdentifiesEncryptedOnes() {
        val url = "https://example.test/sub?id=one%2Btwo+three"
        assertEquals(url, unwrapProfileInput("happ://add/$url"))
        assertEquals(
            "https://example.test/sub?id=one+two",
            unwrapProfileInput("happ://add/https%3A%2F%2Fexample.test%2Fsub%3Fid%3Done%2Btwo"),
        )
        assertThrows(EncryptedHappLink::class.java) { unwrapProfileInput("happ://crypt3/opaque") }
    }

    @Test
    fun convertsLegacyVmessInsideBase64Subscriptions() {
        val config = """{"ps":"Old node","add":"example.test","port":"443","id":"3c49675a-9bd0-4f09-8884-67bdde23af35","aid":"0","net":"ws","path":"/long path","tls":"tls"}"""
        val profile = "vmess://" + Base64.getEncoder().encodeToString(config.toByteArray())
        val subscription = Base64.getEncoder().encodeToString(profile.toByteArray())
        assertEquals(
            "vmess://3c49675a-9bd0-4f09-8884-67bdde23af35@example.test:443?type=ws&encryption=auto&security=tls&path=%2Flong+path#Old%20node",
            normalizeProfileSource(subscription),
        )
    }

    @Test
    fun flattensXrayConfigListsAndKeepsOnlyOutbounds() {
        val normalized = JSONObject(normalizeProfileSource("""
            [
                {"outbounds":[{"protocol":"vless"},{"protocol":"trojan"}],"inbounds":[{}]},
                {"protocol":"socks"},
                {"routing": {}}
            ]
        """.trimIndent()))
        val outbounds = normalized.getJSONArray("outbounds")
        assertEquals(3, outbounds.length())
        assertEquals("trojan", outbounds.getJSONObject(1).getString("protocol"))
        assertEquals(1, normalized.length())
    }
}

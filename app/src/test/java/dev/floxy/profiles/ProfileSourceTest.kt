package dev.floxy.profiles

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class ProfileSourceTest {
    @Test
    fun stripsBomAndNormalizesCommonAliasesWithoutChangingCredentials() {
        val source = " \uFEFF\n SOCKS5://user:p%40ss@localhost:1080#Name\n shadowsocks://opaque@localhost:8388 "
        assertEquals(
            "socks://user:p%40ss@localhost:1080#Name\nss://opaque@localhost:8388",
            normalizeProfileSource(source),
        )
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

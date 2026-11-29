package dev.floxy.core

import java.io.File
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test

class XrayConfigTest {
    @Test
    fun vpnRoutesToServerAndOnlyPrivateSocketRoutesToMetrics() {
        val outbound = """
            {"tag":"subscription-name","protocol":"vless",
             "settings":{"address":"203.0.113.10","port":443,"id":"test-id"}}
        """.trimIndent()
        val config = xrayConfig(TunnelStart(outbound, 42, File("/private/stats.sock"), "1.1.1.1:53") { true })

        assertEquals("42", config.getJSONObject("env").getString("xray.tun.fd"))
        assertEquals("vless", config.getJSONArray("outbounds").getJSONObject(0).getString("protocol"))
        assertEquals(1, config.getJSONArray("outbounds").length())
        assertEquals("tun", config.getJSONArray("inbounds").getJSONObject(0).getString("protocol"))
        val privateInbound = config.getJSONArray("inbounds").getJSONObject(1)
        assertEquals("/private/stats.sock", privateInbound.getString("listen"))
        assertFalse(config.getJSONObject("metrics").has("listen"))
        val rule = config.getJSONObject("routing").getJSONArray("rules").getJSONObject(0)
        assertEquals(privateInbound.getString("tag"), rule.getJSONArray("inboundTag").getString(0))
        assertEquals(config.getJSONObject("metrics").getString("tag"), rule.getString("outboundTag"))
        assertEquals("none", config.getJSONObject("log").getString("loglevel"))
    }

    @Test
    fun statisticsReadNumericTunCountersWithoutMixingInMetricsTraffic() {
        val metrics = JSONObject("""
            {"stats":{"inbound":{
                "floxy-tun":{"downlink":6000000000,"uplink":19},
                "floxy-metrics-in":{"downlink":44,"uplink":33}
            }}}
        """.trimIndent())
        assertEquals(Traffic(received = 6_000_000_000, sent = 19), trafficFromMetrics(metrics))
        assertNull(trafficFromMetrics(JSONObject()))
    }
}

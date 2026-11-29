package dev.floxy.core

import org.json.JSONArray
import org.json.JSONObject

internal const val VPN_MTU = 1500
internal const val VPN_DNS = "1.1.1.1"
internal const val LATENCY_URL = "https://cp.cloudflare.com/generate_204"
private const val VPN_TAG = "floxy-tun"
private const val METRICS_INBOUND = "floxy-metrics-in"
private const val METRICS_OUTBOUND = "floxy-metrics"
private const val SERVER_TAG = "floxy-server"

internal fun xrayConfig(outbound: String): JSONObject = obj(
    "log" to obj("access" to "none", "error" to "none", "loglevel" to "none", "dnsLog" to false),
    "outbounds" to JSONArray().put(JSONObject(outbound).put("tag", SERVER_TAG)),
)

internal fun xrayConfig(config: TunnelStart): JSONObject = xrayConfig(config.outbound)
    .put("env", obj("xray.tun.fd" to config.fileDescriptor.toString()))
    .put("inbounds", JSONArray()
        .put(obj(
            "tag" to VPN_TAG,
            "protocol" to "tun",
            "settings" to obj("name" to "floxy", "MTU" to VPN_MTU),
        ))
        .put(obj(
            "tag" to METRICS_INBOUND,
            "listen" to config.metricsSocket.absolutePath,
            "protocol" to "dokodemo-door",
            "settings" to obj("address" to "127.0.0.1", "port" to 80, "network" to "tcp"),
        )))
    .put("metrics", obj("tag" to METRICS_OUTBOUND))
    .put("stats", JSONObject())
    .put("policy", obj("system" to obj(
        "statsInboundUplink" to true,
        "statsInboundDownlink" to true,
    )))
    .put("routing", obj("rules" to JSONArray().put(obj(
        "type" to "field",
        "inboundTag" to JSONArray().put(METRICS_INBOUND),
        "outboundTag" to METRICS_OUTBOUND,
    ))))

internal fun trafficFromMetrics(data: JSONObject): Traffic? = data.optJSONObject("stats")
    ?.optJSONObject("inbound")?.optJSONObject(VPN_TAG)
    ?.let { Traffic(received = it.getLong("downlink"), sent = it.getLong("uplink")) }

internal fun obj(vararg entries: Pair<String, Any>): JSONObject = JSONObject().apply {
    for ((key, value) in entries) put(key, value)
}

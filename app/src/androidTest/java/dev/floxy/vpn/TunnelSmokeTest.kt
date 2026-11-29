package dev.floxy.vpn

import android.content.Intent
import android.net.VpnService
import android.os.ParcelFileDescriptor
import android.util.Base64
import android.view.accessibility.AccessibilityNodeInfo
import androidx.test.platform.app.InstrumentationRegistry
import dev.floxy.FloxyApp
import dev.floxy.MainActivity
import dev.floxy.data.Accent
import dev.floxy.data.AppearancePreset
import java.io.IOException
import java.net.InetSocketAddress
import java.net.Socket
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TunnelSmokeTest {
    @Test
    fun opensTheImportSheetFromTheDashboard() = runBlocking {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val app = instrumentation.targetContext.applicationContext
        val activity = instrumentation.startActivitySync(
            Intent(app, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        )
        try {
            awaitText("Скорость")
            clickText("Импорт профиля")
            awaitText("Импортировать")
        } finally {
            instrumentation.runOnMainSync { activity.finish() }
        }
    }

    @Test
    fun opensAppearanceSettingsAndSavesAStyle() = runBlocking {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val app = instrumentation.targetContext.applicationContext as FloxyApp
        val activity = instrumentation.startActivitySync(
            Intent(app, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        )
        try {
            clickText("Настройки")
            clickText("Оформление")
            clickText("Океан")
            val saved = withTimeoutOrNull(10_000) {
                app.preferences.values.first { it.accent == Accent.BLUE }
            }
            assertEquals(AppearancePreset.OCEAN.button, saved?.connectShape)
        } finally {
            app.preferences.appearance(AppearancePreset.FLOXY)
            instrumentation.runOnMainSync { activity.finish() }
        }
    }

    @Test
    fun importsTheSixSupportedProtocolFamilies() = runBlocking {
        val app = InstrumentationRegistry.getInstrumentation().targetContext.applicationContext as FloxyApp
        val vmess = Base64.encodeToString(
            """{"v":"2","ps":"Fixture","add":"192.0.2.10","port":"443","id":"3c49675a-9bd0-4f09-8884-67bdde23af35","aid":"0","net":"tcp"}"""
                .toByteArray(),
            Base64.NO_WRAP,
        )
        val profiles = app.profiles.import(listOf(
            "vless://3c49675a-9bd0-4f09-8884-67bdde23af35@192.0.2.10:443?encryption=none&security=tls&sni=example.test",
            "vmess://$vmess",
            "trojan://fixture@192.0.2.10:443?security=tls&sni=example.test",
            "ss://YWVzLTI1Ni1nY206Zml4dHVyZQ@192.0.2.10:8388",
            "socks5://fixture:password@192.0.2.10:1080",
            "hy2://fixture@192.0.2.10:443?sni=example.test",
        ).joinToString("\n"))
        try {
            assertEquals(
                setOf("vless", "vmess", "trojan", "shadowsocks", "socks", "hysteria"),
                profiles.map { it.protocol }.toSet(),
            )
        } finally {
            profiles.forEach { app.profiles.forget(it.id) }
        }
    }

    @Test
    fun vlessTransportsHttpAndReportsTraffic() = runBlocking {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val app = instrumentation.targetContext.applicationContext as FloxyApp
        val activity = instrumentation.startActivitySync(
            Intent(app, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        )
        val permission = instrumentation.uiAutomation.executeShellCommand(
            "appops set ${app.packageName} ACTIVATE_VPN allow",
        )
        ParcelFileDescriptor.AutoCloseInputStream(permission).use { it.readBytes() }
        assertNull("Android VPN authorization", VpnService.prepare(activity))

        val profile = app.profiles.import(
            "vless://3c49675a-9bd0-4f09-8884-67bdde23af35@10.0.2.2:18888?encryption=none#Floxy%20CI",
        ).single()
        try {
            assertNull("The test IP is unreachable without the tunnel", request())
            FloxyVpnService.requestConnect(activity, profile.id)
            val started = withTimeout(25_000) {
                FloxyVpnService.status.first { it is VpnStatus.Connected || it is VpnStatus.Failed }
            }
            assertTrue("VPN must open. State: $started", started is VpnStatus.Connected)
            val response = request()
            assertNotNull("The server must respond through VLESS", response)
            assertTrue(response.orEmpty().startsWith("HTTP/1.0 200"))
            assertTrue(response.orEmpty().contains("Floxy VLESS test passed"))
            val counted = withTimeoutOrNull(12_000) {
                FloxyVpnService.status.first {
                    it is VpnStatus.Connected && it.rates.isNotEmpty() && it.traffic?.let { traffic ->
                        traffic.received > 0 && traffic.sent > 0
                    } == true
                }
            }
            assertNotNull("Tunnel counters must report both directions and produce a rate", counted)
            awaitText("Подключено")
            FloxyVpnService.requestDisconnect(activity)
            val stopped = withTimeoutOrNull(12_000) { FloxyVpnService.status.first { it == VpnStatus.Idle } }
            assertNotNull("VPN must stop after disconnect", stopped)
            assertNull("The test IP is unreachable after disconnect", request())
        } finally {
            if (FloxyVpnService.status.value != VpnStatus.Idle) {
                FloxyVpnService.requestDisconnect(activity)
            }
            app.profiles.forget(profile.id)
            instrumentation.runOnMainSync { activity.finish() }
        }
    }

    private suspend fun request(): String? = withContext(Dispatchers.IO) {
        try {
            Socket().use { socket ->
                socket.connect(InetSocketAddress("198.51.100.77", 28888), 3_500)
                socket.soTimeout = 3_500
                socket.getOutputStream().write(
                    "GET /floxy HTTP/1.0\r\nHost: test.invalid\r\n\r\n".toByteArray(Charsets.US_ASCII),
                )
                socket.getInputStream().bufferedReader().readText()
            }
        } catch (_: IOException) {
            null
        }
    }

    private suspend fun clickText(label: String) = awaitText(label, click = true)

    private suspend fun awaitText(label: String, click: Boolean = false) {
        val automation = InstrumentationRegistry.getInstrumentation().uiAutomation
        val clicked = withTimeoutOrNull(10_000) {
            var done = false
            while (!done) {
                var node = findText(automation.rootInActiveWindow, label)
                if (click) {
                    while (node != null && !node.isClickable) node = node.parent
                    done = node?.performAction(AccessibilityNodeInfo.ACTION_CLICK) == true
                } else {
                    done = node != null
                }
                if (!done) delay(100)
            }
            true
        }
        assertTrue("Could not find or activate $label", clicked == true)
    }

    private fun findText(node: AccessibilityNodeInfo?, label: String): AccessibilityNodeInfo? {
        if (node == null) return null
        if (node.text?.lineSequence()?.any { it == label } == true || node.contentDescription?.toString() == label) return node
        for (index in 0 until node.childCount) {
            val result = findText(node.getChild(index), label)
            if (result != null) return result
        }
        return null
    }
}

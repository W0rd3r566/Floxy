package dev.floxy.vpn

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.VpnService
import android.os.Build
import android.os.ParcelFileDescriptor
import android.os.SystemClock
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import dev.floxy.FloxyApp
import dev.floxy.MainActivity
import dev.floxy.R
import dev.floxy.core.Traffic
import dev.floxy.core.TrafficHistory
import dev.floxy.core.TunnelEngine
import dev.floxy.core.TunnelStart
import dev.floxy.core.VPN_DNS
import dev.floxy.core.VPN_MTU
import dev.floxy.data.AppRouting
import dev.floxy.data.FloxyPreferences
import java.io.File
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal sealed interface VpnStatus {
    data object Idle : VpnStatus
    data class Connecting(val profileId: String) : VpnStatus
    data class Connected(
        val profileId: String,
        val name: String,
        val traffic: Traffic?,
        val rates: List<Traffic> = emptyList(),
    ) : VpnStatus
    data object Disconnecting : VpnStatus
    data class Failed(val reason: String) : VpnStatus
}

class FloxyVpnService : VpnService() {
    private val app get() = application as FloxyApp
    private val engine: TunnelEngine get() = app.engine
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var session: Job? = null
    private var destroyed = false
    private val notifications get() = getSystemService(NotificationManager::class.java)

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when {
            intent?.action == DISCONNECT -> disconnect()
            intent?.action == CONNECT && session?.isCompleted != false -> {
                val id = intent.getStringExtra(PROFILE_ID)
                if (id == null) stopSelf() else connect(id)
            }
            session?.isActive != true -> stopSelf()
        }
        return START_NOT_STICKY
    }

    private fun connect(id: String) {
        updateStatus(VpnStatus.Connecting(id))
        try {
            if (Build.VERSION.SDK_INT >= 26) {
                notifications.createNotificationChannel(
                    NotificationChannel(CHANNEL, "VPN-подключение", NotificationManager.IMPORTANCE_LOW),
                )
            }
            val notice = notification("Подключение…")
            if (Build.VERSION.SDK_INT >= 34) {
                startForeground(NOTIFICATION, notice, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
            } else {
                startForeground(NOTIFICATION, notice)
            }
        } catch (_: Exception) {
            updateStatus(VpnStatus.Failed("Android не разрешил запустить VPN"))
            stopSelf()
            return
        }

        session = scope.launch {
            var descriptor: ParcelFileDescriptor? = null
            var reason: String? = null
            try {
                val profile = app.profiles.profile(id) ?: throw VpnFailure("Профиль удалён")
                val outbound = app.profiles.outbound(profile)
                val prefs = app.preferences.values.first()
                val underlyingDns = underlyingDns()
                descriptor = builder(prefs).establish() ?: throw VpnFailure("Разрешение на VPN отозвано")

                engine.start(TunnelStart(
                    outbound = outbound,
                    fileDescriptor = descriptor.fd,
                    metricsSocket = File(cacheDir, "vpn-metrics.sock"),
                    underlyingDns = underlyingDns,
                    protectSocket = { protect(it) },
                ))
                updateStatus(VpnStatus.Connected(id, profile.name, null))
                notifications.notify(NOTIFICATION, notification("VPN подключён"))

                val history = TrafficHistory()
                while (true) {
                    val traffic = engine.traffic()
                    val rates = history.sample(traffic, SystemClock.elapsedRealtime())
                    updateStatus(VpnStatus.Connected(id, profile.name, traffic, rates))
                    delay(2_000)
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: VpnFailure) {
                reason = error.message
            } catch (_: Exception) {
                reason = "Не удалось открыть туннель. Проверь профиль и попробуй ещё раз."
            } finally {
                withContext(NonCancellable) {
                    try {
                        if (descriptor != null) engine.stop()
                    } catch (_: Exception) {
                        reason = "Ядро сообщило об ошибке при остановке"
                    } finally {
                        runCatching { descriptor?.close() }
                        if (!destroyed) stopForeground(STOP_FOREGROUND_REMOVE)
                        updateStatus(reason?.let(VpnStatus::Failed) ?: VpnStatus.Idle)
                        if (!destroyed) stopSelf()
                    }
                }
            }
        }
    }

    private fun builder(prefs: FloxyPreferences): Builder {
        val launchIntent = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE,
        )
        val builder = Builder()
            .setSession("Floxy")
            .setConfigureIntent(launchIntent)
            .setMtu(VPN_MTU)
            .addAddress("10.18.0.1", 30)
            .addAddress("fd00:18::1", 126)
            .addDnsServer(VPN_DNS)
            .addRoute("0.0.0.0", 0)
            .addRoute("::", 0)
        if (Build.VERSION.SDK_INT >= 29) builder.setMetered(false)

        var included = 0
        for (name in prefs.packages) {
            try {
                when (prefs.routing) {
                    AppRouting.INCLUDE -> {
                        builder.addAllowedApplication(name)
                        included++
                    }
                    AppRouting.EXCLUDE -> builder.addDisallowedApplication(name)
                    AppRouting.ALL -> break
                }
            } catch (_: PackageManager.NameNotFoundException) {
                // The app may have been uninstalled after saving the selection.
            }
        }
        if (prefs.routing == AppRouting.INCLUDE && included == 0) {
            throw VpnFailure("Выбери хотя бы одно установленное приложение для VPN")
        }
        return builder
    }

    private fun underlyingDns(): String {
        val cm = getSystemService(ConnectivityManager::class.java)
        val active = cm.activeNetwork
        val servers = if (cm.getNetworkCapabilities(active)?.hasCapability(
                NetworkCapabilities.NET_CAPABILITY_NOT_VPN,
            ) == true
        ) cm.getLinkProperties(active)?.dnsServers.orEmpty() else emptyList()
        val address = servers.firstOrNull()?.hostAddress ?: VPN_DNS
        return if (':' in address) "[$address]:53" else "$address:53"
    }

    private fun disconnect() {
        val running = session
        if (running?.isActive == true) {
            updateStatus(VpnStatus.Disconnecting)
            running.cancel()
        } else if (running == null || running.isCompleted) {
            stopSelf()
        }
    }

    override fun onRevoke() {
        scope.launch { disconnect() }
    }

    override fun onDestroy() {
        destroyed = true
        scope.cancel()
        super.onDestroy()
    }

    private fun notification(message: String): Notification {
        val open = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE,
        )
        val stop = PendingIntent.getService(
            this, 1, Intent(this, FloxyVpnService::class.java).setAction(DISCONNECT),
            PendingIntent.FLAG_IMMUTABLE,
        )
        return NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle("Floxy")
            .setContentText(message)
            .setContentIntent(open)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .addAction(R.drawable.ic_notification, "Отключить", stop)
            .build()
    }

    companion object {
        private const val CONNECT = "dev.floxy.CONNECT"
        private const val DISCONNECT = "dev.floxy.DISCONNECT"
        private const val PROFILE_ID = "profile"
        private const val CHANNEL = "vpn"
        private const val NOTIFICATION = 1
        private val mutableStatus = MutableStateFlow<VpnStatus>(VpnStatus.Idle)
        internal val status = mutableStatus.asStateFlow()

        private fun updateStatus(state: VpnStatus) { mutableStatus.value = state }

        internal fun requestConnect(context: Context, profileId: String) {
            ContextCompat.startForegroundService(
                context,
                Intent(context, FloxyVpnService::class.java).setAction(CONNECT)
                    .putExtra(PROFILE_ID, profileId),
            )
        }

        internal fun requestDisconnect(context: Context) {
            context.startService(Intent(context, FloxyVpnService::class.java).setAction(DISCONNECT))
        }
    }
}

private class VpnFailure(message: String) : Exception(message)

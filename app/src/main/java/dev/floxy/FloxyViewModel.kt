package dev.floxy

import android.app.Application
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import dev.floxy.core.EngineBusy
import dev.floxy.data.FloxyPreferences
import dev.floxy.data.PreferencesStore
import dev.floxy.data.Profile
import dev.floxy.data.Subscription
import dev.floxy.profiles.EncryptedHappLink
import dev.floxy.profiles.UnsupportedProfile
import dev.floxy.profiles.readProfileText
import dev.floxy.profiles.readQr
import dev.floxy.updates.ReleaseCheck
import dev.floxy.updates.latestRelease
import dev.floxy.vpn.FloxyVpnService
import java.io.IOException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal data class InstalledApp(val name: String, val packageName: String)
internal sealed interface Latency {
    data object Measuring : Latency
    data object Failed : Latency
    data class Measured(val milliseconds: Long) : Latency
}

internal class FloxyViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application as FloxyApp
    private val repo = app.profiles
    private val preferences = app.preferences
    val prefs = preferences.values.stateIn(viewModelScope, SharingStarted.Eagerly, FloxyPreferences())
    val profiles = repo.profiles.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    val subscriptions = repo.subscriptions.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    val vpn = FloxyVpnService.status

    private val _working = MutableStateFlow(false)
    val working = _working.asStateFlow()
    private val _importError = MutableStateFlow<String?>(null)
    val importError = _importError.asStateFlow()

    fun clearImportError() { _importError.value = null }
    private val _latency = MutableStateFlow<Map<String, Latency>>(emptyMap())
    val latency = _latency.asStateFlow()
    private val _apps = MutableStateFlow<List<InstalledApp>?>(null)
    val installedApps = _apps.asStateFlow()
    private val _messages = Channel<String>(Channel.BUFFERED)
    val messages = _messages.receiveAsFlow()

    private val _release = MutableStateFlow<ReleaseCheck>(ReleaseCheck.Idle)
    val release = _release.asStateFlow()

    fun checkForUpdate() {
        if (_release.value == ReleaseCheck.Checking) return
        _release.value = ReleaseCheck.Checking
        viewModelScope.launch {
            _release.value = try {
                latestRelease(Build.SUPPORTED_ABIS.toList())
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                ReleaseCheck.Error
            }
        }
    }

    fun message(value: String) { _messages.trySend(value) }

    fun importLink(value: String, finished: () -> Unit) = importProfile(finished) { value }

    fun importFile(uri: Uri, finished: () -> Unit) = importProfile(finished) {
        withContext(Dispatchers.IO) {
            app.contentResolver.openInputStream(uri)?.use { it.readProfileText() } ?: throw IOException()
        }
    }

    fun importQr(uri: Uri, finished: () -> Unit, cleanup: () -> Unit = {}) {
        if (_working.value) {
            cleanup()
            return
        }
        importProfile(finished) {
            try {
                withContext(Dispatchers.IO) { readQr(app.contentResolver, uri) }
            } finally {
                cleanup()
            }
        }
    }

    private fun importProfile(finished: () -> Unit, source: suspend () -> String) {
        clearImportError()
        work(onError = { _importError.value = it }) {
            val imported = repo.import(source())
            preferences.select(imported.first().id)
            message("Импортировано профилей: ${imported.size}")
            finished()
        }
    }

    fun refresh(subscription: Subscription) = work {
        repo.refresh(subscription.id)
        message("Подписка обновлена")
    }

    fun forget(profile: Profile) = work {
        repo.forget(profile.id)
        _latency.value = _latency.value - profile.id
    }

    fun forget(subscription: Subscription) = work { repo.forgetSubscription(subscription.id) }

    fun measure(profile: Profile) {
        if (_latency.value.values.any { it == Latency.Measuring }) return
        _latency.value = _latency.value + (profile.id to Latency.Measuring)
        viewModelScope.launch {
            var value: Latency = Latency.Failed
            try {
                val delay = app.engine.latency(repo.outbound(profile))
                if (delay != null) value = Latency.Measured(delay)
            } catch (error: CancellationException) {
                throw error
            } catch (_: EngineBusy) {
                message("Отключи VPN перед замером задержки")
            } catch (_: Exception) {
                message("Не удалось измерить задержку")
            } finally {
                _latency.value = _latency.value + (profile.id to value)
            }
        }
    }

    fun change(action: suspend PreferencesStore.() -> Unit) {
        viewModelScope.launch {
            try {
                preferences.action()
            } catch (_: IOException) {
                message("Не удалось сохранить настройку")
            }
        }
    }

    fun loadApps() {
        viewModelScope.launch {
            _apps.value = withContext(Dispatchers.IO) {
                val query = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
                app.packageManager.queryIntentActivities(query, PackageManager.MATCH_ALL)
                    .asSequence()
                    .filter { it.activityInfo.packageName != app.packageName }
                    .map { InstalledApp(it.loadLabel(app.packageManager).toString(), it.activityInfo.packageName) }
                    .distinctBy(InstalledApp::packageName)
                    .sortedBy { it.name.lowercase() }
                    .toList()
            }
        }
    }

    private fun work(onError: (String) -> Unit = ::message, block: suspend () -> Unit) {
        if (_working.value) return
        _working.value = true
        viewModelScope.launch {
            try {
                block()
            } catch (error: CancellationException) {
                throw error
            } catch (_: UnreadableQr) {
                onError("На изображении не найден читаемый QR-код")
            } catch (_: EncryptedHappLink) {
                onError("Это зашифрованная ссылка Happ. Импортируй обычную HTTPS-подписку или ссылку на сервер.")
            } catch (_: UnsupportedProfile) {
                onError("Не найдено поддерживаемых профилей. Проверь формат ссылки или подписки.")
            } catch (_: IOException) {
                onError("Не удалось получить данные. Проверь сеть и повтори.")
            } catch (_: Exception) {
                onError("Не удалось выполнить действие")
            } finally {
                _working.value = false
            }
        }
    }
}

internal class UnreadableQr : Exception()

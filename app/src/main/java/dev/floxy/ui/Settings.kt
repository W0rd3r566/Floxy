package dev.floxy.ui

import android.content.ActivityNotFoundException
import android.content.Intent
import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.floxy.BuildConfig
import dev.floxy.FloxyViewModel
import dev.floxy.InstalledApp
import dev.floxy.data.Accent
import dev.floxy.data.AppRouting
import dev.floxy.data.ConnectShape
import dev.floxy.data.Corners
import dev.floxy.data.FloxyPreferences
import dev.floxy.data.ThemeMode
import dev.floxy.updates.ReleaseCheck
import dev.floxy.vpn.VpnStatus

@Composable
internal fun Settings(prefs: FloxyPreferences, vpn: VpnStatus, apps: List<InstalledApp>?, model: FloxyViewModel) {
    var query by rememberSaveable { mutableStateOf("") }
    var editAccent by rememberSaveable { mutableStateOf(false) }
    val routingApps = prefs.routing != AppRouting.ALL
    LaunchedEffect(routingApps) { if (routingApps) model.loadApps() }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(20.dp, 10.dp, 20.dp, 20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item { ScreenTitle("Настройки") }
        item {
            SettingsSection("Оформление") {
                Choices("Тема", prefs.theme,
                    listOf(
                        ThemeMode.SYSTEM to "Системная", ThemeMode.LIGHT to "Светлая",
                        ThemeMode.DARK to "Тёмная", ThemeMode.AMOLED to "AMOLED",
                    ),
                ) { value -> model.change { theme(value) } }
                Text("Акцент", style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    val accents = listOf(
                        Accent.DYNAMIC to "Обои", Accent.VIOLET to "Фиолетовый", Accent.BLUE to "Синий",
                        Accent.TEAL to "Бирюзовый", Accent.ROSE to "Розовый", Accent.AMBER to "Янтарный",
                    )
                    for ((option, label) in accents) {
                        if (option == Accent.DYNAMIC && Build.VERSION.SDK_INT < 31) continue
                        FilterChip(
                            selected = prefs.accent == option,
                            onClick = { model.change { accent(option) } },
                            label = { Text(label) },
                            leadingIcon = if (option == Accent.DYNAMIC) null else {
                                { Box(Modifier.size(14.dp).background(option.swatch(), CircleShape)) }
                            },
                        )
                    }
                    FilterChip(
                        selected = prefs.accent == Accent.CUSTOM,
                        onClick = { editAccent = true },
                        label = { Text("Свой цвет") },
                        leadingIcon = {
                            Box(Modifier.size(14.dp).background(accentColor(prefs.customAccent), CircleShape))
                        },
                    )
                }
                Choices("Скругление", prefs.corners,
                    listOf(Corners.SHARP to "Малое", Corners.SOFT to "Среднее", Corners.ROUND to "Большое"),
                ) { value -> model.change { corners(value) } }
                Choices("Кнопка VPN", prefs.connectShape,
                    listOf(ConnectShape.CIRCLE to "Круг", ConnectShape.SQUIRCLE to "Квадрат", ConnectShape.PILL to "Пилюля"),
                ) { value -> model.change { connectShape(value) } }
            }
        }
        item {
            SettingsSection("Главный экран") {
                Toggle("Выбранный сервер", prefs.showServer) { value -> model.change { showServer(value) } }
                Toggle("Трафик за сеанс", prefs.showTraffic) { value -> model.change { showTraffic(value) } }
                if (prefs.showServer && prefs.showTraffic) {
                    Toggle("Трафик выше сервера", prefs.trafficFirst) { value -> model.change { trafficFirst(value) } }
                }
                Toggle("Компактный экран", prefs.compactHome) { value -> model.change { compactHome(value) } }
            }
        }
        item {
            SettingsSection("Подписки") {
                Toggle("Автообновление", prefs.automaticRefresh) { value -> model.change { automaticRefresh(value) } }
                Text(
                    "Android проверяет подписки примерно каждые 6 часов при наличии сети.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        item { UpdateSettings(model) }
        item {
            SettingsSection("Раздельное туннелирование") {
                Choices("Приложения через VPN", prefs.routing, listOf(
                    AppRouting.ALL to "Все",
                    AppRouting.EXCLUDE to "Кроме выбранных",
                    AppRouting.INCLUDE to "Только выбранные",
                )) { value -> model.change { routing(value) } }
                if (vpn is VpnStatus.Connected || vpn is VpnStatus.Connecting) {
                    Text("Изменения вступят в силу при следующем подключении.", style = MaterialTheme.typography.bodySmall)
                }
                if (routingApps) {
                    Text("Выбрано: ${prefs.packages.size}", style = MaterialTheme.typography.bodySmall)
                    OutlinedTextField(
                        query, { query = it }, modifier = Modifier.fillMaxWidth(),
                        label = { Text("Поиск приложения") }, singleLine = true,
                    )
                }
            }
        }
        if (routingApps && apps == null) item {
            Box(Modifier.fillMaxWidth().padding(10.dp), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(Modifier.size(24.dp))
            }
        }
        if (routingApps && apps != null) {
            val results = apps.filter { it.name.contains(query, true) || it.packageName.contains(query, true) }
            if (results.isEmpty()) item {
                Text("Приложения не найдены", style = MaterialTheme.typography.bodyMedium)
            }
            items(results, key = InstalledApp::packageName) { installed ->
                val toggle = { model.change { togglePackage(installed.packageName) } }
                Surface(
                    onClick = toggle, modifier = Modifier.fillMaxWidth(),
                    color = MaterialTheme.colorScheme.surfaceContainerLow, shape = MaterialTheme.shapes.medium,
                ) {
                    Row(
                        Modifier.padding(horizontal = 14.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(installed.name, style = MaterialTheme.typography.titleMedium,
                                maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(installed.packageName, style = MaterialTheme.typography.bodySmall,
                                maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        Checkbox(installed.packageName in prefs.packages, onCheckedChange = null)
                    }
                }
            }
        }
    }
    if (editAccent) {
        CustomAccentDialog(prefs.customAccent, dismiss = { editAccent = false }) { value ->
            model.change { customAccent(value) }
            editAccent = false
        }
    }
}

private val hexColor = Regex("[0-9A-Fa-f]{6}")

@Composable
private fun CustomAccentDialog(initial: Int, dismiss: () -> Unit, save: (Int) -> Unit) {
    var input by rememberSaveable { mutableStateOf(initial.toString(16).padStart(6, '0').uppercase()) }
    val value = input.trim().removePrefix("#").takeIf(hexColor::matches)?.toIntOrNull(16)
    AlertDialog(
        onDismissRequest = dismiss,
        title = { Text("Свой акцент") },
        text = {
            OutlinedTextField(
                value = input,
                onValueChange = { if (it.length <= 7) input = it },
                label = { Text("HEX-цвет") },
                placeholder = { Text("#673DE1") },
                singleLine = true,
                isError = input.isNotEmpty() && value == null,
                leadingIcon = {
                    Box(Modifier.size(22.dp).background(accentColor(value ?: initial), CircleShape))
                },
            )
        },
        confirmButton = { TextButton(onClick = { value?.let(save) }, enabled = value != null) { Text("Применить") } },
        dismissButton = { TextButton(onClick = dismiss) { Text("Отмена") } },
    )
}

@Composable
private fun UpdateSettings(model: FloxyViewModel) {
    val update by model.release.collectAsStateWithLifecycle()
    val context = LocalContext.current

    SettingsSection("Обновления") {
        Text("Floxy ${BuildConfig.VERSION_NAME}", style = MaterialTheme.typography.bodyMedium)
        when (val state = update) {
            ReleaseCheck.Idle -> Unit
            ReleaseCheck.Checking -> Text("Проверяем GitHub…")
            ReleaseCheck.Current -> Text("Установлена актуальная версия.")
            ReleaseCheck.NoRelease -> Text("Подписанных релизов пока нет.")
            ReleaseCheck.Error -> Text("Не удалось проверить обновления.")
            is ReleaseCheck.Available -> {
                Text("Доступна версия ${state.tag.removePrefix("v")}.")
                FilledTonalButton(onClick = {
                    try {
                        context.startActivity(Intent(Intent.ACTION_VIEW, state.url.toUri()))
                    } catch (_: ActivityNotFoundException) {
                        model.message("Для открытия ссылки нужен браузер")
                    }
                }) { Text("Скачать APK") }
            }
        }
        if (update !is ReleaseCheck.Available) {
            FilledTonalButton(onClick = model::checkForUpdate, enabled = update != ReleaseCheck.Checking) {
                Text("Проверить обновления")
            }
        }
    }
}

@Composable
private fun SettingsSection(title: String, content: @Composable () -> Unit) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(title, style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(bottom = 5.dp))
            content()
        }
    }
}

@Composable
private fun <T> Choices(title: String, selected: T, options: List<Pair<T, String>>, action: (T) -> Unit) {
    Text(title, style = MaterialTheme.typography.labelLarge)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        for ((option, label) in options) {
            FilterChip(selected == option, { action(option) }, label = { Text(label) })
        }
    }
}

@Composable
private fun Toggle(title: String, enabled: Boolean, action: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(title, Modifier.weight(1f).padding(end = 10.dp), style = MaterialTheme.typography.bodyLarge)
        Switch(enabled, action)
    }
}

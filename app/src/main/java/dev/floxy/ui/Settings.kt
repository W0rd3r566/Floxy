package dev.floxy.ui

import android.content.ActivityNotFoundException
import android.content.Intent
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
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.floxy.BuildConfig
import dev.floxy.FloxyViewModel
import dev.floxy.InstalledApp
import dev.floxy.data.Accent
import dev.floxy.data.AppRouting
import dev.floxy.data.FloxyPreferences
import dev.floxy.data.ThemeMode
import dev.floxy.updates.ReleaseCheck

internal enum class SettingsPage {
    APPEARANCE, HOME, ROUTING, SUBSCRIPTIONS, UPDATES;

    val title get() = when (this) {
        APPEARANCE -> "Оформление"
        HOME -> "Главный экран"
        ROUTING -> "Раздельное туннелирование"
        SUBSCRIPTIONS -> "Подписки"
        UPDATES -> "Обновления"
    }

    val icon get() = when (this) {
        APPEARANCE -> Icon.PALETTE
        HOME -> Icon.SETTINGS
        ROUTING -> Icon.ROUTE
        SUBSCRIPTIONS -> Icon.SERVERS
        UPDATES -> Icon.REFRESH
    }
}

@Composable
internal fun Settings(
    current: SettingsPage?,
    prefs: FloxyPreferences,
    vpnActive: Boolean,
    apps: List<InstalledApp>?,
    model: FloxyViewModel,
    open: (SettingsPage) -> Unit,
) {
    key(current) {
        when (current) {
            SettingsPage.ROUTING -> RoutingSettings(prefs, vpnActive, apps, model)
            else -> LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(16.dp, 4.dp, 16.dp, 20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                if (current == null) {
                    val groups = listOf(
                        listOf(SettingsPage.APPEARANCE, SettingsPage.HOME),
                        listOf(SettingsPage.ROUTING, SettingsPage.SUBSCRIPTIONS),
                        listOf(SettingsPage.UPDATES),
                    )
                    for (group in groups) item(group.first().name) {
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            for ((index, destination) in group.withIndex()) {
                                val summary = when (destination) {
                                    SettingsPage.APPEARANCE -> "${prefs.theme.displayName()} · ${prefs.accent.displayName()}"
                                    SettingsPage.HOME -> if (prefs.compactHome) "Компактный макет" else "Блоки и плотность"
                                    SettingsPage.ROUTING -> prefs.routing.displayName()
                                    SettingsPage.SUBSCRIPTIONS ->
                                        if (prefs.automaticRefresh) "Автообновление включено" else "Обновление вручную"
                                    SettingsPage.UPDATES -> "Floxy ${BuildConfig.VERSION_NAME}"
                                }
                                SettingsDestination(destination, summary, index, group.size) { open(destination) }
                            }
                        }
                    }
                } else {
                    when (current) {
                        SettingsPage.APPEARANCE -> item { AppearanceSettings(prefs, model) }
                        SettingsPage.HOME -> item { HomeSettings(prefs, model) }
                        SettingsPage.SUBSCRIPTIONS -> item {
                            SettingsSection("Обновление списка серверов") {
                                Toggle("Автообновление", prefs.automaticRefresh) { value ->
                                    model.change { automaticRefresh(value) }
                                }
                                Text(
                                    "Android проверяет подписки примерно каждые 6 часов при наличии сети.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                        SettingsPage.UPDATES -> item { UpdateSettings(model) }
                        SettingsPage.ROUTING -> Unit
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingsDestination(page: SettingsPage, summary: String, index: Int, count: Int, open: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    SegmentedListItem(
        onClick = open,
        shapes = ListItemDefaults.segmentedShapes(index, count),
        supportingContent = { Text(summary) },
        leadingContent = {
            Surface(shape = CircleShape, color = colors.secondaryContainer, contentColor = colors.onSecondaryContainer) {
                Box(Modifier.size(42.dp), contentAlignment = Alignment.Center) { Glyph(page.icon, 21.dp) }
            }
        },
        trailingContent = { Glyph(Icon.RIGHT, 18.dp) },
    ) { Text(page.title) }
}

@Composable
private fun HomeSettings(prefs: FloxyPreferences, model: FloxyViewModel) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        SettingsSection("Плотность") {
            Toggle("Компактный экран", prefs.compactHome) { value -> model.change { compactHome(value) } }
        }
        SettingsSection("Блоки главного экрана") {
            for ((index, panel) in prefs.homePanels.withIndex()) {
                Surface(
                    modifier = Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                ) {
                    Column(Modifier.padding(horizontal = 12.dp, vertical = 4.dp)) {
                        Toggle(panel.title, prefs.shows(panel)) { value -> model.change { show(panel, value) } }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("Порядок блока", style = MaterialTheme.typography.labelMedium, modifier = Modifier.weight(1f))
                            IconButton(
                                onClick = { model.change { move(panel, -1) } },
                                enabled = index > 0,
                                modifier = Modifier.semantics { contentDescription = "${panel.title} выше" },
                            ) { Glyph(Icon.UP, 20.dp) }
                            IconButton(
                                onClick = { model.change { move(panel, 1) } },
                                enabled = index < prefs.homePanels.lastIndex,
                                modifier = Modifier.semantics { contentDescription = "${panel.title} ниже" },
                            ) { Glyph(Icon.DOWN, 20.dp) }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun RoutingSettings(
    prefs: FloxyPreferences, vpnActive: Boolean, apps: List<InstalledApp>?, model: FloxyViewModel,
) {
    var query by rememberSaveable { mutableStateOf("") }
    var onlySelected by rememberSaveable { mutableStateOf(false) }
    val routingApps = prefs.routing != AppRouting.ALL
    LaunchedEffect(routingApps) { if (routingApps) model.loadApps() }
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp, 4.dp, 16.dp, 20.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item {
            SettingsSection("Приложения через VPN") {
                Choices("Режим", prefs.routing, AppRouting.entries.map { it to it.displayName() }) { value ->
                    model.change { routing(value) }
                }
                if (vpnActive) {
                    Text("Изменения вступят в силу при следующем подключении.", style = MaterialTheme.typography.bodySmall)
                }
                if (routingApps) {
                    OutlinedTextField(
                        query, { query = it }, modifier = Modifier.fillMaxWidth(),
                        label = { Text("Поиск приложения") }, singleLine = true,
                    )
                    Toggle("Только отмеченные · ${prefs.packages.size}", onlySelected) { onlySelected = it }
                }
            }
        }
        if (routingApps && apps == null) item {
            Box(Modifier.fillMaxWidth().padding(10.dp), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(Modifier.size(24.dp))
            }
        }
        if (routingApps && apps != null) {
            val results = apps.filter {
                (!onlySelected || it.packageName in prefs.packages) &&
                    (it.name.contains(query, true) || it.packageName.contains(query, true))
            }
            if (results.isEmpty()) item {
                Text("Приложения не найдены", style = MaterialTheme.typography.bodyMedium)
            }
            items(results, key = InstalledApp::packageName) { installed ->
                Surface(
                    onClick = { model.change { togglePackage(installed.packageName) } },
                    modifier = Modifier.fillMaxWidth(),
                    color = MaterialTheme.colorScheme.surfaceContainerLow, shape = MaterialTheme.shapes.medium,
                ) {
                    Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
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
}

internal fun ThemeMode.displayName() = when (this) {
    ThemeMode.SYSTEM -> "Системная"
    ThemeMode.LIGHT -> "Светлая"
    ThemeMode.DARK -> "Тёмная"
    ThemeMode.AMOLED -> "AMOLED"
}

internal fun Accent.displayName() = when (this) {
    Accent.DYNAMIC -> "Цвета обоев"
    Accent.VIOLET -> "Фиолетовый"
    Accent.BLUE -> "Синий"
    Accent.TEAL -> "Бирюзовый"
    Accent.ROSE -> "Розовый"
    Accent.AMBER -> "Янтарный"
    Accent.CUSTOM -> "Свой цвет"
}

private fun AppRouting.displayName() = when (this) {
    AppRouting.ALL -> "Все приложения"
    AppRouting.EXCLUDE -> "Кроме отмеченных"
    AppRouting.INCLUDE -> "Только отмеченные"
}

@Composable
private fun UpdateSettings(model: FloxyViewModel) {
    val update by model.release.collectAsStateWithLifecycle()
    val context = LocalContext.current

    SettingsSection("Floxy ${BuildConfig.VERSION_NAME}") {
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
internal fun SettingsSection(title: String, content: @Composable () -> Unit) {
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
internal fun <T> Choices(title: String, selected: T?, options: List<Pair<T, String>>, action: (T) -> Unit) {
    Text(title, style = MaterialTheme.typography.labelLarge)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        for ((option, label) in options) {
            FilterChip(selected == option, { action(option) }, label = { Text(label) })
        }
    }
}

@Composable
internal fun Toggle(title: String, enabled: Boolean, action: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().toggleable(enabled, role = Role.Switch, onValueChange = action),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(title, Modifier.weight(1f).padding(end = 10.dp), style = MaterialTheme.typography.bodyLarge)
        Switch(enabled, onCheckedChange = null)
    }
}

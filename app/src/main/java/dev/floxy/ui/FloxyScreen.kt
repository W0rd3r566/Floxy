package dev.floxy.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ShortNavigationBar
import androidx.compose.material3.ShortNavigationBarItem
import androidx.compose.material3.ShortNavigationBarItemDefaults
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.floxy.FloxyViewModel
import dev.floxy.Latency
import dev.floxy.R
import dev.floxy.vpn.VpnStatus

private enum class Page {
    HOME, SERVERS, SETTINGS;

    val label get() = when (this) {
        HOME -> "Обзор"
        SERVERS -> "Серверы"
        SETTINGS -> "Настройки"
    }

    val icon get() = when (this) {
        HOME -> Icon.DASHBOARD
        SERVERS -> Icon.SERVERS
        SETTINGS -> Icon.SETTINGS
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun FloxyScreen(
    model: FloxyViewModel,
    connect: (String) -> Unit,
    disconnect: () -> Unit,
    chooseQr: (() -> Unit) -> Unit,
    takeQr: (() -> Unit) -> Unit,
    chooseProfile: (() -> Unit) -> Unit,
) {
    val prefs by model.prefs.collectAsStateWithLifecycle()
    val profiles by model.profiles.collectAsStateWithLifecycle()
    val subscriptions by model.subscriptions.collectAsStateWithLifecycle()
    val vpn by model.vpn.collectAsStateWithLifecycle()
    val working by model.working.collectAsStateWithLifecycle()
    val importError by model.importError.collectAsStateWithLifecycle()
    val latency by model.latency.collectAsStateWithLifecycle()
    val apps by model.installedApps.collectAsStateWithLifecycle()
    val selected = profiles.firstOrNull { it.id == prefs.selectedProfile } ?: profiles.firstOrNull()
    val canMeasure = vpn == VpnStatus.Idle || vpn is VpnStatus.Failed
    var page by rememberSaveable { mutableStateOf(Page.HOME) }
    var settingsPage by rememberSaveable { mutableStateOf<SettingsPage?>(null) }
    var importing by rememberSaveable { mutableStateOf(false) }
    val stateHolder = rememberSaveableStateHolder()
    val snack = remember { SnackbarHostState() }
    val settingsDetail = settingsPage.takeIf { page == Page.SETTINGS }
    val pinned = remember(profiles, prefs.pinnedProfiles) { profiles.filter { it.id in prefs.pinnedProfiles } }

    BackHandler(page != Page.HOME && !importing) {
        if (settingsDetail != null) settingsPage = null else page = Page.HOME
    }
    LaunchedEffect(model) { model.messages.collect { snack.showSnackbar(it) } }
    FloxyTheme(prefs) {
        Scaffold(
            snackbarHost = { SnackbarHost(snack) },
            topBar = {
                TopAppBar(
                    title = {
                        if (page == Page.HOME) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Image(
                                    painterResource(R.drawable.floxy_logo), null,
                                    Modifier.size(30.dp).clip(MaterialTheme.shapes.small),
                                )
                                Text("Floxy")
                            }
                        } else {
                            Text(settingsDetail?.title ?: page.label, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        }
                    },
                    navigationIcon = {
                        if (settingsDetail != null) {
                            IconButton(
                                onClick = { settingsPage = null },
                                modifier = Modifier.semantics { contentDescription = "Назад" },
                            ) { Glyph(Icon.LEFT) }
                        }
                    },
                    actions = {
                        if (page != Page.SETTINGS) {
                            FilledTonalIconButton(
                                onClick = { importing = true },
                                enabled = !working,
                                modifier = Modifier.padding(end = 12.dp)
                                    .semantics { contentDescription = "Импорт профиля" },
                            ) { Glyph(Icon.PLUS, 21.dp) }
                        }
                    },
                )
            },
            bottomBar = {
                Box(
                    Modifier.fillMaxWidth().windowInsetsPadding(WindowInsets.navigationBars)
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    ShortNavigationBar(
                        modifier = Modifier.widthIn(max = 520.dp).fillMaxWidth().clip(CircleShape),
                        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                        windowInsets = WindowInsets(0, 0, 0, 0),
                    ) {
                        for (destination in Page.entries) {
                            ShortNavigationBarItem(
                                selected = page == destination,
                                onClick = {
                                    if (page == destination && destination == Page.SETTINGS) settingsPage = null
                                    page = destination
                                },
                                icon = { Glyph(destination.icon, 21.dp) },
                                label = { Text(destination.label, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                colors = ShortNavigationBarItemDefaults.colors(
                                    selectedIconColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                    selectedIndicatorColor = MaterialTheme.colorScheme.primaryContainer,
                                ),
                            )
                        }
                    }
                }
            },
        ) { padding ->
            Box(
                Modifier.padding(padding).consumeWindowInsets(padding).fillMaxSize(),
                contentAlignment = Alignment.TopCenter,
            ) {
                Box(Modifier.widthIn(max = 640.dp).fillMaxSize()) {
                    stateHolder.SaveableStateProvider(page.name) {
                        when (page) {
                            Page.HOME -> Dashboard(
                                prefs, vpn, selected, pinned,
                                working || latency.values.any { it == Latency.Measuring },
                                onSelect = { id -> model.change { select(id) } },
                                onServers = { page = Page.SERVERS },
                                onPower = {
                                    when (vpn) {
                                        is VpnStatus.Connected, is VpnStatus.Connecting -> disconnect()
                                        VpnStatus.Disconnecting -> Unit
                                        else -> if (selected != null) connect(selected.id) else importing = true
                                    }
                                },
                            )
                            Page.SERVERS -> Servers(
                                profiles, subscriptions, selected?.id, prefs.pinnedProfiles,
                                (vpn as? VpnStatus.Connected)?.profileId, latency,
                                canMeasure, working, model,
                            )
                            Page.SETTINGS -> Settings(
                                settingsDetail, prefs, vpn is VpnStatus.Connected || vpn is VpnStatus.Connecting, apps, model,
                            ) { settingsPage = it }
                        }
                    }
                }
            }
        }
        if (importing) {
            val close = {
                model.clearImportError()
                importing = false
            }
            ImportSheet(
                working = working,
                error = importError,
                clearError = model::clearImportError,
                dismiss = close,
                submit = { model.importLink(it, close) },
                chooseQr = { chooseQr(close) },
                takeQr = { takeQr(close) },
                chooseProfile = { chooseProfile(close) },
            )
        }
    }
}

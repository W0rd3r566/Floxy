package dev.floxy.ui

import android.text.format.Formatter
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularWavyProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ShortNavigationBar
import androidx.compose.material3.ShortNavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.floxy.FloxyViewModel
import dev.floxy.Latency
import dev.floxy.R
import dev.floxy.core.Traffic
import dev.floxy.data.ConnectShape
import dev.floxy.data.FloxyPreferences
import dev.floxy.data.HomePanel
import dev.floxy.data.Profile
import dev.floxy.profiles.protocolLabel
import dev.floxy.vpn.VpnStatus

private enum class Page {
    HOME, SERVERS, SETTINGS;

    val label get() = when (this) {
        HOME -> "Главная"
        SERVERS -> "Серверы"
        SETTINGS -> "Настройки"
    }

    val icon get() = when (this) {
        HOME -> Icon.POWER
        SERVERS -> Icon.SERVERS
        SETTINGS -> Icon.SETTINGS
    }
}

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
    var importing by rememberSaveable { mutableStateOf(false) }
    val snack = remember { SnackbarHostState() }

    BackHandler(page != Page.HOME && !importing) { page = Page.HOME }
    LaunchedEffect(model) { model.messages.collect { snack.showSnackbar(it) } }
    FloxyTheme(prefs) {
        Scaffold(
            snackbarHost = { SnackbarHost(snack) },
            bottomBar = {
                ShortNavigationBar(containerColor = MaterialTheme.colorScheme.surfaceContainer) {
                    for (destination in Page.entries) {
                        ShortNavigationBarItem(
                            selected = page == destination,
                            onClick = { page = destination },
                            icon = { Glyph(destination.icon) },
                            label = { Text(destination.label) },
                        )
                    }
                }
            },
        ) { padding ->
            Box(Modifier.padding(padding).fillMaxSize(), contentAlignment = Alignment.TopCenter) {
                Box(Modifier.widthIn(max = 640.dp).fillMaxSize()) {
                    when (page) {
                        Page.HOME -> Home(
                            prefs, vpn, selected, profiles.filter { it.id in prefs.pinnedProfiles },
                            working || latency.values.any { it == Latency.Measuring },
                            onSelect = { id -> model.change { select(id) } },
                            onServers = { page = Page.SERVERS },
                            onPower = {
                                when (vpn) {
                                    is VpnStatus.Connected, is VpnStatus.Connecting -> disconnect()
                                    VpnStatus.Disconnecting -> Unit
                                    else -> {
                                        if (selected != null) connect(selected.id)
                                        else { page = Page.SERVERS; importing = true }
                                    }
                                }
                            },
                        )
                        Page.SERVERS -> Servers(
                            profiles, subscriptions, selected?.id, prefs.pinnedProfiles, vpn, latency, canMeasure, working,
                            model, onImport = { importing = true },
                        )
                        Page.SETTINGS -> Settings(prefs, vpn, apps, model)
                    }
                }
            }
            if (importing) {
                val close = {
                    model.clearImportError()
                    importing = false
                }
                ImportDialog(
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
}

@Composable
private fun Home(
    prefs: FloxyPreferences,
    vpn: VpnStatus,
    selected: Profile?,
    pinned: List<Profile>,
    busy: Boolean,
    onSelect: (String) -> Unit,
    onServers: () -> Unit,
    onPower: () -> Unit,
) {
    val connected = vpn as? VpnStatus.Connected
    val active = connected != null
    val compact = prefs.compactHome
    val colors = MaterialTheme.colorScheme
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 10.dp, bottom = 20.dp),
        verticalArrangement = Arrangement.spacedBy(if (compact) 8.dp else 14.dp),
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(vertical = 4.dp)) {
                Image(
                    painterResource(R.drawable.floxy_logo), null,
                    Modifier.size(36.dp).clip(RoundedCornerShape(10.dp)),
                )
                Spacer(Modifier.width(12.dp))
                Text("Floxy", style = MaterialTheme.typography.headlineLarge)
            }
        }
        item {
            val heroColor by animateColorAsState(
                if (active) colors.primaryContainer else colors.surfaceContainer,
                label = "panelColor",
            )
            Surface(
                shape = MaterialTheme.shapes.extraLarge,
                color = heroColor,
                contentColor = if (active) colors.onPrimaryContainer else colors.onSurface,
                border = BorderStroke(1.dp, colors.outlineVariant.copy(alpha = 0.54f)),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = if (compact) 14.dp else 24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    val statusLabel = when (vpn) {
                        is VpnStatus.Connected -> "VPN подключён"
                        is VpnStatus.Connecting -> "Подключение…"
                        VpnStatus.Disconnecting -> "Отключение…"
                        is VpnStatus.Failed -> "Ошибка подключения"
                        VpnStatus.Idle -> "VPN отключён"
                    }
                    AnimatedContent(statusLabel, label = "vpnStatus") { status ->
                        Text(status, textAlign = TextAlign.Center, style = MaterialTheme.typography.headlineMedium)
                    }
                    Spacer(Modifier.height(5.dp))
                    val detail = when (vpn) {
                        is VpnStatus.Connected -> vpn.name
                        is VpnStatus.Failed -> vpn.reason
                        else -> selected?.name ?: "Добавь сервер, чтобы подключиться"
                    }
                    Text(detail, style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center,
                        maxLines = 3, overflow = TextOverflow.Ellipsis)
                    Spacer(Modifier.height(if (compact) 12.dp else 18.dp))
                    PowerButton(prefs, vpn, selected != null, busy, onPower)
                }
            }
        }
        for (panel in prefs.homePanels.filter(prefs::shows)) {
            when (panel) {
                HomePanel.TRAFFIC -> trafficSection(connected?.traffic)
                HomePanel.SERVER -> item(key = panel.name) {
                    ProfileTile(selected, "Выбранный сервер", onServers)
                }
                HomePanel.PINNED -> if (pinned.isNotEmpty()) {
                    item(key = panel.name) {
                        Text(panel.title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(start = 4.dp))
                    }
                    for (profile in pinned) {
                        item(key = "pinned-${profile.id}") {
                            ProfileTile(profile, protocolLabel(profile.protocol), { onSelect(profile.id) }, profile.id == selected?.id)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ProfileTile(profile: Profile?, label: String, onClick: () -> Unit, selected: Boolean = false) {
    val colors = MaterialTheme.colorScheme
    Surface(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        color = if (selected) colors.secondaryContainer else colors.surfaceContainerLow,
        contentColor = if (selected) colors.onSecondaryContainer else colors.onSurface,
        shape = MaterialTheme.shapes.large,
    ) {
        Row(
            Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Surface(shape = CircleShape, color = colors.primaryContainer) {
                Box(Modifier.size(40.dp), contentAlignment = Alignment.Center) { Glyph(Icon.SERVERS, 21.dp) }
            }
            Column(Modifier.weight(1f)) {
                Text(label, style = MaterialTheme.typography.labelMedium, color = colors.onSurfaceVariant)
                Text(
                    profile?.name ?: "Добавить профиль",
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (selected) Glyph(Icon.CHECK, 18.dp) else Glyph(Icon.RIGHT, 18.dp)
        }
    }
}

private fun LazyListScope.trafficSection(traffic: Traffic?) {
    item(key = "traffic") {
        val context = LocalContext.current
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Трафик за сеанс", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(start = 4.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TrafficCell(Modifier.weight(1f), Icon.DOWN, "Получено",
                    traffic?.let { Formatter.formatShortFileSize(context, it.received) })
                TrafficCell(Modifier.weight(1f), Icon.UP, "Отправлено",
                    traffic?.let { Formatter.formatShortFileSize(context, it.sent) })
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun PowerButton(
    prefs: FloxyPreferences, status: VpnStatus, hasProfile: Boolean, busy: Boolean, onClick: () -> Unit,
) {
    val active = status is VpnStatus.Connected
    val connecting = status is VpnStatus.Connecting
    val stopping = status == VpnStatus.Disconnecting
    val shape = prefs.connectShape
    val wide = shape == ConnectShape.PILL
    val size by animateDpAsState((prefs.buttonSize + if (wide) 60 else 0).dp, label = "buttonWidth")
    val height by animateDpAsState((if (wide) 58 + (prefs.buttonSize - 112) / 3 else prefs.buttonSize).dp,
        label = "buttonHeight")
    val corner by animateDpAsState(
        (prefs.buttonSize * if (shape == ConnectShape.SQUIRCLE) (if (active) 0.34f else 0.24f) else 0.5f).dp,
        label = "buttonShape",
    )
    val buttonShape = if (shape == ConnectShape.FLOWER) MaterialShapes.Cookie9Sided.toShape()
        else RoundedCornerShape(corner)
    val colors = MaterialTheme.colorScheme
    val label = when {
        active -> "Отключить"
        connecting -> "Отменить"
        stopping -> "Отключение"
        hasProfile -> "Подключить"
        else -> "Добавить"
    }

    Surface(
        shape = buttonShape,
        color = Color.Transparent,
        border = if (prefs.buttonOutline) BorderStroke(1.dp, colors.primary.copy(alpha = 0.35f)) else null,
    ) {
        Box(Modifier.padding(if (prefs.buttonOutline) 7.dp else 0.dp)) {
            Button(
                onClick = onClick,
                enabled = !stopping && (!busy || connecting || active),
                modifier = Modifier.width(size).heightIn(min = height),
                shape = buttonShape,
                contentPadding = PaddingValues(11.dp),
                colors = ButtonDefaults.buttonColors(containerColor = colors.primary, contentColor = colors.onPrimary),
            ) {
                val icon: @Composable () -> Unit = {
                    if (connecting || stopping) CircularWavyProgressIndicator(
                        Modifier.size(26.dp), color = if (stopping) colors.primary else colors.onPrimary,
                    ) else Glyph(if (!hasProfile && !active) Icon.PLUS else Icon.POWER, if (wide) 25.dp else 31.dp)
                }
                if (wide) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        icon()
                        Text(label)
                    }
                } else {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        icon()
                        Text(label, textAlign = TextAlign.Center)
                    }
                }
            }
        }
    }
}

@Composable
private fun TrafficCell(modifier: Modifier, icon: Icon, title: String, value: String?) {
    Surface(modifier, shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.surfaceContainerLow) {
        Row(
            Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Glyph(icon, 20.dp, MaterialTheme.colorScheme.primary)
            Column {
                Text(title, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(value ?: "—", style = MaterialTheme.typography.titleMedium)
            }
        }
    }
}

@Composable
internal fun ScreenTitle(title: String, action: @Composable () -> Unit = {}) {
    Row(
        Modifier.fillMaxWidth().padding(vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(title, style = MaterialTheme.typography.headlineLarge, modifier = Modifier.weight(1f))
        action()
    }
}

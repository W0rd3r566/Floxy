package dev.floxy.ui

import android.text.format.Formatter
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularWavyProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.floxy.core.TRAFFIC_HISTORY_SIZE
import dev.floxy.core.Traffic
import dev.floxy.data.ConnectShape
import dev.floxy.data.FloxyPreferences
import dev.floxy.data.HomePanel
import dev.floxy.data.Profile
import dev.floxy.profiles.protocolLabel
import dev.floxy.vpn.VpnStatus

@Composable
internal fun Dashboard(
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
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 20.dp),
        verticalArrangement = Arrangement.spacedBy(if (prefs.compactHome) 8.dp else 12.dp),
    ) {
        item("connection") { ConnectionCard(prefs, vpn, selected, busy, onPower) }
        for (panel in prefs.homePanels.filter(prefs::shows)) {
            when (panel) {
                HomePanel.TRAFFIC -> item(panel.name) { TrafficCard(connected, prefs.compactHome) }
                HomePanel.SERVER -> item(panel.name) {
                    ProfileTile(selected, "Выбранный сервер", onServers)
                }
                HomePanel.PINNED -> if (pinned.isNotEmpty()) {
                    item(panel.name) {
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
private fun ConnectionCard(
    prefs: FloxyPreferences, vpn: VpnStatus, selected: Profile?, busy: Boolean, action: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val (container, ink) = when (vpn) {
        is VpnStatus.Connected -> colors.primary to colors.onPrimary
        is VpnStatus.Failed -> colors.errorContainer to colors.onErrorContainer
        else -> colors.primaryContainer to colors.onPrimaryContainer
    }
    val status = when (vpn) {
        is VpnStatus.Connected -> "Подключено"
        is VpnStatus.Connecting -> "Подключение"
        VpnStatus.Disconnecting -> "Отключение"
        is VpnStatus.Failed -> "Ошибка"
        VpnStatus.Idle -> "Отключено"
    }
    val detail = when (vpn) {
        is VpnStatus.Connected -> vpn.name
        is VpnStatus.Failed -> vpn.reason
        else -> selected?.let { protocolLabel(it.protocol) } ?: "Добавь сервер для подключения"
    }
    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = container,
        contentColor = ink,
        shape = MaterialTheme.shapes.extraLarge,
    ) {
        Row(
            Modifier.padding(horizontal = 20.dp, vertical = if (prefs.compactHome) 16.dp else 20.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("VPN", style = MaterialTheme.typography.labelLarge, color = ink.copy(alpha = 0.85f))
                AnimatedContent(status, label = "connectionStatus") {
                    Text(it, style = MaterialTheme.typography.headlineSmall)
                }
                Text(
                    detail, style = MaterialTheme.typography.bodySmall,
                    maxLines = 3, overflow = TextOverflow.Ellipsis,
                )
            }
            PowerButton(prefs, vpn, selected != null, busy, action)
        }
    }
}

@Composable
private fun ProfileTile(profile: Profile?, label: String, onClick: () -> Unit, selected: Boolean = false) {
    val colors = MaterialTheme.colorScheme
    Surface(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        color = if (selected) colors.secondaryContainer else colors.surfaceContainer,
        contentColor = if (selected) colors.onSecondaryContainer else colors.onSurface,
        shape = MaterialTheme.shapes.large,
    ) {
        Row(
            Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Surface(shape = MaterialTheme.shapes.medium, color = colors.secondaryContainer, contentColor = colors.onSecondaryContainer) {
                Box(Modifier.size(44.dp), contentAlignment = Alignment.Center) { Glyph(Icon.SERVERS, 22.dp) }
            }
            Column(Modifier.weight(1f)) {
                Text(label, style = MaterialTheme.typography.labelMedium, color = colors.onSurfaceVariant)
                Text(
                    profile?.name ?: "Выбрать сервер",
                    style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
            }
            Glyph(if (selected) Icon.CHECK else Icon.RIGHT, 18.dp)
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
    val width by animateDpAsState((prefs.buttonSize / 2 + if (shape == ConnectShape.PILL) 22 else 0).dp, label = "buttonWidth")
    val height by animateDpAsState((prefs.buttonSize / 2 - if (shape == ConnectShape.PILL) 8 else 0).dp, label = "buttonHeight")
    val corner by animateDpAsState(
        (prefs.buttonSize * if (shape == ConnectShape.SQUIRCLE) 0.16f else 0.5f).dp, label = "buttonCorner",
    )
    val buttonShape = if (shape == ConnectShape.FLOWER) MaterialShapes.Cookie9Sided.toShape() else RoundedCornerShape(corner)
    val colors = MaterialTheme.colorScheme
    val action = when {
        active -> "Отключить VPN"
        connecting -> "Отменить подключение"
        stopping -> "Отключение VPN"
        hasProfile -> "Подключить VPN"
        else -> "Добавить сервер"
    }
    val fill = if (active) colors.onPrimary else colors.primary
    val ink = if (active) colors.primary else colors.onPrimary
    Surface(
        shape = buttonShape,
        color = Color.Transparent,
        border = if (prefs.buttonOutline) BorderStroke(1.dp, fill.copy(alpha = 0.55f)) else null,
    ) {
        Button(
            onClick = onClick,
            enabled = !stopping && (!busy || connecting || active),
            modifier = Modifier.padding(if (prefs.buttonOutline) 4.dp else 0.dp)
                .width(width).heightIn(min = height)
                .semantics { contentDescription = action },
            shapes = ButtonDefaults.shapes(
                shape = buttonShape,
                pressedShape = if (shape == ConnectShape.FLOWER) MaterialShapes.Cookie7Sided.toShape()
                    else MaterialTheme.shapes.small,
            ),
            contentPadding = PaddingValues(8.dp),
            colors = ButtonDefaults.buttonColors(containerColor = fill, contentColor = ink),
        ) {
            if (connecting || stopping) {
                CircularWavyProgressIndicator(Modifier.size(24.dp), color = LocalContentColor.current)
            } else {
                Glyph(if (!hasProfile && !active) Icon.PLUS else Icon.POWER, 26.dp)
            }
        }
    }
}

@Composable
private fun TrafficCard(session: VpnStatus.Connected?, compact: Boolean) {
    val colors = MaterialTheme.colorScheme
    val rates = session?.rates.orEmpty()
    val speed = rates.lastOrNull()
    val context = LocalContext.current
    val download = colors.primary
    val upload = colors.tertiary
    Surface(modifier = Modifier.fillMaxWidth(), color = colors.surfaceContainerLow, shape = MaterialTheme.shapes.extraLarge) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Скорость", style = MaterialTheme.typography.titleMedium)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TrafficMetric(
                    Modifier.weight(1f), Icon.DOWN, download, "Загрузка",
                    speed?.let { "${Formatter.formatShortFileSize(context, it.received)}/с" },
                    session?.traffic?.let { Formatter.formatShortFileSize(context, it.received) },
                )
                TrafficMetric(
                    Modifier.weight(1f), Icon.UP, upload, "Отдача",
                    speed?.let { "${Formatter.formatShortFileSize(context, it.sent)}/с" },
                    session?.traffic?.let { Formatter.formatShortFileSize(context, it.sent) },
                )
            }
            if (rates.size >= 2) {
                TrafficPlot(rates, download, upload, Modifier.fillMaxWidth().height(if (compact) 52.dp else 82.dp))
            } else {
                Text(
                    if (session == null) "Скорость появится после подключения" else "Измеряем скорость…",
                    style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun TrafficMetric(
    modifier: Modifier, icon: Icon, accent: Color, title: String, rate: String?, total: String?,
) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            Glyph(icon, 15.dp, accent)
            Text(title, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Text(rate ?: "—", style = MaterialTheme.typography.titleLarge)
        if (total != null) {
            Text("$total за сеанс", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun TrafficPlot(rates: List<Traffic>, download: Color, upload: Color, modifier: Modifier) {
    val grid = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)
    Canvas(modifier) {
        val ceiling = rates.maxOf { maxOf(it.sent, it.received, 1L) }.toFloat()
        val step = size.width / (TRAFFIC_HISTORY_SIZE - 1)
        val margin = 3.dp.toPx()
        for (fraction in listOf(0f, 0.5f, 1f)) {
            val y = margin + fraction * (size.height - 2 * margin)
            drawLine(grid, Offset(0f, y), Offset(size.width, y))
        }
        fun trace(value: (Traffic) -> Long) = Path().apply {
            rates.forEachIndexed { index, sample ->
                val x = size.width - step * (rates.lastIndex - index)
                val y = size.height - margin - value(sample) / ceiling * (size.height - 2 * margin)
                if (index == 0) moveTo(x, y) else lineTo(x, y)
            }
        }
        drawPath(trace(Traffic::sent), upload, style = Stroke(4.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
        drawPath(trace(Traffic::received), download, style = Stroke(2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
}

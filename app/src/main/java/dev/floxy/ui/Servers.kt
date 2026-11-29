package dev.floxy.ui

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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularWavyProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.ModalBottomSheetProperties
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.floxy.FloxyViewModel
import dev.floxy.Latency
import dev.floxy.data.Profile
import dev.floxy.data.Subscription
import dev.floxy.profiles.protocolLabel
import java.text.DateFormat
import java.util.Date

@Composable
internal fun Servers(
    profiles: List<Profile>,
    subscriptions: List<Subscription>,
    selectedId: String?,
    pinned: Set<String>,
    activeId: String?,
    latency: Map<String, Latency>,
    canMeasure: Boolean,
    working: Boolean,
    model: FloxyViewModel,
) {
    var query by rememberSaveable { mutableStateOf("") }
    var onlyPinned by rememberSaveable { mutableStateOf(false) }
    val visible = remember(profiles, pinned, query, onlyPinned) {
        profiles.filter {
            (!onlyPinned || it.id in pinned) &&
                (it.name.contains(query, true) || protocolLabel(it.protocol).contains(query, true))
        }
    }
    val bySubscription = remember(visible) { visible.groupBy { it.subscriptionId } }
    val filtered = query.isNotBlank() || onlyPinned
    val measuring = latency.values.any { it == Latency.Measuring }
    var removeSubscription by remember { mutableStateOf<Subscription?>(null) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp, 4.dp, 16.dp, 20.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        if (profiles.isEmpty() && subscriptions.isEmpty()) item {
            Surface(
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(Modifier.padding(22.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Glyph(Icon.SERVERS, 30.dp, MaterialTheme.colorScheme.primary)
                    Text("Здесь будут твои серверы", style = MaterialTheme.typography.titleLarge)
                    Text("Импортируй ссылку на профиль, QR-код или HTTPS-подписку.")
                }
            }
        }
        if (profiles.isNotEmpty() || filtered) item {
            Column {
                OutlinedTextField(
                    query, { query = it }, label = { Text("Поиск по имени или протоколу") },
                    modifier = Modifier.fillMaxWidth(), singleLine = true,
                )
                FilterChip(
                    selected = onlyPinned, onClick = { onlyPinned = !onlyPinned },
                    label = { Text("Избранное") }, leadingIcon = { Glyph(Icon.STAR, 16.dp) },
                )
            }
        }
        if (filtered && visible.isEmpty()) item {
            Text("Подходящих серверов нет", style = MaterialTheme.typography.bodyMedium)
        }
        if (!canMeasure && visible.isNotEmpty()) item {
            Text(
                "Замер задержки доступен при отключённом VPN.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        fun select(profile: Profile) = model.change { select(profile.id) }
        fun pin(profile: Profile) = model.change { togglePinned(profile.id) }
        val manual = bySubscription[null].orEmpty()
        itemsIndexed(manual, key = { _, profile -> profile.id }) { index, profile ->
            ServerRow(profile, selectedId, activeId, latency[profile.id], canMeasure && !measuring, working,
                index = index, count = manual.size,
                pinned = profile.id in pinned,
                onPin = { pin(profile) },
                onSelect = { select(profile) },
                onMeasure = { model.measure(profile) },
                onRemove = { model.forget(profile) },
            )
        }
        for (subscription in subscriptions) {
            val group = bySubscription[subscription.id].orEmpty()
            if (filtered && group.isEmpty()) continue
            item("subscription-${subscription.id}") {
                val count = group.size
                SubscriptionRow(subscription, count, working,
                    refresh = { model.refresh(subscription) },
                    remove = { removeSubscription = subscription },
                )
            }
            itemsIndexed(group, key = { _, profile -> profile.id }) { index, profile ->
                ServerRow(profile, selectedId, activeId, latency[profile.id], canMeasure && !measuring, working,
                    index = index, count = group.size,
                    pinned = profile.id in pinned,
                    onPin = { pin(profile) },
                    onSelect = { select(profile) },
                    onMeasure = { model.measure(profile) },
                    onRemove = null,
                )
            }
        }
    }

    removeSubscription?.let { subscription ->
        AlertDialog(
            onDismissRequest = { removeSubscription = null },
            title = { Text("Удалить подписку?") },
            text = { Text("Профили из ${subscription.name} тоже будут удалены.") },
            confirmButton = {
                TextButton(onClick = {
                    model.forget(subscription)
                    removeSubscription = null
                }) { Text("Удалить") }
            },
            dismissButton = { TextButton({ removeSubscription = null }) { Text("Отмена") } },
        )
    }
}

@Composable
private fun ServerRow(
    profile: Profile,
    selectedId: String?,
    activeId: String?,
    latency: Latency?,
    canMeasure: Boolean,
    working: Boolean,
    index: Int,
    count: Int,
    pinned: Boolean,
    onPin: () -> Unit,
    onSelect: () -> Unit,
    onMeasure: () -> Unit,
    onRemove: (() -> Unit)?,
) {
    val selected = profile.id == selectedId
    val active = profile.id == activeId
    val colors = MaterialTheme.colorScheme
    var expanded by remember { mutableStateOf(false) }

    val result = when (latency) {
        Latency.Measuring -> " · Замер…"
        Latency.Failed -> " · Нет ответа"
        is Latency.Measured -> " · ${latency.milliseconds} мс"
        null -> ""
    }
    SegmentedListItem(
        selected = selected,
        onClick = onSelect,
        shapes = ListItemDefaults.segmentedShapes(index, count),
        colors = ListItemDefaults.segmentedColors(
            selectedContainerColor = colors.secondaryContainer,
            selectedContentColor = colors.onSecondaryContainer,
        ),
        leadingContent = { Glyph(if (active || selected) Icon.CHECK else Icon.SERVERS, 21.dp) },
        supportingContent = {
            Text(protocolLabel(profile.protocol) + (if (active) " · Подключён" else "") + result)
        },
        trailingContent = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (pinned) Glyph(Icon.STAR, 17.dp)
                Box {
                    IconButton(
                        onClick = { expanded = true },
                        modifier = Modifier.semantics { contentDescription = "Действия профиля" },
                    ) { Glyph(Icon.MORE) }
                    DropdownMenu(expanded, { expanded = false }) {
                        DropdownMenuItem(
                            text = { Text(if (pinned) "Убрать из избранного" else "В избранное") },
                            onClick = { expanded = false; onPin() },
                        )
                        DropdownMenuItem(
                            text = { Text("Проверить задержку") },
                            onClick = { expanded = false; onMeasure() },
                            enabled = canMeasure,
                        )
                        if (onRemove != null) DropdownMenuItem(
                            text = { Text("Удалить") },
                            onClick = { expanded = false; onRemove() },
                            enabled = !working && !active,
                        )
                    }
                }
            }
        },
    ) { Text(profile.name, maxLines = 1, overflow = TextOverflow.Ellipsis) }
}

@Composable
private fun SubscriptionRow(subscription: Subscription, count: Int, working: Boolean, refresh: () -> Unit, remove: () -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    val date = remember(subscription.updatedAt) {
        DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT).format(Date(subscription.updatedAt))
    }
    Row(
        Modifier.fillMaxWidth().padding(start = 5.dp, top = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(subscription.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text("Профилей: $count · $date", style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Box {
            IconButton(
                onClick = { expanded = true },
                enabled = !working,
                modifier = Modifier.semantics { contentDescription = "Действия подписки" },
            ) { Glyph(Icon.MORE) }
            DropdownMenu(expanded, { expanded = false }) {
                DropdownMenuItem({ Text("Обновить") }, { expanded = false; refresh() })
                DropdownMenuItem({ Text("Удалить подписку") }, { expanded = false; remove() })
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ImportSheet(
    working: Boolean,
    error: String?,
    clearError: () -> Unit,
    dismiss: () -> Unit,
    submit: (String) -> Unit,
    chooseQr: () -> Unit,
    takeQr: () -> Unit,
    chooseProfile: () -> Unit,
) {
    var value by remember { mutableStateOf("") }
    val busy by rememberUpdatedState(working)
    ModalBottomSheet(
        onDismissRequest = { if (!working) dismiss() },
        sheetState = rememberBottomSheetState(
            initialValue = SheetValue.Hidden,
            enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded),
            confirmValueChange = { !busy || it != SheetValue.Hidden },
        ),
        sheetGesturesEnabled = !working,
        properties = ModalBottomSheetProperties(
            shouldDismissOnBackPress = !working,
            shouldDismissOnClickOutside = !working,
        ),
    ) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState())
                .padding(start = 20.dp, end = 20.dp, bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text("Импорт профиля", style = MaterialTheme.typography.headlineSmall)
            OutlinedTextField(
                value, { value = it; clearError() },
                modifier = Modifier.fillMaxWidth(),
                isError = error != null,
                supportingText = error?.let { { Text(it) } },
                label = { Text("Ссылка или подписка") },
                minLines = 2,
                maxLines = 4,
                enabled = !working,
                keyboardOptions = KeyboardOptions(autoCorrectEnabled = false, keyboardType = KeyboardType.Uri),
            )
            FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                TextButton(chooseQr, enabled = !working) {
                    Glyph(Icon.QR, 18.dp)
                    Text("Фото QR", Modifier.padding(start = 4.dp))
                }
                TextButton(takeQr, enabled = !working) {
                    Glyph(Icon.CAMERA, 18.dp)
                    Text("Камера", Modifier.padding(start = 4.dp))
                }
                TextButton(chooseProfile, enabled = !working) { Text("Файл") }
            }
            Button(
                onClick = { submit(value) },
                enabled = value.isNotBlank() && !working,
                modifier = Modifier.fillMaxWidth(),
            ) {
                if (working) CircularWavyProgressIndicator(Modifier.size(18.dp))
                Text(if (working) "Импортируем…" else "Импортировать", Modifier.padding(start = if (working) 8.dp else 0.dp))
            }
        }
    }
}

package dev.floxy.ui

import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberSliderState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import dev.floxy.FloxyViewModel
import dev.floxy.data.Accent
import dev.floxy.data.AppearancePreset
import dev.floxy.data.ConnectShape
import dev.floxy.data.Corners
import dev.floxy.data.FloxyPreferences
import dev.floxy.data.ThemeMode
import dev.floxy.vpn.VpnStatus
import kotlin.math.roundToInt

@Composable
internal fun AppearanceSettings(prefs: FloxyPreferences, model: FloxyViewModel) {
    var editingColor by rememberSaveable { mutableStateOf(false) }
    var demoConnected by rememberSaveable { mutableStateOf(false) }
    val buttonSize = key(prefs.buttonSize) {
        rememberSliderState(prefs.buttonSize.toFloat(), trackRange = 112f..168f)
    }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        SettingsSection("Готовые стили") {
            val preset = AppearancePreset.entries.firstOrNull {
                it.theme == prefs.theme && it.accent == prefs.accent &&
                    it.corners == prefs.corners && it.button == prefs.connectShape
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                val styles = listOf(
                    AppearancePreset.FLOXY to "Floxy", AppearancePreset.OCEAN to "Океан",
                    AppearancePreset.GRAPHITE to "Графит",
                )
                for ((style, name) in styles) {
                    val selected = style == preset
                    val colors = MaterialTheme.colorScheme
                    Surface(
                        onClick = { model.change { appearance(style) } },
                        modifier = Modifier.weight(1f).semantics { this.selected = selected },
                        shape = MaterialTheme.shapes.medium,
                        color = if (selected) colors.secondaryContainer else colors.surfaceContainerHigh,
                        contentColor = if (selected) colors.onSecondaryContainer else colors.onSurface,
                    ) {
                        Column(
                            Modifier.padding(horizontal = 4.dp, vertical = 12.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            ColorSample(style.accent.swatch())
                            Text(name, textAlign = TextAlign.Center, style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }
            }
        }
        SettingsSection("Тема и цвета") {
            Choices("Режим", prefs.theme, ThemeMode.entries.map { it to it.displayName() }) { value ->
                model.change { theme(value) }
            }
            Text("Палитра", style = MaterialTheme.typography.labelLarge)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                for (accent in Accent.entries) {
                    if (accent == Accent.DYNAMIC && Build.VERSION.SDK_INT < 31) continue
                    FilterChip(
                        selected = accent == prefs.accent,
                        onClick = {
                            if (accent == Accent.CUSTOM) editingColor = true
                            else model.change { accent(accent) }
                        },
                        label = { Text(accent.displayName()) },
                        leadingIcon = if (accent == Accent.DYNAMIC) null else {
                            {
                                val swatch = if (accent == Accent.CUSTOM) accentColor(prefs.customAccent) else accent.swatch()
                                ColorSample(swatch)
                            }
                        },
                    )
                }
            }
            Choices(
                "Скругление карточек", prefs.corners,
                listOf(Corners.SHARP to "Малое", Corners.SOFT to "Среднее", Corners.ROUND to "Большое"),
            ) { value -> model.change { corners(value) } }
        }
        SettingsSection("Кнопка подключения") {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
            ) {
                Column(
                    Modifier.padding(12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text("Предпросмотр", style = MaterialTheme.typography.labelLarge)
                    PowerButton(
                        prefs.copy(buttonSize = buttonSize.value.roundToInt()),
                        if (demoConnected) VpnStatus.Connected("", "", null) else VpnStatus.Idle,
                        hasProfile = true, busy = false,
                    ) { demoConnected = !demoConnected }
                }
            }
            Choices(
                "Форма", prefs.connectShape,
                listOf(
                    ConnectShape.CIRCLE to "Круг", ConnectShape.SQUIRCLE to "Скруглённый квадрат",
                    ConnectShape.PILL to "Капсула", ConnectShape.FLOWER to "Цветок",
                ),
            ) { value -> model.change { connectShape(value) } }
            Text("Размер", style = MaterialTheme.typography.labelLarge)
            Slider(
                state = buttonSize,
                onValueChange = { buttonSize.value = it },
                onValueChangeFinished = {
                    val size = buttonSize.value.roundToInt()
                    model.change { buttonSize(size) }
                },
            )
            Toggle("Контур вокруг кнопки", prefs.buttonOutline) { value -> model.change { buttonOutline(value) } }
        }
    }
    if (editingColor) {
        CustomAccentDialog(prefs.customAccent, dismiss = { editingColor = false }) { value ->
            model.change { customAccent(value) }
            editingColor = false
        }
    }
}

@Composable
private fun ColorSample(color: Color) {
    Box(Modifier.size(16.dp).background(color, CircleShape))
}

private val hexColor = Regex("[0-9A-Fa-f]{6}")
private fun Int.hex() = toString(16).padStart(6, '0').uppercase()

@Composable
private fun CustomAccentDialog(initial: Int, dismiss: () -> Unit, save: (Int) -> Unit) {
    var input by rememberSaveable { mutableStateOf(initial.hex()) }
    val value = input.trim().removePrefix("#").takeIf(hexColor::matches)?.toIntOrNull(16)
    val rgb = value ?: initial
    val initialHsv = FloatArray(3).apply {
        android.graphics.Color.colorToHSV(initial or 0xff000000.toInt(), this)
    }
    val hue = rememberSliderState(initialHsv[0], trackRange = 0f..359.9f)
    val saturation = rememberSliderState(initialHsv[1])
    val brightness = rememberSliderState(initialHsv[2])

    fun updateHex() {
        input = (Color.hsv(hue.value, saturation.value, brightness.value).toArgb() and 0xffffff).hex()
    }

    AlertDialog(
        onDismissRequest = dismiss,
        title = { Text("Свой цвет") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    ColorSample(accentColor(rgb))
                    Text("#${rgb.hex()}", style = MaterialTheme.typography.titleMedium)
                }
                Text("Оттенок", style = MaterialTheme.typography.labelLarge)
                Slider(hue, {
                    hue.value = it
                    updateHex()
                })
                Text("Насыщенность", style = MaterialTheme.typography.labelLarge)
                Slider(saturation, {
                    saturation.value = it
                    updateHex()
                })
                Text("Яркость", style = MaterialTheme.typography.labelLarge)
                Slider(brightness, {
                    brightness.value = it
                    updateHex()
                })
                OutlinedTextField(
                    value = input,
                    onValueChange = { text ->
                        if (text.length <= 7) {
                            input = text
                            val color = text.removePrefix("#").takeIf(hexColor::matches)?.toIntOrNull(16)
                            if (color != null) {
                                val hsv = FloatArray(3)
                                android.graphics.Color.colorToHSV(color or 0xff000000.toInt(), hsv)
                                hue.value = hsv[0]
                                saturation.value = hsv[1]
                                brightness.value = hsv[2]
                            }
                        }
                    },
                    label = { Text("HEX") },
                    singleLine = true,
                    isError = value == null,
                )
            }
        },
        confirmButton = { TextButton(onClick = { value?.let(save) }, enabled = value != null) { Text("Применить") } },
        dismissButton = { TextButton(onClick = dismiss) { Text("Отмена") } },
    )
}

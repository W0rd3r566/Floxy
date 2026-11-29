package dev.floxy.ui

import android.app.Activity
import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import dev.floxy.data.Accent
import dev.floxy.data.Corners
import dev.floxy.data.FloxyPreferences
import dev.floxy.data.ThemeMode

private data class Colors(val ink: Long, val bright: Long, val tint: Long, val dusk: Long, val onDusk: Long)

private fun Accent.colors() = when (this) {
    Accent.DYNAMIC, Accent.VIOLET, Accent.CUSTOM -> Colors(0xff5136a1, 0xffd0bcff, 0xffe9ddff, 0xff402779, 0xffe9ddff)
    Accent.BLUE -> Colors(0xff1550a0, 0xffafc8ff, 0xffd8e3ff, 0xff153d77, 0xffd8e3ff)
    Accent.TEAL -> Colors(0xff006a60, 0xff77dbcb, 0xffa3f3e3, 0xff005149, 0xffa3f3e3)
    Accent.ROSE -> Colors(0xff9a3562, 0xfffdb0d0, 0xffffd8e8, 0xff762349, 0xffffd8e8)
    Accent.AMBER -> Colors(0xff805500, 0xfff6bf63, 0xffffdfaa, 0xff644000, 0xffffdfaa)
}

internal fun Accent.swatch(): Color = Color(colors().ink)

internal fun accentColor(rgb: Int): Color = Color(0xff000000L or (rgb.toLong() and 0xffffffL))

private fun readableOn(color: Color): Color =
    if (color.luminance() > 0.179f) Color.Black else Color.White

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun FloxyTheme(prefs: FloxyPreferences, content: @Composable () -> Unit) {
    val dark = when (prefs.theme) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK, ThemeMode.AMOLED -> true
    }
    val context = LocalContext.current
    val activity = context as? Activity
    SideEffect {
        activity?.window?.let { window ->
            WindowCompat.getInsetsController(window, window.decorView).apply {
                isAppearanceLightStatusBars = !dark
                isAppearanceLightNavigationBars = !dark
            }
        }
    }
    val palette = prefs.accent.colors()
    val chartAccent = when (prefs.accent) {
        Accent.BLUE, Accent.TEAL -> if (dark) Color(0xffe5b3ef) else Color(0xff824595)
        else -> if (dark) Color(0xff83ddcb) else Color(0xff006a60)
    }
    val baseColors = when {
        prefs.accent == Accent.DYNAMIC && Build.VERSION.SDK_INT >= 31 ->
            if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        dark -> darkColorScheme(
            primary = Color(palette.bright),
            onPrimary = Color(0xff211436),
            primaryContainer = Color(palette.dusk),
            onPrimaryContainer = Color(palette.onDusk),
            background = Color(0xff14131b),
            onBackground = Color(0xffece9f4),
            surface = Color(0xff14131b),
            onSurface = Color(0xffece9f4),
            surfaceContainerLow = Color(0xff1d1b26),
            surfaceContainer = Color(0xff23212d),
            surfaceContainerHigh = Color(0xff2d2b39),
            onSurfaceVariant = Color(0xffc8c1d5),
            outlineVariant = Color(0xff464056),
            secondaryContainer = Color(0xff363052),
            onSecondaryContainer = Color(0xffe9e0ff),
        )
        else -> lightColorScheme(
            primary = Color(palette.ink),
            onPrimary = Color.White,
            primaryContainer = Color(palette.tint),
            onPrimaryContainer = Color(0xff251140),
            background = Color(0xfffbf9ff),
            onBackground = Color(0xff201b2d),
            surface = Color(0xfffbf9ff),
            onSurface = Color(0xff201b2d),
            surfaceContainerLow = Color(0xfff5f1ff),
            surfaceContainer = Color(0xfff0ebfb),
            surfaceContainerHigh = Color(0xffebe5f7),
            onSurfaceVariant = Color(0xff595168),
            outlineVariant = Color(0xffd3cbe0),
            secondaryContainer = Color(0xffe6def9),
            onSecondaryContainer = Color(0xff34294b),
        )
    }
    val dynamic = prefs.accent == Accent.DYNAMIC && Build.VERSION.SDK_INT >= 31
    val accentColors = if (!dynamic) {
        val custom = prefs.accent == Accent.CUSTOM
        val seed = if (custom) accentColor(prefs.customAccent) else Color(palette.ink)
        val primary = if (custom) {
            lerp(seed, if (dark) Color.White else Color.Black, if (dark) 0.50f else 0.35f)
        } else baseColors.primary
        val container = if (custom) {
            lerp(seed, if (dark) Color.Black else Color.White, if (dark) 0.65f else 0.78f)
        } else baseColors.primaryContainer
        val neutral = if (dark) Color(0xff151419) else Color(0xfffffcff)
        val neutralHigh = if (dark) Color(0xff2b2a30) else Color(0xfff1edf3)
        val secondary = lerp(neutralHigh, seed, if (dark) 0.24f else 0.18f)
        baseColors.copy(
            primary = primary,
            onPrimary = readableOn(primary),
            primaryContainer = container,
            onPrimaryContainer = readableOn(container),
            background = lerp(neutral, seed, 0.035f),
            surface = lerp(neutral, seed, 0.035f),
            surfaceContainerLow = lerp(neutral, neutralHigh, 0.4f).let { lerp(it, seed, 0.07f) },
            surfaceContainer = lerp(neutral, neutralHigh, 0.7f).let { lerp(it, seed, 0.10f) },
            surfaceContainerHigh = lerp(neutralHigh, seed, 0.13f),
            secondary = primary,
            onSecondary = readableOn(primary),
            secondaryContainer = secondary,
            onSecondaryContainer = readableOn(secondary),
            tertiary = chartAccent,
            onTertiary = readableOn(chartAccent),
        )
    } else {
        baseColors
    }
    val colors = if (prefs.theme == ThemeMode.AMOLED) accentColors.copy(
        background = Color.Black,
        surface = Color.Black,
        surfaceContainerLow = Color(0xff101014),
        surfaceContainer = Color(0xff141418),
        surfaceContainerHigh = Color(0xff1b1b20),
    ) else accentColors

    val (small, medium, large) = when (prefs.corners) {
        Corners.SOFT -> Triple(12, 20, 32)
        Corners.ROUND -> Triple(20, 28, 40)
        Corners.SHARP -> Triple(4, 8, 12)
    }
    val typography = Typography()
    MaterialExpressiveTheme(
        colorScheme = colors,
        shapes = Shapes(
            small = RoundedCornerShape(small.dp),
            medium = RoundedCornerShape(medium.dp),
            large = RoundedCornerShape(large.dp),
            extraLarge = RoundedCornerShape((large + 4).dp),
        ),
        typography = typography.copy(
            headlineLarge = typography.headlineLarge.copy(fontWeight = FontWeight.SemiBold),
            headlineSmall = typography.headlineSmall.copy(fontWeight = FontWeight.SemiBold),
            titleLarge = typography.titleLarge.copy(fontWeight = FontWeight.SemiBold),
            titleMedium = typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
        ),
        content = content,
    )
}

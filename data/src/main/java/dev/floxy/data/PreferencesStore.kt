package dev.floxy.data

import android.content.Context
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import java.io.IOException
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map

private const val DEFAULT_CUSTOM_ACCENT = 0x673de1

private val Context.floxyPreferences by preferencesDataStore(name = "floxy")

enum class ThemeMode { SYSTEM, LIGHT, DARK, AMOLED }
enum class Accent { DYNAMIC, VIOLET, BLUE, TEAL, ROSE, AMBER, CUSTOM }
enum class Corners { SOFT, ROUND, SHARP }
enum class ConnectShape { CIRCLE, SQUIRCLE, PILL, FLOWER }
enum class AppRouting { ALL, EXCLUDE, INCLUDE }
enum class HomePanel(val title: String) {
    SERVER("Выбранный сервер"), TRAFFIC("Трафик за сеанс"), PINNED("Избранные серверы"),
}

enum class AppearancePreset(
    val theme: ThemeMode, val accent: Accent, val corners: Corners, val button: ConnectShape,
) {
    FLOXY(ThemeMode.SYSTEM, Accent.VIOLET, Corners.SOFT, ConnectShape.SQUIRCLE),
    OCEAN(ThemeMode.LIGHT, Accent.BLUE, Corners.ROUND, ConnectShape.CIRCLE),
    GRAPHITE(ThemeMode.AMOLED, Accent.TEAL, Corners.SHARP, ConnectShape.PILL),
}

data class FloxyPreferences(
    val selectedProfile: String? = null,
    val theme: ThemeMode = ThemeMode.SYSTEM,
    val accent: Accent = Accent.VIOLET,
    val customAccent: Int = DEFAULT_CUSTOM_ACCENT,
    val corners: Corners = Corners.SOFT,
    val connectShape: ConnectShape = ConnectShape.SQUIRCLE,
    val compactHome: Boolean = false,
    val buttonSize: Int = 132,
    val buttonOutline: Boolean = true,
    val homePanels: List<HomePanel> = HomePanel.entries,
    val showTraffic: Boolean = true,
    val showServer: Boolean = true,
    val showPinned: Boolean = true,
    val pinnedProfiles: Set<String> = emptySet(),
    val automaticRefresh: Boolean = true,
    val routing: AppRouting = AppRouting.ALL,
    val packages: Set<String> = emptySet(),
) {
    fun shows(panel: HomePanel) = when (panel) {
        HomePanel.SERVER -> showServer
        HomePanel.TRAFFIC -> showTraffic
        HomePanel.PINNED -> showPinned
    }
}

class PreferencesStore(context: Context) {
    private val store = context.applicationContext.floxyPreferences

    val values = store.data.catch { error ->
        if (error is IOException) emit(emptyPreferences()) else throw error
    }.map { p ->
        val routing = p[ROUTING].enumOr(AppRouting.ALL)
        FloxyPreferences(
            selectedProfile = p[PROFILE],
            theme = p[THEME].enumOr(ThemeMode.SYSTEM),
            accent = p[ACCENT].enumOr(Accent.VIOLET),
            customAccent = p[CUSTOM_ACCENT] ?: DEFAULT_CUSTOM_ACCENT,
            corners = p[CORNERS].enumOr(Corners.SOFT),
            connectShape = p[BUTTON].enumOr(ConnectShape.SQUIRCLE),
            compactHome = p[COMPACT_HOME] ?: false,
            buttonSize = (p[BUTTON_SIZE] ?: if (p[COMPACT_HOME] == true) 112 else 132).coerceIn(112, 168),
            buttonOutline = p[BUTTON_OUTLINE] ?: true,
            homePanels = p.panelOrder(),
            showTraffic = p[TRAFFIC] ?: true,
            showServer = p[SERVER] ?: true,
            showPinned = p[PINNED_PANEL] ?: true,
            pinnedProfiles = p[PINNED].orEmpty(),
            automaticRefresh = p[REFRESH] ?: true,
            routing = routing,
            packages = p[routing.packageKey()].orEmpty(),
        )
    }

    suspend fun select(id: String) { store.edit { it[PROFILE] = id } }
    suspend fun theme(value: ThemeMode) { store.edit { it[THEME] = value.name } }
    suspend fun accent(value: Accent) { store.edit { it[ACCENT] = value.name } }
    suspend fun customAccent(rgb: Int) {
        store.edit {
            it[CUSTOM_ACCENT] = rgb
            it[ACCENT] = Accent.CUSTOM.name
        }
    }
    suspend fun compactHome(value: Boolean) { store.edit { it[COMPACT_HOME] = value } }
    suspend fun corners(value: Corners) { store.edit { it[CORNERS] = value.name } }
    suspend fun connectShape(value: ConnectShape) { store.edit { it[BUTTON] = value.name } }
    suspend fun buttonSize(value: Int) { store.edit { it[BUTTON_SIZE] = value.coerceIn(112, 168) } }
    suspend fun buttonOutline(value: Boolean) { store.edit { it[BUTTON_OUTLINE] = value } }
    suspend fun appearance(preset: AppearancePreset) {
        store.edit {
            it[THEME] = preset.theme.name
            it[ACCENT] = preset.accent.name
            it[CORNERS] = preset.corners.name
            it[BUTTON] = preset.button.name
        }
    }

    suspend fun show(panel: HomePanel, value: Boolean) {
        val key = when (panel) {
            HomePanel.SERVER -> SERVER
            HomePanel.TRAFFIC -> TRAFFIC
            HomePanel.PINNED -> PINNED_PANEL
        }
        store.edit { it[key] = value }
    }

    suspend fun move(panel: HomePanel, offset: Int) {
        store.edit {
            val order = it.panelOrder().toMutableList()
            val from = order.indexOf(panel)
            val to = from + offset
            if (to in order.indices) {
                order.add(to, order.removeAt(from))
                it[HOME_ORDER] = order.joinToString(",") { entry -> entry.name }
            }
        }
    }

    suspend fun togglePinned(id: String) {
        store.edit {
            val pins = it[PINNED].orEmpty()
            it[PINNED] = if (id in pins) pins - id else pins + id
        }
    }
    suspend fun automaticRefresh(value: Boolean) { store.edit { it[REFRESH] = value } }
    suspend fun routing(value: AppRouting) { store.edit { it[ROUTING] = value.name } }

    suspend fun togglePackage(name: String) {
        store.edit { preferences ->
            val key = preferences[ROUTING].enumOr(AppRouting.ALL).packageKey()
            val current = preferences[key].orEmpty()
            preferences[key] = if (name in current) current - name else current + name
        }
    }

    private companion object {
        val PROFILE = stringPreferencesKey("profile")
        val THEME = stringPreferencesKey("theme")
        val ACCENT = stringPreferencesKey("accent")
        val CUSTOM_ACCENT = intPreferencesKey("custom_accent")
        val COMPACT_HOME = booleanPreferencesKey("compact_home")
        val TRAFFIC_FIRST = booleanPreferencesKey("traffic_first")
        val CORNERS = stringPreferencesKey("corners")
        val BUTTON = stringPreferencesKey("button")
        val BUTTON_SIZE = intPreferencesKey("button_size")
        val BUTTON_OUTLINE = booleanPreferencesKey("button_outline")
        val HOME_ORDER = stringPreferencesKey("home_order")
        val PINNED_PANEL = booleanPreferencesKey("pinned_panel")
        val PINNED = stringSetPreferencesKey("pinned_profiles")
        val TRAFFIC = booleanPreferencesKey("traffic")
        val SERVER = booleanPreferencesKey("server")
        val REFRESH = booleanPreferencesKey("refresh")
        val ROUTING = stringPreferencesKey("routing")
        val INCLUDED = stringSetPreferencesKey("included_packages")
        val EXCLUDED = stringSetPreferencesKey("excluded_packages")

        fun AppRouting.packageKey() = if (this == AppRouting.INCLUDE) INCLUDED else EXCLUDED

        fun Preferences.panelOrder(): List<HomePanel> {
            val stored = this[HOME_ORDER]
            val initial = if (this[TRAFFIC_FIRST] == true) listOf(HomePanel.TRAFFIC) else emptyList()
            val order = stored?.split(',')?.mapNotNull { name -> HomePanel.entries.find { it.name == name } }
            return (order.orEmpty().ifEmpty { initial } + HomePanel.entries).distinct()
        }

        inline fun <reified T : Enum<T>> String?.enumOr(default: T): T =
            enumValues<T>().firstOrNull { it.name == this } ?: default
    }
}

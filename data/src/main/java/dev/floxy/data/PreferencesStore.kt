package dev.floxy.data

import android.content.Context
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
enum class ConnectShape { CIRCLE, SQUIRCLE, PILL }
enum class AppRouting { ALL, EXCLUDE, INCLUDE }

data class FloxyPreferences(
    val selectedProfile: String? = null,
    val theme: ThemeMode = ThemeMode.SYSTEM,
    val accent: Accent = Accent.VIOLET,
    val customAccent: Int = DEFAULT_CUSTOM_ACCENT,
    val corners: Corners = Corners.SOFT,
    val connectShape: ConnectShape = ConnectShape.SQUIRCLE,
    val compactHome: Boolean = false,
    val trafficFirst: Boolean = false,
    val showTraffic: Boolean = true,
    val showServer: Boolean = true,
    val automaticRefresh: Boolean = true,
    val routing: AppRouting = AppRouting.ALL,
    val packages: Set<String> = emptySet(),
)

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
            trafficFirst = p[TRAFFIC_FIRST] ?: false,
            showTraffic = p[TRAFFIC] ?: true,
            showServer = p[SERVER] ?: true,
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
    suspend fun trafficFirst(value: Boolean) { store.edit { it[TRAFFIC_FIRST] = value } }
    suspend fun corners(value: Corners) { store.edit { it[CORNERS] = value.name } }
    suspend fun connectShape(value: ConnectShape) { store.edit { it[BUTTON] = value.name } }
    suspend fun showTraffic(value: Boolean) { store.edit { it[TRAFFIC] = value } }
    suspend fun showServer(value: Boolean) { store.edit { it[SERVER] = value } }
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
        val TRAFFIC = booleanPreferencesKey("traffic")
        val SERVER = booleanPreferencesKey("server")
        val REFRESH = booleanPreferencesKey("refresh")
        val ROUTING = stringPreferencesKey("routing")
        val INCLUDED = stringSetPreferencesKey("included_packages")
        val EXCLUDED = stringSetPreferencesKey("excluded_packages")

        fun AppRouting.packageKey() = if (this == AppRouting.INCLUDE) INCLUDED else EXCLUDED

        inline fun <reified T : Enum<T>> String?.enumOr(default: T): T =
            enumValues<T>().firstOrNull { it.name == this } ?: default
    }
}

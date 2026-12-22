package org.bonchhub.community.core.settings

import androidx.compose.runtime.Immutable
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import org.bonchhub.community.core.preferences.editAccountPreferences as edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

enum class ThemeChoice { SYSTEM, LIGHT, DARK }

@Immutable
data class AppSettings(
    val theme: ThemeChoice = ThemeChoice.SYSTEM,
    val hapticsEnabled: Boolean = true,
    val tabOrder: List<String> = emptyList(),
    val feedTabEnabled: Boolean = false,
    val snowEnabled: Boolean = true,
)

@Singleton
class AppSettingsRepository @Inject constructor(
    private val dataStore: DataStore<Preferences>,
) {
    val settings: Flow<AppSettings> = dataStore.data
        .catch { error -> if (error is IOException) emit(emptyPreferences()) else throw error }
        .map { preferences ->
            AppSettings(
                theme = themeChoiceOf(preferences[THEME]),
                hapticsEnabled = preferences[HAPTICS_ENABLED] ?: AppSettings().hapticsEnabled,
                tabOrder = tabOrderOf(preferences[TAB_ORDER]),
                feedTabEnabled = preferences[FEED_TAB_ENABLED] ?: AppSettings().feedTabEnabled,
                snowEnabled = preferences[SNOW_ENABLED] ?: AppSettings().snowEnabled,
            )
        }
        .distinctUntilChanged()

    suspend fun setTheme(theme: ThemeChoice) {
        dataStore.edit { it[THEME] = theme.name }
    }

    suspend fun setHapticsEnabled(enabled: Boolean) {
        dataStore.edit { it[HAPTICS_ENABLED] = enabled }
    }

    suspend fun setTabOrder(order: List<String>) {
        dataStore.edit { it[TAB_ORDER] = order.joinToString(TAB_ORDER_SEPARATOR) }
    }

    suspend fun setFeedTabEnabled(enabled: Boolean) {
        dataStore.edit { it[FEED_TAB_ENABLED] = enabled }
    }

    suspend fun setSnowEnabled(enabled: Boolean) {
        dataStore.edit { it[SNOW_ENABLED] = enabled }
    }

    private companion object {
        val THEME = stringPreferencesKey("app_theme")
        val HAPTICS_ENABLED = booleanPreferencesKey("app_haptics_enabled")
        val TAB_ORDER = stringPreferencesKey("app_tab_order")
        val FEED_TAB_ENABLED = booleanPreferencesKey("feed_tab_enabled")
        val SNOW_ENABLED = booleanPreferencesKey("app_snow_enabled")
    }
}

internal fun themeChoiceOf(stored: String?): ThemeChoice =
    ThemeChoice.entries.firstOrNull { it.name == stored } ?: ThemeChoice.SYSTEM

private const val TAB_ORDER_SEPARATOR = ","

internal fun tabOrderOf(stored: String?): List<String> =
    stored.orEmpty().split(TAB_ORDER_SEPARATOR).map(String::trim).filter(String::isNotEmpty)

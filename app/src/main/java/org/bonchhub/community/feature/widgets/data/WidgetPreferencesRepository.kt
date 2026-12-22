package org.bonchhub.community.feature.widgets.data

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import org.bonchhub.community.feature.widgets.domain.WidgetConfig
import org.bonchhub.community.feature.widgets.domain.WidgetTheme
import org.bonchhub.community.feature.widgets.domain.widgetBackgroundOf
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class WidgetPreferencesRepository @Inject constructor(
    private val dataStore: DataStore<Preferences>,
) {
    private val preferences: Flow<Preferences> = dataStore.data
        .catch { error -> if (error is IOException) emit(emptyPreferences()) else throw error }

    fun config(appWidgetId: Int): Flow<WidgetConfig> =
        preferences.map { widgetConfigOf(it, appWidgetId) }.distinctUntilChanged()

    suspend fun currentConfig(appWidgetId: Int): WidgetConfig = config(appWidgetId).first()

    suspend fun updateConfig(appWidgetId: Int, transform: (WidgetConfig) -> WidgetConfig) {
        dataStore.edit { it.write(appWidgetId, transform(widgetConfigOf(it, appWidgetId))) }
    }

    suspend fun forget(appWidgetIds: IntArray) {
        dataStore.edit { preferences -> appWidgetIds.forEach { preferences.clear(it) } }
    }

    suspend fun move(oldIds: IntArray, newIds: IntArray) {
        dataStore.edit { preferences ->
            val configs = oldIds.map { widgetConfigOf(preferences, it) }
            oldIds.forEach { preferences.clear(it) }
            newIds.zip(configs).forEach { (id, config) -> preferences.write(id, config) }
        }
    }
}

internal fun widgetConfigOf(preferences: Preferences, appWidgetId: Int): WidgetConfig {
    val keys = WidgetKeys(appWidgetId)
    val defaults = WidgetConfig()
    return WidgetConfig(
        background = widgetBackgroundOf(preferences[keys.background] ?: preferences[LEGACY_BACKGROUND]),
        theme = WidgetTheme.entries.firstOrNull { it.name == preferences[keys.theme] } ?: defaults.theme,
        showTeacher = preferences[keys.teacher] ?: defaults.showTeacher,
        showAttendance = preferences[keys.attendance] ?: defaults.showAttendance,
        showCountdown = preferences[keys.countdown] ?: defaults.showCountdown,
        showFollowing = preferences[keys.following] ?: defaults.showFollowing,
        showEnded = preferences[keys.ended] ?: defaults.showEnded,
        compactRows = preferences[keys.compact] ?: defaults.compactRows,
    )
}

private fun MutablePreferences.write(appWidgetId: Int, config: WidgetConfig) {
    val keys = WidgetKeys(appWidgetId)
    this[keys.background] = config.background.name
    this[keys.theme] = config.theme.name
    this[keys.teacher] = config.showTeacher
    this[keys.attendance] = config.showAttendance
    this[keys.countdown] = config.showCountdown
    this[keys.following] = config.showFollowing
    this[keys.ended] = config.showEnded
    this[keys.compact] = config.compactRows
}

private fun MutablePreferences.clear(appWidgetId: Int) {
    WidgetKeys(appWidgetId).all.forEach { remove(it) }
}

private class WidgetKeys(appWidgetId: Int) {
    private val prefix = "widget_${appWidgetId}_"
    val background = stringPreferencesKey("${prefix}background")
    val theme = stringPreferencesKey("${prefix}theme")
    val teacher = booleanPreferencesKey("${prefix}teacher")
    val attendance = booleanPreferencesKey("${prefix}attendance")
    val countdown = booleanPreferencesKey("${prefix}countdown")
    val following = booleanPreferencesKey("${prefix}following")
    val ended = booleanPreferencesKey("${prefix}ended")
    val compact = booleanPreferencesKey("${prefix}compact")
    val all: List<Preferences.Key<*>> =
        listOf(background, theme, teacher, attendance, countdown, following, ended, compact)
}

private val LEGACY_BACKGROUND = stringPreferencesKey("widget_background")

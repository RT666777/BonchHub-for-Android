package org.bonchhub.community.core.appentry

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import kotlinx.coroutines.flow.first
import java.time.LocalDate
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class AppEntryPreferences @Inject constructor(
    private val dataStore: DataStore<Preferences>,
) {
    suspend fun installationId(): String {
        dataStore.data.first()[INSTALLATION_ID]?.let { return it }
        return dataStore.edit { preferences ->
            preferences[INSTALLATION_ID] = preferences[INSTALLATION_ID] ?: UUID.randomUUID().toString()
        }[INSTALLATION_ID]!!
    }

    suspend fun lastReportedDate(): LocalDate? =
        dataStore.data.first()[LAST_REPORTED_DATE]?.let { runCatching { LocalDate.parse(it) }.getOrNull() }

    suspend fun markReported(date: LocalDate) {
        dataStore.edit { it[LAST_REPORTED_DATE] = date.toString() }
    }

    private companion object {
        val INSTALLATION_ID = stringPreferencesKey("installation_id")
        val LAST_REPORTED_DATE = stringPreferencesKey("app_entry_last_reported_date")
    }
}

package org.bonchhub.community.feature.notifications.data

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import kotlinx.coroutines.flow.first
import java.time.LocalDateTime
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class ReminderWatermark @Inject constructor(
    private val dataStore: DataStore<Preferences>,
) {
    suspend fun lastDelivered(): LocalDateTime? =
        dataStore.data.first()[LAST_DELIVERED]
            ?.let { runCatching { LocalDateTime.parse(it) }.getOrNull() }

    suspend fun markDelivered(at: LocalDateTime) {
        dataStore.edit { it[LAST_DELIVERED] = at.toString() }
    }

    private companion object {
        val LAST_DELIVERED = stringPreferencesKey("reminder_last_delivered")
    }
}

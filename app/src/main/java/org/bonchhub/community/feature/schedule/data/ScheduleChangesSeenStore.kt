package org.bonchhub.community.feature.schedule.data

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.time.Instant
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class ScheduleChangesSeenStore @Inject constructor(
    private val dataStore: DataStore<Preferences>,
) {
    fun lastSeen(groupId: String): Flow<Instant?> =
        dataStore.data.map { preferences -> preferences[key(groupId)]?.let(Instant::ofEpochSecond) }

    suspend fun markSeen(groupId: String, at: Instant) {
        dataStore.edit { preferences ->
            val stored = preferences[key(groupId)]
            if (stored == null || stored < at.epochSecond) preferences[key(groupId)] = at.epochSecond
        }
    }

    suspend fun markSeenIfUnset(groupId: String, at: Instant) {
        if (lastSeen(groupId).first() == null) markSeen(groupId, at)
    }

    private fun key(groupId: String) = longPreferencesKey("schedule_changes_seen_$groupId")
}

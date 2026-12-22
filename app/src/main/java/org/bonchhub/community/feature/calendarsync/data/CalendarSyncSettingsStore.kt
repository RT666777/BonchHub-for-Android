package org.bonchhub.community.feature.calendarsync.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.time.Instant
import javax.inject.Inject
import javax.inject.Singleton

private val Context.calendarSyncDataStore: DataStore<Preferences> by preferencesDataStore(name = "calendar_sync")

data class CalendarSyncSettings(
    val enabled: Boolean = false,
    val calendarId: Long? = null,
    val syncedGroupId: String? = null,
    val reminderMinutes: Int? = null,
    val includesNotes: Boolean = true,
    val lastSyncAt: Instant? = null,
    val eventCount: Int = 0,
    val removedExternally: Boolean = false,
)

@Singleton
class CalendarSyncSettingsStore @Inject constructor(
    @ApplicationContext context: Context,
) {
    private val dataStore = context.calendarSyncDataStore

    val settings: Flow<CalendarSyncSettings> = dataStore.data.map { p ->
        CalendarSyncSettings(
            enabled = p[ENABLED] ?: false,
            calendarId = p[CALENDAR_ID],
            syncedGroupId = p[GROUP_ID],
            reminderMinutes = p[REMINDER]?.takeIf { it > 0 },
            includesNotes = p[NOTES] ?: true,
            lastSyncAt = p[LAST_SYNC]?.let(Instant::ofEpochMilli),
            eventCount = p[EVENT_COUNT] ?: 0,
            removedExternally = p[REMOVED] ?: false,
        )
    }

    suspend fun current(): CalendarSyncSettings = settings.first()

    suspend fun setEnabled(enabled: Boolean) = dataStore.edit {
        it[ENABLED] = enabled
        if (enabled) it[REMOVED] = false
    }

    suspend fun setReminder(minutes: Int?) = dataStore.edit { it[REMINDER] = minutes ?: 0 }

    suspend fun setIncludesNotes(value: Boolean) = dataStore.edit { it[NOTES] = value }

    suspend fun adoptCalendar(id: Long, groupId: String?) = dataStore.edit {
        it[CALENDAR_ID] = id
        if (groupId == null) it.remove(GROUP_ID) else it[GROUP_ID] = groupId
    }

    suspend fun forgetCalendar() = dataStore.edit {
        it.remove(CALENDAR_ID)
        it.remove(GROUP_ID)
        it.remove(LAST_SYNC)
        it.remove(EVENT_COUNT)
    }

    suspend fun markRemovedExternally() = dataStore.edit {
        it.remove(CALENDAR_ID)
        it.remove(GROUP_ID)
        it.remove(LAST_SYNC)
        it.remove(EVENT_COUNT)
        it[ENABLED] = false
        it[REMOVED] = true
    }

    suspend fun markSynced(groupId: String, at: Instant, eventCount: Int) = dataStore.edit {
        it[GROUP_ID] = groupId
        it[LAST_SYNC] = at.toEpochMilli()
        it[EVENT_COUNT] = eventCount
    }

    private companion object {
        val ENABLED = booleanPreferencesKey("enabled")
        val CALENDAR_ID = longPreferencesKey("calendar_id")
        val GROUP_ID = stringPreferencesKey("group_id")
        val REMINDER = intPreferencesKey("reminder_minutes")
        val NOTES = booleanPreferencesKey("includes_notes")
        val LAST_SYNC = longPreferencesKey("last_sync_at")
        val EVENT_COUNT = intPreferencesKey("event_count")
        val REMOVED = booleanPreferencesKey("removed_externally")
    }
}

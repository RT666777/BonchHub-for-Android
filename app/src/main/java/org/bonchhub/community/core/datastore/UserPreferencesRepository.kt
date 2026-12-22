package org.bonchhub.community.core.datastore

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import org.bonchhub.community.core.preferences.editAccountPreferences as edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import org.bonchhub.community.feature.comparison.domain.COMPARISON_GROUP_LIMIT
import org.bonchhub.community.feature.schedule.domain.model.StudyGroup
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

private const val RECENT_GROUP_LIMIT = 5
private const val RECORD_SEPARATOR = "\u001E"
private const val FIELD_SEPARATOR = "\u001F"

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "user_prefs")

enum class ScheduleLayout { DAY, WEEK }

@Singleton
class UserPreferencesRepository @Inject constructor(
    private val dataStore: DataStore<Preferences>,
) {
    val selectedGroup: Flow<StudyGroup?> = dataStore.data.map { preferences ->
        val id = preferences[SELECTED_GROUP_ID]
        val name = preferences[SELECTED_GROUP_NAME]
        if (id.isNullOrEmpty() || name.isNullOrEmpty()) null else StudyGroup(id, name)
    }

    val recentGroups: Flow<List<StudyGroup>> = dataStore.data.map { preferences ->
        preferences[RECENT_GROUPS].orEmpty().decodeGroups()
    }

    val favoriteGroups: Flow<List<StudyGroup>> = dataStore.data.map { preferences ->
        preferences[FAVORITE_GROUPS].orEmpty().decodeGroups()
    }

    val scheduleLayout: Flow<ScheduleLayout> = dataStore.data.map { preferences ->
        ScheduleLayout.entries.firstOrNull { it.name == preferences[SCHEDULE_LAYOUT] }
            ?: ScheduleLayout.DAY
    }

    val comparedGroups: Flow<List<StudyGroup>> = dataStore.data.map { preferences ->
        preferences[COMPARED_GROUPS].orEmpty().decodeGroups().take(COMPARISON_GROUP_LIMIT)
    }

    val hiddenComparedGroupIds: Flow<Set<String>> = dataStore.data.map { preferences ->
        preferences[HIDDEN_COMPARED_GROUPS].orEmpty().split(RECORD_SEPARATOR).filter { it.isNotEmpty() }.toSet()
    }

    val semesterProgressByDeadline: Flow<Boolean> = dataStore.data.map { preferences ->
        preferences[SEMESTER_PROGRESS_BY_DEADLINE] ?: true
    }

    suspend fun selectGroup(group: StudyGroup) {
        dataStore.edit { preferences ->
            preferences[SELECTED_GROUP_ID] = group.id
            preferences[SELECTED_GROUP_NAME] = group.name
            val updated = (listOf(group) + preferences[RECENT_GROUPS].orEmpty().decodeGroups())
                .distinctBy { it.id }
                .take(RECENT_GROUP_LIMIT)
            preferences[RECENT_GROUPS] = updated.encode()
            preferences.dropComparedGroup(group.id)
        }
    }

    suspend fun addComparedGroup(group: StudyGroup) {
        dataStore.edit { preferences ->
            val current = preferences[COMPARED_GROUPS].orEmpty().decodeGroups()
            if (current.size >= COMPARISON_GROUP_LIMIT) return@edit
            if (current.any { it.id == group.id } || preferences[SELECTED_GROUP_ID] == group.id) return@edit
            preferences[COMPARED_GROUPS] = (current + group).encode()
        }
    }

    suspend fun removeComparedGroup(groupId: String) {
        dataStore.edit { preferences -> preferences.dropComparedGroup(groupId) }
    }

    suspend fun clearComparedGroups() {
        dataStore.edit { preferences ->
            preferences.remove(COMPARED_GROUPS)
            preferences.remove(HIDDEN_COMPARED_GROUPS)
        }
    }

    suspend fun toggleComparedGroupHidden(groupId: String) {
        dataStore.edit { preferences ->
            val compared = preferences[COMPARED_GROUPS].orEmpty().decodeGroups()
            if (compared.none { it.id == groupId }) return@edit
            val hidden = preferences.hiddenIds()
            preferences.setHiddenIds(if (groupId in hidden) hidden - groupId else hidden + groupId)
        }
    }

    private fun MutablePreferences.dropComparedGroup(groupId: String) {
        val current = this[COMPARED_GROUPS].orEmpty().decodeGroups()
        if (current.any { it.id == groupId }) {
            val updated = current.filterNot { it.id == groupId }
            if (updated.isEmpty()) remove(COMPARED_GROUPS) else this[COMPARED_GROUPS] = updated.encode()
        }
        val hidden = hiddenIds()
        if (groupId in hidden) setHiddenIds(hidden - groupId)
    }

    private fun MutablePreferences.hiddenIds(): Set<String> =
        this[HIDDEN_COMPARED_GROUPS].orEmpty().split(RECORD_SEPARATOR).filter { it.isNotEmpty() }.toSet()

    private fun MutablePreferences.setHiddenIds(ids: Set<String>) {
        if (ids.isEmpty()) remove(HIDDEN_COMPARED_GROUPS) else this[HIDDEN_COMPARED_GROUPS] = ids.sorted().joinToString(RECORD_SEPARATOR)
    }

    suspend fun toggleFavorite(group: StudyGroup) {
        dataStore.edit { preferences ->
            val current = preferences[FAVORITE_GROUPS].orEmpty().decodeGroups()
            val updated = if (current.any { it.id == group.id }) {
                current.filterNot { it.id == group.id }
            } else {
                current + group
            }
            preferences[FAVORITE_GROUPS] = updated.encode()
        }
    }

    suspend fun setScheduleLayout(layout: ScheduleLayout) {
        dataStore.edit { preferences -> preferences[SCHEDULE_LAYOUT] = layout.name }
    }

    suspend fun setSemesterProgressByDeadline(byDeadline: Boolean) {
        dataStore.edit { preferences -> preferences[SEMESTER_PROGRESS_BY_DEADLINE] = byDeadline }
    }

    private fun String.decodeGroups(): List<StudyGroup> =
        split(RECORD_SEPARATOR)
            .filter { it.isNotEmpty() }
            .mapNotNull { record ->
                val fields = record.split(FIELD_SEPARATOR)
                if (fields.size == 2) StudyGroup(fields[0], fields[1]) else null
            }

    private fun List<StudyGroup>.encode(): String =
        joinToString(RECORD_SEPARATOR) { "${it.id}$FIELD_SEPARATOR${it.name}" }

    private companion object {
        val SELECTED_GROUP_ID = stringPreferencesKey("selected_group_id")
        val SELECTED_GROUP_NAME = stringPreferencesKey("selected_group_name")
        val RECENT_GROUPS = stringPreferencesKey("recent_groups")
        val FAVORITE_GROUPS = stringPreferencesKey("favorite_groups")
        val SCHEDULE_LAYOUT = stringPreferencesKey("schedule_layout")
        val COMPARED_GROUPS = stringPreferencesKey("compared_groups")
        val HIDDEN_COMPARED_GROUPS = stringPreferencesKey("compared_groups_hidden")
        val SEMESTER_PROGRESS_BY_DEADLINE = booleanPreferencesKey("semester_progress_by_deadline")
    }
}

@Module
@InstallIn(SingletonComponent::class)
object DataStoreModule {
    @Provides
    @Singleton
    fun providePreferencesDataStore(
        @ApplicationContext context: Context,
    ): DataStore<Preferences> = context.dataStore
}

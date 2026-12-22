package org.bonchhub.community.feature.tasks.data

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import org.bonchhub.community.core.preferences.editAccountPreferences as edit
import androidx.datastore.preferences.core.stringPreferencesKey
import org.bonchhub.community.feature.tasks.domain.TaskListOptions
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class TaskListPreferences @Inject constructor(
    private val dataStore: DataStore<Preferences>,
) {
    val options: Flow<TaskListOptions> = dataStore.data.map { preferences ->
        TaskListOptions(
            grouping = TaskListOptions.Grouping.entries.firstOrNull { it.name == preferences[GROUPING] }
                ?: TaskListOptions.Grouping.BY_DUE,
            showsCompleted = preferences[SHOWS_COMPLETED] ?: true,
            onlyLessonTasks = preferences[ONLY_LESSONS] ?: false,
        )
    }.distinctUntilChanged()

    val completedExpanded: Flow<Boolean> = dataStore.data.map { it[COMPLETED_EXPANDED] ?: false }.distinctUntilChanged()

    suspend fun setOptions(options: TaskListOptions) {
        dataStore.edit {
            it[GROUPING] = options.grouping.name
            it[SHOWS_COMPLETED] = options.showsCompleted
            it[ONLY_LESSONS] = options.onlyLessonTasks
        }
    }

    suspend fun setCompletedExpanded(expanded: Boolean) {
        dataStore.edit { it[COMPLETED_EXPANDED] = expanded }
    }

    private companion object {
        val GROUPING = stringPreferencesKey("tasks_grouping")
        val SHOWS_COMPLETED = booleanPreferencesKey("tasks_shows_completed")
        val ONLY_LESSONS = booleanPreferencesKey("tasks_only_lessons")
        val COMPLETED_EXPANDED = booleanPreferencesKey("tasks_completed_expanded")
    }
}

package org.bonchhub.community.feature.teacherchats.data

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import org.bonchhub.community.feature.teacherchats.domain.GroupFileFolder
import org.bonchhub.community.feature.teacherchats.domain.GroupFilesGrouping
import org.bonchhub.community.feature.teacherchats.domain.GroupFilesSort
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class GroupFilesPreferences @Inject constructor(
    private val dataStore: DataStore<Preferences>,
) {
    val sort: Flow<GroupFilesSort> = dataStore.data.map { preferences ->
        preferences[SORT]?.let { name -> GroupFilesSort.entries.firstOrNull { it.name == name } }
            ?: GroupFilesSort.NEWEST
    }

    val grouping: Flow<GroupFilesGrouping> = dataStore.data.map { preferences ->
        preferences[GROUPING]?.let { name -> GroupFilesGrouping.entries.firstOrNull { it.name == name } }
            ?: GroupFilesGrouping.DATE
    }

    val folder: Flow<GroupFileFolder> = dataStore.data.map { preferences ->
        val tree = preferences[FOLDER_TREE]
        if (tree.isNullOrEmpty()) GroupFileFolder.Downloads else GroupFileFolder.Picked(tree, preferences[FOLDER_LABEL].orEmpty())
    }

    suspend fun setFolder(folder: GroupFileFolder) {
        dataStore.edit { preferences ->
            when (folder) {
                GroupFileFolder.Downloads -> {
                    preferences.remove(FOLDER_TREE)
                    preferences.remove(FOLDER_LABEL)
                }
                is GroupFileFolder.Picked -> {
                    preferences[FOLDER_TREE] = folder.treeUri
                    preferences[FOLDER_LABEL] = folder.label
                }
            }
        }
    }

    suspend fun setSort(sort: GroupFilesSort) {
        dataStore.edit { it[SORT] = sort.name }
    }

    suspend fun setGrouping(grouping: GroupFilesGrouping) {
        dataStore.edit { it[GROUPING] = grouping.name }
    }

    private companion object {
        val SORT = stringPreferencesKey("group_files_sort")
        val GROUPING = stringPreferencesKey("group_files_grouping")
        val FOLDER_TREE = stringPreferencesKey("group_files_folder_tree")
        val FOLDER_LABEL = stringPreferencesKey("group_files_folder_label")
    }
}

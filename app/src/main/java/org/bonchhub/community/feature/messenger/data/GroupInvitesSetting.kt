package org.bonchhub.community.feature.messenger.data

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.stringPreferencesKey
import org.bonchhub.community.core.preferences.editAccountPreferences
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

enum class GroupInvitePolicy(val wireName: String) {
    EVERYONE("everyone"),

    FRIENDS("friends"),
    NOBODY("nobody"),
    ;

    companion object {
        fun of(wireName: String?): GroupInvitePolicy = entries.firstOrNull { it.wireName == wireName } ?: EVERYONE
    }
}

@Singleton
class GroupInvitesSetting @Inject constructor(
    private val dataStore: DataStore<Preferences>,
) {
    val policy: Flow<GroupInvitePolicy> = dataStore.data
        .map { GroupInvitePolicy.of(it[KEY]) }
        .distinctUntilChanged()

    suspend fun set(policy: GroupInvitePolicy) {
        dataStore.editAccountPreferences { it[KEY] = policy.wireName }
    }

    private companion object {
        val KEY = stringPreferencesKey("messaging_group_invites")
    }
}

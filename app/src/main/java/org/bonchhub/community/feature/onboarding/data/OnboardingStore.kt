package org.bonchhub.community.feature.onboarding.data

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class OnboardingStore @Inject constructor(
    private val dataStore: DataStore<Preferences>,
) {
    suspend fun seenRelease(): String? = dataStore.data
        .catch { error -> if (error is IOException) emit(emptyPreferences()) else throw error }
        .map { it[SEEN_RELEASE] }
        .first()

    suspend fun markCompleted(releaseKey: String) {
        dataStore.edit { it[SEEN_RELEASE] = releaseKey }
    }

    private companion object {
        val SEEN_RELEASE = stringPreferencesKey("onboarding_seen_release")
    }
}

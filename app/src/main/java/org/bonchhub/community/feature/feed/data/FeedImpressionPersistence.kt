package org.bonchhub.community.feature.feed.data

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import org.bonchhub.community.feature.feed.domain.FeedImpressionSnapshot
import kotlinx.coroutines.flow.first
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import javax.inject.Inject
import javax.inject.Singleton

private val PendingViews = stringPreferencesKey("feed_pending_views")

@Singleton
class FeedImpressionPersistence @Inject constructor(
    private val dataStore: DataStore<Preferences>,
    private val json: Json,
) {
    suspend fun read(): FeedImpressionSnapshot? {
        val raw = dataStore.data.first()[PendingViews] ?: return null
        return try {
            json.decodeFromString(FeedImpressionSnapshot.serializer(), raw)
        } catch (_: SerializationException) {
            null
        } catch (_: IllegalArgumentException) {
            null
        }
    }

    suspend fun write(snapshot: FeedImpressionSnapshot?) {
        dataStore.edit { preferences ->
            if (snapshot == null) {
                preferences.remove(PendingViews)
            } else {
                preferences[PendingViews] = json.encodeToString(FeedImpressionSnapshot.serializer(), snapshot)
            }
        }
    }
}

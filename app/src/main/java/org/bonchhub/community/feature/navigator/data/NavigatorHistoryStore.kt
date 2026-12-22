package org.bonchhub.community.feature.navigator.data

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import org.bonchhub.community.core.preferences.editAccountPreferences as edit
import androidx.datastore.preferences.core.stringPreferencesKey
import org.bonchhub.community.feature.navigator.domain.Campus
import org.bonchhub.community.feature.navigator.domain.MapNodeId
import org.bonchhub.community.feature.navigator.domain.RouteOptions
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class NavigatorHistoryStore @Inject constructor(
    private val dataStore: DataStore<Preferences>,
) {
    val recentPlaceIds: Flow<List<MapNodeId>> =
        dataStore.data.map { decode(it[RECENT_PLACES].orEmpty()) }.distinctUntilChanged()

    val favoritePlaceIds: Flow<List<MapNodeId>> =
        dataStore.data.map { decode(it[FAVORITE_PLACES].orEmpty()) }.distinctUntilChanged()

    val campus: Flow<Campus> = dataStore.data.map { Campus.of(it[CAMPUS]) ?: Campus.BOLSHEVIKOV }
        .distinctUntilChanged()

    val routeOptions: Flow<RouteOptions> = dataStore.data.map { preferences ->
        RouteOptions(
            mode = RouteOptions.Mode.of(preferences[ROUTE_MODE]),
            avoidsOutdoor = preferences[AVOIDS_OUTDOOR] ?: false,
        )
    }.distinctUntilChanged()

    suspend fun recordVisit(id: MapNodeId) {
        dataStore.edit { it[RECENT_PLACES] = encode(recentPlacesAfter(decode(it[RECENT_PLACES].orEmpty()), id)) }
    }

    suspend fun clearRecents() {
        dataStore.edit { it.remove(RECENT_PLACES) }
    }

    suspend fun setFavorite(id: MapNodeId, isFavorite: Boolean) {
        dataStore.edit {
            val existing = decode(it[FAVORITE_PLACES].orEmpty()) - id
            it[FAVORITE_PLACES] = encode(if (isFavorite) listOf(id) + existing else existing)
        }
    }

    suspend fun setRouteOptions(options: RouteOptions) {
        dataStore.edit {
            it[ROUTE_MODE] = options.mode.key
            it[AVOIDS_OUTDOOR] = options.avoidsOutdoor
        }
    }

    suspend fun setCampus(campus: Campus) {
        dataStore.edit { it[CAMPUS] = campus.key }
    }

    internal companion object {
        fun recentPlacesAfter(existing: List<MapNodeId>, chosen: MapNodeId): List<MapNodeId> =
            (listOf(chosen) + existing).distinct().take(RECENT_PLACE_LIMIT)

        const val RECENT_PLACE_LIMIT = 12

        private const val RECORD_SEPARATOR = "\u001E"

        private val RECENT_PLACES = stringPreferencesKey("navigator_recent_places")
        private val FAVORITE_PLACES = stringPreferencesKey("navigator_favorite_places")
        private val ROUTE_MODE = stringPreferencesKey("navigator_route_mode")
        private val AVOIDS_OUTDOOR = booleanPreferencesKey("navigator_avoids_outdoor")
        private val CAMPUS = stringPreferencesKey("navigator_campus")

        fun decode(value: String): List<MapNodeId> =
            value.split(RECORD_SEPARATOR).filter(String::isNotEmpty).map(::MapNodeId)

        fun encode(ids: List<MapNodeId>): String = ids.joinToString(RECORD_SEPARATOR) { it.value }
    }
}

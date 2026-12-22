package org.bonchhub.community.feature.search.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import org.bonchhub.community.core.coroutines.IoDispatcher
import org.bonchhub.community.feature.search.domain.LocalSearchCatalog
import org.bonchhub.community.feature.search.domain.SearchItem
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import javax.inject.Inject
import javax.inject.Singleton

private val Context.searchDataStore: DataStore<Preferences> by preferencesDataStore(name = "search")

@Singleton
class SearchHistoryStore @Inject constructor(
    @param:ApplicationContext private val context: Context,
    @param:IoDispatcher private val ioDispatcher: CoroutineDispatcher,
) {
    private val json = Json { ignoreUnknownKeys = true }
    private val lock = Mutex()
    private val serializer = ListSerializer(StoredSearchItem.serializer())

    fun observe(userId: String?): Flow<List<SearchItem>> = context.searchDataStore.data
        .map { preferences -> decode(preferences[key(userId)]) }
        .distinctUntilChanged()

    suspend fun record(userId: String?, item: SearchItem) = edit(userId) { items ->
        (listOf(item.forHistory()) + items.filter { it.id != item.id }).take(CAPACITY)
    }

    suspend fun remove(userId: String?, item: SearchItem) = edit(userId) { items -> items.filter { it.id != item.id } }

    suspend fun clear(userId: String?) = edit(userId) { emptyList() }

    private suspend fun edit(userId: String?, change: (List<SearchItem>) -> List<SearchItem>) = withContext(ioDispatcher) {
        lock.withLock {
            context.searchDataStore.edit { preferences ->
                val key = key(userId)
                val next = change(decode(preferences[key]))
                preferences.asMap().keys.filter { it.name.startsWith(KEY_PREFIX) && it != key }.forEach { preferences.remove(it) }
                if (next.isEmpty()) {
                    preferences.remove(key)
                } else {
                    preferences[key] = json.encodeToString(serializer, next.map(StoredSearchItem::of))
                }
            }
        }
    }

    private fun decode(raw: String?): List<SearchItem> {
        if (raw == null) return emptyList()
        return runCatching { json.decodeFromString(serializer, raw) }.getOrDefault(emptyList()).map { it.toItem() }
    }

    private fun key(userId: String?): Preferences.Key<String> =
        stringPreferencesKey(KEY_PREFIX + (userId?.takeIf { it.isNotEmpty() } ?: GUEST))

    private companion object {
        const val KEY_PREFIX = "recents."
        const val GUEST = "guest"
        const val CAPACITY = 8
    }
}

const val SEARCH_RECENTS_SHOWN = 6

@Serializable
internal class StoredSearchItem(
    val id: String,
    val kind: String,
    val title: String,
    val subtitle: String? = null,
    val path: List<String> = emptyList(),
    val icon: String? = null,
    val color: String? = null,
    val link: String? = null,
    val action: String? = null,
    val userId: String? = null,
    val username: String? = null,
    val avatarUrl: String? = null,
    val isGroup: Boolean? = null,
    val teacherId: Int? = null,
    val photoUrl: String? = null,
) {
    fun toItem() = SearchItem(
        id = id, kind = kind, title = title, subtitle = subtitle, path = path, icon = icon, color = color,
        link = link, action = action, userId = userId, username = username, avatarUrl = avatarUrl,
        isGroup = isGroup, teacherId = teacherId, photoUrl = photoUrl,
    )

    companion object {
        fun of(item: SearchItem) = StoredSearchItem(
            id = item.id, kind = item.kind, title = item.title, subtitle = item.subtitle, path = item.path,
            icon = item.icon, color = item.color, link = item.link, action = item.action, userId = item.userId,
            username = item.username, avatarUrl = item.avatarUrl, isGroup = item.isGroup,
            teacherId = item.teacherId, photoUrl = item.photoUrl,
        )
    }
}

@Singleton
class SearchCatalogSource @Inject constructor(
    @param:ApplicationContext private val context: Context,
    @param:IoDispatcher private val ioDispatcher: CoroutineDispatcher,
) {
    private val lock = Mutex()
    private var catalog: LocalSearchCatalog? = null

    suspend fun catalog(): LocalSearchCatalog = catalog ?: withContext(ioDispatcher) {
        lock.withLock {
            catalog ?: LocalSearchCatalog.parse(
                context.assets.open(CATALOG_ASSET).bufferedReader().use { it.readText() },
            ).also { catalog = it }
        }
    }

    private companion object {
        const val CATALOG_ASSET = "search/catalog.json"
    }
}

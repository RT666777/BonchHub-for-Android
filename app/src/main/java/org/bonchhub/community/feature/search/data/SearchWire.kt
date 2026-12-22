package org.bonchhub.community.feature.search.data

import org.bonchhub.community.core.network.SessionClient
import org.bonchhub.community.feature.search.domain.SEARCH_QUERY_MAX_LENGTH
import org.bonchhub.community.feature.search.domain.SearchCorrection
import org.bonchhub.community.feature.search.domain.SearchItem
import org.bonchhub.community.feature.search.domain.SearchRange
import org.bonchhub.community.feature.search.domain.SearchResponse
import org.bonchhub.community.feature.search.domain.SearchSection
import org.bonchhub.community.feature.search.domain.SearchSectionId
import org.bonchhub.community.feature.search.domain.SearchSnippet
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.intOrNull
import retrofit2.Retrofit
import retrofit2.http.GET
import retrofit2.http.Query
import javax.inject.Inject
import javax.inject.Singleton

interface SearchApi {
    @GET("search")
    suspend fun search(
        @Query("q") query: String,
        @Query("scope") scope: String? = null,
        @Query("limit") limit: Int? = null,
        @Query("cursor") cursor: String? = null,
    ): JsonObject
}

@Singleton
class SearchRemoteDataSource @Inject constructor(private val api: SearchApi) {
    suspend fun search(
        query: String,
        scope: SearchSectionId? = null,
        limit: Int? = null,
        cursor: String? = null,
    ): SearchResponse = searchResponseOf(
        api.search(query.take(SEARCH_QUERY_MAX_LENGTH), scope?.wire, limit, cursor),
    )
}

fun searchResponseOf(json: JsonObject): SearchResponse = SearchResponse(
    query = json.text("query").orEmpty(),
    correction = (json["correction"] as? JsonObject)?.let { correction ->
        val text = correction.text("text") ?: return@let null
        SearchCorrection(text = text, kind = correction.text("kind").orEmpty())
    },
    topHit = (json["topHit"] as? JsonObject)?.let(::searchItemOf),
    sections = (json["sections"] as? JsonArray).orEmpty().mapNotNull { (it as? JsonObject)?.let(::searchSectionOf) }
        .filter { it.items.isNotEmpty() },
    partial = (json["partial"] as? JsonArray).orEmpty().mapNotNull { SearchSectionId.of((it as? JsonPrimitive)?.contentOrNullSafe()) },
)

private fun searchSectionOf(json: JsonObject): SearchSection? {
    val id = SearchSectionId.of(json.text("id")) ?: return null
    val items = (json["items"] as? JsonArray).orEmpty().mapNotNull { (it as? JsonObject)?.let(::searchItemOf) }
    return SearchSection(
        id = id,
        title = json.text("title") ?: return null,
        items = items,
        total = json.number("total") ?: items.size,
        hasMore = (json["hasMore"] as? JsonPrimitive)?.booleanOrNull ?: false,
        nextCursor = json.text("nextCursor"),
    )
}

fun searchItemOf(json: JsonObject): SearchItem? {
    val id = json.text("id") ?: return null
    val kind = json.text("kind") ?: return null
    val title = json.text("title") ?: return null
    return SearchItem(
        id = id,
        kind = kind,
        title = title,
        titleHighlights = rangesOf(json["titleHighlights"]),
        subtitle = json.text("subtitle"),
        path = (json["path"] as? JsonArray).orEmpty().mapNotNull { (it as? JsonPrimitive)?.contentOrNullSafe() },
        icon = json.text("icon"),
        color = json.text("color"),
        link = json.text("link"),
        action = json.text("action"),
        locked = json.text("locked"),
        snippet = (json["snippet"] as? JsonObject)?.let { snippet ->
            val text = snippet.text("text") ?: return@let null
            SearchSnippet(text, rangesOf(snippet["highlights"]))
        },
        userId = json.text("userId"),
        username = json.text("username"),
        avatarUrl = json.text("avatarUrl"),
        isGroup = (json["isGroup"] as? JsonPrimitive)?.booleanOrNull,
        sentAt = json.text("sentAt"),
        date = json.text("date"),
        fileName = json.text("fileName"),
        teacherId = json.number("teacherId"),
        photoUrl = json.text("photoUrl"),
    )
}

private fun rangesOf(element: JsonElement?): List<SearchRange> = (element as? JsonArray).orEmpty().mapNotNull { pair ->
    val bounds = (pair as? JsonArray)?.takeIf { it.size == 2 } ?: return@mapNotNull null
    val start = (bounds[0] as? JsonPrimitive)?.intOrNull ?: return@mapNotNull null
    val end = (bounds[1] as? JsonPrimitive)?.intOrNull ?: return@mapNotNull null
    SearchRange(start, end).takeIf { start in 0 until end }
}

private fun JsonObject.text(key: String): String? =
    (get(key) as? JsonPrimitive)?.contentOrNullSafe()?.takeIf { it.isNotEmpty() }

private fun JsonObject.number(key: String): Int? {
    val primitive = get(key) as? JsonPrimitive ?: return null
    return primitive.intOrNull ?: primitive.contentOrNullSafe()?.toIntOrNull()
}

private fun JsonPrimitive.contentOrNullSafe(): String? = if (this is JsonNull) null else content

@Module
@InstallIn(SingletonComponent::class)
object SearchDataModule {
    @Provides
    @Singleton
    fun provideSearchApi(@SessionClient retrofit: Retrofit): SearchApi = retrofit.create(SearchApi::class.java)
}

package org.bonchhub.community.feature.spotlight.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import org.bonchhub.community.BuildConfig
import org.bonchhub.community.core.network.CLIENT_PLATFORM
import org.bonchhub.community.core.network.SessionClient
import org.bonchhub.community.feature.spotlight.domain.QueuedSpotlightEvent
import org.bonchhub.community.feature.spotlight.domain.Spotlight
import org.bonchhub.community.feature.spotlight.domain.SpotlightAction
import org.bonchhub.community.feature.spotlight.domain.SpotlightAnswer
import org.bonchhub.community.feature.spotlight.domain.SpotlightFieldKind
import org.bonchhub.community.feature.spotlight.domain.SpotlightForm
import org.bonchhub.community.feature.spotlight.domain.SpotlightFormField
import org.bonchhub.community.feature.spotlight.domain.SpotlightEvent
import org.bonchhub.community.feature.spotlight.domain.SpotlightEventStore
import org.bonchhub.community.feature.spotlight.domain.SpotlightRemoteDataSource
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.flow.first
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import retrofit2.Retrofit
import retrofit2.http.Body
import retrofit2.http.POST
import retrofit2.http.Path
import javax.inject.Inject
import javax.inject.Singleton

interface SpotlightApi {
    @POST("spotlights/pending")
    suspend fun pending(@Body request: PendingSpotlightsRequest): PendingSpotlightsDto

    @POST("spotlights/{id}/events")
    suspend fun report(@Path("id") spotlightId: Int, @Body request: SpotlightEventRequest)

    @POST("spotlights/{id}/response")
    suspend fun respond(@Path("id") spotlightId: Int, @Body request: SpotlightResponseRequest)
}

@Serializable
data class PendingSpotlightsRequest(val platform: String, val appVersion: String, val features: List<String>)

internal val SPOTLIGHT_FEATURES = listOf("forms")

@Serializable
data class SpotlightResponseRequest(
    val answers: Map<String, JsonElement>,
    val platform: String,
    val appVersion: String,
)

internal fun Map<String, SpotlightAnswer>.toWire(): Map<String, JsonElement> = mapValues { (_, answer) ->
    when (answer) {
        is SpotlightAnswer.Text -> JsonPrimitive(answer.text)
        is SpotlightAnswer.Flag -> JsonPrimitive(answer.value)
    }
}

@Serializable
data class SpotlightEventRequest(val event: SpotlightEvent)

@Serializable
data class PendingSpotlightsDto(val spotlights: List<SpotlightDto> = emptyList())

@Serializable
data class SpotlightDto(
    val id: Int,
    val trigger: String = "",
    val eyebrow: String? = null,
    val title: String = "",
    val body: String = "",
    val image: SpotlightImageDto? = null,
    val action: SpotlightActionDto? = null,
    val form: SpotlightFormDto? = null,
)

@Serializable
data class SpotlightFormDto(
    val fields: List<SpotlightFormFieldDto> = emptyList(),
    val submitTitle: String? = null,
    val successTitle: String? = null,
    val successBody: String? = null,
)

@Serializable
data class SpotlightFormFieldDto(
    val key: String = "",
    val kind: String = "",
    val label: String = "",
    val placeholder: String? = null,
    val required: Boolean = false,
    val options: List<String>? = null,
    val value: JsonElement? = null,
)

@Serializable
data class SpotlightImageDto(val url: String = "")

@Serializable
data class SpotlightActionDto(val title: String = "", val link: String = "")

internal fun PendingSpotlightsDto.toDomain(): List<Spotlight> = spotlights
    .filter { it.title.isNotBlank() }
    .map { dto ->
        Spotlight(
            id = dto.id,
            trigger = dto.trigger.trim(),
            eyebrow = dto.eyebrow?.trim()?.takeIf(String::isNotEmpty),
            title = dto.title.trim(),
            body = dto.body.trim(),
            imageUrl = dto.image?.url?.trim()?.takeIf(String::isNotEmpty),
            action = dto.action
                ?.let { SpotlightAction(title = it.title.trim(), link = it.link.trim()) }
                ?.takeIf { it.title.isNotEmpty() && it.link.isNotEmpty() },
            form = dto.form?.toDomain(),
        )
    }

private fun SpotlightFormDto.toDomain(): SpotlightForm? {
    val fields = fields.filter { it.key.isNotBlank() }.map { dto ->
        val kind = SpotlightFieldKind.ofWire(dto.kind)
        SpotlightFormField(
            key = dto.key,
            kind = kind,
            label = dto.label.trim(),
            placeholder = dto.placeholder?.trim()?.takeIf(String::isNotEmpty),
            required = dto.required,
            options = if (kind == SpotlightFieldKind.CHOICE) dto.options.orEmpty() else emptyList(),
            value = (dto.value as? JsonPrimitive)?.let { value ->
                when {
                    value.isString -> SpotlightAnswer.Text(value.content)
                    else -> value.booleanOrNull?.let(SpotlightAnswer::Flag)
                }
            },
        )
    }
    if (fields.none { it.kind != SpotlightFieldKind.CONSENT }) return null
    return SpotlightForm(
        fields = fields,
        submitTitle = submitTitle?.trim()?.takeIf(String::isNotEmpty),
        successTitle = successTitle?.trim()?.takeIf(String::isNotEmpty),
        successBody = successBody?.trim()?.takeIf(String::isNotEmpty),
    )
}

@Singleton
class RetrofitSpotlightRemoteDataSource @Inject constructor(
    private val api: SpotlightApi,
) : SpotlightRemoteDataSource {
    override suspend fun pending(): List<Spotlight> =
        api.pending(
            PendingSpotlightsRequest(
                platform = CLIENT_PLATFORM,
                appVersion = BuildConfig.VERSION_NAME,
                features = SPOTLIGHT_FEATURES,
            ),
        ).toDomain()

    override suspend fun report(spotlightId: Int, event: SpotlightEvent) =
        api.report(spotlightId, SpotlightEventRequest(event))

    override suspend fun submit(spotlightId: Int, answers: Map<String, SpotlightAnswer>) =
        api.respond(
            spotlightId,
            SpotlightResponseRequest(
                answers = answers.toWire(),
                platform = CLIENT_PLATFORM,
                appVersion = BuildConfig.VERSION_NAME,
            ),
        )
}

@Singleton
class MockSpotlightRemoteDataSource @Inject constructor() : SpotlightRemoteDataSource {
    override suspend fun pending(): List<Spotlight> = emptyList()

    override suspend fun report(spotlightId: Int, event: SpotlightEvent) = Unit

    override suspend fun submit(spotlightId: Int, answers: Map<String, SpotlightAnswer>) = Unit
}

private val Context.spotlightDataStore: DataStore<Preferences> by preferencesDataStore(name = "spotlight")

private val UNSENT_EVENTS = stringPreferencesKey("unsent_events")

@Singleton
class DataStoreSpotlightEventStore @Inject constructor(
    @param:ApplicationContext private val context: Context,
) : SpotlightEventStore {
    private val serializer = ListSerializer(QueuedSpotlightEvent.serializer())

    override suspend fun read(): List<QueuedSpotlightEvent> {
        val raw = context.spotlightDataStore.data.first()[UNSENT_EVENTS] ?: return emptyList()
        return runCatching { Json.decodeFromString(serializer, raw) }.getOrDefault(emptyList())
    }

    override suspend fun write(events: List<QueuedSpotlightEvent>) {
        context.spotlightDataStore.edit { preferences ->
            if (events.isEmpty()) {
                preferences.remove(UNSENT_EVENTS)
            } else {
                preferences[UNSENT_EVENTS] = Json.encodeToString(serializer, events)
            }
        }
    }
}

@Module
@InstallIn(SingletonComponent::class)
object SpotlightDataModule {
    @Provides
    @Singleton
    fun provideSpotlightApi(@SessionClient retrofit: Retrofit): SpotlightApi =
        retrofit.create(SpotlightApi::class.java)

    @Provides
    @Singleton
    fun provideSpotlightRemoteDataSource(
        mock: dagger.Lazy<MockSpotlightRemoteDataSource>,
        real: dagger.Lazy<RetrofitSpotlightRemoteDataSource>,
    ): SpotlightRemoteDataSource = if (BuildConfig.USE_MOCK_DATA) mock.get() else real.get()
}

@Module
@InstallIn(SingletonComponent::class)
abstract class SpotlightBindingsModule {
    @Binds
    abstract fun bindSpotlightEventStore(impl: DataStoreSpotlightEventStore): SpotlightEventStore
}

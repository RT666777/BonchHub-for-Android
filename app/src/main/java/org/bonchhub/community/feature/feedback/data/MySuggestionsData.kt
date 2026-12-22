package org.bonchhub.community.feature.feedback.data

import org.bonchhub.community.BuildConfig
import org.bonchhub.community.core.time.parseServerTimestamp
import org.bonchhub.community.core.video.data.VideoMediaDto
import org.bonchhub.community.feature.feedback.domain.Suggestion
import org.bonchhub.community.feature.feedback.domain.SuggestionStatus
import org.bonchhub.community.feature.feedback.domain.SuggestionStatusEvent
import org.bonchhub.community.feature.feedback.domain.SuggestionVideo
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import retrofit2.http.POST

interface MySuggestionsApi {
    @POST("suggestions/my")
    suspend fun mySuggestions(): List<MySuggestionDto>
}

@Serializable
data class MySuggestionDto(
    val id: Int = 0,
    val text: String = "",
    val images: List<String> = emptyList(),
    val videos: List<VideoMediaDto> = emptyList(),
    val status: String = "",
    @SerialName("created_at") val createdAt: String = "",
    @SerialName("updated_at") val updatedAt: String = "",
    val events: List<SuggestionStatusEventDto> = emptyList(),
)

@Serializable
data class SuggestionStatusEventDto(
    val status: String = "",
    val comment: String? = null,
    @SerialName("created_at") val createdAt: String = "",
)

internal fun List<MySuggestionDto>.toDomain(): List<Suggestion> = map { dto ->
    Suggestion(
        id = dto.id,
        text = dto.text.trim(),
        imagePaths = dto.images,
        videos = dto.videos.map { video ->
            SuggestionVideo(
                id = video.id,
                durationMs = video.durationMs ?: 0,
                width = video.width,
                height = video.height,
            )
        },
        status = SuggestionStatus.of(dto.status),
        rawStatus = dto.status,
        createdAt = parseServerTimestamp(dto.createdAt),
        updatedAt = parseServerTimestamp(dto.updatedAt),
        events = dto.events.map { event ->
            SuggestionStatusEvent(
                status = SuggestionStatus.of(event.status),
                rawStatus = event.status,
                comment = event.comment?.trim()?.takeIf(String::isNotEmpty),
                at = parseServerTimestamp(event.createdAt),
            )
        },
    )
}

fun suggestionImageUrl(path: String): String =
    "${BuildConfig.BASE_URL.trimEnd('/')}/suggestions/media?file_path=$path"

fun suggestionVideoImageUrl(videoId: Long, variant: String = "thumbnail"): String =
    "${BuildConfig.BASE_URL.trimEnd('/')}/suggestions/videos/$videoId/$variant"

internal fun mockSuggestions(nowIso: (daysAgo: Long) -> String): List<MySuggestionDto> = listOf(
    MySuggestionDto(
        id = 42,
        text = "Хочу видеть на виджете следующую пару, а не только первую за день — по утрам это разные вещи.",
        status = SuggestionStatus.IN_PROGRESS.wireName,
        createdAt = nowIso(9),
        updatedAt = nowIso(1),
        events = listOf(
            SuggestionStatusEventDto(status = "new", createdAt = nowIso(9)),
            SuggestionStatusEventDto(
                status = "accepted",
                comment = "Хорошая идея, добавим в ближайшее обновление.",
                createdAt = nowIso(6),
            ),
            SuggestionStatusEventDto(status = "in_progress", createdAt = nowIso(1)),
        ),
    ),
    MySuggestionDto(
        id = 37,
        text = "Добавьте тёмную тему для карты корпуса.",
        status = SuggestionStatus.REJECTED.wireName,
        createdAt = nowIso(30),
        updatedAt = nowIso(24),
        events = listOf(
            SuggestionStatusEventDto(status = "new", createdAt = nowIso(30)),
            SuggestionStatusEventDto(status = "accepted", createdAt = nowIso(28)),
            SuggestionStatusEventDto(
                status = "rejected",
                comment = "Карта уже перекрашивается под тему приложения — похоже, у вас старая версия.",
                createdAt = nowIso(24),
            ),
        ),
    ),
)

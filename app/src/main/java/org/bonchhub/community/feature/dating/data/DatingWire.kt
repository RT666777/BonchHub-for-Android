package org.bonchhub.community.feature.dating.data

import org.bonchhub.community.feature.dating.domain.DatingAcademic
import org.bonchhub.community.feature.dating.domain.DatingAudience
import org.bonchhub.community.feature.dating.domain.DatingDeckPage
import org.bonchhub.community.feature.dating.domain.DatingFilters
import org.bonchhub.community.feature.dating.domain.DatingGender
import org.bonchhub.community.feature.dating.domain.DatingIncomingLike
import org.bonchhub.community.feature.dating.domain.DatingLikeResult
import org.bonchhub.community.feature.dating.domain.DatingLikeTarget
import org.bonchhub.community.feature.dating.domain.DatingLikesPage
import org.bonchhub.community.feature.dating.domain.DatingMatch
import org.bonchhub.community.feature.dating.domain.DatingMode
import org.bonchhub.community.feature.dating.domain.DatingOwnProfile
import org.bonchhub.community.feature.dating.domain.DatingPhoto
import org.bonchhub.community.feature.dating.domain.DatingProfile
import org.bonchhub.community.feature.dating.domain.DatingProfileDraft
import org.bonchhub.community.feature.dating.domain.DatingProfileStatus
import org.bonchhub.community.feature.dating.domain.DatingPromptAnswer
import org.bonchhub.community.feature.dating.domain.DatingQuota
import org.bonchhub.community.feature.dating.domain.DatingSentLike
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import java.time.Instant
import java.time.LocalDate
import java.time.OffsetDateTime
import java.time.format.DateTimeFormatter

@Serializable
data class DatingPhotoDto(
    val id: String,
    val url: String,
    val fullUrl: String? = null,
)

@Serializable
data class DatingAnswerDto(
    val promptId: String,
    val answer: String,
)

@Serializable
data class DatingAcademicDto(
    val faculty: String? = null,
    val course: Int? = null,
)

@Serializable
data class DatingTargetDto(
    val kind: String,
    val id: String,
)

@Serializable
data class DatingQuotaDto(
    val limit: Int,
    val remaining: Int,
    val resetsAt: String,
)

@Serializable
data class DatingProfileDto(
    val id: String,
    val firstName: String,
    val age: Int,
    val modes: List<String> = emptyList(),
    val photos: List<DatingPhotoDto> = emptyList(),
    val about: String = "",
    val answers: List<DatingAnswerDto> = emptyList(),
    val interestIds: List<String> = emptyList(),
    val academic: DatingAcademicDto? = null,
    val isVerifiedStudent: Boolean = false,
)

@Serializable
data class DatingOwnEnvelopeDto(
    val profile: DatingOwnProfileDto? = null,
)

@Serializable
data class DatingOwnContentDto(
    val modes: List<String> = emptyList(),
    val birthDate: String? = null,
    val gender: String? = null,
    val audience: String? = null,
    val photos: List<DatingPhotoDto> = emptyList(),
    val answers: List<DatingAnswerDto> = emptyList(),
    val interestIds: List<String> = emptyList(),
    val about: String = "",
    val showsAcademic: Boolean = true,
    val hidesFromClassmates: Boolean = false,
)

@Serializable
data class DatingOwnProfileDto(
    val userId: String,
    val firstName: String = "",
    val content: DatingOwnContentDto,
    val status: String = "active",
    val moderationReason: String? = null,
    val academic: DatingAcademicDto? = null,
    val isVerifiedStudent: Boolean = false,
    val createdAt: String? = null,
)

@Serializable
data class DatingDeckDto(
    val profiles: List<DatingProfileDto> = emptyList(),
    val nextCursor: String? = null,
    val quota: DatingQuotaDto,
    val hasSkipped: Boolean = false,
)

@Serializable
data class DatingMatchDto(
    val id: String,
    val profile: DatingProfileDto,
    val target: DatingTargetDto,
    val startedByMe: Boolean = false,
    val comment: String? = null,
    val mode: String = "",
    val peerUserId: String? = null,
    val createdAt: String,
)

@Serializable
data class DatingLikeResultDto(
    val result: String,
    val match: DatingMatchDto? = null,
    val quota: DatingQuotaDto,
)

@Serializable
data class DatingIncomingLikeDto(
    val id: String,
    val profile: DatingProfileDto,
    val target: DatingTargetDto,
    val comment: String? = null,
    val mode: String = "",
    val createdAt: String,
    val isNew: Boolean = false,
)

@Serializable
data class DatingIncomingPageDto(
    val likes: List<DatingIncomingLikeDto> = emptyList(),
    val nextCursor: String? = null,
)

@Serializable
data class DatingMatchesDto(
    val matches: List<DatingMatchDto> = emptyList(),
)

@Serializable
data class DatingSentLikeDto(
    val id: String,
    val profile: DatingProfileDto,
    val target: DatingTargetDto,
    val comment: String? = null,
    val mode: String = "",
    val createdAt: String,
)

@Serializable
data class DatingSentLikesDto(
    val likes: List<DatingSentLikeDto> = emptyList(),
)

@Serializable
data class DatingBlockedDto(
    val profiles: List<DatingProfileDto> = emptyList(),
)

@Serializable
data class DatingProfileRequest(
    val modes: List<String>,
    val birthDate: String?,
    val gender: String?,
    val audience: String?,
    val photoIds: List<String>,
    val answers: List<DatingAnswerDto>,
    val interestIds: List<String>,
    val about: String,
    val showsAcademic: Boolean,
    val hidesFromClassmates: Boolean,
)

@Serializable
data class DatingPausedRequest(val paused: Boolean)

@Serializable
data class DatingLikeRequest(
    val userId: String,
    val target: DatingTargetDto,
    val comment: String?,
    val mode: String?,
)

@Serializable
data class DatingSkipRequest(val userId: String)

@Serializable
data class DatingSeenRequest(val ids: List<String>)

data class DatingDeckQuery(
    val mode: String?,
    val ageMin: Int,
    val ageMax: Int,
    val verifiedOnly: String?,
    val courses: String?,
)

fun DatingFilters.toDeckQuery(): DatingDeckQuery = DatingDeckQuery(
    mode = mode?.wireName,
    ageMin = ageMin,
    ageMax = ageMax,
    verifiedOnly = "true".takeIf { verifiedOnly },
    courses = courses.takeIf { it.isNotEmpty() }?.sorted()?.joinToString(","),
)

fun DatingProfileDraft.toRequest(): DatingProfileRequest = DatingProfileRequest(
    modes = modes.map { it.wireName },
    birthDate = birthDate?.format(DateTimeFormatter.ISO_LOCAL_DATE),
    gender = gender?.wireName,
    audience = audience?.wireName,
    photoIds = photos.map { it.id },
    answers = answers.map { DatingAnswerDto(promptId = it.promptId, answer = it.answer) },
    interestIds = interestIds,
    about = about,
    showsAcademic = showsAcademic,
    hidesFromClassmates = hidesFromClassmates,
)

fun DatingLikeTarget.toDto(): DatingTargetDto = when (this) {
    is DatingLikeTarget.Photo -> DatingTargetDto(kind = "photo", id = id)
    is DatingLikeTarget.Prompt -> DatingTargetDto(kind = "prompt", id = id)
}

internal fun parseWireInstant(raw: String?): Instant? {
    if (raw.isNullOrBlank()) return null
    return runCatching { Instant.parse(raw) }.getOrNull()
        ?: runCatching { OffsetDateTime.parse(raw).toInstant() }.getOrNull()
}

private fun requiredInstant(raw: String?, field: String): Instant =
    parseWireInstant(raw) ?: throw SerializationException("Неверная дата в поле $field: $raw")

internal fun parseBirthDate(raw: String?): LocalDate? =
    raw?.let { runCatching { LocalDate.parse(it.trim()) }.getOrNull() }

private fun List<String>.toModes(): List<DatingMode> = mapNotNull(DatingMode::of)

private fun String.toModeOrFriendship(): DatingMode = DatingMode.of(this) ?: DatingMode.FRIENDSHIP

fun DatingPhotoDto.toDomain(): DatingPhoto =
    DatingPhoto(id = id, url = url, fullUrl = fullUrl?.takeIf { it.isNotBlank() } ?: url)

fun DatingAnswerDto.toDomain(): DatingPromptAnswer = DatingPromptAnswer(promptId = promptId, answer = answer)

fun DatingAcademicDto.toDomain(): DatingAcademic? =
    DatingAcademic(faculty = faculty?.takeIf { it.isNotBlank() }, course = course).takeUnless { it.isEmpty }

fun DatingTargetDto.toDomain(): DatingLikeTarget =
    if (kind == "prompt") DatingLikeTarget.Prompt(id) else DatingLikeTarget.Photo(id)

fun DatingQuotaDto.toDomain(): DatingQuota =
    DatingQuota(limit = limit, remaining = remaining, resetsAt = requiredInstant(resetsAt, "resetsAt"))

fun DatingProfileDto.toDomain(): DatingProfile = DatingProfile(
    id = id,
    firstName = firstName,
    age = age,
    modes = modes.toModes(),
    photos = photos.map { it.toDomain() },
    about = about,
    answers = answers.map { it.toDomain() },
    interestIds = interestIds,
    academic = academic?.toDomain(),
    isVerifiedStudent = isVerifiedStudent,
)

fun DatingOwnProfileDto.toDomain(): DatingOwnProfile = DatingOwnProfile(
    userId = userId,
    firstName = firstName,
    content = DatingProfileDraft(
        modes = content.modes.toModes(),
        birthDate = parseBirthDate(content.birthDate),
        gender = DatingGender.of(content.gender),
        audience = DatingAudience.of(content.audience),
        photos = content.photos.map { it.toDomain() },
        answers = content.answers.map { it.toDomain() },
        interestIds = content.interestIds,
        about = content.about,
        showsAcademic = content.showsAcademic,
        hidesFromClassmates = content.hidesFromClassmates,
    ),
    status = when (status) {
        "paused" -> DatingProfileStatus.Paused
        "hidden" -> DatingProfileStatus.HiddenByModeration(moderationReason?.takeIf { it.isNotBlank() })
        else -> DatingProfileStatus.Active
    },
    academic = academic?.toDomain(),
    isVerifiedStudent = isVerifiedStudent,
    createdAt = parseWireInstant(createdAt),
)

fun DatingDeckDto.toDomain(): DatingDeckPage = DatingDeckPage(
    profiles = profiles.map { it.toDomain() },
    nextCursor = nextCursor,
    quota = quota.toDomain(),
    hasSkipped = hasSkipped,
)

fun DatingMatchDto.toDomain(): DatingMatch = DatingMatch(
    id = id,
    profile = profile.toDomain(),
    target = target.toDomain(),
    startedByMe = startedByMe,
    comment = comment,
    mode = mode.toModeOrFriendship(),
    peerUserId = peerUserId?.takeIf { it.isNotBlank() } ?: profile.id,
    createdAt = requiredInstant(createdAt, "createdAt"),
)

fun DatingLikeResultDto.toDomain(): DatingLikeResult {
    val quota = quota.toDomain()
    val match = match
    return if (result == "matched" && match != null) {
        DatingLikeResult.Matched(match.toDomain(), quota)
    } else {
        DatingLikeResult.Sent(quota)
    }
}

fun DatingIncomingLikeDto.toDomain(): DatingIncomingLike = DatingIncomingLike(
    id = id,
    profile = profile.toDomain(),
    target = target.toDomain(),
    comment = comment,
    mode = mode.toModeOrFriendship(),
    createdAt = requiredInstant(createdAt, "createdAt"),
    isNew = isNew,
)

fun DatingIncomingPageDto.toDomain(): DatingLikesPage =
    DatingLikesPage(likes = likes.map { it.toDomain() }, nextCursor = nextCursor)

fun DatingSentLikeDto.toDomain(): DatingSentLike = DatingSentLike(
    id = id,
    profile = profile.toDomain(),
    target = target.toDomain(),
    comment = comment,
    mode = mode.toModeOrFriendship(),
    createdAt = requiredInstant(createdAt, "createdAt"),
)

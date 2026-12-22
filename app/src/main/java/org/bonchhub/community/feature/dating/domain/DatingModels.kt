package org.bonchhub.community.feature.dating.domain

import androidx.compose.runtime.Immutable
import java.time.Instant
import java.time.LocalDate

enum class DatingMode(val wireName: String) {
    RELATIONSHIP("relationship"),
    FRIENDSHIP("friendship"),
    STUDY("study"),
    ;

    companion object {
        fun of(wire: String?): DatingMode? = entries.firstOrNull { it.wireName == wire }
    }
}

enum class DatingGender(val wireName: String) {
    MALE("male"),
    FEMALE("female"),
    ;

    companion object {
        fun of(wire: String?): DatingGender? = entries.firstOrNull { it.wireName == wire }
    }
}

enum class DatingAudience(val wireName: String) {
    MEN("men"),
    WOMEN("women"),
    EVERYONE("everyone"),
    ;

    fun accepts(gender: DatingGender?): Boolean = when (this) {
        EVERYONE -> true
        MEN -> gender == DatingGender.MALE
        WOMEN -> gender == DatingGender.FEMALE
    }

    companion object {
        fun of(wire: String?): DatingAudience? = entries.firstOrNull { it.wireName == wire }
    }
}

@Immutable
data class DatingPhoto(
    val id: String,
    val url: String,
    val fullUrl: String = url,
)

@Immutable
data class DatingPromptAnswer(
    val promptId: String,
    val answer: String,
)

@Immutable
data class DatingAcademic(
    val faculty: String? = null,
    val course: Int? = null,
) {
    val isEmpty: Boolean get() = faculty.isNullOrBlank() && course == null
}

@Immutable
data class DatingProfile(
    val id: String,
    val firstName: String,
    val age: Int,
    val modes: List<DatingMode>,
    val photos: List<DatingPhoto>,
    val about: String,
    val answers: List<DatingPromptAnswer>,
    val interestIds: List<String>,
    val academic: DatingAcademic?,
    val isVerifiedStudent: Boolean,
) {
    val mainPhoto: DatingPhoto? get() = photos.firstOrNull()
}

@Immutable
data class DatingProfileDraft(
    val modes: List<DatingMode> = emptyList(),
    val birthDate: LocalDate? = null,
    val gender: DatingGender? = null,
    val audience: DatingAudience? = null,
    val photos: List<DatingPhoto> = emptyList(),
    val answers: List<DatingPromptAnswer> = emptyList(),
    val interestIds: List<String> = emptyList(),
    val about: String = "",
    val showsAcademic: Boolean = true,
    val hidesFromClassmates: Boolean = false,
) {
    val isEmpty: Boolean get() = this == DatingProfileDraft()
}

sealed interface DatingProfileStatus {
    data object Active : DatingProfileStatus

    data object Paused : DatingProfileStatus

    data class HiddenByModeration(val reason: String?) : DatingProfileStatus
}

@Immutable
data class DatingOwnProfile(
    val userId: String,
    val firstName: String,
    val content: DatingProfileDraft,
    val status: DatingProfileStatus,
    val academic: DatingAcademic?,
    val isVerifiedStudent: Boolean,
    val createdAt: Instant?,
) {
    val isHiddenByModeration: Boolean get() = status is DatingProfileStatus.HiddenByModeration
}

sealed interface DatingLikeTarget {
    val id: String

    data class Photo(override val id: String) : DatingLikeTarget
    data class Prompt(override val id: String) : DatingLikeTarget
}

@Immutable
data class DatingIncomingLike(
    val id: String,
    val profile: DatingProfile,
    val target: DatingLikeTarget,
    val comment: String?,
    val mode: DatingMode,
    val createdAt: Instant,
    val isNew: Boolean,
)

@Immutable
data class DatingMatch(
    val id: String,
    val profile: DatingProfile,
    val target: DatingLikeTarget,
    val startedByMe: Boolean,
    val comment: String?,
    val mode: DatingMode,
    val peerUserId: String,
    val createdAt: Instant,
)

@Immutable
data class DatingSentLike(
    val id: String,
    val profile: DatingProfile,
    val target: DatingLikeTarget,
    val comment: String?,
    val mode: DatingMode,
    val createdAt: Instant,
)

@Immutable
data class DatingFilters(
    val mode: DatingMode? = null,
    val ageMin: Int = DatingRules.FILTER_AGE_MIN,
    val ageMax: Int = DatingRules.FILTER_AGE_MAX,
    val verifiedOnly: Boolean = false,
    val courses: Set<Int> = emptySet(),
) {
    val isDefault: Boolean get() = this == DatingFilters()
}

@Immutable
data class DatingQuota(
    val limit: Int,
    val remaining: Int,
    val resetsAt: Instant,
) {
    val isExhausted: Boolean get() = remaining <= 0
}

data class DatingDeckPage(
    val profiles: List<DatingProfile>,
    val nextCursor: String?,
    val quota: DatingQuota,
    val hasSkipped: Boolean,
)

sealed interface DatingLikeResult {
    val quota: DatingQuota

    data class Sent(override val quota: DatingQuota) : DatingLikeResult
    data class Matched(val match: DatingMatch, override val quota: DatingQuota) : DatingLikeResult
}

data class DatingLikesPage(
    val likes: List<DatingIncomingLike>,
    val nextCursor: String?,
)

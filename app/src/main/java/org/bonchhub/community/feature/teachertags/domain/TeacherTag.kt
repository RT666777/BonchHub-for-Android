package org.bonchhub.community.feature.teachertags.domain

import androidx.compose.runtime.Immutable

enum class TeacherTagCategory(val wire: String) {
    ATTENDANCE("attendance"),
    ASSIGNMENTS("assignments"),
    ASSESSMENT("assessment"),
    CLASSROOM("classroom"),
    CUSTOM("custom"),
    ;

    companion object {
        fun fromWire(value: String): TeacherTagCategory? = entries.firstOrNull { it.wire == value }
    }
}

enum class TeacherTagVote(val wire: String) {
    AGREE("agree"),

    DISAGREE("disagree"),
    ;

    companion object {
        fun fromWire(value: String?): TeacherTagVote? = entries.firstOrNull { it.wire == value }
    }
}

enum class TeacherTagReportReason(val wire: String) {
    OFFENSIVE("offensive"),
    PERSONAL_DATA("personalData"),
    NOT_ABOUT_CLASSES("notAboutClasses"),
    SPAM("spam"),
}

@Immutable
data class TeacherTag(
    val id: String,
    val title: String,
    val category: TeacherTagCategory,
    val isPendingReview: Boolean,
)

@Immutable
data class TeacherTagEntry(
    val tag: TeacherTag,
    val agreeCount: Int,
    val disagreeCount: Int,
    val myVote: TeacherTagVote? = null,
    val isAuthoredByMe: Boolean = false,
) {
    val id: String get() = tag.id

    val isVotedByMe: Boolean get() = myVote == TeacherTagVote.AGREE
    val isDisagreedByMe: Boolean get() = myVote == TeacherTagVote.DISAGREE

    val isReportable: Boolean
        get() = tag.category == TeacherTagCategory.CUSTOM && !tag.isPendingReview && !isAuthoredByMe

    val score: Int get() = agreeCount - disagreeCount

    val isListed: Boolean get() = agreeCount > 0 || myVote != null
}

@Immutable
data class TeacherTagLimits(
    val maxAgree: Int,
    val maxDisagree: Int,
    val maxCustomTags: Int,
) {
    companion object {
        val Standard = TeacherTagLimits(maxAgree = 6, maxDisagree = 6, maxCustomTags = 2)
    }
}

sealed interface TeacherTagLimitReached {
    val limit: Int

    data class Agree(override val limit: Int) : TeacherTagLimitReached
    data class Disagree(override val limit: Int) : TeacherTagLimitReached
    data class CustomTags(override val limit: Int) : TeacherTagLimitReached
}

@Immutable
data class TeacherTagsSnapshot(
    val entries: List<TeacherTagEntry>,
    val limits: TeacherTagLimits = TeacherTagLimits.Standard,
) {
    val myTagIds: Set<String> get() = entries.filter { it.isVotedByMe }.mapTo(mutableSetOf()) { it.id }

    val hasMyVotes: Boolean get() = entries.any { it.myVote != null }

    val myAgreeCount: Int get() = entries.count { it.isVotedByMe }
    val myDisagreeCount: Int get() = entries.count { it.isDisagreedByMe }

    fun entry(tagId: String): TeacherTagEntry? = entries.firstOrNull { it.id == tagId }

    fun limitReached(vote: TeacherTagVote?, tagId: String): TeacherTagLimitReached? {
        val entry = entry(tagId) ?: return null
        if (entry.myVote == vote) return null
        return when {
            vote == TeacherTagVote.AGREE && myAgreeCount >= limits.maxAgree ->
                TeacherTagLimitReached.Agree(limits.maxAgree)

            vote == TeacherTagVote.DISAGREE && myDisagreeCount >= limits.maxDisagree ->
                TeacherTagLimitReached.Disagree(limits.maxDisagree)

            else -> null
        }
    }
}

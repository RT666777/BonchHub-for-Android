package org.bonchhub.community.feature.dating.domain

import org.bonchhub.community.core.time.UniversityZone
import java.time.Instant
import java.time.LocalDate
import java.time.ZonedDateTime

object DatingRules {
    const val MAX_PHOTOS = 6
    const val MIN_PHOTOS = 1
    const val MAX_ANSWERS = 3
    const val MAX_INTERESTS = 10
    const val ABOUT_LIMIT = 300
    const val ANSWER_LIMIT = 150
    const val COMMENT_LIMIT = 140
    const val DAILY_LIKE_LIMIT = 30

    const val MIN_AGE = 18

    const val FILTER_AGE_MIN = MIN_AGE
    const val FILTER_AGE_MAX = 45

    const val MAX_AGE = FILTER_AGE_MAX

    const val UNDO_WINDOW_MILLIS = 8_000L

    const val PHOTO_ASPECT = 4f / 5f

    fun age(birth: LocalDate, today: LocalDate): Int {
        var years = today.year - birth.year
        var month = birth.monthValue
        var day = birth.dayOfMonth
        if (month == 2 && day == 29 && !today.isLeapYear) {
            month = 3
            day = 1
        }
        if (today.monthValue < month || (today.monthValue == month && today.dayOfMonth < day)) years -= 1
        return maxOf(0, years)
    }

    fun birthDateBounds(today: LocalDate): ClosedRange<LocalDate> =
        today.minusYears(MAX_AGE + 1L).plusDays(1)..today.minusYears(MIN_AGE.toLong())

    sealed interface Issue {
        data object NoModes : Issue
        data object NoBirthDate : Issue
        data object NoGender : Issue
        data object NoAudience : Issue
        data object NoPhotos : Issue
        data object TooManyPhotos : Issue
        data object TooManyAnswers : Issue
        data class AnswerTooLong(val promptId: String) : Issue
        data class EmptyAnswer(val promptId: String) : Issue
        data object TooManyInterests : Issue
        data object AboutTooLong : Issue
    }

    fun needsGender(draft: DatingProfileDraft): Boolean = DatingMode.RELATIONSHIP in draft.modes

    fun issues(draft: DatingProfileDraft): List<Issue> = buildList {
        if (draft.modes.isEmpty()) add(Issue.NoModes)
        if (draft.birthDate == null) add(Issue.NoBirthDate)
        if (needsGender(draft)) {
            if (draft.gender == null) add(Issue.NoGender)
            if (draft.audience == null) add(Issue.NoAudience)
        }
        if (draft.photos.size < MIN_PHOTOS) add(Issue.NoPhotos)
        if (draft.photos.size > MAX_PHOTOS) add(Issue.TooManyPhotos)
        if (draft.answers.size > MAX_ANSWERS) add(Issue.TooManyAnswers)
        for (answer in draft.answers) {
            val text = answer.answer.trim()
            if (text.isEmpty()) add(Issue.EmptyAnswer(answer.promptId))
            if (text.codePointCount() > ANSWER_LIMIT) add(Issue.AnswerTooLong(answer.promptId))
        }
        if (draft.interestIds.size > MAX_INTERESTS) add(Issue.TooManyInterests)
        if (draft.about.trim().codePointCount() > ABOUT_LIMIT) add(Issue.AboutTooLong)
    }

    fun canPublish(draft: DatingProfileDraft): Boolean = issues(draft).isEmpty()

    fun normalized(draft: DatingProfileDraft): DatingProfileDraft {
        val keepsGender = needsGender(draft)
        return draft.copy(
            about = draft.about.trim(),
            answers = draft.answers.map { it.copy(answer = it.answer.trim()) },
            modes = DatingMode.entries.filter { it in draft.modes },
            gender = draft.gender.takeIf { keepsGender },
            audience = draft.audience.takeIf { keepsGender },
        )
    }

    fun clamp(text: String, limit: Int): String =
        if (text.codePointCount() <= limit) text else text.substring(0, text.offsetByCodePoints(0, limit))

    fun String.codePointCount(): Int = codePointCount(0, length)

    data class Candidate(
        val profile: DatingProfile,
        val gender: DatingGender? = null,
        val audience: DatingAudience? = null,
        val groupId: String? = null,
        val hidesFromClassmates: Boolean = false,
        val isPaused: Boolean = false,
    )

    fun compatible(viewer: Candidate, other: Candidate, mode: DatingMode): Boolean {
        if (mode !in viewer.profile.modes || mode !in other.profile.modes) return false
        if (mode != DatingMode.RELATIONSHIP) return true
        val viewerAudience = viewer.audience ?: return false
        val otherAudience = other.audience ?: return false
        return viewerAudience.accepts(other.gender) && otherAudience.accepts(viewer.gender)
    }

    fun hiddenAsClassmates(viewer: Candidate, other: Candidate): Boolean {
        val viewerGroup = viewer.groupId ?: return false
        if (viewerGroup != other.groupId) return false
        return viewer.hidesFromClassmates || other.hidesFromClassmates
    }

    fun matches(profile: DatingProfile, filters: DatingFilters): Boolean {
        if (profile.age !in filters.ageMin..maxOf(filters.ageMin, filters.ageMax)) return false
        if (filters.verifiedOnly && !profile.isVerifiedStudent) return false
        if (filters.courses.isNotEmpty()) {
            val course = profile.academic?.course ?: return false
            if (course !in filters.courses) return false
        }
        return true
    }

    fun isVisible(other: Candidate, viewer: Candidate, mode: DatingMode?, filters: DatingFilters): Boolean {
        if (other.profile.id == viewer.profile.id || other.isPaused) return false
        if (hiddenAsClassmates(viewer, other)) return false
        val modes = mode?.let(::listOf) ?: viewer.profile.modes
        if (modes.none { compatible(viewer, other, it) }) return false
        return matches(other.profile, filters)
    }

    fun sharedMode(viewer: Candidate, other: Candidate, preferred: DatingMode?): DatingMode? {
        if (preferred != null && compatible(viewer, other, preferred)) return preferred
        return DatingMode.entries.firstOrNull { compatible(viewer, other, it) }
    }

    fun nextReset(now: Instant): Instant =
        ZonedDateTime.ofInstant(now, UniversityZone).toLocalDate().plusDays(1).atStartOfDay(UniversityZone).toInstant()

    fun quota(likesSentAt: List<Instant>, now: Instant, limit: Int = DAILY_LIKE_LIMIT): DatingQuota {
        val start = ZonedDateTime.ofInstant(now, UniversityZone).toLocalDate().atStartOfDay(UniversityZone).toInstant()
        val used = likesSentAt.count { !it.isBefore(start) && !it.isAfter(now) }
        return DatingQuota(limit = limit, remaining = maxOf(0, limit - used), resetsAt = nextReset(now))
    }

    fun clampFilters(filters: DatingFilters): DatingFilters {
        val min = filters.ageMin.coerceIn(FILTER_AGE_MIN, FILTER_AGE_MAX)
        val max = filters.ageMax.coerceIn(min, FILTER_AGE_MAX)
        return filters.copy(ageMin = min, ageMax = max)
    }

    sealed interface CardBlock {
        data object Hero : CardBlock

        data object Facts : CardBlock
        data class Prompt(val index: Int) : CardBlock
        data class Photo(val index: Int) : CardBlock
        data object About : CardBlock
    }

    fun cardBlocks(photoCount: Int, answerCount: Int, hasAbout: Boolean, hasFacts: Boolean): List<CardBlock> {
        val blocks = mutableListOf<CardBlock>(CardBlock.Hero)
        if (hasFacts) blocks += CardBlock.Facts
        val aboutAfterPhoto = photoCount >= 2
        if (hasAbout && !aboutAfterPhoto) blocks += CardBlock.About

        val photos = ArrayDeque((1 until maxOf(1, photoCount)).toList())
        val prompts = ArrayDeque((0 until answerCount).toList())
        var takePrompt = true
        while (photos.isNotEmpty() || prompts.isNotEmpty()) {
            if (takePrompt && prompts.isNotEmpty()) {
                blocks += CardBlock.Prompt(prompts.removeFirst())
            } else if (photos.isNotEmpty()) {
                val index = photos.removeFirst()
                blocks += CardBlock.Photo(index)
                if (index == 1 && hasAbout) blocks += CardBlock.About
            } else {
                blocks += CardBlock.Prompt(prompts.removeFirst())
            }
            takePrompt = !takePrompt
        }
        return blocks
    }

    fun orderedInterests(ids: List<String>, own: Set<String>): List<String> {
        val known = ids.filter { DatingCatalog.interest(it) != null }
        return known.filter { it in own } + known.filterNot { it in own }
    }

    enum class WizardStep {
        MODES,
        BIRTH_DATE,
        GENDER,
        PHOTOS,
        PROMPTS,
        ABOUT,
        PREVIEW,
        ;

        val isOptional: Boolean get() = this == PROMPTS || this == ABOUT
    }

    fun wizardSteps(draft: DatingProfileDraft): List<WizardStep> =
        WizardStep.entries.filter { it != WizardStep.GENDER || needsGender(draft) }

    fun resumeStep(draft: DatingProfileDraft, saved: WizardStep?): WizardStep {
        val steps = wizardSteps(draft)
        val target = saved ?: return steps.first()
        return steps.firstOrNull { it.ordinal >= target.ordinal } ?: steps.first()
    }

    fun canAdvance(step: WizardStep, draft: DatingProfileDraft): Boolean = when (step) {
        WizardStep.MODES -> draft.modes.isNotEmpty()
        WizardStep.BIRTH_DATE -> draft.birthDate != null
        WizardStep.GENDER -> draft.gender != null && draft.audience != null
        WizardStep.PHOTOS -> draft.photos.isNotEmpty()
        WizardStep.PROMPTS -> draft.answers.all { it.answer.isNotBlank() }
        WizardStep.ABOUT -> true
        WizardStep.PREVIEW -> canPublish(draft)
    }

    fun isSkipping(step: WizardStep, draft: DatingProfileDraft): Boolean = when (step) {
        WizardStep.PROMPTS -> draft.answers.isEmpty()
        WizardStep.ABOUT -> draft.about.isEmpty() && draft.interestIds.isEmpty()
        else -> false
    }

    fun preview(
        draft: DatingProfileDraft,
        userId: String,
        firstName: String,
        academic: DatingAcademic?,
        isVerifiedStudent: Boolean,
        today: LocalDate,
    ): DatingProfile = DatingProfile(
        id = userId,
        firstName = firstName,
        age = draft.birthDate?.let { age(it, today) } ?: 0,
        modes = DatingMode.entries.filter { it in draft.modes },
        photos = draft.photos,
        about = draft.about.trim(),
        answers = draft.answers.filter { it.answer.isNotBlank() },
        interestIds = draft.interestIds,
        academic = academic.takeIf { draft.showsAcademic && it?.isEmpty == false },
        isVerifiedStudent = isVerifiedStudent,
    )
}

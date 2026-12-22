package org.bonchhub.community.feature.teachertags.ui

import android.content.res.Resources
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.material3.MaterialTheme
import org.bonchhub.community.R
import org.bonchhub.community.core.designsystem.component.BonchIcons
import org.bonchhub.community.core.designsystem.theme.LocalAccentPalette
import org.bonchhub.community.feature.teachertags.domain.TeacherTagCategory
import org.bonchhub.community.feature.teachertags.domain.TeacherTagEntry
import org.bonchhub.community.feature.teachertags.domain.TeacherTagLimitReached
import org.bonchhub.community.feature.teachertags.domain.TeacherTagRefusal
import org.bonchhub.community.feature.teachertags.domain.TeacherTagReportReason
import org.bonchhub.community.feature.teachertags.domain.TeacherTagTitle
import org.bonchhub.community.feature.teachertags.domain.TeacherTagVote

internal val TeacherTagCategoryOrder = TeacherTagCategory.entries

internal val TeacherTagCategory.titleRes: Int
    get() = when (this) {
        TeacherTagCategory.ATTENDANCE -> R.string.teacher_tags_category_attendance
        TeacherTagCategory.ASSIGNMENTS -> R.string.teacher_tags_category_assignments
        TeacherTagCategory.ASSESSMENT -> R.string.teacher_tags_category_assessment
        TeacherTagCategory.CLASSROOM -> R.string.teacher_tags_category_classroom
        TeacherTagCategory.CUSTOM -> R.string.teacher_tags_category_custom
    }

internal val TeacherTagCategory.icon: ImageVector
    @Composable get() = when (this) {
        TeacherTagCategory.ATTENDANCE -> BonchIcons.FactCheck
        TeacherTagCategory.ASSIGNMENTS -> BonchIcons.Description
        TeacherTagCategory.ASSESSMENT -> BonchIcons.School
        TeacherTagCategory.CLASSROOM -> BonchIcons.CoPresent
        TeacherTagCategory.CUSTOM -> BonchIcons.Tag
    }

internal val TeacherTagCategory.tint: Color
    @Composable @ReadOnlyComposable get() {
        val palette = LocalAccentPalette.current
        return when (this) {
            TeacherTagCategory.ATTENDANCE -> palette.green.accent
            TeacherTagCategory.ASSIGNMENTS -> palette.orange.accent
            TeacherTagCategory.ASSESSMENT -> palette.purple.accent
            TeacherTagCategory.CLASSROOM -> palette.blue.accent
            TeacherTagCategory.CUSTOM -> MaterialTheme.colorScheme.onSurfaceVariant
        }
    }

internal val TeacherTagReportReason.titleRes: Int
    get() = when (this) {
        TeacherTagReportReason.OFFENSIVE -> R.string.teacher_tags_report_offensive
        TeacherTagReportReason.PERSONAL_DATA -> R.string.teacher_tags_report_personal_data
        TeacherTagReportReason.NOT_ABOUT_CLASSES -> R.string.teacher_tags_report_not_about_classes
        TeacherTagReportReason.SPAM -> R.string.teacher_tags_report_spam
    }

internal fun Resources.limitTitle(limit: TeacherTagLimitReached): String = when (limit) {
    is TeacherTagLimitReached.Agree ->
        getQuantityString(R.plurals.teacher_tags_limit_agree_title, limit.limit, limit.limit)

    is TeacherTagLimitReached.Disagree ->
        getQuantityString(R.plurals.teacher_tags_limit_disagree_title, limit.limit, limit.limit)

    is TeacherTagLimitReached.CustomTags ->
        getQuantityString(R.plurals.teacher_tags_limit_custom_title, limit.limit, limit.limit)
}

internal fun Resources.limitBody(limit: TeacherTagLimitReached): String = getString(
    when (limit) {
        is TeacherTagLimitReached.Agree -> R.string.teacher_tags_limit_agree_body
        is TeacherTagLimitReached.Disagree -> R.string.teacher_tags_limit_disagree_body
        is TeacherTagLimitReached.CustomTags -> R.string.teacher_tags_limit_custom_body
    },
)

internal fun Resources.titleProblem(problem: TeacherTagTitle.Problem): String = when (problem) {
    TeacherTagTitle.Problem.TOO_SHORT -> getString(R.string.teacher_tags_title_too_short)
    TeacherTagTitle.Problem.TOO_LONG -> getString(R.string.teacher_tags_title_too_long, TeacherTagTitle.MAX_LENGTH)
    TeacherTagTitle.Problem.NO_LETTERS -> getString(R.string.teacher_tags_title_no_letters)
    TeacherTagTitle.Problem.UNSUPPORTED_CHARACTERS -> getString(R.string.teacher_tags_title_unsupported)
}

internal fun Resources.refusalMessage(refusal: TeacherTagRefusal): String = when (refusal) {
    is TeacherTagRefusal.LimitReached ->
        getString(R.string.teacher_tags_refused_limit, limitTitle(refusal.limit), limitBody(refusal.limit))

    is TeacherTagRefusal.InvalidTitle -> titleProblem(refusal.problem)
    is TeacherTagRefusal.TitleBlocked -> getString(R.string.teacher_tags_refused_blocked, refusal.title)
    TeacherTagRefusal.TagNotFound -> getString(R.string.teacher_tags_refused_not_found)
    TeacherTagRefusal.DuplicateTitle -> getString(R.string.teacher_tags_refused_duplicate)
    is TeacherTagRefusal.Refused -> refusal.message
    TeacherTagRefusal.SignInRequired -> getString(R.string.teacher_tags_refused_sign_in)
    TeacherTagRefusal.Unavailable -> getString(R.string.teacher_tags_refused_unavailable)
}

internal fun Resources.votesSummary(entry: TeacherTagEntry): String {
    val agree = getQuantityString(R.plurals.teacher_tags_agree, entry.agreeCount, entry.agreeCount)
    return if (entry.disagreeCount > 0) {
        getString(R.string.teacher_tags_votes_with_against, agree, entry.disagreeCount)
    } else {
        agree
    }
}

internal fun Resources.stateDescription(entry: TeacherTagEntry): String {
    if (entry.tag.isPendingReview) return getString(R.string.teacher_tags_state_pending)
    val agree = getQuantityString(R.plurals.teacher_tags_people_agree, entry.agreeCount, entry.agreeCount)
    return when (entry.myVote) {
        TeacherTagVote.AGREE -> getString(R.string.teacher_tags_state_mine, agree)
        TeacherTagVote.DISAGREE -> getString(R.string.teacher_tags_state_disputed, agree)
        null -> agree
    }
}

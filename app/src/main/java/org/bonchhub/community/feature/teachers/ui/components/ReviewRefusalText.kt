package org.bonchhub.community.feature.teachers.ui.components

import android.content.res.Resources
import org.bonchhub.community.R
import org.bonchhub.community.core.ui.waitText
import org.bonchhub.community.feature.teachers.domain.ReviewRefusal
import java.time.Instant

fun Resources.reviewRefusalMessage(refusal: ReviewRefusal, now: Instant): String = when (refusal) {
    is ReviewRefusal.AlreadyReviewed -> getString(R.string.teacher_review_refused_already)

    is ReviewRefusal.EditLimit -> listOfNotNull(
        refusal.limit?.let { getQuantityString(R.plurals.teacher_review_refused_edit_limit_count, it, it) }
            ?: getString(R.string.teacher_review_refused_edit_limit),
        refusal.availableAt?.let { getString(R.string.teacher_review_edit_next, waitText(it, now)) + "." },
    ).joinToString(" ")

    is ReviewRefusal.CreateLimit -> listOfNotNull(
        refusal.limit?.let { getQuantityString(R.plurals.teacher_review_refused_create_limit_count, it, it) }
            ?: getString(R.string.teacher_review_refused_create_limit),
        refusal.availableAt?.let { getString(R.string.teacher_review_refused_next_create, waitText(it, now)) },
    ).joinToString(" ")

    is ReviewRefusal.RecentlyDeleted -> getString(
        R.string.teacher_review_refused_recently_deleted,
        refusal.availableAt?.let { waitText(it, now) } ?: getString(R.string.teacher_review_refused_later),
    )

    ReviewRefusal.NotFound -> getString(R.string.teacher_review_refused_not_found)
    ReviewRefusal.NotAuthor -> getString(R.string.teacher_review_refused_not_author)

    ReviewRefusal.SignInRequired -> getString(R.string.teacher_review_refused_sign_in)
    is ReviewRefusal.Refused -> refusal.message
    ReviewRefusal.Unavailable -> getString(R.string.teacher_review_refused_unavailable)
}

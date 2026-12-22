package org.bonchhub.community.feature.feedback.domain

object SuggestionLimits {
    const val MAX_TEXT_LENGTH = 5_000

    const val MIN_TEXT_LENGTH = 10

    const val MAX_IMAGES = 5

    const val MAX_IMAGE_BYTES = 2 * 1024 * 1024

    const val MAX_VIDEOS = 3
}

enum class SuggestionProblem { TOO_SHORT, TOO_LONG, TOO_MANY_IMAGES }

fun suggestionProblem(text: String, imageCount: Int): SuggestionProblem? {
    val trimmed = text.trim()
    return when {
        trimmed.length < SuggestionLimits.MIN_TEXT_LENGTH -> SuggestionProblem.TOO_SHORT
        trimmed.length > SuggestionLimits.MAX_TEXT_LENGTH -> SuggestionProblem.TOO_LONG
        imageCount > SuggestionLimits.MAX_IMAGES -> SuggestionProblem.TOO_MANY_IMAGES
        else -> null
    }
}

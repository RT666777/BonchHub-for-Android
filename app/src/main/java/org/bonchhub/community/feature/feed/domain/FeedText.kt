package org.bonchhub.community.feature.feed.domain

import java.util.Locale

private const val INVISIBLE_EDGES = " \t\n\u00A0\u200B\u200C\u200D\u2060\uFEFF"

private val BlankRun = Regex("\n(?:[ \t]*\n){2,}")

fun cleanFeedBody(raw: String): String =
    raw.replace("\r\n", "\n")
        .replace('\r', '\n')
        .replace(BlankRun, "\n\n")
        .trim { it in INVISIBLE_EDGES }

fun feedTextLength(text: String): Int = text.codePointCount(0, text.length)

fun oneLine(raw: String): String {
    val collapsed = StringBuilder(raw.length)
    var pendingSpace = false
    var index = 0
    while (index < raw.length) {
        val codePoint = raw.codePointAt(index)
        index += Character.charCount(codePoint)
        if (Character.isWhitespace(codePoint) || Character.isSpaceChar(codePoint)) {
            pendingSpace = true
        } else {
            if (pendingSpace) collapsed.append(' ')
            pendingSpace = false
            collapsed.appendCodePoint(codePoint)
        }
    }
    if (pendingSpace) collapsed.append(' ')
    return collapsed.toString().trim { it in INVISIBLE_EDGES }
}

fun cleanPollOptions(raw: List<String>): List<String> = raw.map(::oneLine).filter(String::isNotEmpty)

enum class FeedPollProblem { TOO_FEW, TOO_MANY, TOO_LONG, DUPLICATE }

fun pollProblem(raw: List<String>): FeedPollProblem? {
    val options = cleanPollOptions(raw)
    return when {
        options.size < FEED_POLL_MIN_OPTIONS -> FeedPollProblem.TOO_FEW
        options.size > FEED_POLL_MAX_OPTIONS -> FeedPollProblem.TOO_MANY
        options.any { feedTextLength(it) > FEED_POLL_OPTION_MAX_LENGTH } -> FeedPollProblem.TOO_LONG
        options.map { it.lowercase(Locale.ROOT) }.toSet().size != options.size -> FeedPollProblem.DUPLICATE
        else -> null
    }
}

enum class FeedBodyProblem { EMPTY, TOO_LONG }

fun feedBodyProblem(text: String, hasAttachments: Boolean): FeedBodyProblem? {
    val cleaned = cleanFeedBody(text)
    return when {
        cleaned.isEmpty() && !hasAttachments -> FeedBodyProblem.EMPTY
        feedTextLength(cleaned) > FEED_POST_MAX_LENGTH -> FeedBodyProblem.TOO_LONG
        else -> null
    }
}

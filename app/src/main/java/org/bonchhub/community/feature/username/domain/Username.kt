package org.bonchhub.community.feature.username.domain

import org.bonchhub.community.BuildConfig
import java.net.URI

object Username {
    const val MIN_LENGTH = 3
    const val MAX_LENGTH = 32

    fun normalize(raw: String): String {
        var value = raw.trim()
        while (value.startsWith('@')) {
            value = value.removePrefix("@").trim()
        }
        return value
    }

    fun filter(raw: String): String =
        normalize(raw).filter(::isAllowed).take(MAX_LENGTH)

    fun validate(value: String): UsernameProblem? = when {
        value.length < MIN_LENGTH -> UsernameProblem.TOO_SHORT
        value.length > MAX_LENGTH -> UsernameProblem.TOO_LONG
        value.first() == '_' -> UsernameProblem.STARTS_WITH_UNDERSCORE
        value.first().isAsciiDigit() -> UsernameProblem.STARTS_WITH_DIGIT
        value.last() == '_' -> UsernameProblem.ENDS_WITH_UNDERSCORE
        !value.all(::isAllowed) -> UsernameProblem.INVALID_CHARACTERS
        else -> null
    }

    fun display(username: String): String = "@" + normalize(username)

    fun link(username: String): String = "${BuildConfig.LINK_SCHEME}://$LINK_HOST/${normalize(username)}"

    fun isAllowed(character: Char): Boolean =
        character.isAsciiLetter() || character.isAsciiDigit() || character == '_'

    internal const val LINK_HOST = "user"
}

enum class UsernameProblem {
    TOO_SHORT,
    TOO_LONG,
    STARTS_WITH_DIGIT,
    STARTS_WITH_UNDERSCORE,
    ENDS_WITH_UNDERSCORE,
    INVALID_CHARACTERS,
}

data class UsernameMention(val range: IntRange, val username: String)

fun usernameMentions(text: String): List<UsernameMention> {
    if ('@' !in text) return emptyList()

    val mentions = mutableListOf<UsernameMention>()
    var index = 0
    while (index < text.length) {
        if (text[index] != '@') {
            index++
            continue
        }
        if (index > 0 && breaksMention(text[index - 1])) {
            index++
            continue
        }

        var end = index + 1
        while (end < text.length && Username.isAllowed(text[end])) {
            end++
        }

        val name = text.substring(index + 1, end)
        if (Username.validate(name) == null) {
            mentions += UsernameMention(range = index until end, username = name)
        }
        index = if (end > index) end else index + 1
    }
    return mentions
}

fun usernameLinkOf(uri: String?): String? {
    val address = uri?.takeIf { it.isNotBlank() } ?: return null
    val parsed = runCatching { URI(address) }.getOrNull() ?: return null
    if (!Username.LINK_HOST.equals(parsed.host, ignoreCase = true)) return null
    val name = parsed.path.orEmpty().trim('/')
    return name.takeIf { Username.validate(it) == null }
}

private fun breaksMention(character: Char): Boolean =
    Username.isAllowed(character) || character == '@'

private fun Char.isAsciiLetter(): Boolean = this in 'a'..'z' || this in 'A'..'Z'

private fun Char.isAsciiDigit(): Boolean = this in '0'..'9'

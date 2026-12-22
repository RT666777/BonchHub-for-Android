package org.bonchhub.community.feature.teacherchats.domain

object TeacherNameKey {
    const val UNKNOWN = "unknown"

    fun candidates(name: String): Set<String> {
        val normalized = normalize(name)
        if (normalized.isEmpty()) return setOf(UNKNOWN)

        val tokens = normalized.split(' ').filter { it.isNotEmpty() }
        if (tokens.isEmpty()) return setOf(normalized)

        val keys = linkedSetOf(normalized)
        val nameTokens = tokens.filter { it.length > 1 }

        for (surname in nameTokens) {
            val initials = tokens.filter { it != surname }.take(2).joinToString("") { it.take(1) }
            keys += if (initials.isEmpty()) surname else "$surname|$initials"
        }

        nameTokens.firstOrNull()?.let { first ->
            val initials = tokens.drop(1).take(2).joinToString("") { it.take(1) }
            keys += if (initials.isEmpty()) first else "$first|$initials"
        }
        nameTokens.lastOrNull()?.let { last ->
            val initials = tokens.dropLast(1).takeLast(2).joinToString("") { it.take(1) }
            keys += if (initials.isEmpty()) last else "$last|$initials"
        }

        return keys
    }

    fun normalize(name: String): String = name
        .lowercase()
        .replace('ё', 'е')
        .replace(NonLetters, " ")
        .replace(Whitespace, " ")
        .trim()

    fun score(name: String): Int {
        val tokenCount = name.split(Whitespace).count { it.isNotBlank() }
        val letterCount = name.count { it.isLetter() }
        return tokenCount * 100 + letterCount
    }

    fun preferred(current: String, incoming: String): String {
        val currentScore = score(current)
        val incomingScore = score(incoming)
        return when {
            incomingScore > currentScore -> incoming
            incomingScore == currentScore && incoming.length > current.length -> incoming
            else -> current
        }
    }

    private val NonLetters = Regex("[^\\p{L}\\p{N}]+")
    private val Whitespace = Regex("\\s+")
}

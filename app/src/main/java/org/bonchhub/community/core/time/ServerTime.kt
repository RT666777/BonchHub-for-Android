package org.bonchhub.community.core.time

import java.time.Instant
import java.time.LocalDateTime
import java.time.OffsetDateTime

fun parseServerTimestamp(raw: String?): Instant? {
    val text = raw?.trim()?.takeIf { it.isNotEmpty() } ?: return null
    val isoText = text.replace(' ', 'T')
    return runCatching { OffsetDateTime.parse(isoText).toInstant() }
        .recoverCatching { LocalDateTime.parse(isoText).atZone(UniversityZone).toInstant() }
        .getOrNull()
}

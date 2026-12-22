package org.bonchhub.community.core.ratelimit

import androidx.compose.runtime.Immutable
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import java.time.Instant

@Immutable
data class RateLimitNotice(
    val scope: String,
    val title: String?,
    val message: String?,
    val retryAt: Instant?,
    val presentation: RateLimitPresentation,
)

enum class RateLimitPresentation {
    ALERT,

    NONE,
}

fun rateLimitNoticeOf(
    statusCode: Int,
    body: JsonObject?,
    retryAfterHeader: String?,
    receivedAt: Instant,
): RateLimitNotice? {
    val headerDelay = retryAfterHeader?.trim()?.toDoubleOrNull()?.coerceAtLeast(0.0)
    val block = body?.get(RATE_LIMIT_KEY) as? JsonObject

    if (block == null) {
        if (statusCode != TOO_MANY_REQUESTS) return null
        return RateLimitNotice(
            scope = "",
            title = null,
            message = null,
            retryAt = headerDelay?.let(receivedAt::plusSecondsExact),
            presentation = RateLimitPresentation.NONE,
        )
    }

    val delay = block.number("retryAfterSeconds")?.coerceAtLeast(0.0) ?: headerDelay
    return RateLimitNotice(
        scope = block.text("scope").orEmpty(),
        title = block.text("title"),
        message = block.text("message"),
        retryAt = delay?.let(receivedAt::plusSecondsExact),
        presentation = when (block.text("presentation")) {
            "none" -> RateLimitPresentation.NONE
            else -> RateLimitPresentation.ALERT
        },
    )
}

private fun Instant.plusSecondsExact(seconds: Double): Instant = plusMillis((seconds * 1000).toLong())

private fun JsonObject.text(name: String): String? =
    (get(name) as? JsonPrimitive)?.takeIf { it.isString }?.contentOrNull?.trim()?.takeIf { it.isNotEmpty() }

private fun JsonObject.number(name: String): Double? =
    (get(name) as? JsonPrimitive)?.takeUnless { it.isString }?.doubleOrNull

private const val RATE_LIMIT_KEY = "rateLimit"

private const val TOO_MANY_REQUESTS = 429

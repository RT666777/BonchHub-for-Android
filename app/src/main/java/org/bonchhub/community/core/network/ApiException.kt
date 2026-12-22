package org.bonchhub.community.core.network

import org.bonchhub.community.core.ratelimit.RateLimitNotice
import kotlinx.serialization.json.JsonObject
import java.io.IOException

class ApiException(
    val statusCode: Int,
    val code: String? = null,
    val serverMessage: String? = null,
    val detail: JsonObject? = null,
    val rateLimit: RateLimitNotice? = null,
) : IOException(
    buildString {
        append("HTTP ").append(statusCode)
        code?.let { append(" (").append(it).append(")") }
        serverMessage?.let { append(": ").append(it) }
    }
) {
    val isUnauthorized: Boolean get() = statusCode == 401

    val isTransient: Boolean get() = statusCode == 429 || statusCode >= 500
}

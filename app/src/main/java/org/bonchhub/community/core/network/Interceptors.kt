package org.bonchhub.community.core.network

import android.util.Log
import org.bonchhub.community.BuildConfig
import org.bonchhub.community.core.account.TokenStore
import org.bonchhub.community.core.ratelimit.RateLimitAlerts
import org.bonchhub.community.core.ratelimit.rateLimitNoticeOf
import org.bonchhub.community.core.time.AppClock
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.Interceptor
import okhttp3.Response
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class ApiKeyInterceptor @Inject constructor() : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response =
        chain.proceed(
            chain.request().newBuilder()
                .header("X-API-Key", BuildConfig.API_KEY)
                .build()
        )
}

@Singleton
class AuthInterceptor @Inject constructor(
    private val tokenStore: TokenStore,
    private val refresher: TokenRefresher,
) : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val session = runBlocking { tokenStore.read() } ?: return chain.proceed(chain.request())

        val accessToken = if (session.isExpiringWithin(RENEW_MARGIN_SECONDS, nowEpochSeconds())) {
            runBlocking { refresher.refresh(staleAccessToken = session.accessToken) }
        } else {
            session.accessToken
        } ?: return chain.proceed(chain.request())

        return chain.proceed(
            chain.request().newBuilder()
                .header("Authorization", "Bearer $accessToken")
                .build()
        )
    }

    private fun nowEpochSeconds(): Long = System.currentTimeMillis() / 1000

    private companion object {
        const val RENEW_MARGIN_SECONDS = 5L * 60
    }
}

@Singleton
class ApiErrorInterceptor @Inject constructor(
    private val json: Json,
    private val rateLimits: RateLimitAlerts,
    private val clock: AppClock,
) : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val response = chain.proceed(chain.request())
        if (response.isSuccessful || response.code == HTTP_NOT_MODIFIED) return response

        val body = runCatching { response.peekBody(ERROR_BODY_LIMIT_BYTES).string() }.getOrNull()
        val root = body?.let(::parseObject)
        val detail = root?.get("detail")
        val rateLimit = rateLimitNoticeOf(
            statusCode = response.code,
            body = root,
            retryAfterHeader = response.header("Retry-After"),
            receivedAt = clock.instant(),
        )

        response.close()
        rateLimit?.let(rateLimits::report)
        throw when (detail) {
            is JsonObject -> ApiException(
                statusCode = response.code,
                code = detail["code"]?.jsonPrimitive?.contentOrNull,
                serverMessage = detail["message"]?.jsonPrimitive?.contentOrNull,
                detail = detail,
                rateLimit = rateLimit,
            )
            is JsonPrimitive -> ApiException(
                statusCode = response.code,
                serverMessage = detail.contentOrNull,
                rateLimit = rateLimit,
            )
            else -> ApiException(statusCode = response.code, rateLimit = rateLimit)
        }
    }

    private fun parseObject(body: String): JsonObject? = runCatching {
        json.parseToJsonElement(body).jsonObject
    }.getOrNull()

    private companion object {
        const val ERROR_BODY_LIMIT_BYTES = 4L * 1024
        const val HTTP_NOT_MODIFIED = 304
    }
}

@Singleton
class RequestLoggingInterceptor @Inject constructor() : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        if (!BuildConfig.DEBUG) return chain.proceed(chain.request())

        val request = chain.request()
        val path = redact(request.url.encodedPath)
        val startedAt = System.nanoTime()
        return try {
            chain.proceed(request).also { response ->
                Log.d(TAG, "${request.method} $path -> ${response.code} in ${elapsedMs(startedAt)}ms")
            }
        } catch (failure: Exception) {
            Log.d(TAG, "${request.method} $path -> ${failure.javaClass.simpleName} in ${elapsedMs(startedAt)}ms")
            throw failure
        }
    }

    private fun redact(path: String): String {
        if (!path.contains(IDENTITY_LINK_PREFIX)) return path
        return path.substringBefore(IDENTITY_LINK_PREFIX) + IDENTITY_LINK_PREFIX + "…"
    }

    private fun elapsedMs(startedAt: Long): Long = (System.nanoTime() - startedAt) / 1_000_000

    private companion object {
        const val TAG = "BonchHttp"
        const val IDENTITY_LINK_PREFIX = "/identity/link/requests/"
    }
}

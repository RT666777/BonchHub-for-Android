package org.bonchhub.community.core.lkdirect

import android.os.Build
import org.bonchhub.community.core.coroutines.IoDispatcher
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import okhttp3.Call
import okhttp3.Callback
import okhttp3.Headers
import okhttp3.HttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InterruptedIOException
import java.net.ConnectException
import java.net.NoRouteToHostException
import java.net.UnknownHostException
import java.nio.ByteBuffer
import java.nio.charset.CharacterCodingException
import java.nio.charset.Charset
import java.nio.charset.CodingErrorAction
import java.util.UUID
import javax.inject.Inject
import javax.inject.Qualifier
import javax.inject.Singleton
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class LkDirectClient

@Singleton
class LkDirectHttp @Inject constructor(
    @param:LkDirectClient private val client: OkHttpClient,
    @param:IoDispatcher private val ioDispatcher: CoroutineDispatcher,
) {
    class Response(val bytes: ByteArray, val status: Int, val miden: String?) {
        val text: String by lazy { decode(bytes, WINDOWS_1251) ?: String(bytes, Charsets.UTF_8) }
    }

    suspend fun get(url: String, miden: String? = null, referer: String? = null): Response =
        send(buildRequest(url, "GET", null, miden, referer))

    suspend fun post(
        url: String,
        form: List<Pair<String, String>>,
        miden: String? = null,
        referer: String? = null,
        extraHeaders: Map<String, String> = emptyMap(),
    ): Response {
        val body = form.joinToString("&") { (name, value) -> "${formEncode(name)}=${formEncode(value)}" }
            .toRequestBody(FORM_TYPE)
        return send(buildRequest(url, "POST", body, miden, referer, extraHeaders))
    }

    suspend fun uploadAttachment(
        url: String,
        idinfo: String,
        fileName: String,
        mimeType: String,
        bytes: ByteArray,
        miden: String,
        referer: String,
    ): Response {
        val boundary = "----LKBoundary" + UUID.randomUUID().toString().replace("-", "")
        val body = ByteArrayOutputStream()
        fun write(text: String) = body.write(text.toByteArray(Charsets.UTF_8))
        for ((name, value) in listOf("id" to idinfo, "item" to "0", "upload" to "1")) {
            write("--$boundary\r\nContent-Disposition: form-data; name=\"$name\"\r\n\r\n$value\r\n")
        }
        val safeName = fileName.replace("\\", "_").replace("\"", "'").replace("\r", "").replace("\n", "")
            .ifEmpty { "file" }
        write("--$boundary\r\nContent-Disposition: form-data; name=\"userfile\"; filename=\"")
        body.write(safeName.toByteArray(WINDOWS_1251))
        write("\"\r\nContent-Type: ${mimeType.ifBlank { "application/octet-stream" }}\r\n\r\n")
        body.write(bytes)
        write("\r\n--$boundary--\r\n")

        val requestBody = body.toByteArray().toRequestBody("multipart/form-data; boundary=$boundary".toMediaType())
        return send(buildRequest(url, "POST", requestBody, miden, referer))
    }

    private suspend fun send(initial: Request): Response = withContext(ioDispatcher) {
        var request = initial
        var miden: String? = null
        repeat(MAX_REDIRECTS + 1) {
            val response = try {
                client.newCall(request).await()
            } catch (failure: IOException) {
                throw map(failure)
            }
            response.use {
                midenIn(it.headers)?.let { fresh -> miden = fresh }
                val location = it.header("Location")
                if (it.code !in REDIRECTS || location == null) {
                    return@withContext Response(it.body.bytes(), it.code, miden)
                }
                request = redirected(request, it.code, location, miden) ?: return@withContext Response(
                    it.body.bytes(), it.code, miden,
                )
            }
        }
        throw LkDirectException.Unreachable(requestMayHaveArrived = true)
    }

    private fun redirected(previous: Request, code: Int, location: String, miden: String?): Request? {
        val target = fixMalformedRedirect(previous.url.resolve(location) ?: return null)
        val keepsMethod = code == 307 || code == 308
        val builder = previous.newBuilder().url(target)
        if (!keepsMethod && previous.method != "GET") {
            builder.method("GET", null)
            builder.removeHeader("Content-Type")
        }
        miden?.let { builder.header("Cookie", "miden=$it") }
        return builder.build()
    }

    private fun buildRequest(
        url: String,
        method: String,
        body: RequestBody?,
        miden: String?,
        referer: String?,
        extraHeaders: Map<String, String> = emptyMap(),
    ): Request = Request.Builder()
        .url(url)
        .method(method, body)
        .header("User-Agent", USER_AGENT)
        .header("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8")
        .header("Accept-Language", "ru-RU,ru;q=0.9,en-US;q=0.8,en;q=0.7")
        .apply {
            miden?.let { header("Cookie", "miden=$it") }
            referer?.let { header("Referer", it) }
            extraHeaders.forEach { (name, value) -> header(name, value) }
        }
        .build()

    companion object {
        private const val MAX_REDIRECTS = 10
        private val REDIRECTS = setOf(301, 302, 303, 307, 308)
        private val FORM_TYPE = "application/x-www-form-urlencoded; charset=UTF-8".toMediaType()
        val WINDOWS_1251: Charset = Charset.forName("windows-1251")

        val USER_AGENT: String =
            "Mozilla/5.0 (Linux; Android ${Build.VERSION.RELEASE ?: "14"}; K) AppleWebKit/537.36 " +
                "(KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"

        internal fun fixMalformedRedirect(url: HttpUrl): HttpUrl {
            if (url.host.lowercase() != "lk.sut.ru" || url.scheme != "http") return url
            val fixed = url.newBuilder().scheme("https")
            if (url.port == 443 || url.port == 80) fixed.port(443)
            return fixed.build()
        }

        internal fun midenIn(headers: Headers): String? {
            for (header in headers.values("Set-Cookie")) {
                for (part in header.replace(",", ";").split(";")) {
                    val trimmed = part.trim()
                    if (trimmed.startsWith("miden=")) {
                        trimmed.removePrefix("miden=").takeIf { it.isNotEmpty() }?.let { return it }
                    }
                }
            }
            return null
        }

        internal fun formEncode(value: String): String = buildString {
            for (byte in value.toByteArray(Charsets.UTF_8)) {
                val c = byte.toInt() and 0xFF
                if (c in 'A'.code..'Z'.code || c in 'a'.code..'z'.code || c in '0'.code..'9'.code ||
                    c == '-'.code || c == '.'.code || c == '_'.code || c == '~'.code
                ) {
                    append(c.toChar())
                } else {
                    append('%').append(HEX[c shr 4]).append(HEX[c and 0xF])
                }
            }
        }

        private const val HEX = "0123456789ABCDEF"

        fun json(response: Response): JsonElement? =
            runCatching { Json.parseToJsonElement(decode(response.bytes, Charsets.UTF_8)!!) }.getOrNull()
                ?: runCatching { Json.parseToJsonElement(response.text) }.getOrNull()

        private fun decode(bytes: ByteArray, charset: Charset): String? = try {
            charset.newDecoder()
                .onMalformedInput(CodingErrorAction.REPORT)
                .onUnmappableCharacter(CodingErrorAction.REPORT)
                .decode(ByteBuffer.wrap(bytes))
                .toString()
        } catch (_: CharacterCodingException) {
            null
        }

        internal fun map(failure: IOException): IOException = when (failure) {
            is LkDirectException -> failure
            is UnknownHostException -> LkDirectException.Offline
            is ConnectException, is NoRouteToHostException -> LkDirectException.Unreachable(requestMayHaveArrived = false)
            is InterruptedIOException -> LkDirectException.Unreachable(requestMayHaveArrived = true)
            else -> LkDirectException.Unreachable(requestMayHaveArrived = true)
        }
    }
}

private suspend fun Call.await(): okhttp3.Response = suspendCancellableCoroutine { continuation ->
    continuation.invokeOnCancellation { cancel() }
    enqueue(
        object : Callback {
            override fun onResponse(call: Call, response: okhttp3.Response) =
                continuation.resume(response) { _, value, _ -> value.close() }

            override fun onFailure(call: Call, e: IOException) {
                if (!continuation.isCancelled) continuation.resumeWithException(e)
            }
        },
    )
}

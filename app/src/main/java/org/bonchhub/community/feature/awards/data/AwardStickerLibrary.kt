package org.bonchhub.community.feature.awards.data

import android.content.Context
import android.util.Log
import android.util.LruCache
import com.airbnb.lottie.LottieComposition
import com.airbnb.lottie.LottieCompositionFactory
import org.bonchhub.community.BuildConfig
import org.bonchhub.community.core.coroutines.ApplicationScope
import org.bonchhub.community.core.coroutines.IoDispatcher
import org.bonchhub.community.core.media.MediaClient
import org.bonchhub.community.feature.awards.domain.AwardSticker
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.async
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.Call
import okhttp3.Callback
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import java.io.ByteArrayInputStream
import java.io.File
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

fun interface AwardStickerPrefetcher {
    fun prefetch(stickers: List<AwardSticker>)
}

interface AwardStickerSource {
    suspend fun fetch(sticker: AwardSticker): ByteArray
}

@Singleton
class HttpAwardStickerSource @Inject constructor(
    @param:MediaClient private val client: OkHttpClient,
) : AwardStickerSource {
    override suspend fun fetch(sticker: AwardSticker): ByteArray {
        val request = Request.Builder().url(BuildConfig.BASE_URL + endpointOf(sticker)).build()
        return suspendCancellableCoroutine { continuation ->
            val call = client.newCall(request)
            continuation.invokeOnCancellation { call.cancel() }
            call.enqueue(object : Callback {
                override fun onFailure(call: Call, e: IOException) {
                    continuation.resumeWithException(e)
                }

                override fun onResponse(call: Call, response: Response) {
                    val result = runCatching {
                        response.use {
                            if (!it.isSuccessful) throw IOException("HTTP ${it.code}")
                            val length = it.body.contentLength()
                            if (length > AwardStickerStore.MAX_BYTES) throw IOException("sticker too large")
                            it.body.bytes()
                        }
                    }
                    result.fold(continuation::resume, continuation::resumeWithException)
                }
            })
        }
    }

    internal fun endpointOf(sticker: AwardSticker): String {
        val path = sticker.path
        return if (path.startsWith("/") && "://" !in path && ".." !in path) {
            path.removePrefix("/")
        } else {
            "awards/stickers/${sticker.id}.tgs"
        }
    }
}

@Singleton
class AssetAwardStickerSource @Inject constructor(
    @param:ApplicationContext private val context: Context,
    @param:IoDispatcher private val ioDispatcher: CoroutineDispatcher,
) : AwardStickerSource {
    override suspend fun fetch(sticker: AwardSticker): ByteArray = withContext(ioDispatcher) {
        val name = sticker.path.substringAfterLast('/')
        context.assets.open("$MOCK_STICKER_ASSETS/$name").use { it.readBytes() }
    }
}

const val MOCK_STICKER_ASSETS = "mock/award_stickers"

@Singleton
class AwardStickerLibrary @Inject constructor(
    @param:ApplicationContext context: Context,
    private val source: AwardStickerSource,
    @param:ApplicationScope private val scope: CoroutineScope,
    @param:IoDispatcher private val ioDispatcher: CoroutineDispatcher,
) : AwardStickerPrefetcher {
    private val store = AwardStickerStore(File(context.cacheDir, STICKER_DIRECTORY))

    private val compositions = LruCache<String, LottieComposition>(MAX_COMPOSITIONS)

    private val lock = Mutex()
    private val inFlight = HashMap<String, Deferred<LottieComposition?>>()

    private val marked: MutableSet<String> = java.util.Collections.synchronizedSet(HashSet())

    @Volatile
    private var evicted = false

    fun cached(sticker: AwardSticker): LottieComposition? = compositions.get(sticker.id)

    suspend fun composition(sticker: AwardSticker): LottieComposition? {
        compositions.get(sticker.id)?.let { return it }
        val job = lock.withLock {
            inFlight.getOrPut(sticker.id) {
                scope.async(ioDispatcher) { load(sticker) }
                    .also { deferred ->
                        deferred.invokeOnCompletion {
                            scope.launch { lock.withLock { inFlight.remove(sticker.id, deferred) } }
                        }
                    }
            }
        }
        return job.await()
    }

    override fun prefetch(stickers: List<AwardSticker>) {
        val missing = stickers.distinctBy { it.id }.filter { compositions.get(it.id) == null }
        if (missing.isEmpty()) return
        scope.launch(ioDispatcher) {
            missing.forEach { sticker ->
                if (store.read(sticker.id) == null) runCatching { download(sticker) }
            }
        }
    }

    private suspend fun load(sticker: AwardSticker): LottieComposition? {
        if (!AwardStickerStore.isValidId(sticker.id)) {
            Log.w(TAG, "sticker id is not a SHA-256: ${sticker.id.take(16)}")
            return null
        }
        evictOnce()
        return try {
            val bytes = store.read(sticker.id) ?: download(sticker) ?: return null
            val composition = parse(sticker, bytes)
            if (composition == null) {
                store.remove(sticker.id)
                return null
            }
            if (marked.add(sticker.id)) store.markUsed(sticker.id)
            compositions.put(sticker.id, composition)
            composition
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (error: Exception) {
            Log.w(TAG, "sticker ${sticker.id.take(12)} unavailable: ${error.javaClass.simpleName}")
            null
        }
    }

    private suspend fun download(sticker: AwardSticker): ByteArray? {
        val bytes = source.fetch(sticker)
        if (!store.save(sticker.id, bytes)) {
            Log.w(TAG, "downloaded sticker ${sticker.id.take(12)} does not match its id")
            return null
        }
        return bytes
    }

    private fun parse(sticker: AwardSticker, bytes: ByteArray): LottieComposition? {
        val json = runCatching { TgsDecoder.jsonBytes(bytes) }.getOrNull() ?: return null
        val result = LottieCompositionFactory.fromJsonInputStreamSync(ByteArrayInputStream(json), null)
        result.exception?.let { Log.w(TAG, "sticker ${sticker.id.take(12)} did not parse", it) }
        return result.value
    }

    private fun evictOnce() {
        if (evicted) return
        evicted = true
        store.evict()
    }

    private companion object {
        const val TAG = "AwardStickers"
        const val STICKER_DIRECTORY = "award_stickers"

        const val MAX_COMPOSITIONS = 24
    }
}

package org.bonchhub.community.feature.messenger.data

import org.bonchhub.community.core.account.AccountRepository
import org.bonchhub.community.core.coroutines.ApplicationScope
import org.bonchhub.community.core.time.AppClock
import org.bonchhub.community.core.video.domain.VideoStream
import org.bonchhub.community.feature.messenger.domain.MessagePhoto
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import android.content.Context
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.Duration
import java.time.Instant
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class MessengerVideoLinks @Inject constructor(
    private val remote: MessengerRemoteDataSource,
    private val accounts: AccountRepository,
    private val clock: AppClock,
    @param:ApplicationScope private val scope: CoroutineScope,
) {
    private data class Key(val owner: String, val videoId: Long)

    private class Link(val url: String, val expiresAt: Instant)

    private val lock = Mutex()
    private val links = HashMap<Key, Link>()
    private val inFlight = HashMap<Key, Deferred<String?>>()

    suspend fun url(videoId: Long): String? {
        val owner = accounts.account.first()?.userId ?: return null
        val key = Key(owner, videoId)
        val request = lock.withLock {
            links[key]?.takeIf { Duration.between(clock.instant(), it.expiresAt) > FRESH_MARGIN }?.let { return it.url }
            inFlight[key] ?: scope.async { fetch(key) }.also { inFlight[key] = it }
        }
        return request.await()
    }

    fun streamOf(photo: MessagePhoto): VideoStream? {
        val video = photo.video ?: return null
        video.localFile?.let { return VideoStream.Direct("file://$it") }
        val id = photo.serverId ?: return null
        return VideoStream.OnDemand("messaging-video-$id") { url(id) }
    }

    private suspend fun fetch(key: Key): String? {
        val answer = try {
            remote.videoPlayback(key.videoId)
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (_: Exception) {
            null
        }
        lock.withLock {
            inFlight.remove(key)
            if (answer != null) {
                val expiresAt = answer.expiresAt.takeIf { it > 0 }?.let(Instant::ofEpochSecond)
                    ?: clock.instant().plus(ASSUMED_LIFETIME)
                links[key] = Link(answer.url, expiresAt)
            }
        }
        return answer?.url
    }

    private companion object {
        val FRESH_MARGIN: Duration = Duration.ofMinutes(30)

        val ASSUMED_LIFETIME: Duration = Duration.ofHours(6)
    }
}

@EntryPoint
@InstallIn(SingletonComponent::class)
interface MessengerVideoEntryPoint {
    fun videoLinks(): MessengerVideoLinks
}

fun Context.messengerVideoLinks(): MessengerVideoLinks =
    EntryPointAccessors.fromApplication(applicationContext, MessengerVideoEntryPoint::class.java).videoLinks()

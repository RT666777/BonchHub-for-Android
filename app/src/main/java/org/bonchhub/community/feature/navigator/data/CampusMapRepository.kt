package org.bonchhub.community.feature.navigator.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import org.bonchhub.community.core.coroutines.ApplicationScope
import org.bonchhub.community.core.coroutines.DefaultDispatcher
import org.bonchhub.community.feature.navigator.domain.BuildingMap
import org.bonchhub.community.feature.navigator.domain.Campus
import org.bonchhub.community.feature.navigator.domain.CampusContent
import org.bonchhub.community.feature.navigator.domain.CampusContentComposer
import org.bonchhub.community.feature.navigator.domain.Floor
import org.bonchhub.community.feature.navigator.domain.NavigatorOverlay
import org.bonchhub.community.feature.navigator.domain.PlaceDirectory
import org.bonchhub.community.feature.navigator.domain.ScheduleRoomLocator
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.async
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TimeSource

@Singleton
class CampusMapRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    @DefaultDispatcher private val dispatcher: CoroutineDispatcher,
    @ApplicationScope private val scope: CoroutineScope,
    private val overlayStore: NavigatorOverlayStore,
    private val overlayRemote: NavigatorOverlayRemoteDataSource,
) {
    private val lock = Mutex()
    private val graphs = HashMap<Campus, BuildingMap>()
    private val basePlaces = HashMap<Campus, PlaceDirectory>()
    private val contents = HashMap<Campus, CampusContent>()
    private var roomLocator: ScheduleRoomLocator? = null

    private var overlay: NavigatorOverlay = NavigatorOverlay.Empty
    private var overlayEtag: String? = null
    private var hasReadStoredOverlay = false
    private var lastOverlayCheck: TimeSource.Monotonic.ValueTimeMark? = null
    private var overlayRefresh: Deferred<Unit>? = null

    private val planLock = Mutex()
    private val plans = LinkedHashMap<PlanKey, FloorPlan>()
    private val logos = HashMap<String, Bitmap?>()

    private data class PlanKey(val campus: Campus, val floor: Floor, val overlayRevision: Long)

    suspend fun map(campus: Campus = Campus.BOLSHEVIKOV): BuildingMap = lock.withLock { graphLocked(campus) }

    suspend fun roomLocator(): ScheduleRoomLocator = lock.withLock {
        roomLocator ?: withContext(dispatcher) { ScheduleRoomLocator(graphLocked(Campus.BOLSHEVIKOV)) }
            .also { roomLocator = it }
    }

    suspend fun content(campus: Campus = Campus.BOLSHEVIKOV): CampusContent {
        if (!campus.hasServerOverlay) return lock.withLock { contentLocked(campus, NavigatorOverlay.Empty) }

        readStoredOverlayIfNeeded()
        if (lock.withLock { overlay.isEmpty && overlayEtag == null && lastOverlayCheck == null }) {
            val refresh = startOverlayRefresh()
            withTimeoutOrNull(FIRST_OVERLAY_DEADLINE) { refresh.await() }
        } else {
            refreshOverlayIfNeeded()
        }

        return lock.withLock { contentLocked(campus, overlay) }
    }

    private suspend fun contentLocked(campus: Campus, overlay: NavigatorOverlay): CampusContent =
        contents[campus]?.takeIf { it.overlayRevision == overlay.revision }
            ?: withContext(dispatcher) {
                val map = graphLocked(campus)
                val places = basePlaces[campus]
                    ?: PlaceDirectoryLoader.parse(readAsset(campus.placesAsset), map).also { basePlaces[campus] = it }
                CampusContentComposer.compose(map, places, overlay)
            }.also { contents[campus] = it }

    suspend fun plan(floor: Floor, content: CampusContent): FloorPlan = planLock.withLock {
        val key = PlanKey(content.map.campus, floor, content.overlayRevision)
        plans.remove(key)?.also { plans[key] = it }
            ?: withContext(dispatcher) {
                FloorPlanLoader.parse(
                    floor = floor,
                    raw = readAsset(content.map.campus.planAsset(floor)),
                    places = content.places.placesOn(floor),
                    logo = ::logo,
                )
            }.also { parsed ->
                plans[key] = parsed
                while (plans.size > PLAN_CACHE_SIZE) plans.remove(plans.keys.first())
            }
    }

    fun refreshOverlayIfNeeded() {
        val last = lastOverlayCheck
        if (last != null && last.elapsedNow() < OVERLAY_REFRESH_INTERVAL) return
        startOverlayRefresh()
    }

    private fun startOverlayRefresh(): Deferred<Unit> = synchronized(this) {
        overlayRefresh?.takeIf { it.isActive }?.let { return it }
        scope.async {
            readStoredOverlayIfNeeded()
            val etag = lock.withLock { overlayEtag }
            val fetched = runCatching { overlayRemote.fetch(etag) }.getOrNull()
            if (fetched is OverlayFetch.Updated) {
                val parsed = runCatching { NavigatorOverlayWire.parse(fetched.document) }.getOrNull()
                if (parsed != null) {
                    overlayStore.save(NavigatorOverlayStore.Stored(fetched.document, fetched.etag))
                    lock.withLock {
                        overlay = parsed
                        overlayEtag = fetched.etag
                    }
                }
            }
            lock.withLock { lastOverlayCheck = TimeSource.Monotonic.markNow() }
        }.also { overlayRefresh = it }
    }

    private suspend fun readStoredOverlayIfNeeded() {
        if (lock.withLock { hasReadStoredOverlay }) return
        val stored = overlayStore.load()
        val parsed = stored?.let { runCatching { NavigatorOverlayWire.parse(it.document) }.getOrNull() }
        lock.withLock {
            if (hasReadStoredOverlay) return
            hasReadStoredOverlay = true
            if (parsed != null) {
                overlay = parsed
                overlayEtag = stored.etag
            }
        }
    }

    private suspend fun graphLocked(campus: Campus): BuildingMap =
        graphs[campus] ?: withContext(dispatcher) {
            BuildingMapLoader.parse(readAsset(campus.graphAsset), campus)
        }.also { graphs[campus] = it }

    private fun logo(name: String): Bitmap? = synchronized(logos) {
        logos.getOrPut(name) {
            runCatching {
                context.assets.open("navigator/$name.webp").use(BitmapFactory::decodeStream)
            }.getOrNull()
        }
    }

    private fun readAsset(name: String): String =
        context.assets.open(name).bufferedReader().use { it.readText() }

    private companion object {
        const val PLAN_CACHE_SIZE = 3

        val OVERLAY_REFRESH_INTERVAL = 15.minutes

        val FIRST_OVERLAY_DEADLINE = 1.5.seconds
    }
}

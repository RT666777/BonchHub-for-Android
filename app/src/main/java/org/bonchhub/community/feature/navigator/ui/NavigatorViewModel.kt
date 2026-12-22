package org.bonchhub.community.feature.navigator.ui

import androidx.compose.runtime.Immutable
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import org.bonchhub.community.core.time.AppClock
import org.bonchhub.community.feature.lesson.data.RoomPhotosRepository
import org.bonchhub.community.feature.lesson.domain.RoomPhoto
import org.bonchhub.community.feature.navigator.data.CampusMapRepository
import org.bonchhub.community.feature.navigator.data.FloorPlan
import org.bonchhub.community.feature.navigator.data.LessonContextSource
import org.bonchhub.community.feature.navigator.data.NavigatorHistoryStore
import org.bonchhub.community.feature.navigator.domain.Campus
import org.bonchhub.community.feature.navigator.domain.CampusContent
import org.bonchhub.community.feature.navigator.domain.EndpointRole
import org.bonchhub.community.feature.navigator.domain.EndpointSource
import org.bonchhub.community.feature.navigator.domain.Floor
import org.bonchhub.community.feature.navigator.domain.MapNodeId
import org.bonchhub.community.feature.navigator.domain.MapPlace
import org.bonchhub.community.feature.navigator.domain.MapPoint
import org.bonchhub.community.feature.navigator.domain.MapSearchIndex
import org.bonchhub.community.feature.navigator.domain.NavigatorEndpoint
import org.bonchhub.community.feature.navigator.domain.NavigatorLessonContext
import org.bonchhub.community.feature.navigator.domain.NavigatorShortcut
import org.bonchhub.community.feature.navigator.domain.NearbyPlace
import org.bonchhub.community.feature.navigator.domain.NaturalOrder
import org.bonchhub.community.feature.navigator.domain.NodeKind
import org.bonchhub.community.feature.navigator.domain.Route
import org.bonchhub.community.feature.navigator.domain.RouteFinder
import org.bonchhub.community.feature.navigator.domain.RouteOptions
import org.bonchhub.community.feature.navigator.domain.RoutePlan
import org.bonchhub.community.feature.navigator.domain.RoutingFailure
import org.bonchhub.community.feature.navigator.domain.nearbyPlaces
import org.bonchhub.community.navigation.NavigatorDestination
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDateTime
import javax.inject.Inject

@Immutable
sealed interface PlaceListQuery {
    data class Shortcut(val shortcut: NavigatorShortcut) : PlaceListQuery

    data class FloorDirectory(val floor: Floor) : PlaceListQuery
}

@Immutable
sealed interface NavigatorCard {
    data object Home : NavigatorCard
    data class PlaceList(val query: PlaceListQuery) : NavigatorCard
    data class Place(val id: MapNodeId) : NavigatorCard
    data object Route : NavigatorCard

    data class EndpointPicker(val role: EndpointRole) : NavigatorCard

    data class PickOnMap(val role: EndpointRole) : NavigatorCard
}

@Immutable
data class NavigatorUiState(
    val isLoading: Boolean = true,

    val assetFailure: Boolean = false,

    val content: CampusContent? = null,

    val campus: Campus = Campus.BOLSHEVIKOV,

    val switchingCampus: Campus? = null,

    val shortcuts: List<NavigatorShortcut> = emptyList(),

    val visibleFloor: Floor = Floor.FIRST,
    val plan: FloorPlan? = null,

    val cards: List<NavigatorCard> = listOf(NavigatorCard.Home),

    val origin: NavigatorEndpoint? = null,
    val destination: NavigatorEndpoint? = null,
    val routeOptions: RouteOptions = RouteOptions(),
    val route: Route? = null,
    val routeFailure: RoutingFailure? = null,
    val minutesByMode: Map<RouteOptions.Mode, Int> = emptyMap(),
    val selectedSegment: Int = 0,

    val pickingMissed: Boolean = false,

    val lessonContext: NavigatorLessonContext = NavigatorLessonContext.Empty,
    val recentPlaceIds: List<MapNodeId> = emptyList(),
    val favoritePlaceIds: List<MapNodeId> = emptyList(),

    val searchQuery: String = "",
    val searchResults: MapSearchIndex.Results = MapSearchIndex.Results(),

    val nearby: List<NearbyPlace> = emptyList(),
    val listPlaces: List<MapPlace> = emptyList(),
    val now: LocalDateTime = LocalDateTime.MIN,
) {
    val topCard: NavigatorCard get() = cards.last()

    val selectedPlace: MapPlace?
        get() = (topCard as? NavigatorCard.Place)?.id?.let { content?.places?.place(it) }

    val pickingRole: EndpointRole? get() = (topCard as? NavigatorCard.PickOnMap)?.role

    val showsRoute: Boolean get() = NavigatorCard.Route in cards

    fun place(id: MapNodeId): MapPlace? = content?.places?.place(id)
}

interface NavigatorIntents {
    fun onCloseTopCard()
    fun onSelectPlace(id: MapNodeId)
    fun onOpenShortcut(shortcut: NavigatorShortcut)
    fun onOpenFloorDirectory()
    fun onToggleFavorite(id: MapNodeId)
    fun onClearRecents()
    fun onSearchQueryChanged(query: String)
    fun onSelectFloor(floor: Floor)

    fun onSelectCampus(campus: Campus)
    fun onMapTap(point: MapPoint, tolerance: Float)
    fun onRouteTo(id: MapNodeId)
    fun onRouteFrom(id: MapNodeId)
    fun onRouteToNextLesson()
    fun onEditEndpoint(role: EndpointRole)
    fun onChooseEndpoint(id: MapNodeId, role: EndpointRole)
    fun onChooseEntrance(role: EndpointRole)
    fun onChooseCurrentLesson(role: EndpointRole)
    fun onBeginPickingOnMap(role: EndpointRole)
    fun onSwapEndpoints()
    fun onSetRouteMode(mode: RouteOptions.Mode)
    fun onSetAvoidsOutdoor(avoids: Boolean)
    fun onSelectSegment(index: Int)
}

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class NavigatorViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val repository: CampusMapRepository,
    private val history: NavigatorHistoryStore,
    private val lessons: LessonContextSource,
    private val roomPhotos: RoomPhotosRepository,
    private val clock: AppClock,
) : ViewModel(), NavigatorIntents {
    private val requestedPlace: String = savedStateHandle.toRoute<NavigatorDestination>().placeId

    private val _uiState = MutableStateFlow(NavigatorUiState())
    val uiState: StateFlow<NavigatorUiState> = _uiState.asStateFlow()

    val placePhotos: StateFlow<List<RoomPhoto>?> = _uiState
        .map { it.selectedPlace?.takeIf { place -> place.roomNumber != null }?.roomNumberText }
        .distinctUntilChanged()
        .flatMapLatest { room ->
            if (room == null) {
                flowOf(null)
            } else {
                val section = roomPhotos.photosSection(room)
                section.observe().onStart {
                    viewModelScope.launch { runCatching { if (!section.isFresh()) section.refresh() } }
                }
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private var finder: RouteFinder? = null
    private var planJob: Job? = null
    private var planFloor: Floor? = null
    private var planContent: CampusContent? = null

    init {
        load()
    }

    private fun load() {
        viewModelScope.launch {
            val initialCampus = if (requestedPlace.isNotEmpty()) {
                Campus.BOLSHEVIKOV
            } else {
                runCatching { history.campus.first() }.getOrDefault(Campus.BOLSHEVIKOV)
            }
            val content = runCatching { repository.content(initialCampus) }.getOrNull()
            if (content == null) {
                _uiState.update { it.copy(isLoading = false, assetFailure = true) }
                return@launch
            }
            finder = RouteFinder(content.map)
            val options = runCatching { history.routeOptions.first() }.getOrDefault(RouteOptions())
            val campusOptions = if (content.map.hasElevators) options else options.copy(mode = RouteOptions.Mode.OPTIMAL)

            update {
                it.copy(
                    isLoading = false,
                    content = content,
                    campus = initialCampus,
                    shortcuts = NavigatorShortcut.of(content.places),
                    visibleFloor = content.map.floors.firstOrNull() ?: Floor.FIRST,
                    routeOptions = campusOptions,
                )
            }
            if (requestedPlace.isNotEmpty()) onSelectPlace(MapNodeId(requestedPlace))

            launch { history.recentPlaceIds.collect { ids -> update { it.copy(recentPlaceIds = ids) } } }
            launch { history.favoritePlaceIds.collect { ids -> update { it.copy(favoritePlaceIds = ids) } } }
            launch {
                val context = runCatching { lessons.read(content) }.getOrDefault(NavigatorLessonContext.Empty)
                update { it.copy(lessonContext = context) }
            }
        }
    }

    override fun onSelectCampus(campus: Campus) {
        if (campus == _uiState.value.campus) return
        viewModelScope.launch { history.setCampus(campus) }

        viewModelScope.launch {
            _uiState.update { it.copy(switchingCampus = campus) }
            try {
                switchCampus(campus)
            } finally {
                _uiState.update { state -> if (state.switchingCampus == campus) state.copy(switchingCampus = null) else state }
            }
        }
    }

    private suspend fun switchCampus(campus: Campus) {
        val content = runCatching { repository.content(campus) }.getOrNull() ?: return
        finder = RouteFinder(content.map)
        val stored = runCatching { history.routeOptions.first() }.getOrDefault(_uiState.value.routeOptions)
        val options = if (content.map.hasElevators) stored else stored.copy(mode = RouteOptions.Mode.OPTIMAL)
        val floor = content.map.floors.firstOrNull() ?: Floor.FIRST

        update { state ->
            state.copy(
                content = content,
                campus = campus,
                shortcuts = NavigatorShortcut.of(content.places),
                visibleFloor = floor,
                plan = null,
                routeOptions = options,
                cards = listOf(NavigatorCard.Home),
            ).clearingRoute().copy(
                pickingMissed = false,
                searchQuery = "",
                searchResults = MapSearchIndex.Results(),
            )
        }

        val context = runCatching { lessons.read(content) }.getOrDefault(NavigatorLessonContext.Empty)
        update { it.copy(lessonContext = context) }
    }

    override fun onCloseTopCard() {
        update { state ->
            if (state.cards.size <= 1) return@update state
            val closing = state.topCard
            val next = state.copy(cards = state.cards.dropLast(1), pickingMissed = false)
            if (closing == NavigatorCard.Route) next.clearingRoute() else next
        }
    }

    override fun onSelectPlace(id: MapNodeId) {
        val place = _uiState.value.place(id) ?: return
        update { state ->
            val base = if (state.topCard is NavigatorCard.Place) state.cards.dropLast(1) else state.cards
            state.copy(cards = base + NavigatorCard.Place(id), visibleFloor = place.floor)
        }
        viewModelScope.launch { history.recordVisit(id) }
    }

    override fun onOpenShortcut(shortcut: NavigatorShortcut) {
        val places = _uiState.value.content?.places?.places.orEmpty().filter(shortcut::matches)
        update { state ->
            val counts = places.groupingBy(MapPlace::floor).eachCount()
            val floor = if (state.visibleFloor in counts) {
                state.visibleFloor
            } else {
                counts.maxWithOrNull(compareBy<Map.Entry<Floor, Int>> { it.value }.thenByDescending { it.key.number })
                    ?.key ?: state.visibleFloor
            }
            state.copy(
                cards = state.cards + NavigatorCard.PlaceList(PlaceListQuery.Shortcut(shortcut)),
                visibleFloor = floor,
            )
        }
    }

    override fun onOpenFloorDirectory() {
        update { it.copy(cards = it.cards + NavigatorCard.PlaceList(PlaceListQuery.FloorDirectory(it.visibleFloor))) }
    }

    override fun onToggleFavorite(id: MapNodeId) {
        val isFavorite = id in _uiState.value.favoritePlaceIds
        viewModelScope.launch { history.setFavorite(id, !isFavorite) }
    }

    override fun onClearRecents() {
        viewModelScope.launch { history.clearRecents() }
    }

    override fun onSearchQueryChanged(query: String) {
        val content = _uiState.value.content ?: return
        _uiState.update {
            it.copy(
                searchQuery = query,
                searchResults = if (query.isBlank()) {
                    MapSearchIndex.Results()
                } else {
                    content.searchIndex.search(query, near = it.visibleFloor)
                },
            )
        }
    }

    override fun onSelectFloor(floor: Floor) {
        update { state ->
            val leg = state.route?.segments?.indexOfFirst { it.floor == floor }?.takeIf { it >= 0 }
            state.copy(visibleFloor = floor, selectedSegment = leg ?: state.selectedSegment)
        }
    }

    override fun onMapTap(point: MapPoint, tolerance: Float) {
        val state = _uiState.value
        val content = state.content ?: return
        val hit = content.places.hitTest(point, state.visibleFloor, tolerance)

        val role = state.pickingRole
        if (role != null) {
            val endpoint = when {
                hit != null -> NavigatorEndpoint(hit.node, EndpointSource.PLACE)
                else -> content.map.nearestWalkableNode(point, state.visibleFloor)
                    ?.let { NavigatorEndpoint(it, EndpointSource.PICKED_ON_MAP) }
            }
            if (endpoint == null) {
                _uiState.update { it.copy(pickingMissed = true) }
            } else {
                setEndpoint(endpoint, role)
            }
            return
        }

        when {
            hit != null -> onSelectPlace(hit.id)
            state.topCard is NavigatorCard.Place -> onCloseTopCard()
        }
    }

    override fun onRouteTo(id: MapNodeId) {
        val place = _uiState.value.place(id) ?: return
        update { state ->
            val origin = state.origin?.takeIf { it.node.id != id } ?: state.defaultOrigin(excluding = id)
            state.copy(destination = NavigatorEndpoint(place.node, EndpointSource.PLACE), origin = origin)
                .showingRouteCard()
                .rebuildingRoute()
        }
    }

    override fun onRouteFrom(id: MapNodeId) {
        val place = _uiState.value.place(id) ?: return
        update { state ->
            state.copy(
                origin = NavigatorEndpoint(place.node, EndpointSource.PLACE),
                destination = state.destination?.takeIf { it.node.id != id },
            ).showingRouteCard().rebuildingRoute()
        }
    }

    override fun onRouteToNextLesson() {
        _uiState.value.lessonContext.next?.let { onRouteTo(it.place.id) }
    }

    override fun onEditEndpoint(role: EndpointRole) {
        update { it.copy(cards = it.cards + NavigatorCard.EndpointPicker(role)) }
    }

    override fun onChooseEndpoint(id: MapNodeId, role: EndpointRole) {
        val place = _uiState.value.place(id) ?: return
        setEndpoint(NavigatorEndpoint(place.node, EndpointSource.PLACE), role)
        viewModelScope.launch { history.recordVisit(id) }
    }

    override fun onChooseEntrance(role: EndpointRole) {
        val entrance = _uiState.value.content?.map?.entrance ?: return
        setEndpoint(NavigatorEndpoint(entrance, EndpointSource.PLACE), role)
    }

    override fun onChooseCurrentLesson(role: EndpointRole) {
        val current = _uiState.value.lessonContext.current ?: return
        setEndpoint(NavigatorEndpoint(current.place.node, EndpointSource.CURRENT_LESSON), role)
    }

    override fun onBeginPickingOnMap(role: EndpointRole) {
        update { state ->
            val base = if (state.topCard is NavigatorCard.EndpointPicker) state.cards.dropLast(1) else state.cards
            state.copy(cards = base + NavigatorCard.PickOnMap(role), pickingMissed = false)
        }
    }

    override fun onSwapEndpoints() {
        update { it.copy(origin = it.destination, destination = it.origin).rebuildingRoute() }
    }

    override fun onSetRouteMode(mode: RouteOptions.Mode) {
        val options = _uiState.value.routeOptions.copy(mode = mode)
        update { it.copy(routeOptions = options).rebuildingRoute() }
        viewModelScope.launch { history.setRouteOptions(options) }
    }

    override fun onSetAvoidsOutdoor(avoids: Boolean) {
        val options = _uiState.value.routeOptions.copy(avoidsOutdoor = avoids)
        update { it.copy(routeOptions = options).rebuildingRoute() }
        viewModelScope.launch { history.setRouteOptions(options) }
    }

    override fun onSelectSegment(index: Int) {
        update { state ->
            val segment = state.route?.segments?.getOrNull(index) ?: return@update state
            state.copy(selectedSegment = index, visibleFloor = segment.floor)
        }
    }

    private fun setEndpoint(endpoint: NavigatorEndpoint, role: EndpointRole) {
        update { state ->
            var next = when (role) {
                EndpointRole.ORIGIN -> state.copy(origin = endpoint)
                EndpointRole.DESTINATION -> state.copy(destination = endpoint)
            }
            val other = if (role == EndpointRole.ORIGIN) next.destination else next.origin
            if (other?.node?.id == endpoint.node.id) {
                next = if (role == EndpointRole.ORIGIN) next.copy(destination = null) else next.copy(origin = null)
            }
            val top = next.topCard
            if (top is NavigatorCard.EndpointPicker || top is NavigatorCard.PickOnMap) {
                next = next.copy(cards = next.cards.dropLast(1))
            }
            if (NavigatorCard.Route !in next.cards) next = next.copy(cards = next.cards + NavigatorCard.Route)
            next.copy(visibleFloor = endpoint.floor, pickingMissed = false).rebuildingRoute()
        }
    }

    private fun NavigatorUiState.showingRouteCard(): NavigatorUiState {
        val index = cards.lastIndexOf(NavigatorCard.Route)
        return copy(cards = if (index >= 0) cards.take(index + 1) else cards + NavigatorCard.Route)
    }

    private fun NavigatorUiState.defaultOrigin(excluding: MapNodeId): NavigatorEndpoint? {
        lessonContext.current?.takeIf { it.place.id != excluding }?.let {
            return NavigatorEndpoint(it.place.node, EndpointSource.CURRENT_LESSON)
        }
        val entrance = content?.map?.entrance?.takeIf { it.id != excluding } ?: return null
        return NavigatorEndpoint(entrance, EndpointSource.DEFAULT_ENTRANCE)
    }

    private fun NavigatorUiState.rebuildingRoute(): NavigatorUiState {
        val finder = finder
        val origin = origin
        val destination = destination
        if (finder == null || origin == null || destination == null) {
            return copy(route = null, routeFailure = null, minutesByMode = emptyMap(), selectedSegment = 0)
        }

        val minutes = HashMap<RouteOptions.Mode, Int>()
        var chosen: RoutePlan? = null
        for (mode in RouteOptions.Mode.entries) {
            val plan = finder.route(origin.node.id, destination.node.id, routeOptions.copy(mode = mode))
            plan.routeOrNull?.let { minutes[mode] = it.minutes }
            if (mode == routeOptions.mode) chosen = plan
        }
        val route = chosen?.routeOrNull
        return copy(
            route = route,
            routeFailure = (chosen as? RoutePlan.Failed)?.failure,
            minutesByMode = minutes,
            selectedSegment = 0,
            visibleFloor = route?.segments?.firstOrNull()?.floor ?: visibleFloor,
        )
    }

    private fun NavigatorUiState.clearingRoute(): NavigatorUiState = copy(
        origin = null,
        destination = null,
        route = null,
        routeFailure = null,
        minutesByMode = emptyMap(),
        selectedSegment = 0,
    )

    private fun update(transform: (NavigatorUiState) -> NavigatorUiState) {
        _uiState.update { state -> transform(state).withTopCardData(previous = state) }
        val after = _uiState.value
        if (after.content != null && after.plan?.floor != after.visibleFloor) {
            loadPlan(after.visibleFloor, after.content)
        }
    }

    private fun NavigatorUiState.withTopCardData(previous: NavigatorUiState): NavigatorUiState {
        if (topCard == previous.topCard && content === previous.content) return this
        val content = content ?: return this
        val finder = finder
        return copy(
            nearby = (topCard as? NavigatorCard.Place)?.id?.let(content.places::place)
                ?.takeIf { finder != null }
                ?.let { nearbyPlaces(it, content.places, finder!!) }
                .orEmpty(),
            listPlaces = (topCard as? NavigatorCard.PlaceList)?.query?.let { placesFor(it, content) }.orEmpty(),
            now = clock.now(),
        )
    }

    private fun loadPlan(floor: Floor, content: CampusContent) {
        if (planFloor == floor && planContent === content && planJob?.isActive == true) return
        planFloor = floor
        planContent = content
        planJob?.cancel()
        planJob = viewModelScope.launch {
            val plan = try {
                repository.plan(floor, content)
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (_: Exception) {
                _uiState.update { it.copy(assetFailure = true) }
                return@launch
            }
            _uiState.update { state -> if (state.visibleFloor == floor) state.copy(plan = plan) else state }
        }
    }
}

internal fun placesFor(query: PlaceListQuery, content: CampusContent): List<MapPlace> = when (query) {
    is PlaceListQuery.Shortcut -> content.places.places
        .filter(query.shortcut::matches)
        .sortedWith(compareBy<MapPlace> { it.floor.number }.thenComparator(::compareByName))

    is PlaceListQuery.FloorDirectory -> content.places.placesOn(query.floor)
        .filter {
            when (it.node.kind) {
                is NodeKind.Room, NodeKind.Poi, is NodeKind.Restroom, NodeKind.Entrance, is NodeKind.Amenity -> true
                is NodeKind.Elevator, is NodeKind.Stairs, NodeKind.Waypoint -> false
            }
        }
        .sortedWith(compareBy<MapPlace> { it.name == null }.thenComparator(::compareByName))
}

private fun compareByName(a: MapPlace, b: MapPlace): Int =
    NaturalOrder.compare(sortName(a), sortName(b))

private fun sortName(place: MapPlace): String =
    place.name ?: place.amenity?.kind?.title ?: place.roomNumberText ?: place.id.value

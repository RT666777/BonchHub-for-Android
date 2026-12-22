package org.bonchhub.community.feature.navigator.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.BottomSheetScaffold
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberBottomSheetScaffoldState
import androidx.compose.material3.rememberStandardBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.bonchhub.community.R
import org.bonchhub.community.core.designsystem.component.BonchIcons
import org.bonchhub.community.core.designsystem.component.BonchListSection
import org.bonchhub.community.core.designsystem.component.BonchModalSheet
import org.bonchhub.community.core.designsystem.component.BonchRadioRow
import org.bonchhub.community.core.designsystem.component.BonchRowText
import org.bonchhub.community.core.designsystem.component.BonchSheetColumn
import org.bonchhub.community.core.designsystem.component.MessageState
import org.bonchhub.community.core.designsystem.component.SearchQueryEffect
import org.bonchhub.community.core.designsystem.component.maxSheetHeight
import org.bonchhub.community.core.designsystem.component.rememberBonchSheetHandle
import org.bonchhub.community.core.designsystem.theme.BonchMotion
import org.bonchhub.community.core.ui.LocalHaptics
import org.bonchhub.community.feature.lesson.domain.RoomPhoto
import org.bonchhub.community.feature.navigator.domain.Campus
import org.bonchhub.community.feature.navigator.domain.EndpointRole
import org.bonchhub.community.feature.navigator.domain.MapPoint
import org.bonchhub.community.feature.navigator.domain.MapRect
import org.bonchhub.community.feature.navigator.ui.canvas.CampusMapCanvas
import org.bonchhub.community.feature.navigator.ui.canvas.CampusMapState
import org.bonchhub.community.feature.navigator.ui.canvas.MapMarker
import org.bonchhub.community.feature.navigator.ui.canvas.MapPinModel
import org.bonchhub.community.feature.navigator.ui.canvas.MapViewportInsets
import org.bonchhub.community.feature.navigator.ui.components.FloorSwitcher
import org.bonchhub.community.feature.navigator.ui.components.FloorSwitcherWidth
import org.bonchhub.community.feature.navigator.ui.components.CoversNavigatorSheet
import org.bonchhub.community.feature.navigator.ui.components.HomeCard
import org.bonchhub.community.feature.navigator.ui.components.LocalNavigatorSheetCover
import org.bonchhub.community.feature.navigator.ui.components.NavigatorSheetCover
import org.bonchhub.community.feature.navigator.ui.components.PickOnMapCard
import org.bonchhub.community.feature.navigator.ui.components.PlaceCard
import org.bonchhub.community.feature.navigator.ui.components.PlaceListCard
import org.bonchhub.community.feature.navigator.ui.components.RouteCard
import org.bonchhub.community.feature.navigator.ui.components.SheetBottomPadding
import org.bonchhub.community.feature.navigator.ui.components.fadeThroughSpec
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

@Composable
fun NavigatorRoute(
    onBack: () -> Unit,
    viewModel: NavigatorViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val photos by viewModel.placePhotos.collectAsStateWithLifecycle()

    NavigatorScreen(uiState = uiState, photos = photos, intents = viewModel, onBack = onBack)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun NavigatorScreen(
    uiState: NavigatorUiState,
    photos: List<RoomPhoto>?,
    intents: NavigatorIntents,
    onBack: () -> Unit,
) {
    val haptics = LocalHaptics.current
    val density = LocalDensity.current
    val focusManager = LocalFocusManager.current
    val scope = rememberCoroutineScope()
    val mapState = remember(uiState.campus) { CampusMapState(onEdgeReached = haptics::tick) }

    val sheetState = rememberStandardBottomSheetState(
        initialValue = SheetValue.PartiallyExpanded,
        skipHiddenState = true,
    )
    val scaffoldState = rememberBottomSheetScaffoldState(bottomSheetState = sheetState)

    val top = uiState.topCard
    val searchStates = remember { HashMap<NavigatorCard, TextFieldState>() }
    val searchState = (top as? NavigatorCard.EndpointPicker ?: top.takeIf { it == NavigatorCard.Home })
        ?.let { card -> searchStates.getOrPut(card) { TextFieldState() } }
    LaunchedEffect(uiState.cards) { searchStates.keys.retainAll(uiState.cards.toSet()) }
    if (searchState != null) SearchQueryEffect(searchState, intents::onSearchQueryChanged)

    var isSearchFocused by remember { mutableStateOf(false) }

    val restingHeights = remember { mutableStateMapOf<NavigatorCard, Dp>() }

    val navigationInset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    val maxSheetHeight = maxSheetHeight() - SheetHandleHeight

    val hasMap = !uiState.isLoading && !uiState.assetFailure
    val restingHeight = if (hasMap) {
        SheetHandleHeight + (restingHeights[top] ?: 0.dp) + navigationInset + SheetBottomPadding
    } else {
        0.dp
    }
    val peekHeight by animateDpAsState(restingHeight, BonchMotion.Resize, label = "sheetPeek")

    LaunchedEffect(top) {
        if (top is NavigatorCard.EndpointPicker) sheetState.expand() else sheetState.partialExpand()
    }
    LaunchedEffect(isSearchFocused) {
        if (isSearchFocused) sheetState.expand()
    }

    val sheetCover = remember { NavigatorSheetCover() }
    val sheetAway = remember { Animatable(0f) }
    LaunchedEffect(sheetCover.isCovered) {
        sheetAway.animateTo(if (sheetCover.isCovered) 1f else 0f, BonchMotion.NavScroll)
    }

    BackHandler(enabled = hasMap && (uiState.cards.size > 1 || isSearchFocused || sheetState.targetValue == SheetValue.Expanded)) {
        when {
            isSearchFocused -> {
                focusManager.clearFocus()
                scope.launch { sheetState.partialExpand() }
            }
            uiState.cards.size > 1 -> intents.onCloseTopCard()
            else -> scope.launch { sheetState.partialExpand() }
        }
    }

    var canvasHeight by remember { mutableIntStateOf(0) }
    var backButtonHeight by remember { mutableStateOf(0.dp) }
    var campusSelectorHeight by remember { mutableStateOf(0.dp) }
    val topBarHeight = maxOf(backButtonHeight, campusSelectorHeight) + MapEdgePadding * 2

    val campus = uiState.campus
    var showCampusPicker by rememberSaveable { mutableStateOf(false) }

    val bottomSheetInsets = MapViewportInsets(
        left = with(density) { MapEdgePadding.toPx() },
        top = with(density) { topBarHeight.toPx() },
        right = with(density) { (FloorSwitcherWidth + MapEdgePadding * 2).toPx() },
        bottom = with(density) { restingHeight.toPx() },
    )

    val naming = rememberPlaceNaming()

    CompositionLocalProvider(LocalNavigatorSheetCover provides sheetCover) {
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val sideSheet = maxWidth >= SideSheetMinWindowWidth && maxWidth > maxHeight
            val sheetColumnWidth = if (sideSheet) SideSheetWidth + MapEdgePadding else 0.dp
            val cardMaxHeight = if (sideSheet) {
                maxSheetHeight - backButtonHeight - MapEdgePadding
            } else {
                maxSheetHeight
            }
            val insets = if (sideSheet) {
                bottomSheetInsets.copy(
                    left = with(density) { (sheetColumnWidth + MapEdgePadding).toPx() },
                    bottom = with(density) { (navigationInset + MapEdgePadding).toPx() },
                )
            } else {
                bottomSheetInsets
            }

            MapLayer(
                uiState = uiState,
                mapState = mapState,
                insets = insets,
                onMapTap = { point, tolerance ->
                    if (uiState.pickingRole != null) haptics.tick()
                    focusManager.clearFocus()
                    intents.onMapTap(point, tolerance)
                },
                modifier = Modifier.fillMaxSize().onSizeChanged { canvasHeight = it.height },
            )

            MapButton(
                icon = Icons.AutoMirrored.Filled.ArrowBack,
                description = stringResource(R.string.action_back),
                onClick = onBack,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .statusBarsPadding()
                    .padding(MapEdgePadding)
                    .onSizeChanged { backButtonHeight = with(density) { it.height.toDp() } },
            )

            if (!uiState.isLoading) {
                CampusSelector(
                    campus = campus,
                    onClick = { showCampusPicker = true },
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(start = sheetColumnWidth)
                        .statusBarsPadding()
                        .padding(top = MapEdgePadding)
                        .onSizeChanged { campusSelectorHeight = with(density) { it.height.toDp() } },
                )
            }

            if (hasMap) {
                MapCameraEffects(uiState, mapState)

                MapControls(
                    uiState = uiState,
                    onSelectFloor = {
                        haptics.tick()
                        intents.onSelectFloor(it)
                    },
                    onLocate = {
                        val origin = uiState.origin
                        if (uiState.showsRoute && origin != null) {
                            intents.onSelectFloor(origin.floor)
                            mapState.focus(Offset(origin.point.x, origin.point.y), animated = true)
                        } else {
                            intents.onBeginPickingOnMap(EndpointRole.ORIGIN)
                        }
                    },
                    onOverview = { showOverview(uiState, mapState) },
                    columnBottom = {
                        if (sideSheet) {
                            canvasHeight - (navigationInset + MapEdgePadding).toPx()
                        } else {
                            val sheetTop = runCatching { sheetState.requireOffset() }
                                .getOrDefault(canvasHeight - peekHeight.toPx())
                            val away = sheetAway.value.coerceIn(0f, 1f) * (canvasHeight - sheetTop)
                            sheetTop + away - MapEdgePadding.toPx()
                        }
                    },
                    topLimit = { topBarHeight.toPx() },
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(end = MapEdgePadding),
                )
            }

            BottomSheetScaffold(
                scaffoldState = scaffoldState,
                sheetPeekHeight = peekHeight,
                sheetDragHandle = { BottomSheetDefaults.DragHandle() },
                sheetContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                sheetShadowElevation = SheetElevation,
                containerColor = Color.Transparent,
                modifier = Modifier
                    .then(
                        if (sideSheet) {
                            Modifier
                                .align(Alignment.BottomStart)
                                .padding(start = MapEdgePadding)
                                .width(SideSheetWidth)
                        } else {
                            Modifier
                        },
                    )
                    .graphicsLayer {
                        val sheetTop = runCatching { sheetState.requireOffset() }.getOrDefault(size.height)
                        translationY = sheetAway.value.coerceIn(0f, 1f) * (size.height - sheetTop)
                    },
                sheetContent = {
                    if (!hasMap) return@BottomSheetScaffold
                    val content = uiState.content ?: return@BottomSheetScaffold
                    AnimatedContent(
                        targetState = top,
                        transitionSpec = {
                            fadeThroughSpec() using SizeTransform(clip = false) { _, _ -> BonchMotion.Expand }
                        },
                        label = "navigatorCard",
                    ) { card ->
                        val onResting: (Dp) -> Unit = { restingHeights[card] = it }
                        val bottomInset = navigationInset + SheetBottomPadding
                        when (card) {
                            NavigatorCard.Home -> HomeCard(
                                state = uiState,
                                content = content,
                                pickingRole = null,
                                searchState = searchStates.getOrPut(card) { TextFieldState() },
                                naming = naming,
                                intents = intents,
                                maxHeight = cardMaxHeight,
                                bottomInset = bottomInset,
                                onRestingHeight = onResting,
                                isSearchFocused = isSearchFocused,
                                onSearchFocusChanged = { isSearchFocused = it },
                            )
                            is NavigatorCard.EndpointPicker -> HomeCard(
                                state = uiState,
                                content = content,
                                pickingRole = card.role,
                                searchState = searchStates.getOrPut(card) { TextFieldState() },
                                naming = naming,
                                intents = intents,
                                maxHeight = cardMaxHeight,
                                bottomInset = bottomInset,
                                onRestingHeight = onResting,
                                isSearchFocused = isSearchFocused,
                                onSearchFocusChanged = { isSearchFocused = it },
                            )
                            is NavigatorCard.PlaceList -> PlaceListCard(
                                query = card.query,
                                places = uiState.listPlaces.takeIf { top == card } ?: placesFor(card.query, content),
                                visibleFloor = uiState.visibleFloor,
                                directory = content.places,
                                naming = naming,
                                intents = intents,
                                maxHeight = cardMaxHeight,
                                bottomInset = bottomInset,
                                onRestingHeight = onResting,
                            )
                            is NavigatorCard.Place -> content.places.place(card.id)?.let { place ->
                                PlaceCard(
                                    place = place,
                                    isFavorite = card.id in uiState.favoritePlaceIds,
                                    nearby = uiState.nearby.takeIf { top == card }.orEmpty(),
                                    photos = photos.takeIf { top == card },
                                    now = uiState.now,
                                    buildingTitle = content.map.title,
                                    naming = naming,
                                    intents = intents,
                                    maxHeight = cardMaxHeight,
                                    bottomInset = bottomInset,
                                    onRestingHeight = onResting,
                                )
                            }
                            NavigatorCard.Route -> RouteCard(
                                state = uiState,
                                directory = content.places,
                                naming = naming,
                                intents = intents,
                                maxHeight = cardMaxHeight,
                                bottomInset = bottomInset,
                                onRestingHeight = onResting,
                            )
                            is NavigatorCard.PickOnMap -> PickOnMapCard(
                                role = card.role,
                                missed = uiState.pickingMissed,
                                onClose = intents::onCloseTopCard,
                                bottomInset = bottomInset,
                                onRestingHeight = onResting,
                            )
                        }
                    }
                },
            ) {}

            if (uiState.switchingCampus != null) CoversNavigatorSheet()

            if (showCampusPicker) {
                CampusPickerSheet(
                    campus = campus,
                    onDismiss = { showCampusPicker = false },
                    onSelect = intents::onSelectCampus,
                )
            }
        }
    }
}

@Composable
private fun CampusPickerSheet(
    campus: Campus,
    onDismiss: () -> Unit,
    onSelect: (Campus) -> Unit,
) {
    CoversNavigatorSheet()
    val handle = rememberBonchSheetHandle()
    val scope = rememberCoroutineScope()
    BonchModalSheet(onDismissRequest = onDismiss, handle = handle) {
        BonchSheetColumn(title = stringResource(R.string.navigator_campus_title)) {
            BonchListSection(items = Campus.entries.toList()) { option, shape ->
                BonchRadioRow(
                    shape = shape,
                    selected = campus == option,
                    onClick = {
                        scope.launch {
                            handle.close()
                            onDismiss()
                            onSelect(option)
                        }
                    },
                ) {
                    BonchRowText(
                        title = stringResource(option.titleRes),
                        subtitle = stringResource(option.addressRes),
                        titleMaxLines = 1,
                    )
                }
            }
        }
    }
}

@Composable
private fun CampusSelector(
    campus: Campus,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val name = stringResource(campus.titleRes)
    val address = stringResource(campus.addressRes)
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(percent = 50),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        shadowElevation = SheetElevation,
        modifier = modifier.semantics { contentDescription = "$name, $address" },
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
        ) {
            Text(text = name, style = MaterialTheme.typography.titleMedium)
            Icon(
                imageVector = Icons.Filled.KeyboardArrowDown,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

private val Campus.titleRes: Int
    get() = when (this) {
        Campus.BOLSHEVIKOV -> R.string.navigator_campus_university
        Campus.MOIKA -> R.string.navigator_campus_college
    }

private val Campus.addressRes: Int
    get() = when (this) {
        Campus.BOLSHEVIKOV -> R.string.navigator_campus_university_address
        Campus.MOIKA -> R.string.navigator_campus_college_address
    }

@Composable
private fun MapLayer(
    uiState: NavigatorUiState,
    mapState: CampusMapState,
    insets: MapViewportInsets,
    onMapTap: (MapPoint, Float) -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(modifier) {
        val content = uiState.content
        when {
            uiState.assetFailure -> MessageState(
                icon = BonchIcons.Map,
                title = stringResource(R.string.navigator_unavailable_title),
                body = stringResource(R.string.navigator_unavailable_body),
                modifier = Modifier.align(Alignment.Center),
            )

            uiState.isLoading || content == null -> LoadingPlan()

            else -> {
                val floor = uiState.visibleFloor
                val selected = uiState.selectedPlace
                val listPlaces = uiState.listPlaces.takeIf { uiState.topCard is NavigatorCard.PlaceList }.orEmpty()

                val listMarkers = listPlaces.filter { it.floor == floor }.map { place ->
                    MapMarker(place.id, place.center, placeColors(place).accent, placeGlyph(place))
                }
                val suppressed = listPlaces.mapTo(HashSet()) { it.id }.apply { selected?.let { add(it.id) } }
                val amenityMarkers = content.places.placesOn(floor)
                    .filter { it.amenity != null && it.id !in suppressed }
                    .map { place -> MapMarker(place.id, place.anchor, placeColors(place).accent, placeGlyph(place)) }

                CampusMapCanvas(
                    state = mapState,
                    plan = uiState.plan?.takeIf { it.floor == floor },
                    contentBounds = content.map.contentBounds,
                    campus = content.map.campus,
                    route = uiState.route,
                    visibleFloor = floor,
                    selectedPlaceId = selected?.id,
                    listMarkers = listMarkers,
                    amenityMarkers = amenityMarkers,
                    pins = pinsOf(uiState),
                    insets = insets,
                    rasterDispatcher = Dispatchers.Default,
                    onTapMapPoint = onMapTap,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
    }
}

@Composable
private fun pinsOf(state: NavigatorUiState): List<MapPinModel> {
    val scheme = MaterialTheme.colorScheme
    return buildList {
        if (state.showsRoute) {
            state.origin?.let {
                add(MapPinModel(it.point, it.floor, scheme.primary, scheme.onPrimary, R.drawable.ic_location_on, "origin:${it.node.id}"))
            }
            state.destination?.let {
                add(MapPinModel(it.point, it.floor, scheme.error, scheme.onError, R.drawable.ic_flag, "destination:${it.node.id}"))
            }
        }
        val selected = state.selectedPlace
        if (selected != null && !(state.showsRoute && state.destination?.node?.id == selected.id)) {
            val colors = placeColors(selected)
            add(MapPinModel(selected.center, selected.floor, colors.accent, scheme.surface, placeGlyph(selected), "place:${selected.id}"))
        }
    }
}

@Composable
private fun MapCameraEffects(uiState: NavigatorUiState, mapState: CampusMapState) {
    val selected = uiState.selectedPlace

    LaunchedEffect(selected?.id, mapState.isReady, mapState.insets) {
        val place = selected ?: return@LaunchedEffect
        mapState.fit(place.bounds.inset(-PLACE_FIT_MARGIN).corners(), animated = true)
    }

    val list = (uiState.topCard as? NavigatorCard.PlaceList)?.query
    LaunchedEffect(list, uiState.visibleFloor, mapState.isReady, mapState.insets) {
        if (list == null) return@LaunchedEffect
        val points = uiState.listPlaces.filter { it.floor == uiState.visibleFloor }.map { Offset(it.center.x, it.center.y) }
        when (points.size) {
            0 -> Unit
            1 -> mapState.focus(points.single(), animated = true)
            else -> mapState.fit(points, animated = true)
        }
    }

    LaunchedEffect(uiState.route, uiState.selectedSegment, uiState.visibleFloor, mapState.isReady, mapState.insets) {
        val segment = uiState.route?.segments?.getOrNull(uiState.selectedSegment) ?: return@LaunchedEffect
        if (segment.floor != uiState.visibleFloor) return@LaunchedEffect
        mapState.fit(segment.points.map { Offset(it.x, it.y) }, animated = true)
    }

    LaunchedEffect(uiState.origin?.node?.id, uiState.destination?.node?.id, uiState.visibleFloor, mapState.isReady) {
        if (uiState.route != null || !uiState.showsRoute) return@LaunchedEffect
        val visible = listOfNotNull(uiState.origin, uiState.destination)
            .filter { it.floor == uiState.visibleFloor }
            .map { Offset(it.point.x, it.point.y) }
        when (visible.size) {
            0 -> Unit
            1 -> mapState.focus(visible.single(), animated = true)
            else -> mapState.fit(visible, animated = true)
        }
    }
}

private fun showOverview(uiState: NavigatorUiState, mapState: CampusMapState) {
    uiState.route?.segments?.firstOrNull { it.floor == uiState.visibleFloor }?.let { segment ->
        mapState.fit(segment.points.map { Offset(it.x, it.y) }, animated = true)
        return
    }
    uiState.selectedPlace?.takeIf { it.floor == uiState.visibleFloor }?.let { place ->
        mapState.fit(place.bounds.inset(-PLACE_FIT_MARGIN).corners(), animated = true)
        return
    }
    mapState.showEntirePlan(animated = true)
}

private fun MapRect.corners(): List<Offset> = listOf(Offset(left, top), Offset(right, bottom))

@Composable
private fun LoadingPlan() {
    Column(
        modifier = Modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        CircularProgressIndicator()
        Spacer(Modifier.height(16.dp))
        Text(
            text = stringResource(R.string.navigator_loading),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun MapControls(
    uiState: NavigatorUiState,
    onSelectFloor: (org.bonchhub.community.feature.navigator.domain.Floor) -> Unit,
    onLocate: () -> Unit,
    onOverview: () -> Unit,
    columnBottom: androidx.compose.ui.unit.Density.() -> Float,
    topLimit: androidx.compose.ui.unit.Density.() -> Float,
    modifier: Modifier = Modifier,
) {
    val marked = uiState.route?.floors?.toSet()
        ?: uiState.listPlaces.takeIf { uiState.topCard is NavigatorCard.PlaceList }?.mapTo(HashSet()) { it.floor }
        ?: emptySet()
    val located = uiState.showsRoute && uiState.origin != null
    var columnHeight by remember { mutableIntStateOf(0) }

    Layout(
        modifier = modifier
            .offset { IntOffset(0, (columnBottom() - columnHeight).toInt()) }
            .onSizeChanged { columnHeight = it.height },
        content = {
            MapButton(
                icon = BonchIcons.MyLocation,
                description = stringResource(if (located) R.string.navigator_locate_set else R.string.navigator_locate_unset),
                onClick = onLocate,
            )
            MapButton(
                icon = BonchIcons.ZoomOutMap,
                description = stringResource(if (uiState.route == null) R.string.navigator_fit else R.string.navigator_fit_route),
                onClick = onOverview,
            )
            key(uiState.campus) {
                FloorSwitcher(
                    floors = uiState.content?.map?.floors.orEmpty(),
                    selected = uiState.visibleFloor,
                    markedFloors = marked,
                    onSelect = onSelectFloor,
                    modifier = Modifier.width(FloorSwitcherWidth),
                )
            }
        },
    ) { measurables, constraints ->
        val gap = ControlsGap.roundToPx()
        val placeables = measurables.map { it.measure(constraints.copy(minWidth = 0, minHeight = 0)) }
        val width = placeables.maxOf { it.width }
        val height = placeables.sumOf { it.height } + gap * (placeables.size - 1)
        layout(width, height) {
            var y = 0
            for (placeable in placeables) {
                val top = y
                placeable.placeWithLayer((width - placeable.width) / 2, top) {
                    val onScreen = columnBottom() - height + top
                    alpha = if (onScreen >= topLimit()) 1f else 0f
                }
                y += placeable.height + gap
            }
        }
    }
}

private val ControlsGap = 10.dp

@Composable
private fun MapButton(
    icon: ImageVector,
    description: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(percent = 50),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        shadowElevation = SheetElevation,
        modifier = modifier.size(FloorSwitcherWidth),
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(imageVector = icon, contentDescription = description)
        }
    }
}

private val SideSheetMinWindowWidth = 600.dp

private val SideSheetWidth = 380.dp

private val MapEdgePadding = 12.dp

private val SheetHandleHeight = 48.dp

private val SheetElevation = 3.dp

private const val PLACE_FIT_MARGIN = 90f

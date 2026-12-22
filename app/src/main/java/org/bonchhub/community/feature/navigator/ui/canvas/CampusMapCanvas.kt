package org.bonchhub.community.feature.navigator.ui.canvas

import androidx.annotation.DrawableRes
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.asComposePath
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.VectorPainter
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.unit.dp
import org.bonchhub.community.R
import org.bonchhub.community.core.designsystem.theme.BonchMotion
import org.bonchhub.community.feature.navigator.data.FloorPlan
import org.bonchhub.community.feature.navigator.domain.Campus
import org.bonchhub.community.feature.navigator.domain.Floor
import org.bonchhub.community.feature.navigator.domain.MapNodeId
import org.bonchhub.community.feature.navigator.domain.MapPoint
import org.bonchhub.community.feature.navigator.domain.MapRect
import org.bonchhub.community.feature.navigator.domain.Route
import org.bonchhub.community.feature.navigator.domain.RouteSegmentExit
import kotlinx.coroutines.CoroutineDispatcher
import kotlin.math.acos
import kotlin.math.cos
import kotlin.math.sin

@Immutable
data class MapPinModel(
    val point: MapPoint,
    val floor: Floor,
    val color: Color,
    val onColor: Color,
    @param:DrawableRes val glyph: Int,
    val key: String,
)

@Immutable
data class MapMarker(
    val id: MapNodeId,
    val point: MapPoint,
    val color: Color,
    @param:DrawableRes val glyph: Int,
)

@Composable
fun CampusMapCanvas(
    state: CampusMapState,
    plan: FloorPlan?,
    contentBounds: MapRect,
    campus: Campus,
    route: Route?,
    visibleFloor: Floor,
    selectedPlaceId: MapNodeId?,
    listMarkers: List<MapMarker>,
    amenityMarkers: List<MapMarker>,
    pins: List<MapPinModel>,
    insets: MapViewportInsets,
    rasterDispatcher: CoroutineDispatcher,
    onTapMapPoint: (point: MapPoint, tolerance: Float) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colorScheme = MaterialTheme.colorScheme
    val isDark = colorScheme.surface.luminance() < 0.5f
    val density = LocalDensity.current.density

    val resolvedPlan = remember(plan, colorScheme) {
        plan?.resolved(
            campus = campus,
            palette = PlanPalette(colorScheme, isDark),
            bounds = contentBounds,
            isDark = isDark,
            labelColor = colorScheme.onSurfaceVariant.toArgb(),
            paintedLabelColor = colorScheme.onSurface.toArgb(),
            themeKey = System.identityHashCode(colorScheme),
        )
    }
    val currentPlan by rememberUpdatedState(resolvedPlan)
    val selectedPath = remember(resolvedPlan, selectedPlaceId) {
        resolvedPlan?.rooms?.firstOrNull { it.id == selectedPlaceId }?.path?.asComposePath()
    }

    val raster = remember(rasterDispatcher) { FloorPlanRaster(rasterDispatcher) }

    LaunchedEffect(state) { state.run() }
    LaunchedEffect(raster, state) { raster.run(state) { currentPlan } }
    LaunchedEffect(raster) { raster.runFades(tween(FLOOR_CROSSFADE_MILLIS)) }

    LaunchedEffect(resolvedPlan) {
        resolvedPlan?.let { state.onContentBoundsChanged(it.bounds) }
    }
    var canvasSize by remember { mutableStateOf(Size.Zero) }
    LaunchedEffect(state, insets, density) {
        state.onViewportChanged(canvasSize, insets, density)
    }

    val fadeLayer = remember { Paint() }

    val routeReveal = remember { Animatable(1f) }
    LaunchedEffect(route, visibleFloor) {
        if (route == null) return@LaunchedEffect
        routeReveal.snapTo(0f)
        routeReveal.animateTo(1f, tween(ROUTE_REVEAL_MILLIS))
    }

    val painters = rememberGlyphPainters(
        buildSet {
            listMarkers.forEach { add(it.glyph) }
            amenityMarkers.forEach { add(it.glyph) }
            add(R.drawable.ic_stairs)
            add(R.drawable.ic_elevator)
        },
    )

    val accent = colorScheme.primary
    val casing = colorScheme.surface
    val onMarker = Color.White
    val background = colorScheme.surfaceContainerLowest

    Box(
        modifier = modifier
            .background(background)
            .clipToBounds()
            .onSizeChanged { size ->
                canvasSize = Size(size.width.toFloat(), size.height.toFloat())
                state.onViewportChanged(size = canvasSize, insets = insets, density = density)
            }
            .pointerInput(state) {
                detectMapGestures(state) { position ->
                    val point = state.camera.mapPoint(position, state.viewportSize)
                    val tolerance = TAP_TOLERANCE_DP * density / state.camera.scale.coerceAtLeast(0.01f)
                    onTapMapPoint(MapPoint(point.x, point.y), tolerance)
                }
            },
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val camera = state.camera
            val viewport = Size(size.width, size.height)

            drawPlan(raster, camera, viewport, background, fadeLayer)

            if (raster.map !== state) return@Canvas

            val amenityAlpha = amenityOpacity(camera.scale / density)
            if (amenityAlpha > 0.01f) {
                for (marker in amenityMarkers) {
                    drawMarker(marker, camera, viewport, painters, AMENITY_RADIUS_DP, AMENITY_GLYPH_DP, onMarker, amenityAlpha)
                }
            }

            selectedPath?.let { drawSelection(it, camera, viewport, accent) }

            for (marker in listMarkers) {
                if (marker.id == selectedPlaceId) continue
                drawMarker(marker, camera, viewport, painters, MARKER_RADIUS_DP, MARKER_GLYPH_DP, onMarker, 1f)
            }

            route?.let {
                drawRoute(it, visibleFloor, camera, viewport, routeReveal.value, accent, casing, painters)
            }
        }

        for (pin in pins) {
            if (pin.floor != visibleFloor) continue
            key(pin.key) { MapPin(pin = pin, state = state) }
        }
    }
}

private fun amenityOpacity(pointsPerUnit: Float): Float =
    ((pointsPerUnit - AMENITY_FADE_IN_SCALE) / (AMENITY_VISIBLE_SCALE - AMENITY_FADE_IN_SCALE)).coerceIn(0f, 1f)

@Composable
private fun rememberGlyphPainters(ids: Set<Int>): Map<Int, VectorPainter> {
    val painters = HashMap<Int, VectorPainter>(ids.size)
    for (id in ids) {
        key(id) { painters[id] = rememberVectorPainter(ImageVector.vectorResource(id)) }
    }
    return painters
}

private fun DrawScope.drawPlan(
    raster: FloorPlanRaster,
    camera: MapCamera,
    viewport: Size,
    background: Color,
    layer: Paint,
) {
    val fade = raster.fade
    raster.outgoing?.takeIf { fade < 1f }?.let { old ->
        val oldCamera = old.map?.camera ?: camera
        old.base?.let { drawFrame(it, oldCamera, viewport, alpha = 1f) }
        old.detail?.let { drawFrame(it, oldCamera, viewport, alpha = 1f) }
    }
    val currentCamera = raster.map?.camera ?: camera
    val layered = fade < 1f
    if (layered) {
        layer.alpha = fade
        drawContext.canvas.saveLayer(Rect(Offset.Zero, size), layer)
        drawRect(background)
    }
    raster.base?.let { drawFrame(it, currentCamera, viewport, alpha = 1f) }
    raster.detail?.let { drawFrame(it, currentCamera, viewport, alpha = 1f) }
    if (layered) drawContext.canvas.restore()
}

private fun DrawScope.drawFrame(frame: PlanFrame, camera: MapCamera, viewport: Size, alpha: Float) {
    if (alpha <= 0f) return
    val topLeft = camera.viewPoint(Offset(frame.mapRect.left, frame.mapRect.top), viewport)
    val width = frame.mapRect.width * camera.scale
    val height = frame.mapRect.height * camera.scale
    if (width <= 0f || height <= 0f) return
    if (topLeft.x > viewport.width || topLeft.y > viewport.height ||
        topLeft.x + width < 0f || topLeft.y + height < 0f
    ) {
        return
    }

    withTransform({
        translate(topLeft.x, topLeft.y)
        scale(scaleX = width / frame.image.width, scaleY = height / frame.image.height, pivot = Offset.Zero)
    }) {
        drawImage(image = frame.image, topLeft = Offset.Zero, alpha = alpha)
    }
}

private fun DrawScope.drawSelection(path: Path, camera: MapCamera, viewport: Size, accent: Color) {
    val origin = camera.viewPoint(Offset.Zero, viewport)
    withTransform({
        translate(origin.x, origin.y)
        scale(camera.scale, camera.scale, pivot = Offset.Zero)
    }) {
        drawPath(path, accent.copy(alpha = 0.2f))
        drawPath(
            path,
            accent,
            style = Stroke(width = SELECTION_STROKE_DP.dp.toPx() / camera.scale, join = StrokeJoin.Round),
        )
    }
}

private fun DrawScope.drawMarker(
    marker: MapMarker,
    camera: MapCamera,
    viewport: Size,
    painters: Map<Int, VectorPainter>,
    radiusDp: Float,
    glyphDp: Float,
    onColor: Color,
    alpha: Float,
) {
    val center = camera.viewPoint(Offset(marker.point.x, marker.point.y), viewport)
    val radius = radiusDp.dp.toPx()
    if (center.x < -radius || center.y < -radius || center.x > size.width + radius || center.y > size.height + radius) {
        return
    }
    drawCircle(marker.color, radius, center, alpha = alpha)
    drawCircle(onColor, radius - 0.75.dp.toPx(), center, alpha = 0.9f * alpha, style = Stroke(1.5.dp.toPx()))
    drawGlyph(painters[marker.glyph], center, glyphDp.dp.toPx(), onColor, alpha)
}

private fun DrawScope.drawGlyph(painter: VectorPainter?, center: Offset, side: Float, tint: Color, alpha: Float) {
    painter ?: return
    translate(center.x - side / 2f, center.y - side / 2f) {
        with(painter) { draw(Size(side, side), alpha = alpha, colorFilter = ColorFilter.tint(tint)) }
    }
}

private fun DrawScope.drawRoute(
    route: Route,
    floor: Floor,
    camera: MapCamera,
    viewport: Size,
    progress: Float,
    color: Color,
    casing: Color,
    painters: Map<Int, VectorPainter>,
) {
    val segments = route.segments.filter { it.floor == floor }
    if (segments.isEmpty()) return

    val lineWidth = ROUTE_WIDTH_DP.dp.toPx()
    val casingWidth = ROUTE_CASING_DP.dp.toPx()
    val dash = PathEffect.dashPathEffect(floatArrayOf(0.1f, lineWidth * 2f))

    for (segment in segments) {
        val points = segment.points.map { camera.viewPoint(Offset(it.x, it.y), viewport) }
        if (points.size < 2) continue
        val legs = trimmedLegs(points, segment.outdoorLegs, progress)

        for (leg in legs) {
            drawPath(polylinePath(leg.points), casing, style = Stroke(casingWidth, cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
        for (leg in legs) {
            drawPath(
                polylinePath(leg.points),
                color,
                style = Stroke(
                    width = lineWidth,
                    cap = StrokeCap.Round,
                    join = StrokeJoin.Round,
                    pathEffect = if (leg.isOutdoor) dash else null,
                ),
            )
        }
    }

    val appearance = ((progress - TERMINAL_APPEARANCE_START) / (1f - TERMINAL_APPEARANCE_START)).coerceIn(0f, 1f)
    for (segment in segments) {
        val first = segment.points.firstOrNull() ?: continue
        val last = segment.points.last()
        drawStartDot(camera.viewPoint(Offset(first.x, first.y), viewport), color, casing)
        if (appearance <= 0f) continue
        val glyph = when (segment.exit) {
            RouteSegmentExit.Arrival -> continue
            is RouteSegmentExit.Stairs -> R.drawable.ic_stairs
            is RouteSegmentExit.Elevator -> R.drawable.ic_elevator
        }
        val center = camera.viewPoint(Offset(last.x, last.y), viewport)
        val radius = TRANSITION_RADIUS_DP.dp.toPx() * appearance
        drawCircle(color, radius, center)
        drawCircle(Color.White, radius - 1.dp.toPx(), center, style = Stroke(2.dp.toPx()))
        if (appearance > 0.6f) drawGlyph(painters[glyph], center, TRANSITION_GLYPH_DP.dp.toPx(), Color.White, 1f)
    }
}

private fun DrawScope.drawStartDot(center: Offset, color: Color, casing: Color) {
    val radius = TERMINAL_RADIUS_DP.dp.toPx()
    drawCircle(casing, radius, center)
    drawCircle(color, radius, center, style = Stroke(TERMINAL_STROKE_DP.dp.toPx()))
}

private class Leg(val points: MutableList<Offset>, val isOutdoor: Boolean)

private fun trimmedLegs(points: List<Offset>, outdoor: Set<Int>, progress: Float): List<Leg> {
    val total = points.zipWithNext { a, b -> (b - a).getDistance() }.sum()
    var remaining = total * progress.coerceIn(0f, 1f)
    val legs = mutableListOf<Leg>()
    for (index in 0 until points.size - 1) {
        if (remaining <= 0f) break
        val start = points[index]
        var end = points[index + 1]
        val length = (end - start).getDistance()
        if (length > remaining && length > 0f) end = start + (end - start) * (remaining / length)
        remaining -= length

        val isOutdoor = index in outdoor
        val last = legs.lastOrNull()
        if (last != null && last.isOutdoor == isOutdoor) {
            last.points += end
        } else {
            legs += Leg(mutableListOf(start, end), isOutdoor)
        }
    }
    return legs
}

private fun polylinePath(points: List<Offset>): Path = Path().apply {
    moveTo(points.first().x, points.first().y)
    for (point in points.drop(1)) lineTo(point.x, point.y)
}

@Composable
private fun MapPin(pin: MapPinModel, state: CampusMapState) {
    val appearance = remember(pin.key) { Animatable(0f) }
    LaunchedEffect(pin.key) { appearance.animateTo(1f, BonchMotion.Rebound) }

    val casing = MaterialTheme.colorScheme.surface
    val point = Offset(pin.point.x, pin.point.y)

    Box(
        modifier = Modifier
            .size(width = PIN_HEAD_DP.dp, height = (PIN_HEAD_DP + PIN_TIP_DP).dp)
            .graphicsLayer {
                val view = state.camera.viewPoint(point, state.viewportSize)
                translationX = view.x - size.width / 2f
                translationY = view.y - size.height
                transformOrigin = TransformOrigin(0.5f, 1f)
                scaleX = appearance.value
                scaleY = appearance.value
                alpha = appearance.value
            },
        contentAlignment = Alignment.TopCenter,
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val path = pinPath(size.width, size.height, PIN_HEAD_DP.dp.toPx())
            drawPath(path, pin.color)
            drawPath(path, casing, style = Stroke(width = PIN_STROKE_DP.dp.toPx()))
        }
        Icon(
            imageVector = ImageVector.vectorResource(pin.glyph),
            contentDescription = null,
            tint = pin.onColor,
            modifier = Modifier
                .size(PIN_ICON_DP.dp)
                .graphicsLayer { translationY = (PIN_HEAD_DP.dp.toPx() - PIN_ICON_DP.dp.toPx()) / 2f },
        )
    }
}

private fun pinPath(width: Float, height: Float, headDiameter: Float): Path {
    val radius = headDiameter / 2f
    val centerX = width / 2f
    val centerY = radius
    val distance = height - centerY

    val path = Path()
    val circle = Rect(centerX - radius, centerY - radius, centerX + radius, centerY + radius)
    if (distance <= radius) {
        path.addOval(circle)
        return path
    }

    val tangentAngle = acos(radius / distance)
    val start = (Math.PI / 2 + tangentAngle).toFloat()
    val sweep = (Math.PI * 2 - 2 * tangentAngle).toFloat()

    path.moveTo(centerX + radius * cos(start), centerY + radius * sin(start))
    path.arcToRad(rect = circle, startAngleRadians = start, sweepAngleRadians = sweep, forceMoveTo = false)
    path.lineTo(centerX, height)
    path.close()
    return path
}

private const val FLOOR_CROSSFADE_MILLIS = 220
private const val ROUTE_REVEAL_MILLIS = 500
private const val TERMINAL_APPEARANCE_START = 0.8f

private const val TAP_TOLERANCE_DP = 24f

private const val ROUTE_WIDTH_DP = 6f
private const val ROUTE_CASING_DP = 10f
private const val TERMINAL_RADIUS_DP = 7f
private const val TERMINAL_STROKE_DP = 3f
private const val TRANSITION_RADIUS_DP = 13f
private const val TRANSITION_GLYPH_DP = 16f
private const val SELECTION_STROKE_DP = 2.5f

private const val MARKER_RADIUS_DP = 13f
private const val MARKER_GLYPH_DP = 15f
private const val AMENITY_RADIUS_DP = 11f
private const val AMENITY_GLYPH_DP = 13f

private const val AMENITY_FADE_IN_SCALE = 0.5f
private const val AMENITY_VISIBLE_SCALE = 0.72f

private const val PIN_HEAD_DP = 32f
private const val PIN_TIP_DP = 12f
private const val PIN_STROKE_DP = 2.5f
private const val PIN_ICON_DP = 18f

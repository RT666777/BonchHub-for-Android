package org.bonchhub.community.feature.navigator.ui.canvas

import android.graphics.Paint
import android.graphics.RectF
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.animate
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.core.graphics.createBitmap
import androidx.core.graphics.withTranslation
import android.graphics.Bitmap
import android.graphics.Typeface
import org.bonchhub.community.feature.navigator.domain.Campus
import org.bonchhub.community.feature.navigator.domain.MapNodeId
import org.bonchhub.community.feature.navigator.domain.MapPoint
import org.bonchhub.community.feature.navigator.domain.MapRect
import org.bonchhub.community.feature.navigator.domain.PlaceLabel
import org.bonchhub.community.feature.navigator.data.FloorPlan
import org.bonchhub.community.feature.navigator.domain.Floor
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.withContext
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.sqrt

class ResolvedFloorPlan(
    val campus: Campus,
    val floor: Floor,
    val bounds: Rect,
    val shapes: List<Shape>,
    val rooms: List<Room>,
    val themeKey: Int,
) {
    class Shape(
        val path: android.graphics.Path,
        val bounds: RectF,
        val fill: Paint?,
        val stroke: Paint?,
    )

    class Room(
        val id: MapNodeId,
        val path: android.graphics.Path?,
        val bounds: RectF,
        val fill: Paint?,
        val stroke: Paint?,
        val label: PlaceLabel?,
        val text: Paint,
        val logo: Bitmap?,
        val logoCenter: MapPoint?,
        val logoHeight: Float,
    )
}

internal fun FloorPlan.resolved(
    campus: Campus,
    palette: PlanPalette,
    bounds: MapRect,
    isDark: Boolean,
    labelColor: Int,
    paintedLabelColor: Int,
    themeKey: Int,
): ResolvedFloorPlan {
    val wall = palette.resolve(WALL_COLOR).toArgb()
    return ResolvedFloorPlan(
        campus = campus,
        floor = floor,
        bounds = Rect(bounds.left, bounds.top, bounds.right, bounds.bottom),
        themeKey = themeKey,
        shapes = shapes.map { shape ->
            ResolvedFloorPlan.Shape(
                path = shape.path,
                bounds = shape.bounds,
                fill = shape.fill?.let { source -> fillPaint(palette.resolve(source).toArgb()) },
                stroke = shape.stroke?.takeIf { shape.strokeWidth > 0f }?.let { source ->
                    strokePaint(palette.resolve(source).toArgb(), shape.strokeWidth)
                },
            )
        },
        rooms = rooms.map { room ->
            val painted = room.category != null && room.path != null
            ResolvedFloorPlan.Room(
                id = room.id,
                path = room.path,
                bounds = room.bounds,
                fill = room.category?.takeIf { room.path != null }
                    ?.let { fillPaint(palette.resolve(it.color or OPAQUE).toArgb()) },
                stroke = if (painted) strokePaint(wall, ROOM_STROKE_WIDTH) else null,
                label = room.label,
                text = Paint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG).apply {
                    color = if (painted) paintedLabelColor else labelColor
                    typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                    textAlign = Paint.Align.CENTER
                },
                logo = room.logo?.let { if (isDark) it.dark else it.light },
                logoCenter = room.logo?.center,
                logoHeight = room.logo?.height ?: 0f,
            )
        },
    )
}

private fun fillPaint(argb: Int) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
    style = Paint.Style.FILL
    color = argb
}

private fun strokePaint(argb: Int, width: Float) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
    style = Paint.Style.STROKE
    strokeWidth = width
    strokeJoin = Paint.Join.ROUND
    color = argb
}

private const val WALL_COLOR = 0xFF4D4D4D.toInt()
private const val OPAQUE = 0xFF shl 24
private const val ROOM_STROKE_WIDTH = 2f

class PlanFrame(
    val image: ImageBitmap,
    val mapRect: Rect,
    val cameraScale: Float,
    val campus: Campus,
    val floor: Floor,
    val themeKey: Int,
)

internal object FloorPlanRasterizer {
    private const val MAXIMUM_PIXELS = 4_000_000f

    fun render(
        plan: ResolvedFloorPlan,
        mapRect: Rect,
        pixelScale: Float,
        cameraScale: Float,
        drawsLabels: Boolean = true,
    ): PlanFrame? {
        if (mapRect.width <= 0f || mapRect.height <= 0f || pixelScale <= 0f) return null

        val requested = mapRect.width * pixelScale * mapRect.height * pixelScale
        val scale = if (requested > MAXIMUM_PIXELS) {
            pixelScale * sqrt(MAXIMUM_PIXELS / requested)
        } else {
            pixelScale
        }

        val width = (mapRect.width * scale).toInt()
        val height = (mapRect.height * scale).toInt()
        if (width <= 0 || height <= 0) return null

        val bitmap = createBitmap(width, height)
        val canvas = android.graphics.Canvas(bitmap)
        canvas.scale(scale, scale)
        canvas.translate(-mapRect.left, -mapRect.top)

        for (shape in plan.shapes) {
            if (!shape.bounds.intersects(mapRect.left, mapRect.top, mapRect.right, mapRect.bottom)) {
                continue
            }
            shape.fill?.let { canvas.drawPath(shape.path, it) }
            shape.stroke?.let { canvas.drawPath(shape.path, it) }
        }

        val visibleRooms = plan.rooms.filter {
            it.bounds.intersects(mapRect.left, mapRect.top, mapRect.right, mapRect.bottom) ||
                it.bounds.isEmpty && it.logoCenter != null
        }
        for (room in visibleRooms) {
            val path = room.path ?: continue
            room.fill?.let { canvas.drawPath(path, it) }
            room.stroke?.let { canvas.drawPath(path, it) }
        }
        if (drawsLabels) {
            for (room in visibleRooms) drawLabel(canvas, room)
        }

        return PlanFrame(
            image = bitmap.asImageBitmap(),
            mapRect = mapRect,
            cameraScale = cameraScale,
            campus = plan.campus,
            floor = plan.floor,
            themeKey = plan.themeKey,
        )
    }

    private fun drawLabel(canvas: android.graphics.Canvas, room: ResolvedFloorPlan.Room) {
        val logo = room.logo
        val center = room.logoCenter
        if (logo != null && center != null) {
            var height = room.logoHeight
            var width = height * logo.width / logo.height.coerceAtLeast(1)
            if (!room.bounds.isEmpty) {
                val fit = minOf(1f, room.bounds.width() * 0.86f / width.coerceAtLeast(1f), room.bounds.height() * 0.8f / height.coerceAtLeast(1f))
                width *= fit
                height *= fit
            }
            canvas.drawBitmap(
                logo,
                null,
                RectF(center.x - width / 2f, center.y - height / 2f, center.x + width / 2f, center.y + height / 2f),
                LOGO_PAINT,
            )
            return
        }
        val label = room.label ?: return
        room.text.textSize = label.size
        val metrics = room.text.fontMetrics
        canvas.withTranslation(label.point.x, label.point.y) {
            if (label.isRotated) rotate(-90f)
            drawText(label.text, 0f, -(metrics.ascent + metrics.descent) / 2f, room.text)
        }
    }

    private val LOGO_PAINT = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
}

@Stable
class FloorPlanRaster(private val dispatcher: CoroutineDispatcher) {
    var base: PlanFrame? by mutableStateOf(null)
        private set

    var detail: PlanFrame? by mutableStateOf(null)
        private set

    var map: CampusMapState? by mutableStateOf(null)
        private set

    var outgoing: Outgoing? by mutableStateOf(null)
        private set

    var fade: Float by mutableFloatStateOf(1f)
        private set

    private var generation: Int by mutableIntStateOf(0)

    class Outgoing(val base: PlanFrame?, val detail: PlanFrame?, val map: CampusMapState?)

    suspend fun runFades(spec: AnimationSpec<Float>) {
        snapshotFlow { generation }.collectLatest {
            if (fade >= 1f) return@collectLatest
            animate(initialValue = fade, targetValue = 1f, animationSpec = spec) { value, _ -> fade = value }
            outgoing = null
        }
    }

    suspend fun run(map: CampusMapState, plan: () -> ResolvedFloorPlan?) {
        snapshotFlow {
            Request(
                plan = plan(),
                camera = map.camera,
                viewportSize = map.viewportSize,
                isMoving = map.isMoving,
                isReady = map.isReady,
            )
        }
            .distinctUntilChanged()
            .conflate()
            .collect { request -> renderIfNeeded(request, map) }
    }

    private class Request(
        val plan: ResolvedFloorPlan?,
        val camera: MapCamera,
        val viewportSize: Size,
        val isMoving: Boolean,
        val isReady: Boolean,
    ) {
        override fun equals(other: Any?): Boolean = other is Request &&
            other.plan === plan &&
            other.camera == camera &&
            other.viewportSize == viewportSize &&
            other.isMoving == isMoving &&
            other.isReady == isReady

        override fun hashCode(): Int {
            var result = plan?.hashCode() ?: 0
            result = 31 * result + camera.hashCode()
            result = 31 * result + viewportSize.hashCode()
            result = 31 * result + isMoving.hashCode()
            result = 31 * result + isReady.hashCode()
            return result
        }
    }

    private suspend fun renderIfNeeded(request: Request, map: CampusMapState) {
        val plan = request.plan ?: return
        if (request.viewportSize.width <= 0f || request.viewportSize.height <= 0f) return
        if (!request.isReady) return

        val isNewFloor = base?.floor != plan.floor || base?.themeKey != plan.themeKey || base?.campus != plan.campus
        if (!isNewFloor && !needsDetail(plan, request)) return

        val pixelScale = request.camera.scale
        val detailRect = renderRect(request, pixelScale)

        val painted = withContext(dispatcher) {
            val nextBase = if (isNewFloor) {
                FloorPlanRasterizer.render(
                    plan = plan,
                    mapRect = plan.bounds,
                    pixelScale = BASE_PIXEL_WIDTH / max(plan.bounds.width, 1f),
                    cameraScale = BASE_PIXEL_WIDTH / max(plan.bounds.width, 1f),
                    drawsLabels = false,
                )
            } else {
                null
            }
            val nextDetail = FloorPlanRasterizer.render(plan, detailRect, pixelScale, request.camera.scale)
            nextBase to nextDetail
        }

        val (nextBase, nextDetail) = painted
        if (isNewFloor) {
            if (outgoing == null || fade >= 0.5f) {
                outgoing = base?.let { Outgoing(it, detail, this.map) } ?: outgoing
            }
            base = nextBase ?: base
            detail = nextDetail
            this.map = map
            fade = 0f
            generation++
        } else {
            nextDetail?.let { detail = it }
        }
    }

    private fun needsDetail(plan: ResolvedFloorPlan, request: Request): Boolean {
        val current = detail ?: return true
        if (current.floor != plan.floor || current.themeKey != plan.themeKey || current.campus != plan.campus) return true
        val visible = request.camera.visibleMapRect(request.viewportSize)
        if (!current.mapRect.contains(visible.topLeft) || !current.mapRect.contains(visible.bottomRight)) {
            return true
        }
        val ratio = request.camera.scale / current.cameraScale
        val tolerance = if (request.isMoving) MOVING_SCALE_TOLERANCE else RESTING_SCALE_TOLERANCE
        return ratio > tolerance || ratio < 1f / tolerance
    }

    private fun renderRect(request: Request, pixelScale: Float): Rect {
        val visible = request.camera.visibleMapRect(request.viewportSize)
        val padding = if (request.isMoving) MOVING_PADDING else RESTING_PADDING
        val padded = Rect(
            left = visible.left - visible.width * padding,
            top = visible.top - visible.height * padding,
            right = visible.right + visible.width * padding,
            bottom = visible.bottom + visible.height * padding,
        )
        if (pixelScale <= 0f) return padded

        val step = 1f / pixelScale
        return Rect(
            left = floor(padded.left / step) * step,
            top = floor(padded.top / step) * step,
            right = ceil(padded.right / step) * step,
            bottom = ceil(padded.bottom / step) * step,
        )
    }

    private companion object {
        const val BASE_PIXEL_WIDTH = 1280f

        const val RESTING_PADDING = 0.1f
        const val MOVING_PADDING = 0.3f

        const val RESTING_SCALE_TOLERANCE = 1.01f

        const val MOVING_SCALE_TOLERANCE = 1.15f
    }
}

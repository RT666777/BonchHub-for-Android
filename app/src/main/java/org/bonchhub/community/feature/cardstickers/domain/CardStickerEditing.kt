package org.bonchhub.community.feature.cardstickers.domain

import org.bonchhub.community.feature.awards.domain.AwardCardPlacement
import org.bonchhub.community.feature.cardmetal.domain.CardStickerOutline
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.round
import kotlin.math.sin

data class PlacedSticker(val userAwardId: Int, val placement: AwardCardPlacement)

data class StickerPose(val x: Float, val y: Float, val side: Float, val rotation: Float)

data class EditorMetrics(
    val cardWidth: Float,
    val cardHeight: Float,
    val snapDistance: Float,
    val edgeInset: Float,
    val minimumGrip: Float,
    val rubberReach: Float,
) {
    val minSide: Float get() = (AwardCardPlacement.MIN_SIZE * cardWidth).toFloat()
    val maxSide: Float get() = (AwardCardPlacement.MAX_SIZE * cardWidth).toFloat()
}

data class ShownPose(val pose: StickerPose, val snapsX: Boolean, val snapsY: Boolean, val snapsRotation: Boolean)

object CardStickerEditing {
    const val LIFT_SCALE = 1.06f

    const val ROTATION_SNAP = 4 * PI / 180

    const val NEW_STICKER_SIZE = 0.24

    private const val SIDE_OVERSHOOT = 0.15f

    fun poseOf(placement: AwardCardPlacement, metrics: EditorMetrics) = StickerPose(
        x = (placement.x * metrics.cardWidth).toFloat(),
        y = (placement.y * metrics.cardHeight).toFloat(),
        side = (placement.size * metrics.cardWidth).toFloat(),
        rotation = placement.rotation.toFloat(),
    )

    fun heldSide(side: Float, metrics: EditorMetrics): Float =
        side.coerceIn(metrics.minSide * (1 - SIDE_OVERSHOOT), metrics.maxSide * (1 + SIDE_OVERSHOOT))

    fun rubberBand(value: Float, low: Float, high: Float, reach: Float): Float = when {
        value < low -> low - (low - value) * 0.3f / (1 + (low - value) / reach)
        value > high -> high + (value - high) * 0.3f / (1 + (value - high) / reach)
        else -> value
    }

    fun shown(pose: StickerPose, outline: CardStickerOutline, metrics: EditorMetrics, final: Boolean): ShownPose {
        var rotation = pose.rotation
        val quarter = (PI / 2).toFloat()
        val nearest = round(rotation / quarter) * quarter
        val snapsRotation = abs(rotation - nearest) < ROTATION_SNAP
        if (snapsRotation) rotation = nearest

        val side = pose.side.coerceIn(metrics.minSide, metrics.maxSide)
        val (extentX, extentY) = outline.extent(rotation.toDouble())
        val reachX = min(extentX * side + metrics.edgeInset, metrics.cardWidth / 2)
        val reachY = min(extentY * side + metrics.edgeInset, metrics.cardHeight / 2)
        val middleX = metrics.cardWidth / 2
        val middleY = metrics.cardHeight / 2
        val snapsX = abs(pose.x - middleX) < metrics.snapDistance
        val snapsY = abs(pose.y - middleY) < metrics.snapDistance
        var x = if (snapsX) middleX else pose.x
        var y = if (snapsY) middleY else pose.y
        if (final) {
            x = x.coerceIn(reachX, metrics.cardWidth - reachX)
            y = y.coerceIn(reachY, metrics.cardHeight - reachY)
        } else {
            x = rubberBand(x, reachX, metrics.cardWidth - reachX, metrics.rubberReach)
            y = rubberBand(y, reachY, metrics.cardHeight - reachY, metrics.rubberReach)
        }
        return ShownPose(StickerPose(x, y, side, rotation), snapsX, snapsY, snapsRotation)
    }

    fun placementOf(pose: StickerPose, outline: CardStickerOutline, metrics: EditorMetrics): AwardCardPlacement {
        val shown = shown(pose, outline, metrics, final = true).pose
        var rotation = shown.rotation.toDouble().rem(2 * PI)
        if (rotation > PI) rotation -= 2 * PI
        if (rotation < -PI) rotation += 2 * PI
        return AwardCardPlacement(
            x = (shown.x / metrics.cardWidth).toDouble(),
            y = (shown.y / metrics.cardHeight).toDouble(),
            size = (shown.side / metrics.cardWidth).toDouble().coerceIn(AwardCardPlacement.MIN_SIZE, AwardCardPlacement.MAX_SIZE),
            rotation = rotation,
        )
    }

    fun contains(px: Float, py: Float, cx: Float, cy: Float, side: Float, rotation: Float, minimumGrip: Float): Boolean {
        val dx = px - cx
        val dy = py - cy
        val c = cos(-rotation)
        val s = sin(-rotation)
        val half = max(side / 2, minimumGrip)
        return abs(dx * c - dy * s) <= half && abs(dx * s + dy * c) <= half
    }

    fun stickerAt(
        px: Float,
        py: Float,
        placed: List<PlacedSticker>,
        selectedId: Int?,
        lifted: Pair<Int, StickerPose>?,
        metrics: EditorMetrics,
        selectionMargin: Float,
    ): Int? {
        lifted?.let { (id, pose) ->
            if (contains(px, py, pose.x, pose.y, pose.side, pose.rotation, metrics.minimumGrip)) return id
        }
        placed.firstOrNull { it.userAwardId == selectedId }?.let { selected ->
            val pose = poseOf(selected.placement, metrics)
            if (contains(px, py, pose.x, pose.y, pose.side + selectionMargin, pose.rotation, metrics.minimumGrip)) {
                return selected.userAwardId
            }
        }
        for (sticker in placed.asReversed()) {
            val pose = poseOf(sticker.placement, metrics)
            if (contains(px, py, pose.x, pose.y, pose.side * 0.86f, pose.rotation, metrics.minimumGrip)) {
                return sticker.userAwardId
            }
        }
        return null
    }

    fun freePlacement(placed: List<PlacedSticker>): AwardCardPlacement {
        val spot = FREE_SPOTS.firstOrNull { (x, y) ->
            placed.none { abs(it.placement.x - x) < 0.12 && abs(it.placement.y - y) < 0.18 }
        } ?: FREE_SPOTS.first()
        return AwardCardPlacement(x = spot.first, y = spot.second, size = NEW_STICKER_SIZE, rotation = 0.0)
    }

    fun hasChanges(current: List<PlacedSticker>, initial: List<PlacedSticker>): Boolean =
        current.size != initial.size || current.zip(initial).any { (now, before) ->
            now.userAwardId != before.userAwardId || !now.placement.isSameSpot(before.placement)
        }

    private val FREE_SPOTS = listOf(0.5 to 0.5, 0.72 to 0.5, 0.28 to 0.55, 0.6 to 0.3, 0.4 to 0.72, 0.82 to 0.74)
}

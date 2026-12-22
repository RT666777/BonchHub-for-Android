package org.bonchhub.community.feature.cardstickers.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import org.bonchhub.community.core.designsystem.theme.BonchMotion
import org.bonchhub.community.core.ui.BonchHaptics
import org.bonchhub.community.feature.awards.domain.AwardCardPlacement
import org.bonchhub.community.feature.cardmetal.domain.CardStickerOutline
import org.bonchhub.community.feature.cardmetal.ui.CardSticker
import org.bonchhub.community.feature.cardstickers.domain.CardStickerEditing
import org.bonchhub.community.feature.cardstickers.domain.EditorMetrics
import org.bonchhub.community.feature.cardstickers.domain.PlacedSticker
import org.bonchhub.community.feature.cardstickers.domain.StickerPose
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch

internal interface StickerHandHost {
    val metrics: EditorMetrics?
    val placed: List<PlacedSticker>
    val haptics: BonchHaptics

    val reduceMotion: Boolean

    fun outlineOf(userAwardId: Int): CardStickerOutline

    fun isPrintable(userAwardId: Int): Boolean

    fun onLift(userAwardId: Int)

    fun onDrop(userAwardId: Int, placement: AwardCardPlacement)

    fun onRemove(userAwardId: Int)

    fun onPull(userAwardId: Int, placement: AwardCardPlacement): Boolean
}

@Stable
internal class HeldSticker(val id: Int, pose: StickerPose, scale: Float, val fromStrip: Boolean) {
    var pose by mutableStateOf(pose)
    var phase by mutableStateOf(Phase.Held)

    val scale = Animatable(scale)

    val shadow = Animatable(0f)
    val alpha = Animatable(1f)

    val landing = Animatable(0f)
    var landFrom by mutableStateOf(pose)
    var landTo by mutableStateOf(pose)
    var job: Job? = null

    enum class Phase {
        Held,

        Landing,

        Pressed,

        Leaving,
    }
}

@Stable
internal class StickerHand(private val scope: CoroutineScope, private val host: StickerHandHost) {
    var held: HeldSticker? by mutableStateOf(null)
        private set

    var snapsX by mutableStateOf(false)
        private set
    var snapsY by mutableStateOf(false)
        private set
    private var snapsRotation = false

    var overStrip by mutableStateOf(false)
        private set

    private var grips = 0

    val offCardId: Int?
        get() = held?.takeIf { it.phase != HeldSticker.Phase.Pressed }?.id

    fun shown(sticker: HeldSticker): StickerPose = when (sticker.phase) {
        HeldSticker.Phase.Held -> bounded(sticker)
        HeldSticker.Phase.Landing -> lerp(sticker.landFrom, sticker.landTo, sticker.landing.value)
        HeldSticker.Phase.Pressed -> sticker.landTo
        HeldSticker.Phase.Leaving -> sticker.landFrom
    }

    private fun bounded(sticker: HeldSticker): StickerPose {
        val metrics = host.metrics ?: return sticker.pose
        if (sticker.fromStrip && !isOverCard(sticker.pose, metrics)) return sticker.pose
        return CardStickerEditing.shown(sticker.pose, host.outlineOf(sticker.id), metrics, final = false).pose
    }

    private fun isOverCard(pose: StickerPose, metrics: EditorMetrics): Boolean {
        val reach = metrics.minimumGrip
        return pose.x > -reach && pose.x < metrics.cardWidth + reach && pose.y > -reach && pose.y < metrics.cardHeight + reach
    }

    fun take(userAwardId: Int): Boolean {
        val metrics = host.metrics ?: return false
        val current = held
        if (current != null && current.id == userAwardId && current.phase != HeldSticker.Phase.Leaving) {
            if (current.phase != HeldSticker.Phase.Held) {
                current.job?.cancel()
                current.pose = shown(current)
                current.phase = HeldSticker.Phase.Held
                raise(current)
            }
            grips += 1
            return true
        }
        current?.let(::settleNow)
        val sticker = host.placed.firstOrNull { it.userAwardId == userAwardId } ?: return false
        host.onLift(userAwardId)
        val lifted = HeldSticker(userAwardId, CardStickerEditing.poseOf(sticker.placement, metrics), scale = 1f, fromStrip = false)
        held = lifted
        grips = 1
        host.haptics.tick()
        raise(lifted)
        return true
    }

    fun pull(userAwardId: Int, point: Offset): Boolean {
        val metrics = host.metrics ?: return false
        val side = (CardStickerEditing.NEW_STICKER_SIZE * metrics.cardWidth).toFloat()
        val placement = AwardCardPlacement(
            x = (point.x / metrics.cardWidth).toDouble().coerceIn(0.0, 1.0),
            y = (point.y / metrics.cardHeight).toDouble().coerceIn(0.0, 1.0),
            size = CardStickerEditing.NEW_STICKER_SIZE,
            rotation = 0.0,
        )
        held?.let(::settleNow)
        if (!host.onPull(userAwardId, placement)) return false
        val pulled = HeldSticker(userAwardId, StickerPose(point.x, point.y, side, 0f), scale = 0.6f, fromStrip = true)
        held = pulled
        grips = 1
        host.haptics.tick()
        raise(pulled)
        return true
    }

    private fun raise(sticker: HeldSticker) {
        sticker.job = scope.launch {
            if (host.reduceMotion) {
                sticker.scale.snapTo(CardStickerEditing.LIFT_SCALE)
                sticker.shadow.snapTo(1f)
                return@launch
            }
            launch { sticker.shadow.animateTo(1f, BonchMotion.Effects) }
            sticker.scale.animateTo(CardStickerEditing.LIFT_SCALE, BonchMotion.Rebound)
        }
    }

    fun transform(pan: Offset, zoom: Float, rotation: Float) {
        val sticker = held?.takeIf { it.phase == HeldSticker.Phase.Held } ?: return
        val metrics = host.metrics ?: return
        val pose = sticker.pose
        sticker.pose = StickerPose(
            x = pose.x + pan.x,
            y = pose.y + pan.y,
            side = CardStickerEditing.heldSide(pose.side * zoom, metrics),
            rotation = pose.rotation + rotation,
        )
        feelMagnets(sticker, metrics)
    }

    fun follow(point: Offset) {
        val sticker = held?.takeIf { it.phase == HeldSticker.Phase.Held } ?: return
        val metrics = host.metrics ?: return
        sticker.pose = sticker.pose.copy(x = point.x, y = point.y)
        feelMagnets(sticker, metrics)
    }

    fun grip(side: Float, rotation: Float) {
        val sticker = held?.takeIf { it.phase == HeldSticker.Phase.Held } ?: return
        val metrics = host.metrics ?: return
        sticker.pose = sticker.pose.copy(side = CardStickerEditing.heldSide(side, metrics), rotation = rotation)
        feelMagnets(sticker, metrics)
    }

    private fun feelMagnets(sticker: HeldSticker, metrics: EditorMetrics) {
        if (sticker.fromStrip && !isOverCard(sticker.pose, metrics)) {
            snapsX = false
            snapsY = false
            snapsRotation = false
            return
        }
        val shown = CardStickerEditing.shown(sticker.pose, host.outlineOf(sticker.id), metrics, final = false)
        if ((shown.snapsX && !snapsX) || (shown.snapsY && !snapsY) || (shown.snapsRotation && !snapsRotation)) {
            host.haptics.tick()
        }
        snapsX = shown.snapsX
        snapsY = shown.snapsY
        snapsRotation = shown.snapsRotation
    }

    fun hover(overStrip: Boolean) {
        if (overStrip == this.overStrip || held?.phase != HeldSticker.Phase.Held) return
        this.overStrip = overStrip
        if (overStrip) host.haptics.tick()
    }

    fun release() {
        grips = (grips - 1).coerceAtLeast(0)
        if (grips > 0) return
        val sticker = held?.takeIf { it.phase == HeldSticker.Phase.Held } ?: return
        snapsX = false
        snapsY = false
        snapsRotation = false
        if (overStrip) {
            overStrip = false
            host.haptics.tick()
            host.onRemove(sticker.id)
            leave(sticker)
        } else {
            land(sticker)
        }
    }

    private fun land(sticker: HeldSticker) {
        val metrics = host.metrics ?: return
        val outline = host.outlineOf(sticker.id)
        sticker.landFrom = shown(sticker)
        sticker.landTo = CardStickerEditing.shown(sticker.pose, outline, metrics, final = true).pose
        val placement = CardStickerEditing.placementOf(sticker.pose, outline, metrics)
        sticker.phase = HeldSticker.Phase.Landing
        sticker.job = scope.launch {
            if (host.reduceMotion) {
                sticker.scale.snapTo(1f)
                sticker.shadow.snapTo(0f)
            } else {
                coroutineScope {
                    launch { sticker.shadow.animateTo(0f, BonchMotion.Effects) }
                    launch { sticker.scale.animateTo(1f, BonchMotion.Rebound) }
                    sticker.landing.snapTo(0f)
                    sticker.landing.animateTo(1f, BonchMotion.Rebound)
                }
            }
            host.haptics.threshold()
            press(sticker, placement)
        }
    }

    private fun press(sticker: HeldSticker, placement: AwardCardPlacement) {
        sticker.phase = HeldSticker.Phase.Pressed
        host.onDrop(sticker.id, placement)
        if (!host.isPrintable(sticker.id) && held === sticker) held = null
    }

    private fun settleNow(sticker: HeldSticker) {
        sticker.job?.cancel()
        val metrics = host.metrics
        if (metrics != null && (sticker.phase == HeldSticker.Phase.Held || sticker.phase == HeldSticker.Phase.Landing)) {
            val pose = if (sticker.phase == HeldSticker.Phase.Held) sticker.pose else sticker.landTo
            host.onDrop(sticker.id, CardStickerEditing.placementOf(pose, host.outlineOf(sticker.id), metrics))
        }
        held = null
        grips = 0
        overStrip = false
    }

    private fun leave(sticker: HeldSticker) {
        sticker.job?.cancel()
        sticker.landFrom = shown(sticker)
        sticker.phase = HeldSticker.Phase.Leaving
        sticker.job = scope.launch {
            if (!host.reduceMotion) {
                coroutineScope {
                    launch { sticker.alpha.animateTo(0f, BonchMotion.Effects) }
                    sticker.scale.animateTo(sticker.scale.value * 0.4f, BonchMotion.Effects)
                }
            }
            if (held === sticker) held = null
        }
    }

    fun forget(userAwardId: Int) {
        val sticker = held?.takeIf { it.id == userAwardId } ?: return
        sticker.job?.cancel()
        held = null
        grips = 0
    }

    fun onShown(stickers: List<CardSticker>) {
        val sticker = held ?: return
        if (sticker.phase == HeldSticker.Phase.Pressed && stickers.any { it.id == sticker.id }) held = null
    }

    fun reconcile(placed: List<PlacedSticker>) {
        val sticker = held ?: return
        if (sticker.phase != HeldSticker.Phase.Leaving && placed.none { it.userAwardId == sticker.id }) forget(sticker.id)
    }

    private fun lerp(from: StickerPose, to: StickerPose, t: Float) = StickerPose(
        x = from.x + (to.x - from.x) * t,
        y = from.y + (to.y - from.y) * t,
        side = from.side + (to.side - from.side) * t,
        rotation = from.rotation + (to.rotation - from.rotation) * t,
    )
}

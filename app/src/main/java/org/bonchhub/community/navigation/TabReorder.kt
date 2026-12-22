package org.bonchhub.community.navigation

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.changedToUpIgnoreConsumed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChangeIgnoreConsumed
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.zIndex
import org.bonchhub.community.core.designsystem.theme.BonchMotion
import org.bonchhub.community.core.ui.BonchHaptics

private const val LiftedScale = 1.12f

@Stable
internal class TabReorderState(initialOrder: List<TopLevelDestination>) {
    var order: List<TopLevelDestination> by mutableStateOf(initialOrder)
        private set

    var lifted: TopLevelDestination? by mutableStateOf(null)
        private set

    private var liftedFrom by mutableIntStateOf(-1)
    private var dragOffset by mutableFloatStateOf(0f)

    private val centers = mutableStateListOf<Float>()

    private val slots: TabSlots get() = TabSlots(centers.toList())

    val target: Int
        get() = if (lifted == null || centers.size != order.size) -1 else slots.targetOf(liftedFrom, dragOffset)

    fun syncWith(stored: List<TopLevelDestination>) {
        if (lifted == null && stored != order) order = stored
    }

    fun onPlaced(tab: TopLevelDestination, center: Float) {
        val index = order.indexOf(tab)
        if (index < 0) return
        while (centers.size < order.size) centers.add(0f)
        if (centers[index] != center) centers[index] = center
    }

    fun lift(tab: TopLevelDestination) {
        liftedFrom = order.indexOf(tab)
        dragOffset = 0f
        lifted = tab
    }

    fun drag(delta: Float) {
        if (lifted != null) dragOffset += delta
    }

    fun drop(): List<TopLevelDestination>? {
        if (lifted == null) return null
        val to = target
        lifted = null
        if (to < 0 || to == liftedFrom) return null
        order = order.moved(liftedFrom, to)
        return order
    }

    fun step(tab: TopLevelDestination, by: Int): List<TopLevelDestination>? {
        val from = order.indexOf(tab)
        val to = from + by
        if (lifted != null || from < 0 || to !in order.indices) return null
        order = order.moved(from, to)
        return order
    }

    fun slotTargetOf(tab: TopLevelDestination): Float {
        val held = lifted
        val index = order.indexOf(tab)
        if (held == null || tab == held) return index.toFloat()
        val target = target
        if (target < 0) return index.toFloat()
        return order.moved(liftedFrom, target).indexOf(tab).toFloat()
    }

    fun fingerSlot(): Float = slots.slotAt(slots.positionOf(liftedFrom.toFloat()) + dragOffset)

    fun drawnSlotOf(tab: TopLevelDestination, slot: Float): Float = if (lifted == tab) fingerSlot() else slot

    fun offsetOf(tab: TopLevelDestination, slot: Float): Float {
        val index = order.indexOf(tab)
        if (index < 0 || centers.size != order.size) return 0f
        val slots = slots
        return slots.positionOf(slot) - slots.positionOf(index.toFloat())
    }
}

@Composable
internal fun rememberTabReorderState(stored: List<TopLevelDestination>): TabReorderState {
    val state = remember { TabReorderState(stored) }
    val latest by rememberUpdatedState(stored)
    LaunchedEffect(stored) { state.syncWith(stored) }
    LaunchedEffect(state.lifted) { if (state.lifted == null) state.syncWith(latest) }
    return state
}

@Composable
internal fun animateTabSlot(state: TabReorderState, tab: TopLevelDestination): State<Float> {
    val lifted = state.lifted == tab
    return animateFloatAsState(
        targetValue = if (lifted) state.fingerSlot() else state.slotTargetOf(tab),
        animationSpec = if (lifted) snap() else BonchMotion.NavScroll,
        visibilityThreshold = SlotVisibilityThreshold,
        label = "tab-slot",
    )
}

@Composable
internal fun animateTabScale(state: TabReorderState, tab: TopLevelDestination): State<Float> =
    animateFloatAsState(
        targetValue = if (state.lifted == tab) LiftedScale else 1f,
        animationSpec = BonchMotion.Effects,
        label = "tab-lift",
    )

private const val SlotVisibilityThreshold = 0.001f

internal fun Modifier.reorderableTab(
    state: TabReorderState,
    tab: TopLevelDestination,
    slot: State<Float>,
    scale: State<Float>,
    vertical: Boolean,
    haptics: BonchHaptics,
    moveBackwardLabel: String,
    moveForwardLabel: String,
    onOrderChanged: (List<TopLevelDestination>) -> Unit,
): Modifier = this
    .onPlaced { coordinates ->
        val position = coordinates.positionInParent()
        val center = if (vertical) {
            position.y + coordinates.size.height / 2f
        } else {
            position.x + coordinates.size.width / 2f
        }
        state.onPlaced(tab, center)
    }
    .pointerInput(state, tab, vertical, haptics) {
        detectLiftAndDrag(
            onLift = {
                state.lift(tab)
                haptics.threshold()
            },
            onDrag = { delta ->
                val before = state.target
                state.drag(if (vertical) delta.y else delta.x)
                if (state.target != before) haptics.tick()
            },
            onDrop = {
                val changed = state.drop()
                if (changed != null) {
                    haptics.confirm()
                    onOrderChanged(changed)
                }
            },
        )
    }
    .semantics {
        val index = state.order.indexOf(tab)
        customActions = buildList {
            if (index > 0) {
                add(
                    CustomAccessibilityAction(moveBackwardLabel) {
                        state.step(tab, -1)?.let(onOrderChanged) != null
                    },
                )
            }
            if (index in 0 until state.order.lastIndex) {
                add(
                    CustomAccessibilityAction(moveForwardLabel) {
                        state.step(tab, 1)?.let(onOrderChanged) != null
                    },
                )
            }
        }
    }
    .zIndex(if (state.lifted == tab) 1f else 0f)
    .graphicsLayer {
        val offset = state.offsetOf(tab, state.drawnSlotOf(tab, slot.value))
        if (vertical) translationY = offset else translationX = offset
        scaleX = scale.value
        scaleY = scale.value
    }

private suspend fun androidx.compose.ui.input.pointer.PointerInputScope.detectLiftAndDrag(
    onLift: () -> Unit,
    onDrag: (Offset) -> Unit,
    onDrop: () -> Unit,
) = awaitEachGesture {
    val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
    val released = withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) {
        while (true) {
            val change = awaitPointerEvent(PointerEventPass.Initial).changes
                .firstOrNull { it.id == down.id }
            if (change == null || !change.pressed || change.isConsumed) break
            if ((change.position - down.position).getDistance() > viewConfiguration.touchSlop) break
        }
        true
    }
    if (released != null) return@awaitEachGesture

    onLift()
    try {
        while (true) {
            val change = awaitPointerEvent(PointerEventPass.Initial).changes
                .firstOrNull { it.id == down.id } ?: break
            if (change.changedToUpIgnoreConsumed() || !change.pressed) {
                change.consume()
                break
            }
            val delta = change.positionChangeIgnoreConsumed()
            change.consume()
            if (delta != Offset.Zero) onDrag(delta)
        }
    } finally {
        onDrop()
    }
}

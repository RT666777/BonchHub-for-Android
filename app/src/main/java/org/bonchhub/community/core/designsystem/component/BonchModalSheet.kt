@file:OptIn(ExperimentalMaterial3Api::class)

package org.bonchhub.community.core.designsystem.component

import androidx.compose.animation.core.animate
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.rememberScrollableState
import androidx.compose.foundation.gestures.scrollable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.ModalBottomSheetProperties
import androidx.compose.material3.SheetState
import androidx.compose.material3.SheetValue
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import org.bonchhub.community.R
import org.bonchhub.community.core.designsystem.theme.BonchMotion
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

private val SheetTopInset = 24.dp

private val DragHandleWidth = 32.dp
private val DragHandleHeight = 4.dp

private val SheetTopPadding = 24.dp

private val MaxOverdrag = 72.dp

@Stable
class BonchSheetHandle internal constructor(internal val state: SheetState) {
    internal var isAway by mutableStateOf(false)

    suspend fun close() {
        state.hide()
        isAway = true
    }
}

@Composable
fun rememberBonchSheetHandle(
    dismissible: Boolean = true,
    halfOpen: Boolean = false,
): BonchSheetHandle {
    val state = rememberModalBottomSheetState(
        skipPartiallyExpanded = !halfOpen,
        confirmValueChange = { target -> dismissible || target != SheetValue.Hidden },
    )
    return remember(state) { BonchSheetHandle(state) }
}

@Composable
fun BonchModalSheet(
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    dismissible: Boolean = true,
    handle: BonchSheetHandle = rememberBonchSheetHandle(dismissible),
    handleOverContent: Boolean = false,
    content: @Composable ColumnScope.() -> Unit,
) {
    DisposableEffect(handle) { onDispose { handle.isAway = false } }
    if (handle.isAway) return

    ModalBottomSheet(
        onDismissRequest = { if (dismissible) onDismissRequest() },
        sheetState = handle.state,
        dragHandle = null,
        contentWindowInsets = { WindowInsets.navigationBars },
        properties = ModalBottomSheetProperties(shouldDismissOnBackPress = dismissible),
    ) {
        val overdrag = rememberSheetOverdrag()
        val scope = rememberCoroutineScope()
        val closer = remember(handle) { HandleCloser(handle, scope) }

        Column(
            modifier = modifier
                .heightIn(max = maxSheetHeight())
                .nestedScroll(overdrag)
                .scrollable(
                    state = rememberScrollableState { 0f },
                    orientation = Orientation.Vertical,
                ),
        ) {
            CompositionLocalProvider(LocalBonchSheetCloser provides closer) {
                if (handleOverContent) {
                    Box {
                        Column(modifier = Modifier.graphicsLayer { translationY = overdrag.offset }) {
                            content()
                        }
                        if (dismissible) {
                            BonchDragHandle(modifier = Modifier.align(Alignment.TopCenter))
                        }
                    }
                } else {
                    if (dismissible) {
                        BonchDragHandle(modifier = Modifier.align(Alignment.CenterHorizontally))
                    } else {
                        Spacer(Modifier.height(SheetTopPadding))
                    }
                    Column(modifier = Modifier.graphicsLayer { translationY = overdrag.offset }) {
                        content()
                    }
                }
            }
        }
    }
}

fun interface BonchSheetCloser {
    fun closeThen(then: () -> Unit)
}

@Composable
fun rememberSheetCloser(): BonchSheetCloser = LocalBonchSheetCloser.current

private val LocalBonchSheetCloser = staticCompositionLocalOf { BonchSheetCloser { then -> then() } }

private class HandleCloser(
    private val handle: BonchSheetHandle,
    private val scope: CoroutineScope,
) : BonchSheetCloser {
    private var closing = false

    override fun closeThen(then: () -> Unit) {
        if (closing) return
        closing = true
        scope.launch {
            handle.close()
            then()
        }
    }
}

@Composable
private fun BonchDragHandle(modifier: Modifier = Modifier) {
    val description = stringResource(R.string.sheet_drag_handle)
    Box(
        modifier = modifier
            .padding(vertical = 12.dp)
            .size(width = DragHandleWidth, height = DragHandleHeight)
            .clip(RoundedCornerShape(percent = 50))
            .background(MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f))
            .semantics { contentDescription = description },
    )
}

@Composable
private fun rememberSheetOverdrag(): SheetOverdrag {
    val maxOverdrag = with(LocalDensity.current) { MaxOverdrag.toPx() }
    return remember(maxOverdrag) { SheetOverdrag(maxOverdrag) }
}

private class SheetOverdrag(private val maxOverdrag: Float) : NestedScrollConnection {
    private var pulled = 0f

    var offset by mutableFloatStateOf(0f)
        private set

    override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset =
        if (source == NestedScrollSource.UserInput && pulled < 0f && available.y > 0f) {
            Offset(0f, pull(available.y))
        } else {
            Offset.Zero
        }

    private var fingerPulledSheet = false

    override fun onPostScroll(
        consumed: Offset,
        available: Offset,
        source: NestedScrollSource,
    ): Offset {
        if (source != NestedScrollSource.UserInput) return Offset.Zero
        if (available.y > 0f) fingerPulledSheet = true
        return if (available.y < 0f) Offset(0f, pull(available.y)) else Offset.Zero
    }

    override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity {
        val pulledSheet = fingerPulledSheet
        fingerPulledSheet = false
        return if (!pulledSheet && available.y > 0f) available else Velocity.Zero
    }

    override suspend fun onPreFling(available: Velocity): Velocity {
        if (pulled == 0f) return Velocity.Zero
        pulled = 0f
        animate(
            initialValue = offset,
            targetValue = 0f,
            initialVelocity = available.y,
            animationSpec = BonchMotion.Rebound,
        ) { value, _ -> offset = value }
        return available
    }

    private fun pull(delta: Float): Float {
        val next = (pulled + delta).coerceAtMost(0f)
        val consumed = next - pulled
        pulled = next
        offset = -rubberBand(-pulled, maxOverdrag)
        return consumed
    }
}

private fun rubberBand(distance: Float, max: Float): Float =
    distance * max * RUBBER_BAND_GAIN / (max + RUBBER_BAND_GAIN * distance)

private const val RUBBER_BAND_GAIN = 0.55f

@Composable
fun maxSheetHeight(): Dp {
    val density = LocalDensity.current
    val windowHeight = LocalWindowInfo.current.containerSize.height
    val statusBarHeight = WindowInsets.statusBars.getTop(density)
    return with(density) { (windowHeight - statusBarHeight).toDp() } - SheetTopInset
}

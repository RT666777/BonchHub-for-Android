package org.bonchhub.community.core.designsystem.component

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.LocalTextToolbar
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import org.bonchhub.community.core.ui.copyPlainText
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

@Stable
class InPlaceTextSelection {
    var activeKey: Any? by mutableStateOf(null)
        private set

    internal var bounds: Rect? = null

    fun begin(key: Any) {
        bounds = null
        activeKey = key
    }

    fun end() {
        activeKey = null
        bounds = null
    }

    fun isActive(key: Any): Boolean = activeKey == key
}

@Composable
fun rememberInPlaceTextSelection(): InPlaceTextSelection = remember { InPlaceTextSelection() }

fun Modifier.inPlaceSelectionHost(selection: InPlaceTextSelection): Modifier {
    var host: LayoutCoordinates? = null
    return onGloballyPositioned { host = it }
        .pointerInput(selection) {
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                if (selection.activeKey == null) return@awaitEachGesture
                val position = host?.takeIf { it.isAttached }?.localToWindow(down.position)
                if (position != null && selection.bounds?.contains(position) == true) return@awaitEachGesture

                selection.end()
                down.consume()
                while (true) {
                    val event = awaitPointerEvent(PointerEventPass.Initial)
                    val change = event.changes.firstOrNull { it.id == down.id } ?: break
                    if (!change.pressed) {
                        change.consume()
                        break
                    }
                }
            }
        }
}

@Composable
fun InPlaceSelectableText(
    text: String,
    key: Any,
    selection: InPlaceTextSelection,
    style: TextStyle,
    color: Color,
    modifier: Modifier = Modifier,
    maxLines: Int = Int.MAX_VALUE,
    overflow: TextOverflow = TextOverflow.Clip,
) {
    if (!selection.isActive(key)) {
        Text(
            text = text,
            style = style,
            color = color,
            maxLines = maxLines,
            overflow = overflow,
            modifier = modifier,
        )
        return
    }

    val state = remember(text) { TextFieldState(text, initialSelection = TextRange(0, text.length)) }
    val focusRequester = remember { FocusRequester() }
    var wasFocused by remember { mutableStateOf(false) }
    val latestSelection by rememberUpdatedState(selection)
    val toolbar = LocalTextToolbar.current
    val clipboard = LocalClipboard.current
    val scope = rememberCoroutineScope()
    var textBounds by remember { mutableStateOf<Rect?>(null) }

    BasicTextField(
        state = state,
        readOnly = true,
        textStyle = style.merge(color = color),
        cursorBrush = SolidColor(Color.Transparent),
        modifier = modifier
            .focusRequester(focusRequester)
            .onFocusChanged { focus ->
                if (focus.isFocused) {
                    wasFocused = true
                } else if (wasFocused && latestSelection.isActive(key)) {
                    latestSelection.end()
                }
            }
            .onGloballyPositioned {
                latestSelection.bounds = it.boundsInWindow()
                if (textBounds == null) textBounds = it.boundsInRoot()
            },
    )

    LaunchedEffect(textBounds) {
        val bounds = textBounds ?: return@LaunchedEffect
        toolbar.showMenu(
            rect = bounds,
            onCopyRequested = {
                val range = state.selection
                val selected = state.text.substring(range.min, range.max)
                scope.launch { clipboard.copyPlainText(selected) }
                latestSelection.end()
            },
        )
    }

    LaunchedEffect(state) {
        focusRequester.requestFocus()
        snapshotFlow { state.selection.collapsed }.first { it }
        if (latestSelection.isActive(key)) latestSelection.end()
    }
    BackHandler { selection.end() }
    DisposableEffect(key) {
        onDispose {
            toolbar.hide()
            if (latestSelection.isActive(key)) latestSelection.end()
        }
    }
}

@file:OptIn(ExperimentalMaterial3Api::class)

package org.bonchhub.community.core.designsystem.component

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.snapping.SnapPosition
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Text
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.bonchhub.community.R
import org.bonchhub.community.core.ui.LocalHaptics
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneOffset
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.launch

@Composable
fun BonchDateSheet(
    title: String,
    initial: LocalDate?,
    onPick: (LocalDate) -> Unit,
    onDismiss: () -> Unit,
    earliest: LocalDate? = null,
    latest: LocalDate? = null,
    displayedMonth: LocalDate? = null,
) {
    val haptics = LocalHaptics.current
    BonchModalSheet(onDismissRequest = onDismiss) {
        val closer = rememberSheetCloser()
        val shownMonth = (initial ?: displayedMonth)?.withDayOfMonth(1)
        val state = rememberDatePickerState(
            initialSelectedDateMillis = initial?.atStartOfDay(ZoneOffset.UTC)?.toInstant()?.toEpochMilli(),
            initialDisplayedMonthMillis = shownMonth?.atStartOfDay(ZoneOffset.UTC)?.toInstant()?.toEpochMilli(),
            yearRange = (earliest?.year ?: DatePickerDefaults.YearRange.first)..(latest?.year ?: DatePickerDefaults.YearRange.last),
            selectableDates = remember(earliest, latest) {
                object : SelectableDates {
                    override fun isSelectableDate(utcTimeMillis: Long): Boolean {
                        val day = utcTimeMillis.toUtcDate()
                        return (earliest == null || day >= earliest) && (latest == null || day <= latest)
                    }

                    override fun isSelectableYear(year: Int): Boolean =
                        (earliest == null || year >= earliest.year) && (latest == null || year <= latest.year)
                }
            },
        )
        LaunchedEffect(state) {
            snapshotFlow { state.selectedDateMillis }.drop(1).filterNotNull().collect { millis ->
                haptics.tick()
                onPick(millis.toUtcDate())
                closer.closeThen(onDismiss)
            }
        }
        Column(Modifier.fillMaxWidth().padding(bottom = 16.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.headlineSmall,
                modifier = Modifier.padding(horizontal = 16.dp).padding(top = 8.dp),
            )
            DatePicker(
                state = state,
                title = null,
                headline = null,
                showModeToggle = false,
                colors = DatePickerDefaults.colors(containerColor = BottomSheetDefaults.ContainerColor),
            )
        }
    }
}

private fun Long.toUtcDate(): LocalDate = Instant.ofEpochMilli(this).atZone(ZoneOffset.UTC).toLocalDate()

@Composable
fun BonchTimeSheet(
    title: String,
    initial: LocalTime,
    onPick: (LocalTime) -> Unit,
    onDismiss: () -> Unit,
) {
    BonchModalSheet(onDismissRequest = onDismiss) {
        val closer = rememberSheetCloser()
        var hour by rememberSaveable { mutableIntStateOf(initial.hour) }
        var minute by rememberSaveable { mutableIntStateOf(initial.minute) }
        BonchSheetColumn(title = title, scrollable = false) {
            Box(
                modifier = Modifier.fillMaxWidth().height(WheelItemHeight * WheelVisibleItems),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(WheelItemHeight)
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.surfaceContainerHighest),
                )
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
                    BonchWheel(
                        count = 24,
                        selected = hour,
                        onSelect = { hour = it },
                        label = { it.toString().padStart(2, '0') },
                        description = stringResource(R.string.picker_hours),
                        modifier = Modifier.width(WheelWidth),
                    )
                    Text(
                        text = ":",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier.padding(horizontal = 8.dp),
                    )
                    BonchWheel(
                        count = 60,
                        selected = minute,
                        onSelect = { minute = it },
                        label = { it.toString().padStart(2, '0') },
                        description = stringResource(R.string.picker_minutes),
                        modifier = Modifier.width(WheelWidth),
                    )
                }
            }
            Spacer(Modifier.height(20.dp))
            Button(
                onClick = {
                    onPick(LocalTime.of(hour, minute))
                    closer.closeThen(onDismiss)
                },
                modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
            ) { Text(stringResource(R.string.action_save)) }
        }
    }
}

@Composable
private fun BonchWheel(
    count: Int,
    selected: Int,
    onSelect: (Int) -> Unit,
    label: (Int) -> String,
    description: String,
    modifier: Modifier = Modifier,
) {
    val haptics = LocalHaptics.current
    val scope = rememberCoroutineScope()
    val total = count * WheelLoops
    val middle = total / 2 - (total / 2) % count
    val side = WheelVisibleItems / 2
    val state = rememberLazyListState(initialFirstVisibleItemIndex = middle + selected - side)
    val fling = rememberSnapFlingBehavior(state, SnapPosition.Center)

    LaunchedEffect(state) {
        snapshotFlow {
            val info = state.layoutInfo
            val centre = (info.viewportStartOffset + info.viewportEndOffset) / 2
            info.visibleItemsInfo.minByOrNull { abs(it.offset + it.size / 2 - centre) }?.index
        }
            .filterNotNull()
            .distinctUntilChanged()
            .drop(1)
            .collect { index ->
                haptics.tick()
                onSelect(index % count)
            }
    }

    LazyColumn(
        state = state,
        flingBehavior = fling,
        modifier = modifier
            .height(WheelItemHeight * WheelVisibleItems)
            .semantics {
                contentDescription = description
                stateDescription = label(selected)
                progressBarRangeInfo = ProgressBarRangeInfo(selected.toFloat(), 0f..(count - 1).toFloat(), steps = count - 2)
                setProgress { target ->
                    val step = target.roundToInt().coerceIn(0, count - 1) - selected
                    scope.launch { state.scrollToItem(state.firstVisibleItemIndex + step) }
                    true
                }
            },
    ) {
        items(total) { index ->
            val value = index % count
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(WheelItemHeight)
                    .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {
                        scope.launch { state.animateScrollToItem(index - side) }
                    }
                    .graphicsLayer {
                        val info = state.layoutInfo
                        val item = info.visibleItemsInfo.firstOrNull { it.index == index } ?: return@graphicsLayer
                        val centre = (info.viewportStartOffset + info.viewportEndOffset) / 2f
                        val distance = (item.offset + item.size / 2f - centre) / item.size
                        val away = abs(distance).coerceAtMost(side + 0.5f)
                        alpha = (1f - away * 0.32f).coerceAtLeast(0.15f)
                        scaleX = 1f - away * 0.08f
                        scaleY = scaleX
                        rotationX = -distance * 20f
                        cameraDistance = 12f * density
                    },
            ) {
                Text(
                    text = label(value),
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
        }
    }
}

private val WheelItemHeight: Dp = 44.dp
private val WheelWidth: Dp = 72.dp
private const val WheelVisibleItems = 5
private const val WheelLoops = 100

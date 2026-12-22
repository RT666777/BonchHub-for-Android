package org.bonchhub.community.feature.schedule.ui

import androidx.compose.animation.core.animate
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.layout
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import org.bonchhub.community.R
import org.bonchhub.community.core.datastore.UserPreferencesRepository
import org.bonchhub.community.core.designsystem.component.BonchIcons
import org.bonchhub.community.core.designsystem.component.CenteredContent
import org.bonchhub.community.core.designsystem.theme.BonchMotion
import org.bonchhub.community.feature.schedule.domain.ScheduleRepository
import org.bonchhub.community.feature.schedule.domain.SelectGroupUseCase
import org.bonchhub.community.feature.schedule.domain.model.StudyGroup
import org.bonchhub.community.feature.schedule.ui.components.GroupPickerContent
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject
import kotlin.math.roundToInt

@Composable
fun ChooseGroupRoute(viewModel: ChooseGroupViewModel = hiltViewModel()) {
    val state by viewModel.groupPickerState.collectAsStateWithLifecycle()

    ChooseGroupScreen(
        state = state,
        onQueryChange = viewModel::onSearchQueryChanged,
        onGroupSelected = viewModel::onGroupSelected,
    )
}

@Composable
fun ChooseGroupScreen(
    state: GroupPickerUiState,
    onQueryChange: (String) -> Unit,
    onGroupSelected: (StudyGroup) -> Unit,
) {
    Scaffold { padding ->
        CenteredContent(modifier = Modifier.padding(padding)) {
            val headerCollapse = remember { HeaderCollapseConnection() }
            val queryFraction by animateFloatAsState(
                targetValue = if (state.query.isEmpty()) 1f else 0f,
                animationSpec = BonchMotion.Effects,
            )
            val headerFraction: () -> Float =
                { minOf(queryFraction, headerCollapse.expandedFraction) }

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .imePadding()
                    .nestedScroll(headerCollapse),
            ) {
                CollapsibleHeaderItem(
                    fraction = headerFraction,
                    onHeightMeasured = headerCollapse::reportIconHeight,
                ) {
                    Box(
                        modifier = Modifier
                            .padding(start = 20.dp, top = 32.dp)
                            .size(52.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(MaterialTheme.colorScheme.primaryContainer),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = BonchIcons.School,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.size(28.dp),
                        )
                    }
                }

                Text(
                    text = stringResource(R.string.choose_group_title),
                    style = MaterialTheme.typography.headlineMedium,
                    modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 20.dp),
                )

                CollapsibleHeaderItem(
                    fraction = headerFraction,
                    onHeightMeasured = headerCollapse::reportDescriptionHeight,
                ) {
                    Text(
                        text = stringResource(R.string.choose_group_body),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 8.dp),
                    )
                }

                Spacer(Modifier.height(12.dp))

                GroupPickerContent(
                    state = state,
                    onQueryChange = onQueryChange,
                    onGroupSelected = onGroupSelected,
                )
            }
        }
    }
}

private class HeaderCollapseConnection : NestedScrollConnection {
    private var iconHeightPx by mutableFloatStateOf(0f)
    private var descriptionHeightPx by mutableFloatStateOf(0f)

    private val heightOffsetLimit: Float
        get() = -(iconHeightPx + descriptionHeightPx)

    var heightOffset by mutableFloatStateOf(0f)
        private set

    val expandedFraction: Float
        get() {
            val limit = heightOffsetLimit
            return if (limit >= 0f) 1f else (1f - heightOffset / limit).coerceIn(0f, 1f)
        }

    fun reportIconHeight(px: Float) {
        iconHeightPx = px
        heightOffset = heightOffset.coerceIn(heightOffsetLimit, 0f)
    }

    fun reportDescriptionHeight(px: Float) {
        descriptionHeightPx = px
        heightOffset = heightOffset.coerceIn(heightOffsetLimit, 0f)
    }

    private fun consume(delta: Float): Float {
        val previous = heightOffset
        heightOffset = (heightOffset + delta).coerceIn(heightOffsetLimit, 0f)
        return heightOffset - previous
    }

    override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset =
        if (available.y < 0f) Offset(0f, consume(available.y)) else Offset.Zero

    override fun onPostScroll(
        consumed: Offset,
        available: Offset,
        source: NestedScrollSource,
    ): Offset = if (available.y > 0f) Offset(0f, consume(available.y)) else Offset.Zero

    override suspend fun onPreFling(available: Velocity): Velocity {
        val limit = heightOffsetLimit
        if (heightOffset == 0f || heightOffset == limit) return Velocity.Zero
        val target = if (heightOffset > limit / 2f) 0f else limit
        animate(
            initialValue = heightOffset,
            targetValue = target,
            initialVelocity = available.y,
            animationSpec = BonchMotion.Rebound,
        ) { value, _ -> heightOffset = value }
        return Velocity.Zero
    }
}

@Composable
private fun CollapsibleHeaderItem(
    fraction: () -> Float,
    onHeightMeasured: (Float) -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    Box(
        modifier = modifier
            .clipToBounds()
            .graphicsLayer { alpha = fraction() }
            .layout { measurable, constraints ->
                val placeable = measurable.measure(constraints.copy(minHeight = 0))
                onHeightMeasured(placeable.height.toFloat())
                val height = (placeable.height * fraction())
                    .roundToInt()
                    .coerceIn(0, placeable.height)
                layout(placeable.width, height) {
                    placeable.placeRelative(0, 0)
                }
            },
    ) {
        content()
    }
}

@HiltViewModel
class ChooseGroupViewModel @Inject constructor(
    private val repository: ScheduleRepository,
    private val selectGroup: SelectGroupUseCase,
    userPreferences: UserPreferencesRepository,
) : ViewModel() {
    private val searchQuery = MutableStateFlow("")

    val groupPickerState: StateFlow<GroupPickerUiState> = combine(
        repository.observeFaculties(),
        userPreferences.recentGroups,
        searchQuery,
    ) { faculties, recents, query ->
        groupPickerState(
            faculties = faculties,
            favoriteGroups = emptyList(),
            recentGroups = recents,
            selectedGroupId = null,
            query = query,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = GroupPickerUiState(),
    )

    init {
        viewModelScope.launch { runCatching { repository.refreshFaculties() } }
    }

    fun onSearchQueryChanged(query: String) {
        searchQuery.value = query
    }

    fun onGroupSelected(group: StudyGroup) {
        viewModelScope.launch { selectGroup(group) }
    }
}

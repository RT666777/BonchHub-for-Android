package org.bonchhub.community.feature.messenger.ui.groups

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.InputChip
import androidx.compose.material3.InputChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.scale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.bonchhub.community.R
import org.bonchhub.community.core.designsystem.component.BonchAvatar
import org.bonchhub.community.core.designsystem.component.BonchIcons
import org.bonchhub.community.core.designsystem.component.BonchListRow
import org.bonchhub.community.core.designsystem.component.BonchRowText
import org.bonchhub.community.core.designsystem.component.BonchSearchField
import org.bonchhub.community.core.designsystem.component.MessageState
import org.bonchhub.community.core.designsystem.component.SearchQueryEffect
import org.bonchhub.community.core.designsystem.component.bonchListSection
import org.bonchhub.community.core.designsystem.theme.BonchMotion
import org.bonchhub.community.core.ui.LocalHaptics
import org.bonchhub.community.core.ui.collapsingAppBarScroll
import org.bonchhub.community.feature.messenger.domain.CandidateSource
import org.bonchhub.community.feature.messenger.domain.GroupCandidate

@Composable
fun MemberPickerList(
    state: MemberPickerState,
    onQueryChanged: (String) -> Unit,
    onToggle: (GroupCandidate) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    leading: (LazyListScope.() -> Unit)? = null,
) {
    val searchState = rememberTextFieldState(state.query)
    SearchQueryEffect(searchState, onQueryChanged)
    val haptics = LocalHaptics.current
    val toggle: (GroupCandidate) -> Unit = { candidate ->
        haptics.tick()
        onToggle(candidate)
    }

    Column(modifier = modifier.fillMaxSize()) {
        BonchSearchField(state = searchState, placeholder = stringResource(R.string.member_picker_search))

        AnimatedVisibility(
            visible = state.selected.isNotEmpty(),
            enter = expandVertically(BonchMotion.Expand) + fadeIn(BonchMotion.Effects),
            exit = shrinkVertically(BonchMotion.Expand) + fadeOut(BonchMotion.Effects),
        ) {
            SelectedChips(people = state.selected, onRemove = toggle)
        }

        val titles = CandidateSource.entries.associateWith { sectionTitle(it) }
        val listState = rememberLazyListState()
        LaunchedEffect(state.query.isBlank()) { listState.scrollToItem(0) }

        LazyColumn(
            state = listState,
            modifier = Modifier.collapsingAppBarScroll().fillMaxSize(),
            contentPadding = PaddingValues(start = 12.dp, end = 12.dp, bottom = 32.dp),
        ) {
            leading?.invoke(this)

            state.sections.forEach { section ->
                bonchListSection(
                    items = section.people,
                    sectionKey = section.source.name,
                    key = { it.userId },
                    header = titles.getValue(section.source),
                ) { candidate, shape ->
                    val isMember = candidate.userId in state.existingMemberIds
                    val isSelected = isMember || candidate.userId in state.selectedIds
                    CandidateRow(
                        candidate = candidate,
                        isSelected = isSelected,
                        isMember = isMember,
                        enabled = enabled && !isMember,
                        shape = shape,
                        onClick = { toggle(candidate) },
                    )
                }
            }

            val isSearch = state.query.isNotBlank()
            when {
                (isSearch && state.isSearching) || (!isSearch && state.sections.isEmpty() && state.isLoadingSuggestions) ->
                    item(key = "loading") {
                        Box(Modifier.fillMaxWidth().padding(vertical = 24.dp), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator(modifier = Modifier.size(24.dp), strokeWidth = 2.dp)
                        }
                    }

                isSearch && state.searchFailed -> item(key = "search-failed") {
                    MessageState(
                        icon = BonchIcons.Warning,
                        title = stringResource(R.string.member_picker_search_failed),
                        body = stringResource(R.string.group_error_offline),
                        modifier = Modifier.fillMaxWidth().padding(vertical = 40.dp),
                    )
                }

                isSearch && state.sections.isEmpty() -> item(key = "nothing") {
                    MessageState(
                        icon = BonchIcons.People,
                        title = stringResource(R.string.member_picker_nothing_found),
                        body = stringResource(R.string.member_picker_nothing_found_body, state.query.trim()),
                        modifier = Modifier.fillMaxWidth().padding(vertical = 40.dp),
                    )
                }

                !isSearch && state.sections.isEmpty() -> item(key = "empty") {
                    MessageState(
                        icon = BonchIcons.People,
                        title = stringResource(R.string.member_picker_empty_title),
                        body = stringResource(R.string.member_picker_empty_body),
                        modifier = Modifier.fillMaxWidth().padding(vertical = 40.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun sectionTitle(source: CandidateSource): String = stringResource(
    when (source) {
        CandidateSource.FRIENDS -> R.string.member_picker_friends
        CandidateSource.RECENTS -> R.string.member_picker_recents
        CandidateSource.LOCAL_MATCHES -> R.string.member_picker_local_matches
        CandidateSource.DIRECTORY -> R.string.member_picker_directory
    },
)

@Composable
private fun CandidateRow(
    candidate: GroupCandidate,
    isSelected: Boolean,
    isMember: Boolean,
    enabled: Boolean,
    shape: androidx.compose.ui.graphics.Shape,
    onClick: () -> Unit,
) {
    BonchListRow(
        shape = shape,
        onClick = onClick.takeIf { enabled },
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
        modifier = Modifier.semantics {
            selected = isSelected
            role = Role.Checkbox
        },
    ) {
        BonchAvatar(name = candidate.name, size = 40.dp, photoUrl = candidate.avatarUrl)
        Spacer(Modifier.width(14.dp))
        BonchRowText(
            title = candidate.name,
            subtitle = if (isMember) stringResource(R.string.member_picker_already_member) else candidate.subtitle,
            titleMaxLines = 1,
            modifier = Modifier.weight(1f),
        )
        Spacer(Modifier.width(8.dp))
        SelectionMark(isSelected = isSelected, modifier = Modifier.alpha(if (isMember) 0.4f else 1f))
    }
}

@Composable
fun SelectionMark(isSelected: Boolean, modifier: Modifier = Modifier) {
    val progress by animateFloatAsState(
        targetValue = if (isSelected) 1f else 0f,
        animationSpec = BonchMotion.Rebound,
        label = "selection-mark",
    )
    Box(modifier = modifier.size(26.dp), contentAlignment = Alignment.Center) {
        Icon(
            imageVector = BonchIcons.RadioUnchecked,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.outline,
            modifier = Modifier.size(26.dp),
        )
        Icon(
            imageVector = BonchIcons.CheckCircle,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier
                .size(26.dp)
                .scale(0.4f + 0.6f * progress)
                .alpha(progress.coerceIn(0f, 1f)),
        )
    }
}

@Composable
private fun SelectedChips(people: List<GroupCandidate>, onRemove: (GroupCandidate) -> Unit) {
    val listState = rememberLazyListState()
    LaunchedEffect(people.size) { if (people.isNotEmpty()) listState.animateScrollToItem(people.lastIndex) }
    LazyRow(
        state = listState,
        modifier = Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        items(people, key = { it.userId }) { person ->
            InputChip(
                selected = true,
                onClick = { onRemove(person) },
                label = {
                    androidx.compose.material3.Text(
                        text = person.shortName,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
                avatar = {
                    BonchAvatar(
                        name = person.name,
                        size = InputChipDefaults.AvatarSize,
                        photoUrl = person.avatarUrl,
                    )
                },
                trailingIcon = {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = stringResource(R.string.member_picker_selected_remove, person.name),
                        modifier = Modifier.size(InputChipDefaults.IconSize),
                    )
                },
                modifier = Modifier.animateItem(
                    fadeInSpec = BonchMotion.Effects,
                    placementSpec = BonchMotion.Slide,
                    fadeOutSpec = BonchMotion.Effects,
                ),
            )
        }
    }
}

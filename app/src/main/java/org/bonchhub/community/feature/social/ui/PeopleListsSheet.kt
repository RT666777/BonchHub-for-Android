package org.bonchhub.community.feature.social.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.bonchhub.community.R
import org.bonchhub.community.core.designsystem.component.BonchIcons
import org.bonchhub.community.core.designsystem.component.BonchModalSheet
import org.bonchhub.community.core.designsystem.component.MessageState
import org.bonchhub.community.core.designsystem.component.rememberSheetCloser
import org.bonchhub.community.core.ui.LocalHaptics
import org.bonchhub.community.feature.feed.ui.countText
import org.bonchhub.community.feature.social.domain.SocialAction
import org.bonchhub.community.feature.social.domain.SocialCounts
import org.bonchhub.community.feature.social.domain.SocialListKind
import org.bonchhub.community.feature.social.domain.SocialPerson
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PeopleListsSheet(
    state: PeopleListsUiState,
    name: String,
    counts: SocialCounts?,
    onListComposed: (SocialListKind) -> Unit,
    onLoadMore: (SocialListKind) -> Unit,
    onAction: (SocialAction, SocialPerson) -> Unit,
    onOpenProfile: (userId: String) -> Unit,
    onDismiss: () -> Unit,
) {
    BonchModalSheet(onDismissRequest = onDismiss) {
        val closer = rememberSheetCloser()
        val scope = rememberCoroutineScope()
        val haptics = LocalHaptics.current
        val kinds = SocialListKind.entries
        val pagerState = rememberPagerState(initialPage = kinds.indexOf(state.initial)) { kinds.size }

        Column(modifier = Modifier.fillMaxWidth().fillMaxHeight()) {
            Text(
                text = name,
                style = MaterialTheme.typography.headlineSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = 16.dp).padding(top = 8.dp, bottom = 8.dp),
            )
            PrimaryTabRow(selectedTabIndex = pagerState.currentPage, containerColor = Color.Transparent) {
                kinds.forEachIndexed { index, kind ->
                    Tab(
                        selected = pagerState.currentPage == index,
                        onClick = {
                            if (index != pagerState.currentPage) haptics.tick()
                            scope.launch { pagerState.animateScrollToPage(index) }
                        },
                        selectedContentColor = MaterialTheme.colorScheme.primary,
                        unselectedContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        text = {
                            val word = stringResource(kind.titleRes())
                            val count = counts?.of(kind)
                            Text(
                                text = if (count != null) {
                                    stringResource(R.string.people_lists_tab_count, word, countText(count))
                                } else {
                                    word
                                },
                                maxLines = 1,
                            )
                        },
                    )
                }
            }
            HorizontalPager(
                state = pagerState,
                modifier = Modifier.weight(1f).fillMaxWidth(),
                key = { kinds[it].name },
            ) { page ->
                val kind = kinds[page]
                LaunchedEffect(kind) { onListComposed(kind) }
                PeopleListPage(
                    kind = kind,
                    list = state.list(kind),
                    busy = state.busy,
                    onLoadMore = { onLoadMore(kind) },
                    onRetry = { onListComposed(kind) },
                    onAction = { action, person ->
                        haptics.tick()
                        onAction(action, person)
                    },
                    onOpen = { person -> closer.closeThen { onDismiss(); onOpenProfile(person.userId) } },
                )
            }
        }
    }
}

@Composable
private fun PeopleListPage(
    kind: SocialListKind,
    list: PeopleListState,
    busy: Set<String>,
    onLoadMore: () -> Unit,
    onRetry: () -> Unit,
    onAction: (SocialAction, SocialPerson) -> Unit,
    onOpen: (SocialPerson) -> Unit,
) {
    val listState = rememberLazyListState()
    val (mutual, others) = remember(list.people, kind) {
        if (kind == SocialListKind.FRIENDS) {
            list.people.partition { it.relation?.isFriend == true && !it.isSelf }
        } else {
            emptyList<SocialPerson>() to list.people
        }
    }
    val mutualHeader = stringResource(R.string.friends_header_mutual, mutual.size)
    val othersHeader = stringResource(R.string.friends_header_others)
    val selfSubtitle = stringResource(R.string.friends_subtitle_self)

    PeoplePage(
        phase = peoplePagePhase(list.people.isNotEmpty(), list),
        error = list.error,
        listState = listState,
        onRetry = onRetry,
        onLoadMore = onLoadMore,
        topKey = (mutual.firstOrNull() ?: others.firstOrNull())?.userId,
        modifier = Modifier.padding(top = 8.dp),
        empty = {
            MessageState(
                icon = BonchIcons.Group,
                title = stringResource(kind.emptyTitleRes()),
                modifier = Modifier.fillMaxWidth().padding(vertical = 48.dp),
            )
        },
    ) {
        val row: @Composable (SocialPerson, androidx.compose.ui.graphics.Shape) -> Unit = { person, shape ->
            SocialPersonRow(
                person = person,
                subtitle = if (person.isSelf) selfSubtitle else person.defaultSubtitle(),
                presence = null,
                shape = shape,
                onOpen = if (person.isSelf) null else { { onOpen(person) } },
            ) {
                SocialRelationButton(person = person, isBusy = person.userId in busy) { action -> onAction(action, person) }
            }
        }
        peopleSection(people = mutual, sectionKey = "mutual", header = mutualHeader, row = row)
        peopleSection(
            people = others,
            sectionKey = "others",
            header = othersHeader.takeIf { mutual.isNotEmpty() },
            row = row,
        )
    }
}

private fun SocialCounts.of(kind: SocialListKind): Int = when (kind) {
    SocialListKind.FRIENDS -> friends
    SocialListKind.FOLLOWERS -> followers
    SocialListKind.FOLLOWING -> following
}

private fun SocialListKind.titleRes(): Int = when (this) {
    SocialListKind.FRIENDS -> R.string.friends_tab_friends
    SocialListKind.FOLLOWERS -> R.string.friends_tab_followers
    SocialListKind.FOLLOWING -> R.string.friends_tab_following
}

private fun SocialListKind.emptyTitleRes(): Int = when (this) {
    SocialListKind.FRIENDS -> R.string.friends_empty_title
    SocialListKind.FOLLOWERS -> R.string.friends_followers_empty_title
    SocialListKind.FOLLOWING -> R.string.friends_following_empty_title
}

package org.bonchhub.community.feature.social.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.bonchhub.community.R
import org.bonchhub.community.core.designsystem.component.BonchIcons
import org.bonchhub.community.core.designsystem.component.BonchListDefaults
import org.bonchhub.community.core.designsystem.component.BonchListRow
import org.bonchhub.community.core.designsystem.component.BonchSectionHeader
import org.bonchhub.community.core.designsystem.component.ErrorState
import org.bonchhub.community.core.designsystem.component.SectionSkeleton
import org.bonchhub.community.core.designsystem.theme.BonchMotion
import org.bonchhub.community.core.ui.LoadError
import org.bonchhub.community.core.ui.collapsingAppBarScroll
import org.bonchhub.community.feature.presence.domain.UserPresence
import org.bonchhub.community.feature.presence.ui.PresenceAvatar
import org.bonchhub.community.feature.social.domain.SocialAction
import org.bonchhub.community.feature.social.domain.SocialPerson
import org.bonchhub.community.feature.social.domain.SocialStatus
import org.bonchhub.community.feature.username.domain.Username
import org.bonchhub.community.feature.wall.domain.WallException

internal val PeopleGutter = 12.dp

private const val PREFETCH_DISTANCE = 6

@Composable
internal fun SocialPersonRow(
    person: SocialPerson,
    subtitle: String?,
    presence: UserPresence?,
    shape: Shape,
    onOpen: (() -> Unit)?,
    modifier: Modifier = Modifier,
    onLongClick: (() -> Unit)? = null,
    isNew: Boolean = false,
    below: (@Composable () -> Unit)? = null,
    trailing: @Composable RowScope.() -> Unit = {},
) {
    BonchListRow(
        shape = shape,
        modifier = modifier,
        onClick = onOpen,
        onLongClick = onLongClick,
        onLongClickLabel = stringResource(R.string.users_more_actions).takeIf { onLongClick != null },
        contentPadding = PaddingValues(start = 16.dp, end = 8.dp, top = 14.dp, bottom = 14.dp),
    ) {
        PresenceAvatar(
            name = person.name,
            photoUrl = person.avatarUrl,
            size = 44.dp,
            presence = presence.takeUnless { person.isSelf },
            ringColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            modifier = Modifier.align(if (below == null) Alignment.CenterVertically else Alignment.Top),
        )
        Spacer(Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = person.name,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (isNew) {
                    val description = stringResource(R.string.friends_new_request)
                    Spacer(Modifier.width(6.dp))
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primary)
                            .semantics { contentDescription = description },
                    )
                }
            }
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            below?.invoke()
        }
        Spacer(Modifier.width(8.dp))
        trailing()
        Spacer(Modifier.width(8.dp))
    }
}

internal fun SocialPerson.defaultSubtitle(): String? = group ?: username?.let(Username::display)

internal enum class SocialButtonKind { FILLED, TONAL, NEUTRAL }

@Composable
internal fun SocialRowButton(
    label: String,
    kind: SocialButtonKind,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    isBusy: Boolean = false,
    enabled: Boolean = true,
    description: String? = null,
) {
    val (container, content) = kind.colors()
    Surface(
        onClick = onClick,
        enabled = enabled && !isBusy,
        shape = CircleShape,
        color = container,
        contentColor = content,
        modifier = modifier
            .alpha(if (enabled) 1f else DisabledAlpha)
            .then(if (description != null) Modifier.semantics { contentDescription = description } else Modifier),
    ) {
        Box(
            modifier = Modifier.defaultMinSize(minHeight = ButtonHeight).padding(horizontal = 16.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                maxLines = 1,
                modifier = Modifier.alpha(if (isBusy) 0f else 1f),
            )
            if (isBusy) {
                CircularProgressIndicator(color = content, strokeWidth = 2.dp, modifier = Modifier.size(16.dp))
            }
        }
    }
}

@Composable
internal fun SocialRowIconButton(
    icon: ImageVector,
    description: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    kind: SocialButtonKind = SocialButtonKind.TONAL,
    isBusy: Boolean = false,
) {
    val (container, content) = kind.colors()
    Surface(
        onClick = onClick,
        enabled = !isBusy,
        shape = CircleShape,
        color = container,
        contentColor = content,
        modifier = modifier.semantics { contentDescription = description },
    ) {
        Box(modifier = Modifier.size(ButtonHeight), contentAlignment = Alignment.Center) {
            if (isBusy) {
                CircularProgressIndicator(color = content, strokeWidth = 2.dp, modifier = Modifier.size(16.dp))
            } else {
                Icon(imageVector = icon, contentDescription = null, modifier = Modifier.size(20.dp))
            }
        }
    }
}

@Composable
private fun SocialButtonKind.colors(): Pair<Color, Color> = with(MaterialTheme.colorScheme) {
    when (this@colors) {
        SocialButtonKind.FILLED -> primary to onPrimary
        SocialButtonKind.TONAL -> secondaryContainer to onSecondaryContainer
        SocialButtonKind.NEUTRAL -> surfaceContainerHighest to onSurface
    }
}

@Composable
internal fun SocialRelationButton(person: SocialPerson, isBusy: Boolean, onAction: (SocialAction) -> Unit) {
    val relation = person.relation
    if (person.isSelf || relation == null) return
    when (relation.status) {
        SocialStatus.NONE -> SocialRowButton(
            label = stringResource(R.string.friends_action_add),
            kind = SocialButtonKind.TONAL,
            isBusy = isBusy,
            description = stringResource(R.string.friends_action_add_long),
            onClick = { onAction(SocialAction.FOLLOW) },
        )
        SocialStatus.FOLLOWING -> SocialRowButton(
            label = stringResource(R.string.friends_action_request_sent),
            kind = SocialButtonKind.NEUTRAL,
            isBusy = isBusy,
            description = stringResource(R.string.friends_action_request_sent_description),
            onClick = { onAction(SocialAction.UNFOLLOW) },
        )
        SocialStatus.FOLLOWER -> SocialRowButton(
            label = stringResource(R.string.friends_action_accept),
            kind = SocialButtonKind.FILLED,
            isBusy = isBusy,
            onClick = { onAction(SocialAction.FOLLOW) },
        )
        SocialStatus.FRIENDS -> Icon(
            imageVector = BonchIcons.HowToReg,
            contentDescription = stringResource(R.string.friends_already_friend),
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 12.dp).size(24.dp),
        )
    }
}

internal fun LazyListScope.peopleSection(
    people: List<SocialPerson>,
    sectionKey: String,
    header: String? = null,
    row: @Composable (person: SocialPerson, shape: Shape) -> Unit,
) {
    if (people.isEmpty()) return
    if (header != null) {
        item(key = "$sectionKey-header", contentType = "people-header") {
            Box(modifier = Modifier.animateItem().padding(horizontal = PeopleGutter)) { BonchSectionHeader(header) }
        }
    }
    itemsIndexed(items = people, key = { _, person -> "person-${person.userId}" }, contentType = { _, _ -> "person" }) { index, person ->
        Box(
            modifier = Modifier
                .animateItem()
                .padding(horizontal = PeopleGutter)
                .padding(bottom = if (index == people.lastIndex) 0.dp else BonchListDefaults.RowSpacing),
        ) {
            row(person, BonchListDefaults.animatedRowShape(index, people.size))
        }
    }
}

internal enum class PeoplePagePhase { SKELETON, ERROR, EMPTY, CONTENT }

internal fun peoplePagePhase(hasPeople: Boolean, vararg lists: PeopleListState): PeoplePagePhase = when {
    lists.any { it.phase == PeoplePhase.LOADING || it.phase == PeoplePhase.IDLE } -> PeoplePagePhase.SKELETON
    hasPeople -> PeoplePagePhase.CONTENT
    lists.any { it.phase == PeoplePhase.FAILED } -> PeoplePagePhase.ERROR
    else -> PeoplePagePhase.EMPTY
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun PeoplePage(
    phase: PeoplePagePhase,
    error: LoadError?,
    listState: LazyListState,
    onRetry: () -> Unit,
    onLoadMore: () -> Unit,
    empty: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    topKey: Any? = null,
    isRefreshing: Boolean = false,
    onRefresh: (() -> Unit)? = null,
    content: LazyListScope.() -> Unit,
) {
    val lastTopKey = remember(listState) { arrayOf(topKey) }
    if (lastTopKey[0] != topKey) {
        val wasAtTop = Snapshot.withoutReadObservation { !listState.canScrollBackward }
        SideEffect {
            lastTopKey[0] = topKey
            if (wasAtTop) listState.requestScrollToItem(0)
        }
    }

    val nearEnd by remember(listState) {
        derivedStateOf {
            val info = listState.layoutInfo
            val last = info.visibleItemsInfo.lastOrNull()?.index ?: return@derivedStateOf false
            info.totalItemsCount > 0 && last >= info.totalItemsCount - PREFETCH_DISTANCE
        }
    }
    val loadMore by rememberUpdatedState(onLoadMore)
    LaunchedEffect(listState) {
        snapshotFlow { nearEnd }.collect { if (it) loadMore() }
    }

    val scroll = if (onRefresh != null) Modifier.collapsingAppBarScroll() else Modifier
    val body: @Composable () -> Unit = {
        AnimatedContent(
            targetState = phase,
            transitionSpec = { fadeIn(BonchMotion.Effects) togetherWith fadeOut(BonchMotion.Effects) },
            label = "people-page",
            modifier = Modifier.fillMaxSize(),
        ) { shown ->
            when (shown) {
                PeoplePagePhase.CONTENT -> LazyColumn(
                    state = listState,
                    modifier = scroll.fillMaxSize(),
                    contentPadding = PaddingValues(bottom = 32.dp),
                    content = content,
                )
                else -> Box(
                    modifier = scroll.fillMaxSize().verticalScroll(rememberScrollState()),
                    contentAlignment = Alignment.TopCenter,
                ) {
                    when (shown) {
                        PeoplePagePhase.SKELETON -> SectionSkeleton(rows = 5, showsAvatar = true)
                        PeoplePagePhase.ERROR -> ErrorState(
                            error = error ?: LoadError.UNKNOWN,
                            onRetry = onRetry,
                            modifier = Modifier.fillMaxWidth().padding(vertical = 48.dp),
                        )
                        else -> empty()
                    }
                }
            }
        }
    }
    if (onRefresh != null) {
        PullToRefreshBox(isRefreshing = isRefreshing, onRefresh = onRefresh, modifier = modifier.fillMaxSize()) { body() }
    } else {
        Box(modifier = modifier.fillMaxSize()) { body() }
    }
}

@Composable
internal fun PresenceInterest(userId: String, onShown: (String) -> Unit, onHidden: (String) -> Unit) {
    DisposableEffect(userId) {
        onShown(userId)
        onDispose { onHidden(userId) }
    }
}

internal fun socialFailureText(error: Exception, signIn: String, fallback: String): String = when (error) {
    is WallException.Refused -> error.serverMessage
    is WallException.SignInRequired -> signIn
    else -> fallback
}

private val ButtonHeight = 36.dp

private const val DisabledAlpha = 0.38f

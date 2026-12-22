package org.bonchhub.community.feature.search.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyItemScope
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.background
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.bonchhub.community.R
import org.bonchhub.community.core.designsystem.component.BonchAvatar
import org.bonchhub.community.core.designsystem.component.BonchHeaderAction
import org.bonchhub.community.core.designsystem.component.BonchIcons
import org.bonchhub.community.core.designsystem.component.BonchListDefaults
import org.bonchhub.community.core.designsystem.component.BonchListRow
import org.bonchhub.community.core.designsystem.component.BonchRowIcon
import org.bonchhub.community.core.designsystem.component.BonchSectionHeader
import org.bonchhub.community.core.designsystem.theme.BonchMotion
import org.bonchhub.community.core.time.UniversityZone
import org.bonchhub.community.core.time.parseServerTimestamp
import org.bonchhub.community.feature.search.domain.SearchItem
import org.bonchhub.community.feature.search.domain.SearchKind
import org.bonchhub.community.feature.search.domain.SearchRange
import org.bonchhub.community.feature.search.domain.SearchResponse
import org.bonchhub.community.feature.search.domain.SearchSection
import org.bonchhub.community.feature.search.domain.SearchSectionId
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

class SearchResultActions(
    val onOpen: (SearchItem) -> Unit,
    val onShowAll: (SearchSection) -> Unit,
    val onRetry: () -> Unit,
    val onSuggest: () -> Unit,
    val onExample: (String) -> Unit,
    val onRemoveRecent: (SearchItem) -> Unit,
    val onClearRecents: () -> Unit,
)

internal fun LazyListScope.searchResults(state: MenuSearchUiState, today: LocalDate, actions: SearchResultActions) {
    val response = state.response
    if (response == null) {
        emptyQueryContent(state.recents, today, actions)
    } else {
        responseContent(response, state, today, actions)
    }
}

private fun LazyListScope.emptyQueryContent(recents: List<SearchItem>, today: LocalDate, actions: SearchResultActions) {
    if (recents.isEmpty()) {
        item(key = "examples-header", contentType = "header") {
            BonchSectionHeader(stringResource(R.string.search_examples), Modifier.animateItem(fadeInSpec = BonchMotion.Effects, fadeOutSpec = null))
        }
        val examples = listOf(R.string.search_example_notifications, R.string.search_example_record_book, R.string.search_example_haptics)
        examples.forEachIndexed { index, res ->
            item(key = "example-$res", contentType = "example") {
                val text = stringResource(res)
                RowSpacing(index, examples.size) {
                    BonchListRow(shape = BonchListDefaults.rowShape(index, examples.size), onClick = { actions.onExample(text) }) {
                        Icon(Icons.Default.Search, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(Modifier.width(16.dp))
                        Text(text, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                    }
                }
            }
        }
        return
    }

    item(key = "recents-header", contentType = "header") {
        BonchSectionHeader(
            text = stringResource(R.string.search_recents),
            action = BonchHeaderAction(stringResource(R.string.search_recents_clear), actions.onClearRecents),
            modifier = Modifier.animateItem(fadeInSpec = BonchMotion.Effects, fadeOutSpec = null),
        )
    }
    recents.forEachIndexed { index, item ->
        item(key = "recent-${item.id}", contentType = "row") {
            RowSpacing(index, recents.size) {
                SearchResultRow(
                    item = item,
                    shape = BonchListDefaults.rowShape(index, recents.size),
                    today = today,
                    onClick = { actions.onOpen(item) },
                    trailing = {
                        IconButton(onClick = { actions.onRemoveRecent(item) }, modifier = Modifier.size(32.dp)) {
                            Icon(
                                Icons.Default.Close,
                                contentDescription = stringResource(R.string.search_recent_remove),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    },
                )
            }
        }
    }
}

private fun LazyListScope.responseContent(
    response: SearchResponse,
    state: MenuSearchUiState,
    today: LocalDate,
    actions: SearchResultActions,
) {
    response.correction?.let { correction ->
        item(key = "correction", contentType = "note") {
            Text(
                text = stringResource(R.string.search_correction, correction.text),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier
                    .animateItem(fadeInSpec = BonchMotion.Effects, fadeOutSpec = null)
                    .padding(start = 16.dp, end = 16.dp, top = 12.dp),
            )
        }
    }

    state.notice?.let { notice ->
        item(key = "notice", contentType = "notice") {
            RetryTile(
                text = stringResource(
                    when (notice) {
                        SearchNotice.OFFLINE -> R.string.search_notice_offline
                        SearchNotice.UNAVAILABLE -> R.string.search_notice_unavailable
                    },
                ),
                onRetry = actions.onRetry,
                modifier = Modifier.animateItem(fadeInSpec = BonchMotion.Effects, fadeOutSpec = null).padding(top = 12.dp),
            )
        }
    }

    response.topHit?.let { top ->
        item(key = "top-header", contentType = "header") {
            BonchSectionHeader(stringResource(R.string.search_top_hit), Modifier.animateItem(fadeInSpec = BonchMotion.Effects, fadeOutSpec = null))
        }
        item(key = "top-${top.id}", contentType = "top") {
            SearchResultRow(
                item = top,
                shape = BonchListDefaults.RowShape,
                today = today,
                onClick = { actions.onOpen(top) },
                prominent = true,
                modifier = Modifier.animateItem(fadeInSpec = BonchMotion.Effects, fadeOutSpec = null),
            )
        }
    }

    for (section in response.sections) {
        item(key = "header-${section.id}", contentType = "header") {
            BonchSectionHeader(section.title, Modifier.animateItem(fadeInSpec = BonchMotion.Effects, fadeOutSpec = null))
        }
        val count = section.items.size + if (section.hasMore) 1 else 0
        section.items.forEachIndexed { index, item ->
            item(key = "${section.id}-${item.id}", contentType = "row") {
                RowSpacing(index, count) {
                    SearchResultRow(
                        item = item,
                        shape = BonchListDefaults.rowShape(index, count),
                        today = today,
                        onClick = { actions.onOpen(item) },
                    )
                }
            }
        }
        if (section.hasMore) {
            item(key = "${section.id}-more", contentType = "more") {
                RowSpacing(count - 1, count) {
                    ShowAllRow(section, BonchListDefaults.rowShape(count - 1, count)) { actions.onShowAll(section) }
                }
            }
        }
    }

    if (response.partial.isNotEmpty()) {
        item(key = "partial", contentType = "notice") {
            val names = response.partial.map { stringResource(it.partialName()) }.joinToString(", ")
            RetryTile(
                text = stringResource(R.string.search_partial, names),
                onRetry = actions.onRetry,
                modifier = Modifier.animateItem(fadeInSpec = BonchMotion.Effects, fadeOutSpec = null).padding(top = 20.dp),
            )
        }
    }

    if (response.isEmpty) {
        if (state.isLoading) {
            item(key = "loading", contentType = "loading") {
                Box(Modifier.animateItem().fillMaxWidth().padding(top = 48.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            }
        } else {
            item(key = "nothing", contentType = "nothing") {
                NothingFound(Modifier.animateItem(fadeInSpec = BonchMotion.Effects, fadeOutSpec = null))
            }
            item(key = "suggest", contentType = "row") {
                BonchListRow(
                    shape = BonchListDefaults.RowShape,
                    onClick = actions.onSuggest,
                    modifier = Modifier.animateItem(fadeInSpec = BonchMotion.Effects, fadeOutSpec = null),
                ) {
                    Icon(BonchIcons.Lightbulb, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.width(16.dp))
                    Text(stringResource(R.string.search_suggest), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

@Composable
private fun LazyItemScope.RowSpacing(index: Int, count: Int, content: @Composable () -> Unit) {
    Box(
        Modifier
            .animateItem(fadeInSpec = BonchMotion.Effects, fadeOutSpec = null)
            .padding(bottom = if (index < count - 1) BonchListDefaults.RowSpacing else 0.dp),
    ) { content() }
}

@Composable
internal fun SearchResultRow(
    item: SearchItem,
    shape: Shape,
    today: LocalDate,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    prominent: Boolean = false,
    trailing: (@Composable () -> Unit)? = null,
) {
    val look = searchLookOf(item)
    val leadingSize: Dp = if (prominent) 56.dp else 40.dp
    BonchListRow(
        shape = shape,
        onClick = onClick,
        modifier = modifier,
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = if (prominent) 16.dp else 12.dp),
    ) {
        when {
            item.showsFace() -> BonchAvatar(name = item.title, size = leadingSize, photoUrl = item.avatarUrl ?: item.photoUrl)
            prominent -> Box(
                Modifier
                    .size(leadingSize)
                    .clip(RoundedCornerShape(18.dp))
                    .background(look.colors.container),
                contentAlignment = Alignment.Center,
            ) {
                Icon(look.icon, contentDescription = null, tint = look.colors.onContainer, modifier = Modifier.size(28.dp))
            }
            else -> BonchRowIcon(icon = look.icon, container = look.colors.container, tint = look.colors.onContainer, enabled = !item.isLocked)
        }
        Spacer(Modifier.width(if (prominent) 16.dp else 14.dp))
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            val titleColor = if (item.isLocked) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface
            Text(
                text = highlighted(item.title, item.titleHighlights, titleColor),
                style = if (prominent) MaterialTheme.typography.titleMedium else MaterialTheme.typography.bodyLarge,
                color = titleColor,
                maxLines = if (prominent) 2 else 1,
                overflow = TextOverflow.Ellipsis,
            )
            item.displaySubtitle()?.let {
                Text(
                    text = it,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            item.snippet?.takeIf { it.text.isNotEmpty() }?.let { snippet ->
                Text(
                    text = highlighted(snippet.text, snippet.highlights, MaterialTheme.colorScheme.onSurface),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Spacer(Modifier.width(8.dp))
        when {
            trailing != null -> trailing()
            item.isLocked -> Icon(
                Icons.Default.Lock,
                contentDescription = stringResource(R.string.search_locked),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp),
            )
            else -> searchDateLabel(item, today)?.let {
                Text(it, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun ShowAllRow(section: SearchSection, shape: Shape, onClick: () -> Unit) {
    BonchListRow(
        shape = shape,
        onClick = onClick,
        modifier = Modifier.semantics { role = Role.Button },
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
    ) {
        Text(
            text = if (section.total > section.items.size) {
                stringResource(R.string.search_show_all_count, section.total)
            } else {
                stringResource(R.string.search_show_all)
            },
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.weight(1f).padding(start = 54.dp),
        )
        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun RetryTile(text: String, onRetry: () -> Unit, modifier: Modifier = Modifier) {
    BonchListRow(shape = BonchListDefaults.RowShape, modifier = modifier, contentPadding = PaddingValues(start = 16.dp, end = 8.dp, top = 6.dp, bottom = 6.dp)) {
        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f),
        )
        TextButton(onClick = onRetry) { Text(stringResource(R.string.action_retry)) }
    }
}

@Composable
internal fun NothingFound(modifier: Modifier = Modifier) {
    Column(
        modifier = modifier.fillMaxWidth().padding(top = 40.dp, bottom = 24.dp, start = 24.dp, end = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(
            Icons.Default.Search,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(40.dp),
        )
        Spacer(Modifier.height(12.dp))
        Text(
            text = stringResource(R.string.search_nothing_found),
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.semantics { heading() },
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = stringResource(R.string.search_nothing_found_hint),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
    }
}

internal fun highlighted(text: String, ranges: List<SearchRange>, color: Color): AnnotatedString {
    if (ranges.isEmpty()) return AnnotatedString(text)
    return buildAnnotatedString {
        append(text)
        for (range in ranges) {
            if (range.start < 0 || range.end > text.length || range.start >= range.end) continue
            if (text[range.start].isLowSurrogate() || (range.end < text.length && text[range.end].isLowSurrogate())) continue
            addStyle(SpanStyle(fontWeight = FontWeight.Bold, color = color), range.start, range.end)
        }
    }
}

private fun SearchItem.showsFace(): Boolean = when (kind) {
    SearchKind.PERSON -> true
    SearchKind.CHAT -> isGroup != true
    SearchKind.TEACHER -> photoUrl != null
    else -> false
}

private fun SearchItem.displaySubtitle(): String? = when {
    kind == SearchKind.SECTION -> null
    !subtitle.isNullOrEmpty() -> subtitle
    kind == SearchKind.LETTER -> fileName
    else -> null
}

internal fun searchDateLabel(item: SearchItem, today: LocalDate): String? = when (item.kind) {
    SearchKind.MESSAGE -> parseServerTimestamp(item.sentAt)?.atZone(UniversityZone)?.let { moment ->
        val day = moment.toLocalDate()
        when {
            day == today -> moment.format(TimeFormat)
            day.year == today.year -> moment.format(DayMonthFormat)
            else -> moment.format(FullDateFormat)
        }
    }
    SearchKind.LETTER -> item.date
    else -> null
}

private val Russian = Locale.forLanguageTag("ru-RU")
private val TimeFormat = DateTimeFormatter.ofPattern("HH:mm", Russian)
private val DayMonthFormat = DateTimeFormatter.ofPattern("d MMM", Russian)
private val FullDateFormat = DateTimeFormatter.ofPattern("dd.MM.yy", Russian)

private fun SearchSectionId.partialName(): Int = when (this) {
    SearchSectionId.SETTINGS -> R.string.search_partial_settings
    SearchSectionId.ACTIONS -> R.string.search_partial_actions
    SearchSectionId.PEOPLE -> R.string.search_partial_people
    SearchSectionId.TASKS -> R.string.search_partial_tasks
    SearchSectionId.TEACHERS -> R.string.search_partial_teachers
    SearchSectionId.GROUP -> R.string.search_partial_group
    SearchSectionId.MESSAGES -> R.string.search_partial_messages
}

package org.bonchhub.community.feature.search.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import org.bonchhub.community.R
import org.bonchhub.community.core.designsystem.component.CenteredContent
import org.bonchhub.community.core.designsystem.theme.BonchMotion
import org.bonchhub.community.core.ui.ScrollToTopHandler
import kotlinx.coroutines.delay

private val FieldHeight = 52.dp

private val FieldShape = RoundedCornerShape(FieldHeight / 2)

private val FieldInset = 12.dp

private const val FIELD_KEY = "menu-search-field"

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun SharedTransitionScope.MenuSearchFieldRow(
    animatedVisibilityScope: AnimatedVisibilityScope,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val label = stringResource(R.string.search_field_placeholder)
    val hint = stringResource(R.string.search_field_hint)
    Row(
        modifier = modifier
            .padding(top = 8.dp, bottom = 4.dp)
            .fillMaxWidth()
            .sharedBounds(rememberSharedContentState(FIELD_KEY), animatedVisibilityScope)
            .height(FieldHeight)
            .clip(FieldShape)
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .clickable(onClick = onClick)
            .semantics(mergeDescendants = true) {
                role = Role.Button
                contentDescription = "$label. $hint"
            }
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Default.Search, contentDescription = null, tint = MaterialTheme.colorScheme.onSurface)
        Spacer(Modifier.width(16.dp))
        Text(label, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun SharedTransitionScope.MenuSearchPage(
    animatedVisibilityScope: AnimatedVisibilityScope,
    state: MenuSearchUiState,
    field: TextFieldState,
    listState: LazyListState,
    consumeFocusRequest: () -> Boolean,
    onClose: () -> Unit,
    actions: SearchResultActions,
) {
    val keyboard = LocalSoftwareKeyboardController.current
    val focusManager = LocalFocusManager.current
    val focusRequester = remember { FocusRequester() }

    LaunchedEffect(Unit) {
        if (consumeFocusRequest()) focusRequester.requestFocus()
    }
    LaunchedEffect(listState.isScrollInProgress) {
        if (listState.isScrollInProgress) keyboard?.hide()
    }
    ScrollToTopHandler(listState)

    var answeredQuery by rememberSaveable { mutableStateOf(state.shownQuery) }
    LaunchedEffect(state.shownQuery) {
        if (state.shownQuery != answeredQuery) {
            answeredQuery = state.shownQuery
            listState.requestScrollToItem(0)
        }
    }

    val opening = remember(actions) {
        SearchResultActions(
            onOpen = { item ->
                focusManager.clearFocus()
                actions.onOpen(item)
            },
            onShowAll = { section ->
                focusManager.clearFocus()
                actions.onShowAll(section)
            },
            onRetry = actions.onRetry,
            onSuggest = {
                focusManager.clearFocus()
                actions.onSuggest()
            },
            onExample = actions.onExample,
            onRemoveRecent = actions.onRemoveRecent,
            onClearRecents = actions.onClearRecents,
        )
    }

    Scaffold(
        topBar = {
            val scrolled = listState.canScrollBackward
            val barColor by animateColorAsState(
                if (scrolled) MaterialTheme.colorScheme.surfaceContainer else MaterialTheme.colorScheme.surface,
                BonchMotion.EffectsColor,
                label = "search-bar",
            )
            CenteredContent(fillHeight = false, modifier = Modifier.background(barColor)) {
                SearchFieldBar(
                    animatedVisibilityScope = animatedVisibilityScope,
                    field = field,
                    isLoading = state.isLoading,
                    focusRequester = focusRequester,
                    onClose = {
                        focusManager.clearFocus()
                        onClose()
                    },
                    onSubmit = { keyboard?.hide() },
                    modifier = Modifier.statusBarsPadding(),
                )
            }
        },
    ) { innerPadding ->
        CenteredContent(modifier = Modifier.padding(innerPadding).consumeWindowInsets(innerPadding)) {
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize().imePadding(),
                contentPadding = PaddingValues(start = FieldInset, end = FieldInset, bottom = 24.dp),
            ) {
                searchResults(state, state.today, opening)
            }
        }
    }
}

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
private fun SharedTransitionScope.SearchFieldBar(
    animatedVisibilityScope: AnimatedVisibilityScope,
    field: TextFieldState,
    isLoading: Boolean,
    focusRequester: FocusRequester,
    onClose: () -> Unit,
    onSubmit: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var showsSpinner by remember { mutableStateOf(false) }
    LaunchedEffect(isLoading) {
        if (!isLoading) {
            showsSpinner = false
            return@LaunchedEffect
        }
        delay(SPINNER_DELAY_MILLIS)
        showsSpinner = true
    }

    Row(
        modifier = modifier
            .padding(horizontal = FieldInset, vertical = 6.dp)
            .fillMaxWidth()
            .sharedBounds(rememberSharedContentState(FIELD_KEY), animatedVisibilityScope)
            .height(FieldHeight)
            .clip(FieldShape)
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .padding(start = 4.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = onClose) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.search_close))
        }
        val placeholder = stringResource(R.string.search_field_placeholder)
        BasicTextField(
            state = field,
            modifier = Modifier
                .weight(1f)
                .focusRequester(focusRequester)
                .semantics { contentDescription = placeholder },
            textStyle = MaterialTheme.typography.bodyLarge.copy(color = MaterialTheme.colorScheme.onSurface),
            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
            lineLimits = TextFieldLineLimits.SingleLine,
            keyboardOptions = KeyboardOptions(
                capitalization = KeyboardCapitalization.None,
                autoCorrectEnabled = false,
                imeAction = ImeAction.Search,
            ),
            onKeyboardAction = { onSubmit() },
            decorator = { inner ->
                Box(contentAlignment = Alignment.CenterStart) {
                    if (field.text.isEmpty()) {
                        Text(placeholder, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    inner()
                }
            },
        )
        AnimatedVisibility(visible = showsSpinner, enter = fadeIn(BonchMotion.Effects), exit = fadeOut(BonchMotion.Effects)) {
            val loading = stringResource(R.string.search_loading)
            CircularProgressIndicator(
                strokeWidth = 2.dp,
                modifier = Modifier
                    .padding(horizontal = 8.dp)
                    .size(18.dp)
                    .semantics { contentDescription = loading },
            )
        }
        AnimatedVisibility(
            visible = field.text.isNotEmpty(),
            enter = scaleIn(BonchMotion.Effects, initialScale = 0.6f) + fadeIn(BonchMotion.Effects),
            exit = scaleOut(BonchMotion.Effects, targetScale = 0.6f) + fadeOut(BonchMotion.Effects),
        ) {
            IconButton(
                onClick = {
                    field.clearText()
                    focusRequester.requestFocus()
                },
            ) {
                Icon(Icons.Default.Clear, contentDescription = stringResource(R.string.search_clear))
            }
        }
    }
}

private const val SPINNER_DELAY_MILLIS = 350L

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun MenuWithSearch(
    isSearchActive: Boolean,
    search: @Composable SharedTransitionScope.(AnimatedVisibilityScope) -> Unit,
    menu: @Composable SharedTransitionScope.(AnimatedVisibilityScope) -> Unit,
) {
    androidx.compose.animation.SharedTransitionLayout {
        AnimatedContent(
            targetState = isSearchActive,
            transitionSpec = { fadeIn(BonchMotion.Effects) togetherWith fadeOut(BonchMotion.Effects) },
            label = "menu-search",
        ) { active ->
            if (active) search(this) else menu(this)
        }
    }
}

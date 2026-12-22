package org.bonchhub.community.feature.search.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import org.bonchhub.community.BuildConfig
import org.bonchhub.community.R
import org.bonchhub.community.core.account.AccountRepository
import org.bonchhub.community.core.designsystem.component.BonchListDefaults
import org.bonchhub.community.core.designsystem.component.CenteredContent
import org.bonchhub.community.core.designsystem.component.DetailScaffold
import org.bonchhub.community.core.network.ApiException
import org.bonchhub.community.core.time.AppClock
import org.bonchhub.community.core.ui.ScrollToTopHandler
import org.bonchhub.community.core.ui.collapsingAppBarScroll
import org.bonchhub.community.feature.search.data.SearchCatalogSource
import org.bonchhub.community.feature.search.data.SearchHistoryStore
import org.bonchhub.community.feature.search.data.SearchRemoteDataSource
import org.bonchhub.community.feature.search.domain.SearchItem
import org.bonchhub.community.feature.search.domain.SearchResponse
import org.bonchhub.community.feature.search.domain.SearchSectionId
import org.bonchhub.community.feature.search.domain.fittedToThisBuild
import org.bonchhub.community.navigation.SearchSectionDestination
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.IOException
import java.time.LocalDate
import javax.inject.Inject

@Immutable
data class SearchSectionUiState(
    val title: String,
    val items: List<SearchItem>? = null,
    val isLoading: Boolean = false,
    val error: Int? = null,
    val canLoadMore: Boolean = false,
    val isSignedIn: Boolean = false,
    val today: LocalDate,
)

@HiltViewModel
class SearchSectionViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val accounts: AccountRepository,
    private val remote: SearchRemoteDataSource,
    private val catalogs: SearchCatalogSource,
    private val history: SearchHistoryStore,
    clock: AppClock,
) : ViewModel() {
    private val route = savedStateHandle.toRoute<SearchSectionDestination>()
    private val section = SearchSectionId.of(route.section)
    private val pageSize = if (section == SearchSectionId.MESSAGES) MESSAGES_PAGE else WHOLE_SECTION

    private val state = MutableStateFlow(SearchSectionUiState(title = route.title, today = clock.today()))
    val uiState: StateFlow<SearchSectionUiState> = state.asStateFlow()

    private var cursor: String? = null
    private var job: Job? = null
    private var userId: String? = null

    init {
        load(more = false)
    }

    fun retry() = load(more = state.value.items?.isNotEmpty() == true)

    fun loadMore() {
        if (state.value.canLoadMore && !state.value.isLoading) load(more = true)
    }

    fun onOpened(item: SearchItem) {
        viewModelScope.launch { history.record(userId, item) }
    }

    private fun load(more: Boolean) {
        if (job?.isActive == true) return
        job = viewModelScope.launch {
            userId = accounts.account.first()?.userId
            val signedIn = userId != null
            val reachability = searchReachability(signedIn)
            state.update { it.copy(isLoading = true, error = null, isSignedIn = signedIn) }
            if (section == null || !signedIn || BuildConfig.USE_MOCK_DATA) {
                val items = section?.let { catalogs.catalog().allItems(route.query, it, reachability) }.orEmpty()
                state.update { it.copy(items = items, isLoading = false, canLoadMore = false) }
                return@launch
            }
            try {
                val response: SearchResponse = remote.search(route.query, section, pageSize, cursor.takeIf { more })
                    .fittedToThisBuild(reachability)
                val page = response.sections.firstOrNull { it.id == section }
                val fresh = page?.items.orEmpty()
                cursor = page?.nextCursor.takeIf { section == SearchSectionId.MESSAGES }
                state.update { current ->
                    val known = if (more) current.items.orEmpty() else emptyList()
                    val ids = known.mapTo(HashSet()) { it.id }
                    current.copy(
                        items = known + fresh.filter { it.id !in ids },
                        isLoading = false,
                        canLoadMore = cursor != null,
                    )
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                val offline = failure is IOException && failure !is ApiException
                state.update {
                    it.copy(
                        isLoading = false,
                        items = it.items ?: emptyList(),
                        error = if (offline) R.string.search_section_error_offline else R.string.search_section_error,
                    )
                }
            }
        }
    }

    private companion object {
        const val MESSAGES_PAGE = 20
        const val WHOLE_SECTION = 50
    }
}

@Composable
fun SearchSectionRoute(
    onBack: () -> Unit,
    onOpenResult: (SearchTarget) -> Unit,
    onSignIn: () -> Unit,
    viewModel: SearchSectionViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    var locked by remember { mutableStateOf<String?>(null) }
    val listState = rememberLazyListState()
    ScrollToTopHandler(listState)

    LaunchedEffect(listState) {
        snapshotFlow { listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index to listState.layoutInfo.totalItemsCount }
            .collect { (last, total) -> if (last != null && total > 0 && last >= total - 3) viewModel.loadMore() }
    }

    DetailScaffold(title = state.title, onBack = onBack) { padding ->
        CenteredContent(modifier = Modifier.padding(padding)) {
            val items = state.items
            LazyColumn(
                state = listState,
                modifier = Modifier.collapsingAppBarScroll().fillMaxSize(),
                contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 24.dp),
            ) {
                if (items != null) {
                    itemsIndexed(items, key = { _, item -> item.id }) { index, item ->
                        Box(
                            Modifier
                                .animateItem()
                                .padding(bottom = if (index < items.lastIndex) BonchListDefaults.RowSpacing else 0.dp),
                        ) {
                            SearchResultRow(
                                item = item,
                                shape = BonchListDefaults.rowShape(index, items.size),
                                today = state.today,
                                onClick = {
                                    when (val target = searchTargetOf(item, state.isSignedIn)) {
                                        null -> Unit
                                        SearchTarget.NeedsAccount -> locked = item.title
                                        else -> {
                                            viewModel.onOpened(item)
                                            onOpenResult(target)
                                        }
                                    }
                                },
                            )
                        }
                    }
                    if (items.isEmpty() && !state.isLoading && state.error == null) {
                        item(key = "nothing") { NothingFound() }
                    }
                }
                if (state.isLoading) {
                    item(key = "loading") {
                        Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
                    }
                }
                state.error?.let { error ->
                    item(key = "error") {
                        Box(Modifier.fillMaxWidth().padding(top = 16.dp), contentAlignment = Alignment.Center) {
                            androidx.compose.foundation.layout.Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(
                                    stringResource(error),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                TextButton(onClick = viewModel::retry) { Text(stringResource(R.string.action_retry)) }
                            }
                        }
                    }
                }
            }
        }
    }

    locked?.let { title ->
        org.bonchhub.community.feature.menu.ui.components.LinkAccountSheet(
            title = stringResource(R.string.menu_link_sheet_title, title),
            onLink = {
                locked = null
                onSignIn()
            },
            onDismiss = { locked = null },
        )
    }
}

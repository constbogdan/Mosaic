package com.github.damontecres.wholphin.ui.watchlist

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.DropdownMenu
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.tv.material3.Button
import androidx.tv.material3.Text
import com.github.damontecres.wholphin.R
import com.github.damontecres.wholphin.data.filter.DiscoverFilter
import com.github.damontecres.wholphin.data.filter.DiscoverMovieGenreFilter
import com.github.damontecres.wholphin.data.filter.DiscoverSortAndDirection
import com.github.damontecres.wholphin.data.filter.DiscoverTvGenreFilter
import com.github.damontecres.wholphin.data.model.CatalogMediaType
import com.github.damontecres.wholphin.data.model.SeerrItemType
import com.github.damontecres.wholphin.data.model.WatchlistCategory
import com.github.damontecres.wholphin.data.model.WatchlistEntry
import com.github.damontecres.wholphin.data.model.WatchlistFilter
import com.github.damontecres.wholphin.data.model.WatchlistMembership
import com.github.damontecres.wholphin.data.model.WatchlistSort
import com.github.damontecres.wholphin.services.retainSelectedWatchlistGenreValues
import com.github.damontecres.wholphin.ui.AppColors
import com.github.damontecres.wholphin.ui.components.ExpandableFaButton
import com.github.damontecres.wholphin.ui.components.TextButton
import com.github.damontecres.wholphin.ui.components.TvDropdownMenuItem
import com.github.damontecres.wholphin.ui.components.ViewOptions
import com.github.damontecres.wholphin.ui.components.ViewOptionsDialog
import com.github.damontecres.wholphin.ui.discover.DiscoverGridHeader
import com.github.damontecres.wholphin.ui.discover.DiscoverPosterGrid
import com.github.damontecres.wholphin.ui.discover.LocalQuickMovieRequest
import com.github.damontecres.wholphin.ui.discover.rememberHiddenActionRow
import com.github.damontecres.wholphin.ui.nav.LocalActiveDrawerFocusRequester
import com.github.damontecres.wholphin.ui.showToast
import com.github.damontecres.wholphin.ui.tryRequestFocus
import com.github.damontecres.wholphin.util.DataLoadingState
import kotlinx.coroutines.CancellationException
import java.util.Locale

private fun WatchlistSort.title() =
    when (this) {
        WatchlistSort.ADDED_DESC -> R.string.watchlist_sort_added_desc
        WatchlistSort.ADDED_ASC -> R.string.watchlist_sort_added_asc
        WatchlistSort.TITLE_ASC -> R.string.watchlist_sort_title_asc
        WatchlistSort.TITLE_DESC -> R.string.watchlist_sort_title_desc
    }

private val watchlistV2PresentationOptions =
    watchlistPresentationOptions.dropLast(1) +
        ViewOptions.ViewOptionsDetailHeader + ViewOptions.ViewOptionsReset

/** Native-first destination using Discover's header and poster browser with the personal Watchlist source. */
@Composable
fun WatchlistV2Page(
    modifier: Modifier = Modifier,
    showLogos: Boolean = false,
    viewModel: WatchlistViewModel = hiltViewModel(),
) {
    val quickMovieRequest = LocalQuickMovieRequest.current
    val context = LocalContext.current
    val state by viewModel.state.collectAsState()
    val membership by viewModel.repository.state.collectAsState()
    val gridFocusRequester = remember(state.owner) { FocusRequester() }
    val randomFocusRequester = remember(state.owner) { FocusRequester() }
    val drawerFocusRequester = LocalActiveDrawerFocusRequester.current
    val isTop = viewModel.isWatchlistV2Top()
    val actionRow = rememberHiddenActionRow(state.owner, listOf(state.category, state.filters))
    val actionRowRequester = remember(state.owner) { FocusRequester() }
    actionRow.TransferWhenReady(actionRowRequester, isTop)
    var showViewOptions by remember(state.owner) { mutableStateOf(false) }
    var menu by remember(state.owner, state.category, state.filters) { mutableStateOf<WatchlistEntry?>(null) }

    // Random has an asynchronous lookup; Back while pending cancels it rather than popping V2.
    BackHandler(enabled = isTop && state.randomPending) { viewModel.cancelRandom() }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        if (viewModel.isWatchlistV2Top() && !viewModel.state.value.restoreRandomFocus) viewModel.refresh()
    }
    // Match native Library's clicked-Random return: restore the header action, not the saved card.
    LaunchedEffect(state.restoreRandomFocus, isTop, actionRow.visible) {
        if (state.restoreRandomFocus && isTop) {
            if (!actionRow.visible) {
                actionRow.showWithoutTransfer()
            } else {
                withFrameNanos { }
                if (randomFocusRequester.tryRequestFocus()) {
                    viewModel.consumeRandomReturnFocus()
                    viewModel.refresh()
                }
            }
        }
    }
    val focused = state.entries.getOrNull(state.focusedIndex)
    LaunchedEffect(isTop, state.v2ViewOptions.showBackdrop, focused?.gridId) {
        if (isTop) viewModel.updateBackdrop(focused.takeIf { state.v2ViewOptions.showBackdrop })
    }
    val browserState: DataLoadingState<List<WatchlistEntry?>> =
        when {
            state.entries.isNotEmpty() -> DataLoadingState.Success(state.entries)
            state.error != null -> DataLoadingState.Error(state.error)
            state.loading || state.owner == null -> DataLoadingState.Loading
            else -> DataLoadingState.Success(emptyList())
        }
    LaunchedEffect(state.owner, state.loading, state.entries.isEmpty(), state.error) {
        if (state.entries.isEmpty() && !state.loading && state.owner != null) actionRow.showWithoutTransfer()
        if (state.entries.isNotEmpty() && !state.restoreRandomFocus) actionRow.contentAvailable()
    }
    val genreMediaType =
        state.filters.mediaType ?: when (state.category) {
            WatchlistCategory.MOVIES -> CatalogMediaType.MOVIE
            WatchlistCategory.SHOWS -> CatalogMediaType.SERIES
            else -> null
        }

    val screenDescription = stringResource(R.string.watchlist_v2)
    Column(
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = modifier.fillMaxSize().testTag("watchlist-v2-browser").semantics { contentDescription = screenDescription },
    ) {
        DiscoverGridHeader(
            showHeader = actionRow.visible,
            actionRowFocusRequester = actionRowRequester,
            onActionRowReady = actionRow::targetReady,
            showTitle = false,
            title = screenDescription,
            sortAndDirection = DiscoverSortAndDirection(),
            onSortChange = {},
            sortOptions = emptyList(),
            currentFilter = DiscoverFilter(genreIds = state.filters.genreIds),
            filterOptions =
                if (state.owner ==
                    null
                ) {
                    emptyList()
                } else {
                    listOf(
                        if (genreMediaType ==
                            CatalogMediaType.SERIES
                        ) {
                            DiscoverTvGenreFilter
                        } else {
                            DiscoverMovieGenreFilter
                        },
                    )
                },
            onFilterChange = { viewModel.genres(it.genreIds) },
            getPossibleFilterValues = {
                try {
                    val available = viewModel.genreOptions(genreMediaType)
                    retainSelectedWatchlistGenreValues(
                        available,
                        state.filters.genreIds.orEmpty(),
                        { id -> context.getString(R.string.watchlist_genre_id, id) },
                        Locale.getDefault(),
                    )
                } catch (cancel: CancellationException) {
                    throw cancel
                } catch (_: Exception) {
                    showToast(context, context.getString(R.string.watchlist_genres_unavailable))
                    emptyList()
                }
            },
            onClickShowViewOptions = { showViewOptions = true },
            showViewOptionsButton = state.owner != null,
            leadingContent = {
                WatchlistCategory.entries.forEach { category ->
                    val description = stringResource(category.title())
                    ExpandableFaButton(
                        title = category.title(),
                        iconStringRes = category.icon(),
                        iconColor = if (state.category == category) AppColors.Discover.Blue else Color.Unspecified,
                        onClick = {
                            if (state.categoryContractKnown ||
                                category == WatchlistCategory.ALL
                            ) {
                                viewModel.category(category)
                            }
                        },
                        enabled = state.owner != null,
                        modifier =
                            Modifier.semantics {
                                selected = state.category == category
                                contentDescription = description
                            },
                    )
                }
            },
            trailingContent = {
                WatchlistFilterButton(true, state.filters.owned, state.owner != null, viewModel::owned)
                WatchlistFilterButton(false, state.filters.watched, state.owner != null, viewModel::watched)
                WatchlistSortButton(state.filters.sort, state.owner != null, viewModel::sort)
                val randomDescription = stringResource(R.string.sort_by_random)
                ExpandableFaButton(
                    title = R.string.sort_by_random,
                    iconStringRes = R.string.fa_dice,
                    onClick = viewModel::random,
                    enabled = state.owner != null && state.totalResults > 0 && !state.randomPending,
                    modifier = Modifier.focusRequester(randomFocusRequester).semantics { contentDescription = randomDescription },
                )
            },
            modifier = Modifier.fillMaxWidth().then(actionRow.modifier(gridFocusRequester, state.entries.isNotEmpty())),
        )
        if (state.entries.isNotEmpty() && state.error != null) {
            Text(state.error.orEmpty())
            Button(onClick = viewModel::retry) { Text(stringResource(R.string.retry)) }
        }
        val entries = state.entries
        key(state.owner, state.category, state.filters, state.gridEpoch, state.v2ViewOptions.columns) {
            DiscoverPosterGrid(
                state = browserState,
                itemForCard = { it.item },
                onClickItem = { _, entry -> viewModel.open(entry) },
                onLongClickItem = { _, entry ->
                    if (entry.item.type == SeerrItemType.MOVIE) {
                        quickMovieRequest.open(
                            entry.item,
                            onUnavailable = { menu = entry },
                            onOpenDetails = { viewModel.open(entry) },
                        )
                    } else {
                        menu = entry
                    }
                },
                positionCallback = { columns, index -> viewModel.position(index, columns) },
                gridFocusRequester = gridFocusRequester,
                initialPosition = state.focusedIndex,
                totalItems = state.totalResults,
                positionOffset = (state.firstPage - 1) * WATCHLIST_PAGE_SIZE,
                itemKey = { entries[it].gridId },
                focusAnchorKey = state.focusedKey?.let { "${it.mediaType}:${it.tmdbId}" },
                onFirstRowUp = actionRow::reveal,
                absoluteFirstRowOnly = true,
                onGridFocusChanged = actionRow::gridFocusChanged,
                requestInitialFocus = !actionRow.visible && !showViewOptions && !state.restoreRandomFocus,
                onViewportRowsChanged = viewModel::viewportRows,
                onBackToFirstResult = viewModel::backToFirst,
                useBackDispatcherFallback = isTop,
                leftmostItemFocusRequester = drawerFocusRequester,
                savedToWatchlist = { membership.membership[it.key] == WatchlistMembership.MEMBER },
                useFallbackText = true,
                onRetry = if (state.owner != null) viewModel::retry else null,
                onRefreshEmpty = { viewModel.refresh(force = true) },
                emptyMessage = stringResource(R.string.watchlist_empty),
                columns = state.v2ViewOptions.columns,
                spacing = state.v2ViewOptions.spacing.dp,
                showTitles = state.v2ViewOptions.showTitles,
                showDetails = state.v2ViewOptions.showDetails,
                showLogos = showLogos,
                modifier = Modifier.weight(1f),
            )
        }
    }
    if (showViewOptions) {
        ViewOptionsDialog(
            viewOptions = state.v2ViewOptions,
            defaultViewOptions = ViewOptions(),
            optionsOverride = watchlistV2PresentationOptions,
            onViewOptionsChange = viewModel::saveV2ViewOptions,
            onDismissRequest = { showViewOptions = false },
        )
    }
    menu?.let { entry ->
        WatchlistMembershipDialog(entry, membership, onDismiss = { menu = null }, onChange = viewModel::changeMembership)
    }
}

@Composable
private fun WatchlistFilterButton(
    owned: Boolean,
    selection: WatchlistFilter,
    enabled: Boolean,
    onChange: (WatchlistFilter) -> Unit,
) {
    val titles =
        if (owned) {
            listOf(R.string.watchlist_owned_all, R.string.watchlist_owned_yes, R.string.watchlist_owned_no)
        } else {
            listOf(R.string.watchlist_watched_all, R.string.watchlist_watched_yes, R.string.watchlist_watched_no)
        }
    val title = titles[selection.ordinal]
    val description = stringResource(title)
    ExpandableFaButton(
        title = title,
        iconStringRes = if (owned) R.string.fa_film else R.string.fa_check,
        iconColor = watchlistFilterIconColor(selection),
        onClick = { onChange(WatchlistFilter.entries[(selection.ordinal + 1) % WatchlistFilter.entries.size]) },
        enabled = enabled,
        modifier = Modifier.semantics { contentDescription = description },
    )
}

@Composable
private fun WatchlistSortButton(
    current: WatchlistSort,
    enabled: Boolean,
    onChange: (WatchlistSort) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    TextButton(onClick = { expanded = true }, enabled = enabled) {
        Text(stringResource(current.title()))
    }
    DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
        WatchlistSort.entries.forEach { sort ->
            TvDropdownMenuItem(
                text = { Text(stringResource(sort.title())) },
                onClick = {
                    expanded = false
                    onChange(sort)
                },
            )
        }
    }
}

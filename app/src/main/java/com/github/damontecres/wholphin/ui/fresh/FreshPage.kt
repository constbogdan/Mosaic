package com.github.damontecres.wholphin.ui.fresh

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.tv.material3.Button
import androidx.tv.material3.Text
import com.github.damontecres.wholphin.R
import com.github.damontecres.wholphin.api.seerr.model.FreshStatus
import com.github.damontecres.wholphin.data.filter.DiscoverSortAndDirection
import com.github.damontecres.wholphin.data.model.SeerrItemType
import com.github.damontecres.wholphin.preferences.AppPreference
import com.github.damontecres.wholphin.services.FreshCategory
import com.github.damontecres.wholphin.services.FreshSort
import com.github.damontecres.wholphin.ui.AppColors
import com.github.damontecres.wholphin.ui.components.ExpandableFaButton
import com.github.damontecres.wholphin.ui.components.LoadingPage
import com.github.damontecres.wholphin.ui.components.ViewOptions
import com.github.damontecres.wholphin.ui.components.ViewOptionsDialog
import com.github.damontecres.wholphin.ui.components.rememberCustomPageDetailsReturnEpoch
import com.github.damontecres.wholphin.ui.components.rememberCustomPageFocusOwner
import com.github.damontecres.wholphin.ui.discover.DiscoverGridHeader
import com.github.damontecres.wholphin.ui.discover.DiscoverPosterGrid
import com.github.damontecres.wholphin.ui.discover.LocalQuickMovieRequest
import com.github.damontecres.wholphin.ui.discover.rememberHiddenActionRow
import com.github.damontecres.wholphin.ui.nav.LocalActiveDrawerFocusRequester
import com.github.damontecres.wholphin.ui.tryRequestFocus
import com.github.damontecres.wholphin.util.DataLoadingState

private val freshPresentationOptions =
    listOf<AppPreference<ViewOptions, out Any?>>(
        ViewOptions.ViewOptionsColumns,
        ViewOptions.ViewOptionsSpacing,
        ViewOptions.ViewOptionsShowTitles,
        ViewOptions.ViewOptionsBackdrop,
        ViewOptions.ViewOptionsDetailHeader,
        ViewOptions.ViewOptionsReset,
    )

private fun FreshCategory.icon() =
    when (this) {
        FreshCategory.ALL -> R.string.fa_list_ul
        FreshCategory.MOVIES -> R.string.fa_film
        FreshCategory.SHOWS -> R.string.fa_tv
        FreshCategory.ANIMATION -> R.string.fa_images
        FreshCategory.DOCUMENTARY -> R.string.fa_file_video
    }

private fun FreshCategory.title() =
    when (this) {
        FreshCategory.ALL -> R.string.fresh_all
        FreshCategory.MOVIES -> R.string.fresh_movies
        FreshCategory.SHOWS -> R.string.fresh_shows
        FreshCategory.ANIMATION -> R.string.fresh_animation
        FreshCategory.DOCUMENTARY -> R.string.fresh_documentary
    }

@Composable
internal fun FreshPage(
    modifier: Modifier = Modifier,
    viewModel: FreshViewModel = hiltViewModel(),
) {
    val state = viewModel.state.collectAsState().value
    val quickMovieRequest = LocalQuickMovieRequest.current
    val isTop = viewModel.isFreshTop()
    val actionRow = rememberHiddenActionRow(state.owner, listOf(state.category, state.sort))
    val actionRowRequester = remember(state.owner) { FocusRequester() }
    actionRow.TransferWhenReady(actionRowRequester, isTop)
    var requestCategoryFocus by remember(state.owner) { mutableStateOf(false) }
    var showViewOptions by remember(state.owner) { mutableStateOf(false) }
    var restoreViewOptionsFocus by remember(state.owner) { mutableStateOf(false) }
    val categoryFocusRequesters = remember(state.owner) { FreshCategory.entries.associateWith { FocusRequester() } }
    val gridFocusRequester = remember(state.owner, state.category, state.sort) { FocusRequester() }
    val viewOptionsFocusRequester = remember(state.owner) { FocusRequester() }
    val retryFocusRequester = remember(state.owner) { FocusRequester() }
    val restoreFocusEpoch =
        rememberCustomPageDetailsReturnEpoch(
            isTop = isTop,
            focusAnchorKey = state.focusedKey,
            ribbonHasFocus = actionRow.hasFocus,
            scopeKey = listOf(state.owner, state.category, state.sort),
        )
    val drawerFocusRequester = LocalActiveDrawerFocusRequester.current
    var gridReady by remember(
        state.owner,
        state.category,
        state.sort,
        state.gridEpoch,
        state.viewOptions.columns,
    ) {
        mutableStateOf(false)
    }
    val pageFocusModifier =
        rememberCustomPageFocusOwner(
            isTop = isTop,
            contentReady = gridReady && state.entries.isNotEmpty(),
            mayFocusGrid = !actionRow.visible && !showViewOptions,
            gridFocusRequester = gridFocusRequester,
            ribbonVisible = actionRow.visible && !showViewOptions,
            ribbonFocusRequester = categoryFocusRequesters[state.category],
        )
    val focused = state.entries.getOrNull(state.focusedIndex)
    LaunchedEffect(isTop, state.viewOptions.showBackdrop, focused?.key, focused?.item?.backDropUrl) {
        if (isTop) viewModel.updateBackdrop(focused.takeIf { state.viewOptions.showBackdrop })
    }
    LaunchedEffect(state.owner, state.loading, state.entries.isEmpty(), state.error) {
        if (state.entries.isEmpty() && !state.loading && (state.owner != null || state.error != null)) {
            actionRow.showWithoutTransfer()
            if (state.error != null && state.owner != null && !actionRow.hasFocus) {
                withFrameNanos { }
                retryFocusRequester.tryRequestFocus()
            } else if (state.error == null && !actionRow.hasFocus) {
                requestCategoryFocus = true
            }
        }
    }
    LaunchedEffect(actionRow.visible, requestCategoryFocus, state.category) {
        if (actionRow.visible && requestCategoryFocus) {
            withFrameNanos { }
            if (categoryFocusRequesters[state.category]?.tryRequestFocus() == true) requestCategoryFocus = false
        }
    }
    LaunchedEffect(restoreViewOptionsFocus, showViewOptions) {
        if (restoreViewOptionsFocus && !showViewOptions) {
            withFrameNanos { }
            if (viewOptionsFocusRequester.tryRequestFocus()) restoreViewOptionsFocus = false
        }
    }
    val screenDescription = stringResource(R.string.fresh)
    Column(modifier.fillMaxSize().then(pageFocusModifier).semantics { contentDescription = screenDescription }) {
        DiscoverGridHeader(
            showHeader = actionRow.visible,
            actionRowFocusRequester = actionRowRequester,
            onActionRowReady = actionRow::targetReady,
            showTitle = false,
            title = screenDescription,
            sortAndDirection = DiscoverSortAndDirection(),
            onSortChange = {},
            sortOptions = emptyList(),
            getPossibleFilterValues = { emptyList() },
            onClickShowViewOptions = { showViewOptions = true },
            modifier =
                Modifier.fillMaxWidth().then(actionRow.modifier(gridFocusRequester, state.entries.isNotEmpty())),
            leadingContent = {
                FreshCategory.entries.forEach { category ->
                    val description = stringResource(category.title())
                    ExpandableFaButton(
                        title = category.title(),
                        iconStringRes = category.icon(),
                        iconColor = if (state.category == category) AppColors.Discover.Blue else Color.Unspecified,
                        onClick = { viewModel.category(category) },
                        enabled = state.owner != null,
                        modifier =
                            Modifier
                                .focusRequester(categoryFocusRequesters.getValue(category))
                                .semantics {
                                    selected = state.category == category
                                    contentDescription = description
                                },
                    )
                }
            },
            trailingContent = {
                val optionsDescription = stringResource(R.string.view_options)
                ExpandableFaButton(
                    title = R.string.view_options,
                    iconStringRes = R.string.fa_sliders,
                    onClick = { showViewOptions = true },
                    enabled = state.owner != null,
                    modifier = Modifier.focusRequester(viewOptionsFocusRequester).semantics { contentDescription = optionsDescription },
                )
                val sortTitle =
                    when (state.sort) {
                        FreshSort.FRESHEST -> R.string.fresh_sort_freshest
                        FreshSort.OLDEST -> R.string.fresh_sort_oldest
                        FreshSort.RATING -> R.string.fresh_sort_rating
                        FreshSort.VOTES -> R.string.fresh_sort_votes
                    }
                val sortDescription = stringResource(sortTitle)
                ExpandableFaButton(
                    title = sortTitle,
                    iconStringRes = R.string.fa_clock,
                    onClick = { viewModel.sort(FreshSort.entries[(state.sort.ordinal + 1) % FreshSort.entries.size]) },
                    enabled = state.owner != null,
                    modifier = Modifier.semantics { contentDescription = sortDescription },
                )
            },
        )
        state.error?.let { error ->
            Text(error, Modifier.padding(16.dp))
            Button(
                onClick = viewModel::retry,
                enabled = state.owner != null && !state.loading,
                modifier = Modifier.focusRequester(retryFocusRequester),
            ) { Text(stringResource(R.string.retry)) }
        }
        if (state.loading && state.entries.isEmpty()) {
            LoadingPage(Modifier.fillMaxSize(), focusEnabled = false)
        } else if (state.entries.isEmpty()) {
            val message =
                when {
                    state.owner == null -> R.string.fresh_connection_required

                    state.status == FreshStatus.Status.DISABLED -> R.string.fresh_disabled

                    state.status == FreshStatus.Status.PREPARING ||
                        state.status == FreshStatus.Status.REFRESHING -> R.string.fresh_preparing

                    state.status == FreshStatus.Status.UNAVAILABLE -> R.string.fresh_unavailable

                    else -> R.string.fresh_empty
                }
            Text(stringResource(message), Modifier.padding(16.dp))
        } else {
            key(state.owner, state.category, state.sort, state.gridEpoch, state.viewOptions.columns) {
                DiscoverPosterGrid(
                    state = DataLoadingState.Success(state.entries),
                    itemForCard = { it.item },
                    totalItems = state.totalResults,
                    focusAnchorKey = state.focusedKey,
                    focusRequestEpoch = restoreFocusEpoch,
                    onGridFocusChanged = actionRow::gridFocusChanged,
                    onViewportRowsChanged = viewModel::viewportRows,
                    onFirstRowUp = actionRow::reveal,
                    absoluteFirstRowOnly = true,
                    useBackDispatcherFallback = isTop,
                    itemKey = { state.entries[it].key },
                    onClickItem = { _, entry -> viewModel.open(entry) },
                    onLongClickItem = { _, entry ->
                        if (entry.item.type == SeerrItemType.MOVIE) {
                            quickMovieRequest.open(entry.item, onOpenDetails = { viewModel.open(entry) })
                        }
                    },
                    gridFocusRequester = gridFocusRequester,
                    leftmostItemFocusRequester = drawerFocusRequester,
                    onFocusTargetReady = { gridReady = true },
                    requestInitialFocus = false,
                    initialPosition = state.focusedIndex,
                    positionCallback = freshGridPositionCallback(viewModel::position),
                    columns = state.viewOptions.columns,
                    spacing = state.viewOptions.spacing.dp,
                    showTitles = state.viewOptions.showTitles,
                    showDetails = state.viewOptions.showDetails,
                    useFallbackText = true,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
    if (showViewOptions) {
        ViewOptionsDialog(
            viewOptions = state.viewOptions,
            defaultViewOptions = ViewOptions(),
            optionsOverride = freshPresentationOptions,
            onViewOptionsChange = viewModel::saveViewOptions,
            onDismissRequest = {
                showViewOptions = false
                restoreViewOptionsFocus = true
            },
        )
    }
}

/** CardGrid reports (columns, index); FreshViewModel records (index, columns). */
internal fun freshGridPositionCallback(position: (index: Int, columns: Int) -> Unit): (columns: Int, index: Int) -> Unit =
    { columns, index -> position(index, columns) }

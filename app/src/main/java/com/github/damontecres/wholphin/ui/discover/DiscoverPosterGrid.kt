package com.github.damontecres.wholphin.ui.discover

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Button
import androidx.tv.material3.Text
import com.github.damontecres.wholphin.R
import com.github.damontecres.wholphin.data.model.DiscoverItem
import com.github.damontecres.wholphin.data.model.QuickDetailsData
import com.github.damontecres.wholphin.ui.cards.DiscoverItemCard
import com.github.damontecres.wholphin.ui.components.ErrorMessage
import com.github.damontecres.wholphin.ui.components.HeaderUtils
import com.github.damontecres.wholphin.ui.components.LoadingPage
import com.github.damontecres.wholphin.ui.detail.CardGrid
import com.github.damontecres.wholphin.ui.detail.CardGridItem
import com.github.damontecres.wholphin.ui.main.HomePageHeader
import com.github.damontecres.wholphin.ui.tryRequestFocus
import com.github.damontecres.wholphin.ui.util.ScrollToTopBringIntoViewSpec
import com.github.damontecres.wholphin.util.DataLoadingState

/** Discover's poster browser, reusable with a source that supplies typed card keys. */
@Composable
fun <T : CardGridItem> DiscoverPosterGrid(
    state: DataLoadingState<List<T?>>,
    itemForCard: (T) -> DiscoverItem,
    onClickItem: (Int, T) -> Unit,
    onLongClickItem: (Int, T) -> Unit,
    positionCallback: (columns: Int, position: Int) -> Unit,
    gridFocusRequester: FocusRequester,
    modifier: Modifier = Modifier,
    initialPosition: Int = 0,
    totalItems: Int? = null,
    positionOffset: Int = 0,
    itemKey: ((Int) -> Any)? = null,
    focusAnchorKey: Any? = null,
    onViewportRowsChanged: ((columns: Int, rows: Int) -> Unit)? = null,
    onBackToFirstResult: (() -> Unit)? = null,
    useBackDispatcherFallback: Boolean = false,
    leftmostItemFocusRequester: FocusRequester? = null,
    savedToWatchlist: (T) -> Boolean = { false },
    useFallbackText: Boolean = false,
    onRetry: (() -> Unit)? = null,
    onRefreshEmpty: (() -> Unit)? = null,
    emptyMessage: String? = null,
    emptyRefreshLabel: Int = R.string.leaving_soon_refresh,
    columns: Int = 6,
    spacing: Dp = 16.dp,
    showTitles: Boolean = true,
    showDetails: Boolean = false,
    showLogos: Boolean = false,
    focusRequestEpoch: Long = 0,
    onGridFocusChanged: ((Boolean) -> Unit)? = null,
    onFirstRowUp: (() -> Boolean)? = null,
    absoluteFirstRowOnly: Boolean = false,
    onFocusTargetReady: (() -> Unit)? = null,
    requestInitialFocus: Boolean = true,
) {
    when (state) {
        DataLoadingState.Pending, DataLoadingState.Loading -> {
            LoadingPage(Modifier, focusEnabled = requestInitialFocus)
        }

        is DataLoadingState.Error -> {
            ErrorMessage(state, Modifier)
            if (onRetry != null) {
                val retryFocusRequester = remember { FocusRequester() }
                LaunchedEffect(retryFocusRequester, requestInitialFocus) {
                    if (requestInitialFocus) retryFocusRequester.tryRequestFocus()
                }
                Button(onClick = onRetry, modifier = Modifier.focusRequester(retryFocusRequester)) {
                    Text(stringResource(R.string.retry))
                }
            }
        }

        is DataLoadingState.Success -> {
            if (state.data.isEmpty() && onRefreshEmpty != null) {
                val refreshFocusRequester = remember { FocusRequester() }
                LaunchedEffect(refreshFocusRequester, requestInitialFocus) {
                    if (requestInitialFocus) refreshFocusRequester.tryRequestFocus()
                }
                Text(emptyMessage ?: stringResource(R.string.no_results))
                Button(onClick = onRefreshEmpty, modifier = Modifier.focusRequester(refreshFocusRequester)) {
                    Text(stringResource(emptyRefreshLabel))
                }
            } else {
                // The existing Discover browser requests its first card once after content composes.
                DiscoverPosterCards(
                    pager = state.data,
                    itemForCard = itemForCard,
                    onClickItem = onClickItem,
                    onLongClickItem = onLongClickItem,
                    positionCallback = positionCallback,
                    gridFocusRequester = gridFocusRequester,
                    modifier = modifier,
                    initialPosition = initialPosition,
                    totalItems = totalItems ?: state.data.size,
                    positionOffset = positionOffset,
                    itemKey = itemKey,
                    focusAnchorKey = focusAnchorKey,
                    onViewportRowsChanged = onViewportRowsChanged,
                    onBackToFirstResult = onBackToFirstResult,
                    useBackDispatcherFallback = useBackDispatcherFallback,
                    leftmostItemFocusRequester = leftmostItemFocusRequester,
                    savedToWatchlist = savedToWatchlist,
                    useFallbackText = useFallbackText,
                    columns = columns,
                    spacing = spacing,
                    showTitles = showTitles,
                    showDetails = showDetails,
                    showLogos = showLogos,
                    focusRequestEpoch = focusRequestEpoch,
                    onGridFocusChanged = onGridFocusChanged,
                    onFirstRowUp = onFirstRowUp,
                    absoluteFirstRowOnly = absoluteFirstRowOnly,
                    onFocusTargetReady = onFocusTargetReady,
                    requestInitialFocus = requestInitialFocus,
                )
            }
        }
    }
}

@Composable
@OptIn(ExperimentalFoundationApi::class)
private fun <T : CardGridItem> DiscoverPosterCards(
    pager: List<T?>,
    itemForCard: (T) -> DiscoverItem,
    onClickItem: (Int, T) -> Unit,
    onLongClickItem: (Int, T) -> Unit,
    positionCallback: (Int, Int) -> Unit,
    gridFocusRequester: FocusRequester,
    modifier: Modifier,
    initialPosition: Int,
    totalItems: Int,
    positionOffset: Int,
    itemKey: ((Int) -> Any)?,
    focusAnchorKey: Any?,
    onViewportRowsChanged: ((Int, Int) -> Unit)?,
    onBackToFirstResult: (() -> Unit)?,
    useBackDispatcherFallback: Boolean,
    leftmostItemFocusRequester: FocusRequester?,
    savedToWatchlist: (T) -> Boolean,
    useFallbackText: Boolean,
    columns: Int,
    spacing: Dp,
    showTitles: Boolean,
    showDetails: Boolean,
    showLogos: Boolean,
    focusRequestEpoch: Long,
    onGridFocusChanged: ((Boolean) -> Unit)?,
    onFirstRowUp: (() -> Boolean)?,
    absoluteFirstRowOnly: Boolean,
    onFocusTargetReady: (() -> Unit)?,
    requestInitialFocus: Boolean,
) {
    LaunchedEffect(gridFocusRequester, requestInitialFocus) {
        if (requestInitialFocus) gridFocusRequester.tryRequestFocus()
    }
    // Paging replaces the list while focus can stay on the same card. Keep the
    // selected index across those replacements; the parent remounts this grid
    // when the browsing identity (category/filter) actually changes.
    var focusedIndex by remember { mutableIntStateOf(initialPosition) }
    val selected = pager.getOrNull(focusedIndex)?.let(itemForCard)
    val defaultBringIntoViewSpec = LocalBringIntoViewSpec.current
    val density = LocalDensity.current
    val bringIntoViewSpec =
        remember(showDetails, spacing, density) {
            if (showDetails) ScrollToTopBringIntoViewSpec(with(density) { spacing.toPx() }) else defaultBringIntoViewSpec
        }
    Column(modifier = modifier) {
        if (showDetails) {
            HomePageHeader(
                title = selected?.title,
                subtitle = selected?.subtitle,
                overview = selected?.overview,
                overviewTwoLines = false,
                quickDetails = selected?.releaseDate?.year?.let { QuickDetailsData(AnnotatedString(it.toString())) },
                timeRemaining = null,
                endsAt = null,
                showLogo = showLogos,
                logoImageUrl = selected?.logoUrl,
                modifier = Modifier.fillMaxWidth().height(200.dp).padding(HeaderUtils.padding),
            )
        }
        CardGrid(
            pager = pager,
            onClickItem = onClickItem,
            onLongClickItem = onLongClickItem,
            onClickPlay = { _, _ -> },
            letterPosition = { 0 },
            gridFocusRequester = gridFocusRequester,
            showJumpButtons = false,
            showLetterButtons = false,
            initialPosition = initialPosition,
            totalItems = totalItems,
            positionOffset = positionOffset,
            alignWindowToAbsoluteRows = positionOffset > 0,
            itemKey = itemKey,
            focusAnchorKey = focusAnchorKey,
            focusRequestEpoch = focusRequestEpoch,
            onGridFocusChanged = onGridFocusChanged,
            onFirstRowUp =
                onFirstRowUp?.let { callback ->
                    { if (!absoluteFirstRowOnly || isAbsoluteFirstRow(positionOffset, focusedIndex, columns)) callback() else false }
                },
            onFocusTargetReady = onFocusTargetReady,
            onViewportRowsChanged = onViewportRowsChanged,
            onBackToFirstResult = onBackToFirstResult,
            useBackDispatcherFallback = useBackDispatcherFallback,
            leftmostItemFocusRequester = leftmostItemFocusRequester,
            columns = columns,
            spacing = spacing,
            positionCallback = { columns, index ->
                focusedIndex = index
                positionCallback(columns, index)
            },
            bringIntoViewSpec = bringIntoViewSpec,
            modifier = Modifier.weight(1f),
            cardContent = { (entry, _, onClick, onLongClick, _, cardModifier) ->
                DiscoverItemCard(
                    item = entry?.let(itemForCard),
                    onClick = onClick,
                    onLongClick = onLongClick,
                    modifier = cardModifier,
                    width = Dp.Unspecified,
                    useFallbackText = useFallbackText,
                    savedToWatchlist = entry?.let(savedToWatchlist) == true,
                    showTitles = showTitles,
                )
            },
        )
    }
}

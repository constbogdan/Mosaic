package com.github.damontecres.wholphin.ui.detail

import android.view.KeyEvent
import androidx.activity.compose.BackHandler
import androidx.annotation.StringRes
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.gestures.BringIntoViewSpec
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.layout.LazyLayoutCacheWindow
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onLayoutRectChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Button
import androidx.tv.material3.ButtonDefaults
import androidx.tv.material3.LocalContentColor
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import com.github.damontecres.wholphin.R
import com.github.damontecres.wholphin.ui.AppColors
import com.github.damontecres.wholphin.ui.FontAwesome
import com.github.damontecres.wholphin.ui.ifElse
import com.github.damontecres.wholphin.ui.playback.isBackwardButton
import com.github.damontecres.wholphin.ui.playback.isForwardButton
import com.github.damontecres.wholphin.ui.playback.isPlayKeyUp
import com.github.damontecres.wholphin.ui.tryRequestFocus
import com.github.damontecres.wholphin.util.ExceptionHandler
import com.github.damontecres.wholphin.util.WholphinDispatchers
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import timber.log.Timber
import kotlin.math.ceil

private const val DEBUG = false

interface CardGridItem {
    val gridId: String
    val playable: Boolean
    val sortName: String
}

internal fun gridLeadingSlots(
    positionOffset: Int,
    columns: Int,
): Int {
    require(positionOffset >= 0 && columns > 0)
    return positionOffset % columns
}

data class GridItemDetails<T : CardGridItem>(
    val item: T?,
    val index: Int,
    val onClick: () -> Unit,
    val onLongClick: () -> Unit,
    val widthPx: Int,
    val mod: Modifier,
)

/**
 * Shows a vertical grid of [CardGridItem]s
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun <T : CardGridItem> CardGrid(
    pager: List<T?>,
    onClickItem: (Int, T) -> Unit,
    onLongClickItem: (Int, T) -> Unit,
    onClickPlay: (Int, T) -> Unit,
    letterPosition: suspend (Char) -> Int,
    gridFocusRequester: FocusRequester,
    showJumpButtons: Boolean,
    showLetterButtons: Boolean,
    modifier: Modifier = Modifier,
    initialPosition: Int = 0,
    positionCallback: ((columns: Int, position: Int) -> Unit)? = null,
    cardContent: @Composable (GridItemDetails<T>) -> Unit,
    columns: Int = 6,
    spacing: Dp = 16.dp,
    bringIntoViewSpec: BringIntoViewSpec = LocalBringIntoViewSpec.current,
    itemKey: ((Int) -> Any)? = null,
    totalItems: Int = pager.size,
    positionOffset: Int = 0,
    // Keep a paged window in its absolute visual columns. GridCells.Fixed(columns)
    // makes this configured value the actual number of columns, independent of page size.
    alignWindowToAbsoluteRows: Boolean = false,
    focusAnchorKey: Any? = null,
    focusRequestEpoch: Long = 0,
    onGridFocusChanged: ((Boolean) -> Unit)? = null,
    onViewportRowsChanged: ((columns: Int, rows: Int) -> Unit)? = null,
    onFirstRowUp: (() -> Boolean)? = null,
    backToTopOnBack: Boolean = true,
    // A bounded page window can start after the first result. Let its owner load page one.
    onBackToFirstResult: (() -> Unit)? = null,
    // Some Android TV Back events reach the activity dispatcher before the focused grid's key handler.
    useBackDispatcherFallback: Boolean = false,
    backToTopRequestEpoch: Long = 0,
    footerContent: (@Composable () -> Unit)? = null,
    footerFocusRequester: FocusRequester? = null,
    autoScrollToFooterOnRequester: Boolean = true,
    footerFocusRequestEpoch: Long = 0,
    useFooterAsFocusRestorer: Boolean = true,
    prepareFooterFocus: (suspend () -> Unit)? = null,
    leftmostItemFocusRequester: FocusRequester? = null,
    onFocusTargetReady: (() -> Unit)? = null,
) {
    val leadingEmptySlots = if (alignWindowToAbsoluteRows) gridLeadingSlots(positionOffset, columns) else 0
    val startPosition =
        remember(initialPosition, pager.size) {
            initialPosition.coerceIn(0, (pager.size - 1).coerceAtLeast(0))
        }

    var focusedIndex by rememberSaveable { mutableIntStateOf(startPosition) }
    val currentFocusedIndex by rememberUpdatedState(focusedIndex)
    val gridState =
        rememberLazyGridState(
            cacheWindow = LazyLayoutCacheWindow(aheadFraction = 2f, behindFraction = 0.5f),
            initialFirstVisibleItemIndex = focusedIndex + leadingEmptySlots,
        )
    val currentViewportCallback by rememberUpdatedState(onViewportRowsChanged)
    if (onViewportRowsChanged != null) {
        LaunchedEffect(gridState, columns, leadingEmptySlots) {
            snapshotFlow {
                val layout = gridState.layoutInfo
                val rowHeight =
                    layout.visibleItemsInfo
                        .firstOrNull { it.index >= leadingEmptySlots }
                        ?.size
                        ?.height ?: 0
                if (rowHeight > 0 && layout.viewportSize.height > 0) {
                    ceil(layout.viewportSize.height.toDouble() / rowHeight).toInt().coerceIn(1, 20)
                } else {
                    0
                }
            }.distinctUntilChanged().collect { rows ->
                if (rows > 0) currentViewportCallback?.invoke(columns, rows)
            }
        }
    }
    LaunchedEffect(footerFocusRequester, pager.size, footerContent != null, autoScrollToFooterOnRequester) {
        if (autoScrollToFooterOnRequester && footerFocusRequester != null && footerContent != null) {
            gridState.scrollToItem(pager.size + leadingEmptySlots)
        }
    }
    LaunchedEffect(footerFocusRequestEpoch) {
        if (footerFocusRequestEpoch > 0 && footerFocusRequester != null && footerContent != null) {
            val footerIndex = pager.size + leadingEmptySlots
            if (gridState.layoutInfo.visibleItemsInfo.none { it.index == footerIndex }) {
                // Keep part of the preceding movie row in view when the viewport permits it.
                gridState.scrollToItem(footerIndex, -(gridState.layoutInfo.viewportEndOffset / 2))
            }
            withFrameNanos { }
            prepareFooterFocus?.invoke()
            withFrameNanos { }
            footerFocusRequester.tryRequestFocus()
        }
    }
    val scope = rememberCoroutineScope()
    val firstFocus = remember { FocusRequester() }
    val zeroFocus = remember { FocusRequester() }
    val anchoredIndex =
        focusAnchorKey?.let { anchor ->
            pager.indices.firstOrNull { index -> pager[index] != null && itemKey?.invoke(index) == anchor }
        }
    LaunchedEffect(anchoredIndex) {
        if (anchoredIndex != null) focusedIndex = anchoredIndex
    }
    LaunchedEffect(focusRequestEpoch) {
        if (focusRequestEpoch > 0 && anchoredIndex != null) {
            focusedIndex = anchoredIndex
            // A restored grid can already have the card in view. Scrolling it to the
            // first visible row here loses the position the user left behind.
            withFrameNanos { }
            val targetIndex = anchoredIndex + leadingEmptySlots
            if (gridState.layoutInfo.visibleItemsInfo.none { it.index == targetIndex }) {
                gridState.scrollToItem(targetIndex)
            }
            withFrameNanos { }
            gridFocusRequester.tryRequestFocus()
        }
    }
    var previouslyFocusedIndex by rememberSaveable { mutableIntStateOf(0) }

    var alphabetFocus by remember { mutableStateOf(false) }
    val focusOn =
        remember {
            { index: Int ->
                if (DEBUG) Timber.v("focusOn: focusedIndex=$currentFocusedIndex, index=$index")
                if (index != currentFocusedIndex) {
                    previouslyFocusedIndex = currentFocusedIndex
                }
                focusedIndex = index
            }
        }

    // Wait for a recomposition to focus
    val alphabetFocusRequester = remember { FocusRequester() }
    LaunchedEffect(alphabetFocus) {
        if (alphabetFocus) {
            alphabetFocusRequester.tryRequestFocus()
        }
        alphabetFocus = false
    }

    val useBackToJump = backToTopOnBack // uiConfig.preferences.interfacePreferences.scrollTopOnBack
    var gridHasFocus by remember { mutableStateOf(false) }
    var actualFocusedIndex by remember { mutableIntStateOf(-1) }
    val currentActualFocusedIndex by rememberUpdatedState(actualFocusedIndex)
    val showFooter = true // uiConfig.preferences.interfacePreferences.showPositionFooter
    val useJumpRemoteButtons = true // uiConfig.preferences.interfacePreferences.pageWithRemoteButtons
    val jump2 =
        remember(pager.size, columns) {
            if (pager.size >= 25_000) {
                columns * 2000
            } else if (pager.size >= 7_000) {
                columns * 200
            } else if (pager.size >= 2_000) {
                columns * 50
            } else {
                columns * 20
            }
        }
    val jump1 =
        remember(pager.size, columns) {
            if (pager.size >= 25_000) {
                columns * 500
            } else if (pager.size >= 7_000) {
                columns * 50
            } else if (pager.size >= 2_000) {
                columns * 15
            } else {
                columns * 6
            }
        }

    val jump =
        remember(pager.size, leadingEmptySlots) {
            { jump: Int ->
                scope.launch(ExceptionHandler()) {
                    val newPosition =
                        (gridState.firstVisibleItemIndex - leadingEmptySlots + jump).coerceIn(0..<pager.size)
                    if (DEBUG) Timber.d("newPosition=$newPosition")
                    focusOn(newPosition)
                    gridState.scrollToItem(newPosition + leadingEmptySlots, 0)
                }
            }
        }
    val jumpToTop =
        remember(columns) {
            {
                scope.launch(ExceptionHandler()) {
                    if (!useBackDispatcherFallback || gridState.firstVisibleItemIndex != 0 || gridState.firstVisibleItemScrollOffset != 0) {
                        if (currentFocusedIndex < (columns * 6)) {
                            // If close, animate the scroll
                            gridState.animateScrollToItem(0, 0)
                        } else {
                            gridState.scrollToItem(0, 0)
                        }
                    }
                    focusOn(0)
                    // Let a dispatcher-driven focus-anchor update compose before requesting
                    // the first card; a no-distance scroll otherwise returns in the same frame.
                    if (useBackDispatcherFallback) withFrameNanos { }
                    zeroFocus.tryRequestFocus()
                    if (useBackDispatcherFallback && currentActualFocusedIndex != 0) {
                        withFrameNanos { }
                        zeroFocus.tryRequestFocus()
                    }
                }
            }
        }

    val canBackToFirst = focusedIndex > 0 || (positionOffset > 0 && onBackToFirstResult != null)
    val backToFirst = {
        if (positionOffset > 0 && onBackToFirstResult != null) {
            onBackToFirstResult()
        } else {
            jumpToTop()
        }
    }
    BackHandler(enabled = useBackDispatcherFallback && useBackToJump && pager.isNotEmpty() && gridHasFocus && canBackToFirst) {
        if (positionOffset == 0) positionCallback?.invoke(columns, 0)
        backToFirst()
    }

    LaunchedEffect(backToTopRequestEpoch) {
        if (backToTopRequestEpoch > 0) jumpToTop()
    }

    val jumpToLetter: (Char) -> Unit =
        remember(leadingEmptySlots) {
            { letter: Char ->
                scope.launch(ExceptionHandler()) {
                    val jumpPosition =
                        withContext(WholphinDispatchers.IO) {
                            letterPosition.invoke(letter)
                        }
                    Timber.d("Alphabet jump to $jumpPosition")
                    if (jumpPosition >= 0) {
                        pager.getOrNull(jumpPosition)
                        gridState.scrollToItem(jumpPosition + leadingEmptySlots)
                        focusOn(jumpPosition)
                        alphabetFocus = true
                    }
                }
            }
        }

    if (pager.isEmpty()) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = modifier.fillMaxSize(),
        ) {
            Text(
                text = stringResource(R.string.no_results),
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center,
            )
        }
    } else {
        var longPressing by remember { mutableStateOf(false) }
        Row(
//        horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier =
                modifier
                    .fillMaxSize()
                    .onPreviewKeyEvent {
                        if (it.type == KeyEventType.KeyDown && it.key == Key.DirectionUp &&
                            focusedIndex < columns - leadingEmptySlots && onFirstRowUp?.invoke() == true
                        ) {
                            true
                        } else {
                            false
                        }
                    }.onKeyEvent {
                        if (DEBUG) Timber.d("onKeyEvent: ${it.nativeKeyEvent}")
                        if (useBackToJump && it.key == Key.Back && it.nativeKeyEvent.isLongPress) {
                            longPressing = true
                            val newPosition = previouslyFocusedIndex
                            if (DEBUG) Timber.d("Back long pressed: newPosition=$newPosition")
                            if (newPosition > 0) {
                                scope.launch(ExceptionHandler()) {
                                    pager.getOrNull(newPosition)
                                    gridState.scrollToItem(newPosition)
                                    focusOn(newPosition)
                                    alphabetFocus = true
                                }
                            }
                            return@onKeyEvent true
                        } else if (it.type == KeyEventType.KeyUp) {
                            if (longPressing && it.key == Key.Back) {
                                longPressing = false
                                return@onKeyEvent true
                            }
                            longPressing = false
                        }
                        if (it.type != KeyEventType.KeyUp) {
                            return@onKeyEvent false
                        } else if (useBackToJump && it.key == Key.Back && canBackToFirst) {
                            backToFirst()
                            return@onKeyEvent true
                        } else if (isPlayKeyUp(it)) {
                            val item = pager.getOrNull(focusedIndex)
                            if (item?.playable == true) {
                                Timber.v("Clicked play on ${item.gridId}")
                                onClickPlay.invoke(focusedIndex, item)
                            }
                            return@onKeyEvent true
                        } else if (useJumpRemoteButtons && isForwardButton(it)) {
                            jump(jump1)
                            return@onKeyEvent true
                        } else if (useJumpRemoteButtons && isBackwardButton(it)) {
                            jump(-jump1)
                            return@onKeyEvent true
                        } else if (showLetterButtons && pager.isNotEmpty() &&
                            it.nativeKeyEvent.keyCode in (KeyEvent.KEYCODE_A..KeyEvent.KEYCODE_Z)
                        ) {
                            val letter = it.nativeKeyEvent.unicodeChar.toChar()
                            jumpToLetter.invoke(letter)
                            return@onKeyEvent true
                        } else {
                            return@onKeyEvent false
                        }
                    },
        ) {
            if (showJumpButtons && pager.isNotEmpty()) {
                JumpButtons(
                    jump1 = jump1,
                    jump2 = jump2,
                    jumpClick = { jump(it) },
                    modifier = Modifier.align(Alignment.CenterVertically),
                )
            }
            val density = LocalDensity.current
            var cardWidthPx by rememberSaveable { mutableIntStateOf(0) }

            Box(
                modifier = Modifier.weight(1f),
            ) {
                CompositionLocalProvider(LocalBringIntoViewSpec provides bringIntoViewSpec) {
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(columns),
                        horizontalArrangement = Arrangement.spacedBy(spacing),
                        verticalArrangement = Arrangement.spacedBy(spacing),
                        state = gridState,
                        contentPadding = PaddingValues(vertical = 16.dp),
                        modifier =
                            Modifier
                                .fillMaxSize()
                                .onFocusChanged {
                                    gridHasFocus = it.hasFocus
                                    onGridFocusChanged?.invoke(it.hasFocus)
                                }.focusGroup()
                                .focusRestorer(if (useFooterAsFocusRestorer) footerFocusRequester ?: firstFocus else firstFocus)
                                .focusProperties {
                                    onEnter = {
                                        if (focusedIndex < 0 && gridState.firstVisibleItemIndex <= startPosition) {
                                            focusedIndex = startPosition
                                        }
                                    }
                                }.onLayoutRectChanged(0, 0) {
                                    val width = it.width
                                    val spacingPx = with(density) { spacing.toPx() }
                                    val cardWidth =
                                        ceil((width - (spacingPx * (columns - 1))) / columns)
                                    cardWidthPx = cardWidth.toInt()
//                                    Timber.v("cardWidthPx=%s", cardWidthPx)
                                },
                    ) {
                        items(leadingEmptySlots, key = { "grid-leading-slot-${positionOffset - leadingEmptySlots + it}" }) {
                            Spacer(Modifier)
                        }
                        items(pager.size, key = itemKey) { index ->
                            val item = pager[index]
                            val details =
                                remember(index, item, cardWidthPx, columns, focusAnchorKey) {
                                    val mod =
                                        if ((focusAnchorKey != null && itemKey?.invoke(index) == focusAnchorKey) ||
                                            (
                                                focusAnchorKey == null &&
                                                    ((index == currentFocusedIndex) or (currentFocusedIndex < 0 && index == 0))
                                            )
                                        ) {
                                            if (DEBUG) Timber.d("Adding firstFocus to focusedIndex $index")
                                            Modifier
                                                .focusRequester(firstFocus)
                                                .focusRequester(gridFocusRequester)
                                                .focusRequester(alphabetFocusRequester)
                                        } else {
                                            Modifier
                                        }
                                    GridItemDetails(
                                        item = item,
                                        index = index,
                                        onClick = {
                                            if (item != null) {
                                                focusedIndex = index
                                                onClickItem.invoke(index, item)
                                            }
                                        },
                                        onLongClick = {
                                            if (item != null) {
                                                onLongClickItem.invoke(index, item)
                                            }
                                        },
                                        widthPx = cardWidthPx,
                                        mod =
                                            mod
                                                .ifElse(
                                                    leftmostItemFocusRequester != null &&
                                                        (index == 0 || (positionOffset + index) % columns == 0),
                                                    Modifier.focusProperties {
                                                        left = leftmostItemFocusRequester ?: FocusRequester.Default
                                                    },
                                                ).ifElse(
                                                    index == focusedIndex && onFocusTargetReady != null,
                                                    Modifier.onGloballyPositioned { onFocusTargetReady?.invoke() },
                                                ).ifElse(
                                                    index == 0,
                                                    Modifier.focusRequester(zeroFocus),
                                                ).onFocusChanged { focusState ->
                                                    if (DEBUG) {
                                                        Timber.v(
                                                            "$index isFocused=${focusState.isFocused}",
                                                        )
                                                    }
                                                    if (focusState.isFocused) {
                                                        actualFocusedIndex = index
                                                        // Focused, so set that up
                                                        focusOn(index)
                                                        positionCallback?.invoke(columns, index)
                                                    }
                                                },
                                    )
                                }
                            cardContent.invoke(details)
                        }
                        if (footerContent != null) {
                            item(key = "card-grid-footer", span = { GridItemSpan(maxLineSpan) }) {
                                footerContent()
                            }
                        }
                    }
                    if (pager.isEmpty()) {
//                focusedIndex = -1
                        Box(modifier = Modifier.fillMaxSize()) {
                            Text(
                                text = stringResource(R.string.no_results),
                                color = MaterialTheme.colorScheme.onBackground,
                                modifier = Modifier.align(Alignment.Center),
                            )
                        }
                    }
                    if (showFooter) {
                        // Footer
                        Box(
                            modifier =
                                Modifier
                                    .align(Alignment.BottomCenter)
                                    .background(AppColors.TransparentBlack50),
                        ) {
                            val index = (positionOffset + focusedIndex + 1).takeIf { it > 0 } ?: "?"
//                        if (focusedIndex >= 0) {
//                            focusedIndex + 1
//                        } else {
//                            max(savedFocusedIndex, focusedIndexOnExit) + 1
//                        }
                            Text(
                                modifier = Modifier.padding(4.dp),
                                color = MaterialTheme.colorScheme.onBackground,
                                text = "$index / ${if (totalItems < 0) "?" else totalItems}",
                            )
                        }
                    }
                }
            }
            val letters = stringResource(R.string.jump_letters)
            // Letters
            val currentLetter =
                remember(focusedIndex) {
                    pager
                        .getOrNull(focusedIndex)
                        ?.sortName
                        ?.firstOrNull()
                        ?.uppercaseChar()
                        ?.let {
                            when (it) {
                                in '0'..'9' -> '#'
                                in 'A'..'Z' -> it
                                else -> null
                            }
                        }
                        ?: letters[0]
                }
            if (showLetterButtons && pager.isNotEmpty()) {
                AlphabetButtons(
                    letters = letters,
                    currentLetter = currentLetter,
                    modifier =
                        Modifier
                            .align(Alignment.CenterVertically)
                            .padding(start = 16.dp),
                    // Add end padding to push away from edge
                    letterClicked = jumpToLetter,
                )
            } else {
                // Spacer ensures card sizes do not change if the alphabet buttons are not shown
                Spacer(
                    Modifier
                        .padding(start = 16.dp)
                        .width(letterHorizontalPadding * 2 + letterButtonSize),
                )
            }
        }
    }
}

private val letterHorizontalPadding = 2.dp
private val letterButtonSize = 14.dp

@Composable
fun JumpButtons(
    jump1: Int,
    jump2: Int,
    jumpClick: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier,
    ) {
        JumpButton(R.string.fa_angles_up, -jump2, jumpClick)
        JumpButton(R.string.fa_angle_up, -jump1, jumpClick)
        JumpButton(R.string.fa_angle_down, jump1, jumpClick)
        JumpButton(R.string.fa_angles_down, jump2, jumpClick)
    }
}

@Composable
fun JumpButton(
    @StringRes stringRes: Int,
    jumpAmount: Int,
    jumpClick: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    Button(
        modifier = modifier.width(40.dp),
        contentPadding = PaddingValues(4.dp),
        onClick = {
            jumpClick.invoke(jumpAmount)
        },
    ) {
        Text(text = stringResource(stringRes), fontFamily = FontAwesome)
    }
}

@Composable
fun AlphabetButtons(
    letters: String,
    currentLetter: Char,
    letterClicked: (Char) -> Unit,
    modifier: Modifier = Modifier,
) {
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()

    val index = remember(letters, currentLetter) { letters.indexOf(currentLetter) }
    LaunchedEffect(currentLetter) {
        scope.launch(ExceptionHandler()) {
            val firstVisibleItemIndex = listState.firstVisibleItemIndex
            val lastVisibleItemIndex =
                listState.layoutInfo.visibleItemsInfo
                    .lastOrNull()
                    ?.index ?: -1
            if (index >= 0 && index !in firstVisibleItemIndex..lastVisibleItemIndex) {
                listState.animateScrollToItem(index)
            }
        }
    }
    // Focus & interaction states for each letter button
    val focusRequesters = remember { List(letters.length) { FocusRequester() } }
    val interactionSources = remember { List(letters.length) { MutableInteractionSource() } }

    // Track if the entire alphabet picker component has focus
    var alphabetPickerFocused by remember { mutableStateOf(false) }

    LazyColumn(
        contentPadding = PaddingValues(vertical = 1.1.dp, horizontal = letterHorizontalPadding),
        verticalArrangement = Arrangement.spacedBy(1.1.dp),
        state = listState,
        modifier =
            modifier
                .onFocusChanged { focusState ->
                    alphabetPickerFocused = focusState.hasFocus
                }.focusProperties {
                    onEnter = {
                        focusRequesters[index.coerceIn(0, letters.length - 1)].tryRequestFocus()
                    }
                },
    ) {
        items(
            letters.length,
            key = { letters[it] },
        ) { index ->
            val interactionSource = interactionSources[index]
            val focused by interactionSource.collectIsFocusedAsState()

            val isCurrentLetter = letters[index] == currentLetter
            // Apply alpha to individual items, but keep selected letter fully visible when picker is unfocused
            val itemAlpha =
                when {
                    isCurrentLetter && !alphabetPickerFocused -> 1f
                    alphabetPickerFocused -> .85f
                    else -> .25f
                }

            // Only show circle background for the current letter (or when focused)
            // Wrap in Box with clipping to prevent focus indicator from overflowing
            Box(
                modifier =
                    Modifier
                        .size(letterButtonSize)
                        .clip(CircleShape)
                        .alpha(itemAlpha),
            ) {
                Button(
                    modifier =
                        Modifier
                            .size(letterButtonSize)
                            .focusRequester(focusRequesters[index]),
                    contentPadding = PaddingValues(0.dp), // No padding to maximize text space
                    interactionSource = interactionSource,
                    onClick = {
                        letterClicked.invoke(letters[index])
                    },
                    colors =
                        if (isCurrentLetter || focused) {
                            // Use default button colors for current letter or focused
                            ButtonDefaults.colors()
                        } else {
                            // Transparent background for non-current letters (no circle)
                            ButtonDefaults.colors(
                                containerColor = Color.Transparent,
                                contentColor = MaterialTheme.colorScheme.onSurface,
                                focusedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                focusedContentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                            )
                        },
                ) {
                    // Use border color for selected letter when focused, tertiary for unfocused-selected
                    val color =
                        when {
                            isCurrentLetter && focused -> MaterialTheme.colorScheme.border
                            isCurrentLetter -> MaterialTheme.colorScheme.tertiary
                            focused -> LocalContentColor.current
                            else -> MaterialTheme.colorScheme.onSurface
                        }
                    Text(
                        text = letters[index].toString(),
                        color = color,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth(),
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
        }
    }
}

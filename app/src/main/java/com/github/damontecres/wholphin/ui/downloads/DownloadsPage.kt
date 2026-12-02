package com.github.damontecres.wholphin.ui.downloads

import android.content.Context
import android.database.ContentObserver
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Warning
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.tv.material3.Icon
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import com.github.damontecres.wholphin.R
import com.github.damontecres.wholphin.data.model.AcquisitionAggregate
import com.github.damontecres.wholphin.data.model.AcquisitionHealth
import com.github.damontecres.wholphin.data.model.AcquisitionLifecycle
import com.github.damontecres.wholphin.data.model.AcquisitionPhase
import com.github.damontecres.wholphin.data.model.AcquisitionStatus
import com.github.damontecres.wholphin.data.model.DiscoverItem
import com.github.damontecres.wholphin.data.model.RequestStatus
import com.github.damontecres.wholphin.data.model.SeerrAcquisitionState
import com.github.damontecres.wholphin.data.model.SeerrAvailability
import com.github.damontecres.wholphin.data.model.SeerrItemType
import com.github.damontecres.wholphin.data.model.SeerrRequestAcquisition
import com.github.damontecres.wholphin.data.model.TV_PROGRESS_GRACE_POLLS
import com.github.damontecres.wholphin.data.model.TvAcquisitionTiming
import com.github.damontecres.wholphin.data.model.TvSeasonLifecycle
import com.github.damontecres.wholphin.data.model.TvSeasonTarget
import com.github.damontecres.wholphin.data.model.activeTiming
import com.github.damontecres.wholphin.data.model.aggregateAcquisitionEntries
import com.github.damontecres.wholphin.data.model.hasActiveProgress
import com.github.damontecres.wholphin.data.model.isFinishing
import com.github.damontecres.wholphin.data.model.isWithinDownloadsCompletedWindow
import com.github.damontecres.wholphin.data.model.isWithinDownloadsWaitingGrace
import com.github.damontecres.wholphin.data.model.lifecycle
import com.github.damontecres.wholphin.data.model.toTvSeasonTargets
import com.github.damontecres.wholphin.services.BackdropService
import com.github.damontecres.wholphin.services.NavigationManager
import com.github.damontecres.wholphin.services.SeerrAcquisitionTracker
import com.github.damontecres.wholphin.ui.AppColors
import com.github.damontecres.wholphin.ui.Cards
import com.github.damontecres.wholphin.ui.FontAwesome
import com.github.damontecres.wholphin.ui.cards.CardAcquisitionState
import com.github.damontecres.wholphin.ui.cards.CardMediaPresentation
import com.github.damontecres.wholphin.ui.cards.DiscoverItemCard
import com.github.damontecres.wholphin.ui.cards.movieCardPresentation
import com.github.damontecres.wholphin.ui.cards.stringResource
import com.github.damontecres.wholphin.ui.cards.tvSeasonCardPresentation
import com.github.damontecres.wholphin.ui.components.rememberCustomPageDetailsReturnEpoch
import com.github.damontecres.wholphin.ui.components.rememberCustomPageFocusOwner
import com.github.damontecres.wholphin.ui.nav.Destination
import com.github.damontecres.wholphin.ui.nav.LocalActiveDrawerFocusRequester
import com.github.damontecres.wholphin.ui.nav.verifiedSeriesDestination
import com.github.damontecres.wholphin.ui.tryRequestFocus
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.jellyfin.sdk.model.api.BaseItemKind
import java.time.Instant
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import javax.inject.Inject

private const val DOWNLOAD_GRID_COLUMNS = 6
private const val SHIMMER_CYCLE_MILLIS = 1700
private const val STRIPE_CYCLE_MILLIS = 900
private const val SCANNER_TRAVERSAL_MILLIS = 1500

internal fun showDownloadStatusBadge(status: DownloadStatusLabel): Boolean = status != DownloadStatusLabel.AVAILABLE

private data class DownloadActivityClock(
    val shimmer: State<Float>,
    val stripes: State<Float>,
    val scanner: State<Float>,
)

@HiltViewModel
class DownloadsViewModel
    @Inject
    constructor(
        private val tracker: SeerrAcquisitionTracker,
        private val navigationManager: NavigationManager,
        private val backdropService: BackdropService,
        @ApplicationContext private val context: Context,
    ) : ViewModel() {
        val state = tracker.state
        val pageVisit = MutableStateFlow(0)
        var focusedKey: String? = null
            private set
        var focusedItemIndex: Int = 0
            private set
        var firstVisibleItemIndex: Int = 0
            private set
        var firstVisibleItemScrollOffset: Int = 0
            private set
        var restoreScrollIndex: Int = 0
            private set
        var restoreScrollOffset: Int = 0
            private set
        var restoreTargetKey: String? = null
            private set
        var restoreTargetIndex: Int = 0
            private set
        var restoredVisit: Int = -1
        var focusRestoredVisit: Int = -1

        fun pageStarted() {
            restoreTargetKey = focusedKey
            restoreTargetIndex = focusedItemIndex
            pageVisit.update { it + 1 }
            tracker.setFastPolling(true)
            tracker.setProgressVisible("downloads", true)
            tracker.refreshNow()
        }

        fun pageStopped() {
            restoreScrollIndex = firstVisibleItemIndex
            restoreScrollOffset = firstVisibleItemScrollOffset
            tracker.setProgressVisible("downloads", false)
            tracker.setFastPolling(false)
        }

        fun isDownloadsTop() = navigationManager.backStack.lastOrNull() == Destination.Downloads

        suspend fun updateBackdrop(item: DownloadDisplayItem?) {
            val url =
                item
                    ?.request
                    ?.request
                    ?.discoverItem
                    ?.backDropUrl
            if (url == null) backdropService.clearBackdrop() else backdropService.submit("download_${item.key}", url)
        }

        fun open(item: DownloadDisplayItem) {
            restoreScrollIndex = firstVisibleItemIndex
            restoreScrollOffset = firstVisibleItemScrollOffset
            val fallbackTitle =
                context.getString(
                    if (item.request.request.mediaType == SeerrItemType.TV) {
                        R.string.tv_series
                    } else {
                        R.string.movie
                    },
                )
            when (val destination = item.destination(fallbackTitle)) {
                is Destination.DiscoveredItem -> navigationManager.navigateToSeerrItem(destination.item)
                null -> Unit
                else -> navigationManager.navigateTo(destination)
            }
        }

        fun recordFocusedItem(
            key: String,
            index: Int,
        ) {
            focusedKey = key
            focusedItemIndex = index
        }

        fun recordScroll(
            index: Int,
            offset: Int,
        ) {
            firstVisibleItemIndex = index
            firstVisibleItemScrollOffset = offset
        }
    }

@Composable
fun DownloadsPage(
    modifier: Modifier = Modifier,
    viewModel: DownloadsViewModel = hiltViewModel(),
) {
    val trackerState by viewModel.state.collectAsStateWithLifecycle()
    val pageVisit by viewModel.pageVisit.collectAsStateWithLifecycle()
    val sections = (trackerState.requests + trackerState.queueingRequests).toDownloadSections().sortedForDisplay()
    val allItems = sections.active + sections.processing + sections.completed
    val focusRequesters = remember { mutableMapOf<String, FocusRequester>() }
    var focusedKey by remember { mutableStateOf(viewModel.focusedKey) }
    var gridHasFocus by remember { mutableStateOf(false) }
    var handledBackKeyDown by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val gridState =
        rememberLazyGridState(
            initialFirstVisibleItemIndex = viewModel.firstVisibleItemIndex,
            initialFirstVisibleItemScrollOffset = viewModel.firstVisibleItemScrollOffset,
        )
    val visibleKeys by remember(gridState) {
        derivedStateOf {
            gridState.layoutInfo.visibleItemsInfo
                .mapNotNull { it.key as? String }
                .toSet()
        }
    }
    val isTop = viewModel.isDownloadsTop()
    var pageStarted by remember { mutableStateOf(false) }
    val motionEnabled = rememberDownloadMotionEnabled()
    val countdownEstimates = remember { mutableStateMapOf<String, DownloadCountdownEstimate>() }
    val animateVisibleActivity =
        allItems.any {
            canAnimateDownloadActivity(isTop, pageStarted, motionEnabled, it.key in visibleKeys, it.railMode())
        }
    val activityClock = rememberDownloadActivityClock(animateVisibleActivity)
    val countdownDeadline =
        if (isTop && pageStarted) {
            allItems
                .asSequence()
                .filter { it.key in visibleKeys && it.status == DownloadStatusLabel.IN_PROGRESS }
                .mapNotNull { countdownEstimates[it.key] }
                .filter { canRunDownloadCountdown(isTop, pageStarted, true, it) }
                .maxOfOrNull { it.deadlineElapsedMillis }
        } else {
            null
        }
    val expiryDeadlines =
        if (isTop && pageStarted) {
            allItems
                .asSequence()
                .filter { it.key in visibleKeys && it.status == DownloadStatusLabel.IN_PROGRESS }
                .mapNotNull { countdownEstimates[it.key] }
                .filter { canObserveDownloadExpiry(isTop, pageStarted, true, it) }
                .map { it.deadlineElapsedMillis }
                .distinct()
                .sorted()
                .toList()
        } else {
            emptyList()
        }
    val countdownClock = rememberDownloadCountdownClock(countdownDeadline, expiryDeadlines)
    val drawerFocusRequester = LocalActiveDrawerFocusRequester.current
    val restoreKey =
        focusedKey?.takeIf { key -> allItems.any { it.key == key } }
            ?: viewModel.restoreTargetKey?.takeIf { key -> allItems.any { it.key == key } }
            ?: allItems.getOrNull(viewModel.restoreTargetIndex.coerceIn(0, allItems.lastIndex.coerceAtLeast(0)))?.key
            ?: allItems.firstOrNull()?.key
    val targetRequester = restoreKey?.let { focusRequesters.getOrPut(it) { FocusRequester() } } ?: remember { FocusRequester() }
    var gridReady by remember(pageVisit, allItems.isEmpty()) { mutableStateOf(false) }
    var lastFocusHandoff by remember { mutableStateOf<Pair<Int, Long>?>(null) }
    val returnEpoch =
        rememberCustomPageDetailsReturnEpoch(
            isTop = isTop,
            focusAnchorKey = restoreKey,
            ribbonHasFocus = false,
        )
    val pageFocusModifier =
        rememberCustomPageFocusOwner(
            isTop = isTop,
            contentReady = gridReady && allItems.isNotEmpty(),
            mayFocusGrid = true,
            gridFocusRequester = targetRequester,
        )
    val focusedItem = allItems.firstOrNull { it.key == focusedKey } ?: allItems.firstOrNull { it.key == restoreKey }
    // The dispatcher may run after Back has released grid focus; its action must keep its target.
    val firstCardTarget = downloadsFirstCardTarget(sections)
    val backTarget = downloadsBackTarget(sections, focusedKey, isTop, gridHasFocus)
    val backToFirst: () -> Unit = {
        firstCardTarget?.let { target ->
            scope.launch {
                gridState.scrollToItem(target.lazyIndex)
                withFrameNanos { }
                focusRequesters.getOrPut(target.key) { FocusRequester() }.tryRequestFocus()
            }
        }
    }
    BackHandler(enabled = backTarget != null && !handledBackKeyDown, onBack = backToFirst)
    LaunchedEffect(isTop) {
        if (!isTop) handledBackKeyDown = false
    }

    LifecycleStartEffect(Unit) {
        pageStarted = true
        viewModel.pageStarted()
        onStopOrDispose {
            pageStarted = false
            viewModel.pageStopped()
        }
    }
    LaunchedEffect(isTop, pageStarted, visibleKeys, trackerState.lastSuccessfulRefreshEpochMillis, allItems) {
        if (isTop && pageStarted) {
            val nowEpochMillis = System.currentTimeMillis()
            val nowElapsedMillis = SystemClock.elapsedRealtime()
            val activeKeys = allItems.filter { it.status == DownloadStatusLabel.IN_PROGRESS }.mapTo(mutableSetOf()) { it.key }
            countdownEstimates.keys
                .toList()
                .filterNot(activeKeys::contains)
                .forEach(countdownEstimates::remove)
            allItems.filter { it.key in visibleKeys && it.status == DownloadStatusLabel.IN_PROGRESS }.forEach { item ->
                val estimate = reconcileDownloadCountdown(countdownEstimates[item.key], item.timing, nowEpochMillis, nowElapsedMillis)
                if (estimate == null) {
                    countdownEstimates.remove(item.key)
                } else if (estimate != countdownEstimates[item.key]) {
                    countdownEstimates[item.key] = estimate
                }
            }
        }
    }
    LaunchedEffect(gridState) {
        snapshotFlow { gridState.firstVisibleItemIndex to gridState.firstVisibleItemScrollOffset }
            .collect { (index, offset) -> viewModel.recordScroll(index, offset) }
    }
    LaunchedEffect(
        isTop,
        focusedItem?.key,
        focusedItem
            ?.request
            ?.request
            ?.discoverItem
            ?.backDropUrl,
    ) {
        if (isTop) viewModel.updateBackdrop(focusedItem)
    }
    LaunchedEffect(pageVisit, restoreKey) {
        if (pageVisit > 0 && allItems.isNotEmpty() && viewModel.restoredVisit != pageVisit) {
            val targetIndex = restoreKey?.let(sections::lazyIndexOf)
            if (targetIndex != null) {
                val totalGridItems =
                    allItems.size + listOf(sections.active, sections.processing, sections.completed).count { it.isNotEmpty() }
                gridState.scrollToItem(viewModel.restoreScrollIndex.coerceIn(0, totalGridItems - 1), viewModel.restoreScrollOffset)
                withFrameNanos { }
                val visible = gridState.layoutInfo.visibleItemsInfo.any { it.index == targetIndex }
                if (!visible) gridState.scrollToItem(targetIndex)
            }
            viewModel.restoredVisit = pageVisit
        }
    }
    LaunchedEffect(isTop, pageVisit, returnEpoch, gridReady, restoreKey) {
        val handoff = pageVisit to returnEpoch
        if (isTop && gridReady && restoreKey != null && lastFocusHandoff != handoff) {
            if (targetRequester.tryRequestFocus()) {
                viewModel.focusRestoredVisit = pageVisit
                lastFocusHandoff = handoff
            }
        }
    }
    LaunchedEffect(allItems.map { it.key }) {
        val target = refreshFocusTarget(allItems, focusedKey, viewModel.focusedItemIndex)
        if (focusedKey != null && target?.key != focusedKey) {
            focusedKey = target?.key
            target?.let {
                sections.lazyIndexOf(it.key)?.let { index -> gridState.scrollToItem(index) }
                withFrameNanos { }
                focusRequesters[it.key]?.tryRequestFocus()
            }
        }
        focusRequesters.keys.retainAll(allItems.mapTo(mutableSetOf()) { it.key })
    }

    Column(
        modifier = modifier.fillMaxSize().then(pageFocusModifier).padding(horizontal = 28.dp, vertical = 14.dp),
    ) {
        if (allItems.isEmpty()) {
            Text(
                text = stringResource(R.string.no_downloads),
                style = MaterialTheme.typography.bodyLarge,
            )
        } else {
            LazyVerticalGrid(
                columns = GridCells.Fixed(DOWNLOAD_GRID_COLUMNS),
                state = gridState,
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
                contentPadding = PaddingValues(vertical = 16.dp),
                modifier =
                    Modifier
                        .fillMaxSize()
                        .onFocusChanged { gridHasFocus = it.hasFocus }
                        .focusRestorer()
                        .onKeyEvent {
                            when {
                                it.key == Key.Back && it.type == KeyEventType.KeyDown -> {
                                    handledBackKeyDown = backTarget != null
                                    if (handledBackKeyDown) backToFirst()
                                    handledBackKeyDown
                                }

                                it.key == Key.Back && it.type == KeyEventType.KeyUp && handledBackKeyDown -> {
                                    handledBackKeyDown = false
                                    true
                                }

                                else -> {
                                    false
                                }
                            }
                        },
            ) {
                downloadSection(
                    title = R.string.active_downloads,
                    items = sections.active,
                    visibleKeys = visibleKeys,
                    activityClock = activityClock,
                    countdownEstimates = countdownEstimates,
                    countdownClock = countdownClock,
                    restoreKey = restoreKey,
                    onTargetLaidOut = { gridReady = true },
                    onFocused = { key ->
                        focusedKey = key
                        viewModel.recordFocusedItem(key, allItems.indexOfFirst { it.key == key })
                    },
                    onClick = viewModel::open,
                    drawerFocusRequester = drawerFocusRequester,
                    focusRequesterFor = { key -> focusRequesters.getOrPut(key) { FocusRequester() } },
                )
                downloadSection(
                    title = R.string.processing_downloads,
                    items = sections.processing,
                    visibleKeys = visibleKeys,
                    activityClock = activityClock,
                    countdownEstimates = countdownEstimates,
                    countdownClock = countdownClock,
                    restoreKey = restoreKey,
                    onTargetLaidOut = { gridReady = true },
                    onFocused = { key ->
                        focusedKey = key
                        viewModel.recordFocusedItem(key, allItems.indexOfFirst { it.key == key })
                    },
                    onClick = viewModel::open,
                    drawerFocusRequester = drawerFocusRequester,
                    focusRequesterFor = { key -> focusRequesters.getOrPut(key) { FocusRequester() } },
                )
                downloadSection(
                    title = R.string.recently_completed_downloads,
                    items = sections.completed,
                    visibleKeys = visibleKeys,
                    activityClock = activityClock,
                    countdownEstimates = countdownEstimates,
                    countdownClock = countdownClock,
                    restoreKey = restoreKey,
                    onTargetLaidOut = { gridReady = true },
                    onFocused = { key ->
                        focusedKey = key
                        viewModel.recordFocusedItem(key, allItems.indexOfFirst { it.key == key })
                    },
                    onClick = viewModel::open,
                    drawerFocusRequester = drawerFocusRequester,
                    focusRequesterFor = { key -> focusRequesters.getOrPut(key) { FocusRequester() } },
                )
            }
        }
    }
}

@Composable
private fun rememberDownloadMotionEnabled(): Boolean {
    val context = LocalContext.current

    fun currentScale(): Float = Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f)

    var enabled by remember(context) { mutableStateOf(isDownloadMotionEnabled(currentScale())) }
    DisposableEffect(context) {
        val observer =
            object : ContentObserver(Handler(Looper.getMainLooper())) {
                override fun onChange(selfChange: Boolean) {
                    enabled = isDownloadMotionEnabled(currentScale())
                }
            }
        context.contentResolver.registerContentObserver(
            Settings.Global.getUriFor(Settings.Global.ANIMATOR_DURATION_SCALE),
            false,
            observer,
        )
        onDispose { context.contentResolver.unregisterContentObserver(observer) }
    }
    return enabled
}

internal fun isDownloadMotionEnabled(animatorDurationScale: Float): Boolean = animatorDurationScale.isFinite() && animatorDurationScale > 0f

@Composable
private fun rememberDownloadActivityClock(active: Boolean): DownloadActivityClock? {
    if (!active) return null
    val transition = rememberInfiniteTransition(label = "download_activity_rail")
    val shimmer =
        transition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(tween(SHIMMER_CYCLE_MILLIS, easing = LinearEasing), RepeatMode.Restart),
            label = "download_progress_shimmer",
        )
    val stripes =
        transition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(tween(STRIPE_CYCLE_MILLIS, easing = LinearEasing), RepeatMode.Restart),
            label = "download_progress_stripes",
        )
    val scanner =
        transition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(tween(SCANNER_TRAVERSAL_MILLIS, easing = LinearEasing), RepeatMode.Reverse),
            label = "download_activity_scanner",
        )
    return remember(shimmer, stripes, scanner) { DownloadActivityClock(shimmer, stripes, scanner) }
}

@Composable
private fun rememberDownloadCountdownClock(
    tickDeadlineElapsedMillis: Long?,
    expiryDeadlines: List<Long>,
): State<Long>? {
    if (tickDeadlineElapsedMillis == null && expiryDeadlines.isEmpty()) return null
    return produceState(initialValue = SystemClock.elapsedRealtime(), tickDeadlineElapsedMillis, expiryDeadlines) {
        while (true) {
            val now = SystemClock.elapsedRealtime()
            value = now
            val nextTick = tickDeadlineElapsedMillis?.takeIf { it > now }?.let { minOf(1_000L, it - now) }
            val nextExpiry = expiryDeadlines.firstOrNull { it > now }?.minus(now)
            delay(listOfNotNull(nextTick, nextExpiry).minOrNull() ?: break)
        }
    }
}

internal fun refreshFocusTarget(
    items: List<DownloadDisplayItem>,
    focusedKey: String?,
    previousIndex: Int,
): DownloadDisplayItem? {
    if (items.isEmpty() || focusedKey == null) return null
    return items.firstOrNull { it.key == focusedKey }
        ?: items[previousIndex.coerceIn(0, items.lastIndex)]
}

internal data class DownloadsBackTarget(
    val key: String,
    val lazyIndex: Int,
)

internal fun downloadsFirstCardTarget(sections: DownloadSections): DownloadsBackTarget? {
    val first = sections.active.firstOrNull() ?: sections.processing.firstOrNull() ?: sections.completed.firstOrNull() ?: return null
    return DownloadsBackTarget(first.key, sections.lazyIndexOf(first.key) ?: return null)
}

internal fun downloadsBackTarget(
    sections: DownloadSections,
    focusedKey: String?,
    isTop: Boolean,
    gridHasFocus: Boolean,
): DownloadsBackTarget? {
    if (!isTop || !gridHasFocus || focusedKey == null) return null
    val first = downloadsFirstCardTarget(sections) ?: return null
    if (focusedKey == first.key ||
        listOf(sections.active, sections.processing, sections.completed).none { section ->
            section.any { it.key == focusedKey }
        }
    ) {
        return null
    }
    return first
}

private fun LazyGridScope.downloadSection(
    title: Int,
    items: List<DownloadDisplayItem>,
    visibleKeys: Set<String>,
    activityClock: DownloadActivityClock?,
    countdownEstimates: Map<String, DownloadCountdownEstimate>,
    countdownClock: State<Long>?,
    restoreKey: String?,
    onTargetLaidOut: () -> Unit,
    onFocused: (String) -> Unit,
    onClick: (DownloadDisplayItem) -> Unit,
    drawerFocusRequester: FocusRequester?,
    focusRequesterFor: (String) -> FocusRequester,
) {
    if (items.isEmpty()) return
    item(key = "header_$title", span = { GridItemSpan(maxLineSpan) }) {
        Text(
            text = stringResource(title),
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.padding(top = 6.dp, bottom = 2.dp),
        )
    }
    itemsIndexed(items, key = { _, item -> item.key }) { index, item ->
        val focusRequester = focusRequesterFor(item.key)
        DownloadPosterCard(
            item = item,
            isVisible = item.key in visibleKeys,
            activityClock = activityClock,
            countdownEstimate = countdownEstimates[item.key],
            countdownClock = countdownClock,
            onClick = { onClick(item) },
            modifier =
                Modifier
                    .focusRequester(focusRequester)
                    .focusProperties {
                        if (index % DOWNLOAD_GRID_COLUMNS == 0 && drawerFocusRequester != null) {
                            left = drawerFocusRequester
                        }
                    }.onGloballyPositioned { if (item.key == restoreKey) onTargetLaidOut() }
                    .onFocusChanged {
                        if (it.hasFocus) onFocused(item.key)
                    },
        )
    }
}

@Composable
private fun DownloadPosterCard(
    item: DownloadDisplayItem,
    isVisible: Boolean,
    activityClock: DownloadActivityClock?,
    countdownEstimate: DownloadCountdownEstimate?,
    countdownClock: State<Long>?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val request = item.request.request
    val fallbackTitle = stringResource(if (request.mediaType == SeerrItemType.TV) R.string.tv_series else R.string.movie)
    val title = item.title ?: fallbackTitle
    val posterItem =
        remember(request.discoverItem, title, request.mediaType, request.tmdbId) {
            request.discoverItem?.copy(title = title, availability = SeerrAvailability.UNKNOWN)
                ?: DiscoverItem(
                    id = request.tmdbId ?: -request.requestId,
                    type = request.mediaType,
                    title = title,
                    subtitle = null,
                    overview = null,
                    availability = SeerrAvailability.UNKNOWN,
                    releaseDate = null,
                    posterUrl = null,
                    backDropUrl = null,
                    logoUrl = null,
                    jellyfinItemId = null,
                )
        }
    DiscoverItemCard(
        item = posterItem,
        onClick = onClick,
        onLongClick = {},
        modifier = modifier,
        width = androidx.compose.ui.unit.Dp.Unspecified,
        showOverlay = true,
        showAvailableIndicator = false,
        useFallbackText = true,
        bottomBadge = item.seasonNumber?.let { stringResource(R.string.season_number, it) },
        posterOverlay = {
            DownloadStatusOverlay(
                item,
                if (isVisible) activityClock else null,
                if (isVisible) countdownEstimate else null,
                if (isVisible) countdownClock else null,
            )
        },
    )
}

@Composable
private fun BoxScope.DownloadStatusOverlay(
    item: DownloadDisplayItem,
    activityClock: DownloadActivityClock?,
    countdownEstimate: DownloadCountdownEstimate?,
    countdownClock: State<Long>?,
) {
    val authoritative = item.authoritativeProgress()
    val animated = remember(item.key) { Animatable(authoritative ?: 0f) }
    var hadProgress by remember(item.key) { mutableStateOf(authoritative != null) }
    LaunchedEffect(authoritative) {
        if (authoritative == null) {
            hadProgress = false
        } else {
            if (!hadProgress || authoritative <= animated.value) {
                animated.snapTo(authoritative)
            } else {
                animated.animateTo(authoritative, tween(durationMillis = 500))
            }
            hadProgress = true
        }
    }
    val displayed = authoritative?.let { capAnimatedDownloadProgress(animated.value, it) }
    val statusDescription =
        displayed?.let { stringResource(R.string.download_progress_percent, (it * 100).toInt()) }
            ?: stringResource(item.status.stringResource)
    if (showDownloadStatusBadge(item.status)) {
        Box(
            modifier =
                Modifier
                    .align(Alignment.TopEnd)
                    .padding(4.dp)
                    .background(AppColors.TransparentBlack50, RoundedCornerShape(8.dp))
                    .semantics { contentDescription = statusDescription }
                    .padding(horizontal = 6.dp, vertical = 3.dp),
            contentAlignment = Alignment.Center,
        ) {
            if (displayed != null) {
                Text("${(displayed * 100).toInt()}%", color = Color.White, style = MaterialTheme.typography.labelSmall)
            } else if (item.status == DownloadStatusLabel.PROBLEM) {
                Icon(Icons.Default.Warning, contentDescription = null, tint = Color(0xFFFFB4AB), modifier = Modifier.size(16.dp))
            } else {
                val glyph =
                    when (item.status) {
                        DownloadStatusLabel.QUEUEING,
                        DownloadStatusLabel.FINISHING,
                        -> R.string.fa_arrows_rotate

                        DownloadStatusLabel.QUEUED -> R.string.fa_clock

                        DownloadStatusLabel.IN_PROGRESS -> R.string.fa_download

                        DownloadStatusLabel.AVAILABLE -> R.string.fa_check

                        DownloadStatusLabel.PROBLEM -> R.string.fa_check
                    }
                val tint =
                    when (item.status) {
                        DownloadStatusLabel.QUEUEING,
                        DownloadStatusLabel.QUEUED,
                        -> AppColors.Discover.Yellow

                        DownloadStatusLabel.IN_PROGRESS,
                        DownloadStatusLabel.FINISHING,
                        -> AppColors.Discover.Purple

                        DownloadStatusLabel.AVAILABLE -> Color(0xFF9BE7A0)

                        DownloadStatusLabel.PROBLEM -> Color(0xFFFFB4AB)
                    }
                Text(stringResource(glyph), fontFamily = FontAwesome, fontSize = 15.sp, color = tint)
            }
        }
    }
    if (item.status == DownloadStatusLabel.IN_PROGRESS && countdownEstimate != null) {
        DownloadRemainingTime(countdownEstimate, countdownClock)
    }
    when (item.railMode()) {
        DownloadRailMode.DETERMINATE -> {
            if (displayed != null) DownloadProgressRail(displayed, activityClock, Modifier.align(Alignment.BottomStart))
        }

        DownloadRailMode.SCANNER -> {
            DownloadScannerRail(activityClock, Modifier.align(Alignment.BottomStart))
        }

        DownloadRailMode.NONE -> {
        }
    }
}

@Composable
private fun DownloadProgressRail(
    progress: Float,
    clock: DownloadActivityClock?,
    modifier: Modifier = Modifier,
) {
    val filledColor = MaterialTheme.colorScheme.tertiary
    Box(
        modifier
            .fillMaxWidth()
            .height(Cards.playedPercentHeight)
            .drawWithCache {
                val stripePitch = 12.dp.toPx()
                val stripeStroke = 5.dp.toPx()
                val shimmerHalfWidth = 28.dp.toPx()
                val unfilledColor = AppColors.Discover.Purple.copy(alpha = .24f)
                val stripeColor = AppColors.Discover.Purple.copy(alpha = .48f)
                val shimmerColor = Color.White.copy(alpha = .30f)
                onDrawBehind {
                    val filledEnd = progressRailFillEnd(size.width, progress)
                    val unfilledWidth = size.width - filledEnd
                    if (unfilledWidth > 0f) {
                        drawRect(unfilledColor, topLeft = Offset(filledEnd, 0f), size = Size(unfilledWidth, size.height))
                        if (clock != null) {
                            clipRect(left = filledEnd, top = 0f, right = size.width, bottom = size.height) {
                                val shift = clock.stripes.value * stripePitch
                                var x = filledEnd - stripePitch + shift
                                while (x < size.width + size.height) {
                                    drawLine(
                                        color = stripeColor,
                                        start = Offset(x, size.height),
                                        end = Offset(x + size.height, 0f),
                                        strokeWidth = stripeStroke,
                                    )
                                    x += stripePitch
                                }
                            }
                        }
                    }
                    if (filledEnd > 0f) {
                        drawRect(filledColor, size = Size(filledEnd, size.height))
                        if (clock != null) {
                            clipRect(left = 0f, top = 0f, right = filledEnd, bottom = size.height) {
                                val center =
                                    -shimmerHalfWidth + (filledEnd + shimmerHalfWidth * 2f) * clock.shimmer.value
                                drawRect(
                                    brush =
                                        Brush.horizontalGradient(
                                            colorStops =
                                                arrayOf(
                                                    0f to Color.Transparent,
                                                    .5f to shimmerColor,
                                                    1f to Color.Transparent,
                                                ),
                                            startX = center - shimmerHalfWidth,
                                            endX = center + shimmerHalfWidth,
                                        ),
                                    size = Size(filledEnd, size.height),
                                )
                            }
                        }
                    }
                }
            },
    )
}

@Composable
private fun DownloadScannerRail(
    clock: DownloadActivityClock?,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier
            .fillMaxWidth()
            .height(Cards.playedPercentHeight)
            .drawWithCache {
                val halfWidth = 30.dp.toPx()
                val base = AppColors.Discover.Purple.copy(alpha = .24f)
                val highlight = Color.White.copy(alpha = .38f)
                onDrawBehind {
                    drawRect(base)
                    if (clock != null) {
                        val center = -halfWidth + (size.width + 2f * halfWidth) * clock.scanner.value
                        drawRect(
                            brush =
                                Brush.horizontalGradient(
                                    0f to Color.Transparent,
                                    .5f to highlight,
                                    1f to Color.Transparent,
                                    startX = center - halfWidth,
                                    endX = center + halfWidth,
                                ),
                        )
                    }
                }
            },
    )
}

@Composable
private fun BoxScope.DownloadRemainingTime(
    estimate: DownloadCountdownEstimate,
    countdownClock: State<Long>?,
) {
    val remainingSeconds = downloadDisplayedRemainingSeconds(estimate, countdownClock?.value)
    if (remainingSeconds <= 0) return
    val label =
        when {
            remainingSeconds >= 3_600 -> {
                stringResource(R.string.download_time_left_hours_minutes, remainingSeconds / 3_600, remainingSeconds % 3_600 / 60)
            }

            remainingSeconds >= 60 -> {
                stringResource(R.string.download_time_left_minutes_seconds, remainingSeconds / 60, remainingSeconds % 60)
            }

            else -> {
                stringResource(R.string.download_time_left_seconds, remainingSeconds)
            }
        }
    Box(
        modifier =
            Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(bottom = Cards.playedPercentHeight)
                .height(28.dp)
                .background(Brush.verticalGradient(listOf(Color.Transparent, AppColors.TransparentBlack50))),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, color = Color.White, style = MaterialTheme.typography.labelSmall, maxLines = 1)
    }
}

internal fun progressRailFillEnd(
    width: Float,
    progress: Float,
): Float = (width * progress).coerceIn(0f, width)

internal fun DownloadDisplayItem.authoritativeProgress(): Float? =
    progress?.takeIf { status == DownloadStatusLabel.IN_PROGRESS && it.isFinite() && it in 0f..1f }

internal fun capAnimatedDownloadProgress(
    animated: Float,
    authoritative: Float,
): Float = animated.coerceIn(0f, authoritative)

internal enum class DownloadRailMode { DETERMINATE, SCANNER, NONE }

internal fun DownloadDisplayItem.railMode(): DownloadRailMode =
    when (status) {
        DownloadStatusLabel.IN_PROGRESS -> if (authoritativeProgress() != null) DownloadRailMode.DETERMINATE else DownloadRailMode.SCANNER

        DownloadStatusLabel.QUEUEING,
        DownloadStatusLabel.QUEUED,
        DownloadStatusLabel.FINISHING,
        -> DownloadRailMode.SCANNER

        DownloadStatusLabel.AVAILABLE,
        DownloadStatusLabel.PROBLEM,
        -> DownloadRailMode.NONE
    }

internal fun canAnimateDownloadActivity(
    isTop: Boolean,
    pageStarted: Boolean,
    motionEnabled: Boolean,
    isVisible: Boolean,
    mode: DownloadRailMode,
): Boolean = isTop && pageStarted && motionEnabled && isVisible && mode != DownloadRailMode.NONE

internal fun canRunDownloadCountdown(
    isTop: Boolean,
    pageStarted: Boolean,
    isVisible: Boolean,
    estimate: DownloadCountdownEstimate?,
): Boolean = isTop && pageStarted && isVisible && estimate != null && estimate.sampledRemainingSeconds in 1L..59L

internal fun canObserveDownloadExpiry(
    isTop: Boolean,
    pageStarted: Boolean,
    isVisible: Boolean,
    estimate: DownloadCountdownEstimate?,
): Boolean = isTop && pageStarted && isVisible && estimate?.timingAvailable == true && estimate.sampledRemainingSeconds >= 60L

data class DownloadSections(
    val active: List<DownloadDisplayItem>,
    val processing: List<DownloadDisplayItem>,
    val completed: List<DownloadDisplayItem>,
)

data class DownloadDisplayItem(
    val key: String,
    val title: String?,
    val status: DownloadStatusLabel,
    val progress: Float?,
    val timing: DownloadTiming?,
    val completed: Boolean,
    val request: SeerrRequestAcquisition,
    val seasonNumber: Int? = null,
    val flatIndex: Int = 0,
    val lifecycle: AcquisitionLifecycle? = null,
)

enum class DownloadStatusLabel(
    val stringResource: Int,
) {
    QUEUEING(R.string.download_status_queueing),
    QUEUED(R.string.download_status_queued),
    IN_PROGRESS(R.string.download_status_in_progress),
    FINISHING(R.string.download_status_finishing),
    AVAILABLE(R.string.download_status_available),
    PROBLEM(R.string.download_status_problem),
}

data class DownloadTiming(
    val remaining: String? = null,
    val eta: String? = null,
    val remainingSeconds: Long? = null,
    val completionEpochMillis: Long? = null,
    val acquisitionIdentity: String? = null,
)

internal data class DownloadCountdownEstimate(
    val sourceAbsoluteEpochMillis: Long?,
    val sourceRelativeSeconds: Long?,
    val deadlineElapsedMillis: Long,
    val sampledRemainingSeconds: Long,
    val source: DownloadCountdownSource,
    val timingAvailable: Boolean = true,
    val acquisitionIdentity: String? = null,
) {
    fun remainingSeconds(nowElapsedMillis: Long): Long = secondsUntilDeadline(deadlineElapsedMillis, nowElapsedMillis)
}

internal enum class DownloadCountdownSource {
    ABSOLUTE,
    RELATIVE,
}

internal fun downloadDisplayedRemainingSeconds(
    estimate: DownloadCountdownEstimate,
    nowElapsedMillis: Long?,
): Long =
    when {
        !estimate.timingAvailable -> {
            0L
        }

        nowElapsedMillis == null -> {
            estimate.sampledRemainingSeconds
        }

        estimate.sampledRemainingSeconds < 60 || nowElapsedMillis >= estimate.deadlineElapsedMillis -> {
            estimate.remainingSeconds(nowElapsedMillis)
        }

        else -> {
            estimate.sampledRemainingSeconds
        }
    }

private fun secondsUntilDeadline(
    deadlineElapsedMillis: Long,
    nowElapsedMillis: Long,
): Long {
    val difference = deadlineElapsedMillis - nowElapsedMillis
    return if (difference <= 0L) 0L else 1L + (difference - 1L) / 1_000L
}

/** Retain raw timing provenance so expired or briefly missing snapshots cannot restart a deadline. */
internal fun reconcileDownloadCountdown(
    previous: DownloadCountdownEstimate?,
    timing: DownloadTiming?,
    nowEpochMillis: Long,
    nowElapsedMillis: Long,
): DownloadCountdownEstimate? {
    if (timing == null) return previous?.copy(sampledRemainingSeconds = 0L, timingAvailable = false)
    val retained =
        previous?.takeUnless {
            it.acquisitionIdentity != null && timing.acquisitionIdentity != null && it.acquisitionIdentity != timing.acquisitionIdentity
        }
    val absolute = timing.completionEpochMillis
    val relative = timing.remainingSeconds?.takeIf { it > 0 && it <= (Long.MAX_VALUE - nowElapsedMillis) / 1_000L }
    if (absolute == null && relative == null) return retained?.copy(sampledRemainingSeconds = 0L, timingAvailable = false)
    val (deadline, source) =
        when {
            absolute != null && absolute > nowEpochMillis -> {
                val deadline =
                    if (retained?.sourceAbsoluteEpochMillis == absolute && retained.source == DownloadCountdownSource.ABSOLUTE) {
                        retained.deadlineElapsedMillis
                    } else {
                        nowElapsedMillis + (absolute - nowEpochMillis)
                    }
                deadline to DownloadCountdownSource.ABSOLUTE
            }

            absolute != null && retained?.sourceAbsoluteEpochMillis == absolute &&
                retained.source == DownloadCountdownSource.RELATIVE && retained.sourceRelativeSeconds == relative -> {
                retained.deadlineElapsedMillis to DownloadCountdownSource.RELATIVE
            }

            absolute != null && retained != null && relative != null && retained.sourceRelativeSeconds != relative -> {
                (nowElapsedMillis + relative * 1_000L) to DownloadCountdownSource.RELATIVE
            }

            absolute != null -> {
                (retained?.deadlineElapsedMillis?.coerceAtMost(nowElapsedMillis) ?: nowElapsedMillis) to
                    DownloadCountdownSource.ABSOLUTE
            }

            relative != null && retained?.sourceRelativeSeconds == relative -> {
                retained.deadlineElapsedMillis to retained.source
            }

            relative != null -> {
                (nowElapsedMillis + relative * 1_000L) to DownloadCountdownSource.RELATIVE
            }

            else -> {
                return retained?.copy(sampledRemainingSeconds = 0L, timingAvailable = false)
            }
        }
    return DownloadCountdownEstimate(
        sourceAbsoluteEpochMillis = absolute ?: retained?.sourceAbsoluteEpochMillis.takeIf { source == DownloadCountdownSource.ABSOLUTE },
        sourceRelativeSeconds = relative,
        deadlineElapsedMillis = deadline,
        sampledRemainingSeconds = secondsUntilDeadline(deadline, nowElapsedMillis),
        source = source,
        acquisitionIdentity = timing.acquisitionIdentity ?: retained?.acquisitionIdentity,
    )
}

/** Order presentation only; acquisition membership and polling remain owned by toDownloadSections. */
internal fun DownloadSections.sortedForDisplay(): DownloadSections {
    val requested =
        compareByDescending<DownloadDisplayItem> {
            it.request.request.createdAt
                .toEpochMillisOrNull() ?: Long.MIN_VALUE
        }.thenByDescending { it.request.request.requestId }
            .thenBy { it.seasonNumber ?: -1 }
            .thenBy { it.key }
    val available =
        compareByDescending<DownloadDisplayItem> { it.completionEpochMillis() ?: Long.MIN_VALUE }
            .then(requested)
    return copy(
        active = active.sortedWith(requested),
        processing = processing.sortedWith(requested),
        completed = completed.sortedWith(available),
    )
}

internal fun DownloadDisplayItem.completionEpochMillis(): Long? {
    val state = request.request
    return if (seasonNumber != null) {
        state.jellyfinSeasonReadySinceEpochMillis[seasonNumber] ?: state.seasonAvailableSinceEpochMillis[seasonNumber]
    } else {
        state.jellyfinReadySinceEpochMillis ?: state.availableSinceEpochMillis
    }
}

private fun String?.toEpochMillisOrNull(): Long? =
    this?.let { timestamp ->
        runCatching { Instant.parse(timestamp).toEpochMilli() }
            .recoverCatching { OffsetDateTime.parse(timestamp).toInstant().toEpochMilli() }
            .getOrNull()
    }

/** Queue data is authoritative; queue-less requests receive only a short 15-minute grace period. */
internal fun List<SeerrRequestAcquisition>.toDownloadSections(nowEpochMillis: Long = System.currentTimeMillis()): DownloadSections {
    val active = mutableListOf<DownloadDisplayItem>()
    val processing = mutableListOf<DownloadDisplayItem>()
    val completed = mutableListOf<DownloadDisplayItem>()
    forEach { request ->
        val title = request.displayTitle()
        val tvTargets = request.toTvSeasonTargets()
        if (request.acquisition == SeerrAcquisitionState.Queueing) {
            if (request.request.mediaType == SeerrItemType.TV && tvTargets.isNotEmpty()) {
                tvTargets.forEach { target ->
                    processing +=
                        request.queueingRow(
                            key = "${request.request.requestId}_season_${target.seasonNumber}",
                            title = title,
                            seasonNumber = target.seasonNumber,
                        )
                }
            } else {
                val suffix = if (request.request.mediaType == SeerrItemType.MOVIE) "movie" else "tv"
                processing += request.queueingRow("${request.request.requestId}_$suffix", title)
            }
            return@forEach
        }

        if (request.request.mediaType == SeerrItemType.TV && tvTargets.isNotEmpty()) {
            tvTargets.forEach { target ->
                val row = target.toRow(title, nowEpochMillis) ?: return@forEach
                when (row.status) {
                    DownloadStatusLabel.IN_PROGRESS -> active += row

                    DownloadStatusLabel.AVAILABLE -> completed += row

                    DownloadStatusLabel.QUEUEING,
                    DownloadStatusLabel.QUEUED,
                    DownloadStatusLabel.FINISHING,
                    DownloadStatusLabel.PROBLEM,
                    -> processing += row
                }
            }
            return@forEach
        }

        if (request.request.mediaType == SeerrItemType.TV) {
            val unassignedEntries =
                (request.acquisition as? SeerrAcquisitionState.Tv)
                    ?.unassignedEntries
                    .orEmpty()
                    .filter { entry ->
                        entry.status != AcquisitionStatus.PROBLEM &&
                            (
                                entry.presentInQueue ||
                                    (
                                        !entry.observedSuccessfulTransferCompletion &&
                                            entry.absentPollCount <= TV_PROGRESS_GRACE_POLLS
                                    ) ||
                                    entry.observedSuccessfulTransferCompletion
                            )
                    }
            if (unassignedEntries.isNotEmpty()) {
                val aggregate = aggregateAcquisitionEntries(unassignedEntries)
                val row =
                    request.row(
                        key = "${request.request.requestId}_tv",
                        title = title,
                        aggregate = aggregate,
                        completed = false,
                        nowEpochMillis = nowEpochMillis,
                    )
                if (row.status == DownloadStatusLabel.IN_PROGRESS) {
                    active += row
                } else {
                    processing += row
                }
            } else if (request.request.isWithinDownloadsWaitingGrace(nowEpochMillis)) {
                processing += request.row("${request.request.requestId}_tv", title, null, false, nowEpochMillis)
            }
            return@forEach
        }

        val moviePresentation = request.movieCardPresentation()
        if (request.request.mediaType == SeerrItemType.MOVIE && moviePresentation != null) {
            val aggregate = (request.acquisition as? SeerrAcquisitionState.Movie)?.aggregate
            val row =
                request.row(
                    key = "${request.request.requestId}_movie",
                    title = title,
                    aggregate = aggregate,
                    completed = false,
                    nowEpochMillis = nowEpochMillis,
                    mediaPresentation = moviePresentation,
                )
            if (row.status == DownloadStatusLabel.IN_PROGRESS) {
                active += row
            } else {
                processing += row
            }
            return@forEach
        }

        val completedAt = request.request.jellyfinReadySinceEpochMillis ?: request.request.availableSinceEpochMillis
        if (
            request.request.mediaType == SeerrItemType.MOVIE &&
            request.request.jellyfinReadiness.movieReady &&
            completedAt.isWithinDownloadsCompletedWindow(nowEpochMillis)
        ) {
            completed += request.row("${request.request.requestId}_movie", title, null, true, nowEpochMillis)
        }
        if (
            request.request.availability == SeerrAvailability.AVAILABLE ||
            request.request.jellyfinReadiness.movieReady
        ) {
            return@forEach
        }

        if (request.request.isWithinDownloadsWaitingGrace(nowEpochMillis)) {
            processing += request.row("${request.request.requestId}_movie", title, null, false, nowEpochMillis)
        }
    }

    val completedByKey = completed.associateBy { it.key }
    val activeByKey = active.filterNot { it.key in completedByKey }.associateBy { it.key }
    val processingByKey =
        processing
            .filterNot { it.key in completedByKey || it.key in activeByKey }
            .associateBy { it.key }
    val exclusiveActive = activeByKey.values.toList()
    val exclusiveProcessing = processingByKey.values.toList()
    val exclusiveCompleted = completedByKey.values.toList()
    val indices =
        (exclusiveActive + exclusiveProcessing + exclusiveCompleted)
            .mapIndexed { index, item -> item.key to index }
            .toMap()
    return DownloadSections(
        exclusiveActive.map { it.copy(flatIndex = indices.getValue(it.key)) },
        exclusiveProcessing.map { it.copy(flatIndex = indices.getValue(it.key)) },
        exclusiveCompleted.map { it.copy(flatIndex = indices.getValue(it.key)) },
    )
}

private fun TvSeasonTarget.toRow(
    seriesTitle: String?,
    nowEpochMillis: Long,
): DownloadDisplayItem? {
    val mediaPresentation = tvSeasonCardPresentation()
    if (mediaPresentation != null) {
        return DownloadDisplayItem(
            key = "${request.request.requestId}_season_$seasonNumber",
            title = seriesTitle,
            status = mediaPresentation.downloadStatus(),
            progress = mediaPresentation.acquisitionProgress,
            timing =
                mediaPresentation.acquisitionProgress?.let {
                    acquisitionProjection.activeTiming(nowEpochMillis)?.toDownloadTiming(aggregate.timingIdentity())
                },
            completed = false,
            request = request,
            seasonNumber = seasonNumber,
            lifecycle = mediaPresentation.lifecycle,
        )
    }
    val hasAcquisitionEvidence = aggregate?.entries.orEmpty().isNotEmpty()
    val shouldDisplay =
        when (lifecycle) {
            TvSeasonLifecycle.AVAILABLE -> {
                completedAtEpochMillis.isWithinDownloadsCompletedWindow(nowEpochMillis)
            }

            TvSeasonLifecycle.FINISHING -> {
                if (seerrAvailability == SeerrAvailability.AVAILABLE) {
                    completedAtEpochMillis.isWithinDownloadsCompletedWindow(nowEpochMillis)
                } else {
                    true
                }
            }

            TvSeasonLifecycle.IN_PROGRESS -> {
                true
            }

            TvSeasonLifecycle.QUEUED -> {
                hasAcquisitionEvidence || request.request.isWithinDownloadsWaitingGrace(nowEpochMillis)
            }
        }
    if (!shouldDisplay) return null
    val timing = acquisitionProjection.activeTiming(nowEpochMillis)
    return DownloadDisplayItem(
        key = "${request.request.requestId}_season_$seasonNumber",
        title = seriesTitle,
        status =
            when (lifecycle) {
                TvSeasonLifecycle.QUEUED -> DownloadStatusLabel.QUEUED
                TvSeasonLifecycle.IN_PROGRESS -> DownloadStatusLabel.IN_PROGRESS
                TvSeasonLifecycle.FINISHING -> DownloadStatusLabel.FINISHING
                TvSeasonLifecycle.AVAILABLE -> DownloadStatusLabel.AVAILABLE
            },
        progress =
            if (lifecycle == TvSeasonLifecycle.IN_PROGRESS) {
                aggregate
                    ?.progress
                    ?.fraction
                    ?.toFloat()
                    ?.takeIf { it.isFinite() && it > 0f && it < 1f }
            } else {
                null
            },
        timing =
            if (lifecycle == TvSeasonLifecycle.IN_PROGRESS) {
                timing?.toDownloadTiming(aggregate.timingIdentity())
            } else {
                null
            },
        completed = lifecycle == TvSeasonLifecycle.AVAILABLE,
        request = request,
        seasonNumber = seasonNumber,
    )
}

private fun DownloadSections.lazyIndexOf(key: String): Int? {
    var lazyIndex = 0
    for (section in listOf(active, processing, completed)) {
        if (section.isEmpty()) continue
        lazyIndex++
        section.forEach { item ->
            if (item.key == key) return lazyIndex
            lazyIndex++
        }
    }
    return null
}

private fun SeerrRequestAcquisition.row(
    key: String,
    title: String?,
    aggregate: AcquisitionAggregate?,
    completed: Boolean,
    nowEpochMillis: Long,
    seasonNumber: Int? = null,
    mediaPresentation: CardMediaPresentation? = null,
): DownloadDisplayItem =
    DownloadDisplayItem(
        key = key,
        title = title,
        status =
            mediaPresentation?.downloadStatus() ?: when {
                completed -> DownloadStatusLabel.AVAILABLE
                aggregate?.lifecycle != null -> aggregate.lifecycle!!.downloadStatus(aggregate.hasActiveProgress)
                request.status == RequestStatus.FAILURE -> DownloadStatusLabel.PROBLEM
                aggregate == null -> DownloadStatusLabel.QUEUED
                aggregate.isFinishing -> DownloadStatusLabel.FINISHING
                aggregate.hasActiveProgress -> DownloadStatusLabel.IN_PROGRESS
                else -> DownloadStatusLabel.QUEUED
            },
        // Transfer percentage is independent of import/playability; only readiness makes a row completed.
        progress =
            if (mediaPresentation != null) {
                mediaPresentation.acquisitionProgress
            } else if (aggregate?.hasActiveProgress == true && !aggregate.isFinishing) {
                aggregate.progress
                    ?.fraction
                    ?.toFloat()
                    ?.takeIf { it.isFinite() && it > 0f && it < 1f }
            } else {
                null
            },
        timing =
            if (mediaPresentation != null) {
                mediaPresentation.acquisitionProgress?.let { aggregate?.activeTiming(nowEpochMillis) }
            } else {
                aggregate?.activeTiming(nowEpochMillis)
            },
        completed = completed,
        request = this,
        seasonNumber = seasonNumber,
        lifecycle = mediaPresentation?.lifecycle ?: aggregate?.lifecycle,
    )

private fun CardMediaPresentation.downloadStatus(): DownloadStatusLabel =
    lifecycle?.downloadStatus(acquisitionProgress != null) ?: when {
        acquisitionProgress != null -> DownloadStatusLabel.IN_PROGRESS
        acquisitionState == CardAcquisitionState.QUEUEING -> DownloadStatusLabel.QUEUEING
        acquisitionState == CardAcquisitionState.FINISHING -> DownloadStatusLabel.FINISHING
        else -> DownloadStatusLabel.QUEUED
    }

private fun AcquisitionLifecycle.downloadStatus(hasProgress: Boolean): DownloadStatusLabel =
    when {
        health == AcquisitionHealth.ERROR || phase == AcquisitionPhase.WARNING -> {
            DownloadStatusLabel.PROBLEM
        }

        phase == AcquisitionPhase.DOWNLOADING && hasProgress -> {
            DownloadStatusLabel.IN_PROGRESS
        }

        phase in
            setOf(
                AcquisitionPhase.PROCESSING,
                AcquisitionPhase.IMPORT_PENDING,
                AcquisitionPhase.IMPORTING,
                AcquisitionPhase.FINALIZING,
            )
        -> {
            DownloadStatusLabel.FINISHING
        }

        else -> {
            DownloadStatusLabel.QUEUED
        }
    }

private fun SeerrRequestAcquisition.queueingRow(
    key: String,
    title: String?,
    seasonNumber: Int? = null,
): DownloadDisplayItem =
    DownloadDisplayItem(
        key = key,
        title = title,
        status = DownloadStatusLabel.QUEUEING,
        progress = null,
        timing = null,
        completed = false,
        request = this,
        seasonNumber = seasonNumber,
    )

internal fun DownloadDisplayItem.destination(fallbackTitle: String): Destination? {
    val state = request.request
    if (completed) {
        if (state.mediaType == SeerrItemType.MOVIE) {
            state.jellyfinReadiness.movieItemId?.let { id ->
                return Destination.MediaItem(id, BaseItemKind.MOVIE)
            }
        } else if (
            state.mediaType == SeerrItemType.TV &&
            seasonNumber != null &&
            state.jellyfinReadiness.seasonReady(
                seasonNumber,
                state.seasonEpisodeCounts[seasonNumber],
            )
        ) {
            state.jellyfinReadiness.seriesItemId?.let { id ->
                val seasonId = state.jellyfinReadiness.seasonItemIds[seasonNumber]
                return verifiedSeriesDestination(id, seasonId, seasonNumber)
            }
        }
    }
    val discoverItem = state.discoverItem ?: request.toDiscoverItem(title ?: fallbackTitle)
    return discoverItem?.let { Destination.DiscoveredItem(it) }
}

private fun SeerrRequestAcquisition.displayTitle(): String? =
    request.discoverItem?.title ?: when (val state = acquisition) {
        SeerrAcquisitionState.Queueing -> {
            null
        }

        is SeerrAcquisitionState.Movie -> {
            state.aggregate.entries.firstNotNullOfOrNull { it.title }
        }

        is SeerrAcquisitionState.Tv -> {
            state.seasons
                .asSequence()
                .flatMap { it.aggregate.entries.asSequence() }
                .plus(state.unassignedEntries.asSequence())
                .firstNotNullOfOrNull { it.title }
        }

        else -> {
            null
        }
    }

private fun SeerrRequestAcquisition.toDiscoverItem(title: String): DiscoverItem? =
    request.tmdbId?.let { tmdbId ->
        DiscoverItem(
            id = tmdbId,
            type = request.mediaType,
            title = title,
            subtitle = null,
            overview = null,
            availability = request.availability,
            releaseDate = null,
            posterUrl = null,
            backDropUrl = null,
            logoUrl = null,
            jellyfinItemId = null,
        )
    }

private fun AcquisitionAggregate?.timingIdentity(): String? =
    this
        ?.entries
        ?.asSequence()
        ?.filter {
            it.presentInQueue && it.status == AcquisitionStatus.DOWNLOADING &&
                it.hasObservedProgress && it.sizeLeft?.let { left -> left > 0.0 } == true
        }?.mapNotNull { it.downloadId?.takeIf(String::isNotBlank) }
        ?.distinct()
        ?.sorted()
        ?.toList()
        ?.takeIf(List<String>::isNotEmpty)
        ?.joinToString("|")

private fun AcquisitionAggregate.activeTiming(nowEpochMillis: Long): DownloadTiming? {
    lifecycle?.let { if (it.phase != AcquisitionPhase.DOWNLOADING || it.health != AcquisitionHealth.OK) return null }
    if (!hasActiveProgress || isFinishing) return null
    val entry =
        entries.firstOrNull {
            it.presentInQueue &&
                it.status == AcquisitionStatus.DOWNLOADING &&
                it.hasObservedProgress &&
                it.sizeLeft?.let { left -> left > 0.0 } == true
        } ?: return null
    val remaining = entry.timeLeft?.takeUnless { it.isZeroDuration() || it.isBlank() }
    val eta = entry.estimatedCompletionTime?.toLocalEta(nowEpochMillis)
    return DownloadTiming(
        remaining = remaining,
        eta = eta,
        remainingSeconds = remaining.toPositiveCountdownSeconds(),
        completionEpochMillis = entry.estimatedCompletionTime?.toCompletionEpochMillis(),
        acquisitionIdentity = entry.downloadId,
    )
}

private fun TvAcquisitionTiming.toDownloadTiming(acquisitionIdentity: String?): DownloadTiming {
    val relativeSeconds = remaining.toPositiveCountdownSeconds()
    return DownloadTiming(
        remaining = remaining,
        eta =
            etaEpochMillis?.let {
                Instant
                    .ofEpochMilli(it)
                    .atZone(ZoneId.systemDefault())
                    .format(DateTimeFormatter.ofPattern("HH:mm"))
            },
        remainingSeconds = relativeSeconds,
        // The TV projection synthesizes etaEpochMillis from timeLeft; do not mistake that for a fresh absolute estimate.
        completionEpochMillis = etaEpochMillis.takeIf { relativeSeconds == null },
        acquisitionIdentity = acquisitionIdentity,
    )
}

internal fun String?.toPositiveCountdownSeconds(): Long? {
    val parts = this?.trim()?.split(':') ?: return null
    if (parts.size != 3) return null
    val hours = parts[0].toLongOrNull() ?: return null
    val minutes = parts[1].toLongOrNull() ?: return null
    val seconds = parts[2].toLongOrNull() ?: return null
    if (hours < 0 || hours > (Long.MAX_VALUE - 3_599L) / 3_600L || minutes !in 0..59 || seconds !in 0..59) return null
    return (hours * 3_600L + minutes * 60L + seconds).takeIf { it > 0L }
}

private fun String.toCompletionEpochMillis(): Long? =
    runCatching { Instant.parse(this).toEpochMilli() }
        .recoverCatching { OffsetDateTime.parse(this).toInstant().toEpochMilli() }
        .getOrNull()

private fun String.toLocalEta(nowEpochMillis: Long): String? {
    val epochMillis = toCompletionEpochMillis()?.takeIf { it > nowEpochMillis } ?: return null
    return Instant
        .ofEpochMilli(epochMillis)
        .atZone(ZoneId.systemDefault())
        ?.format(DateTimeFormatter.ofPattern("HH:mm"))
}

private fun String?.isZeroDuration(): Boolean = this?.trim() in setOf("00:00:00", "0:00:00", "00:00")

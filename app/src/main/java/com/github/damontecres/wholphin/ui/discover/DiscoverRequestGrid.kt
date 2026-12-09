package com.github.damontecres.wholphin.ui.discover

import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.datastore.core.DataStore
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.github.damontecres.wholphin.data.filter.DiscoverFilter
import com.github.damontecres.wholphin.data.filter.DiscoverFilterBy
import com.github.damontecres.wholphin.data.filter.DiscoverSort
import com.github.damontecres.wholphin.data.filter.DiscoverSortAndDirection
import com.github.damontecres.wholphin.data.filter.FilterValueOption
import com.github.damontecres.wholphin.data.filter.discoverMovieFilters
import com.github.damontecres.wholphin.data.filter.discoverTvFilters
import com.github.damontecres.wholphin.data.model.DiscoverItem
import com.github.damontecres.wholphin.preferences.AppPreferences
import com.github.damontecres.wholphin.services.BackdropService
import com.github.damontecres.wholphin.services.FilterOptionCache
import com.github.damontecres.wholphin.services.NavigationManager
import com.github.damontecres.wholphin.services.SeerrApi
import com.github.damontecres.wholphin.services.SeerrServerRepository
import com.github.damontecres.wholphin.services.SeerrService
import com.github.damontecres.wholphin.ui.components.ErrorMessage
import com.github.damontecres.wholphin.ui.components.LoadingPage
import com.github.damontecres.wholphin.ui.components.ViewOptions
import com.github.damontecres.wholphin.ui.components.ViewOptionsDialog
import com.github.damontecres.wholphin.ui.launchDefault
import com.github.damontecres.wholphin.ui.nav.Destination
import com.github.damontecres.wholphin.util.DataLoadingState
import com.github.damontecres.wholphin.util.DiscoverMovieRequestHandler
import com.github.damontecres.wholphin.util.DiscoverRequestPager
import com.github.damontecres.wholphin.util.DiscoverRequestType
import com.github.damontecres.wholphin.util.DiscoverTvRequestHandler
import com.github.damontecres.wholphin.util.TrendingRequestHandler
import com.github.damontecres.wholphin.util.UpcomingMovieRequestHandler
import com.github.damontecres.wholphin.util.UpcomingTvRequestHandler
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import timber.log.Timber

@HiltViewModel(assistedFactory = DiscoverRequestViewModel.Factory::class)
class DiscoverRequestViewModel
    @AssistedInject
    constructor(
        @param:ApplicationContext private val context: Context,
        private val seerrService: SeerrService,
        val navigationManager: NavigationManager,
        private val api: SeerrApi,
        private val filterOptionCache: FilterOptionCache,
        private val preferences: DataStore<AppPreferences>,
        private val seerrRepository: SeerrServerRepository,
        private val backdropService: BackdropService,
        @Assisted val type: DiscoverRequestType,
        @Assisted startIndex: Int,
        @Assisted initialFilter: DiscoverFilter,
    ) : ViewModel() {
        @AssistedFactory
        interface Factory {
            fun create(
                type: DiscoverRequestType,
                startIndex: Int,
                initialFilter: DiscoverFilter,
            ): DiscoverRequestViewModel
        }

        private val _state = MutableStateFlow(DiscoverRequestState())
        val state: StateFlow<DiscoverRequestState> = _state

        init {
            if (type == DiscoverRequestType.DISCOVER_MOVIES || type == DiscoverRequestType.DISCOVER_TV) {
                viewModelScope.launch {
                    combine(seerrRepository.current, preferences.data) { current, saved ->
                        val owner = current?.let { "${it.server.url}:${it.config.id}:${type.name}" }
                        owner to discoverViewOptions(owner?.let(saved.discoverViewOptionsMap::get))
                    }.collect { (owner, options) ->
                        _state.update { it.copy(viewOptionsOwner = owner, viewOptions = options) }
                    }
                }
            }
        }

        fun saveViewOptions(value: ViewOptions) {
            val owner = state.value.viewOptionsOwner ?: return
            val options = discoverViewOptions(Json.encodeToString(value))
            _state.update { it.copy(viewOptions = options) }
            viewModelScope.launch {
                preferences.updateData { current ->
                    current.toBuilder().putDiscoverViewOptions(owner, Json.encodeToString(options)).build()
                }
            }
        }

        suspend fun updateBackdrop(item: DiscoverItem?) {
            if (item?.backDropUrl.isNullOrBlank()) {
                backdropService.clearBackdrop()
            } else {
                backdropService.submit("discover_${item.type}_${item.id}", item.backDropUrl)
            }
        }

        init {
            viewModelScope.launchDefault {
                val (sortOptions, potentialFilterOptions) =
                    when (type) {
                        DiscoverRequestType.DISCOVER_TV -> DiscoverSort.entries.toList() to discoverTvFilters
                        DiscoverRequestType.DISCOVER_MOVIES -> DiscoverSort.entries.toList() to discoverMovieFilters
                        DiscoverRequestType.TRENDING -> emptyList<DiscoverSort>() to emptyList()
                        DiscoverRequestType.UPCOMING_TV -> emptyList<DiscoverSort>() to emptyList()
                        DiscoverRequestType.UPCOMING_MOVIES -> emptyList<DiscoverSort>() to emptyList()
                        DiscoverRequestType.UNKNOWN -> emptyList<DiscoverSort>() to emptyList()
                    }
                val sortAndDirection =
                    when (type) {
                        DiscoverRequestType.DISCOVER_TV -> DiscoverSortAndDirection()
                        DiscoverRequestType.DISCOVER_MOVIES -> DiscoverSortAndDirection()
                        DiscoverRequestType.TRENDING -> DiscoverSortAndDirection()
                        DiscoverRequestType.UPCOMING_TV -> DiscoverSortAndDirection()
                        DiscoverRequestType.UPCOMING_MOVIES -> DiscoverSortAndDirection()
                        DiscoverRequestType.UNKNOWN -> DiscoverSortAndDirection()
                    }
                val filterOptions =
                    if (potentialFilterOptions.isNotEmpty()) {
                        // If the initial filter includes filtering (eg genres), then don't allow for changing it
                        potentialFilterOptions.filter { it.get(initialFilter) == null }
                    } else {
                        potentialFilterOptions
                    }
                _state.update {
                    it.copy(
                        startIndex = startIndex,
                        sortOptions = sortOptions,
                        filterOptions = filterOptions,
                        sortAndDirection = sortAndDirection,
                    )
                }
                fetchData(sortAndDirection, initialFilter, startIndex)
            }
        }

        private var fetchJob: Job? = null

        private suspend fun fetchData(
            sortAndDirection: DiscoverSortAndDirection,
            filter: DiscoverFilter,
            startIndex: Int = 0,
        ) {
            fetchJob?.cancel()
            try {
                _state.update {
                    it.copy(
                        filter = filter,
                        sortAndDirection = sortAndDirection,
                        loading = DataLoadingState.Loading,
                    )
                }
                val filter = filter.copy(sortBy = sortAndDirection)
                fetchJob =
                    viewModelScope.launchDefault {
                        val pager =
                            when (type) {
                                DiscoverRequestType.DISCOVER_TV -> {
                                    DiscoverRequestPager(
                                        api,
                                        DiscoverTvRequestHandler(filter),
                                        seerrService::createDiscoverItem,
                                        viewModelScope,
                                    )
                                }

                                DiscoverRequestType.DISCOVER_MOVIES -> {
                                    DiscoverRequestPager(
                                        api,
                                        DiscoverMovieRequestHandler(filter),
                                        seerrService::createDiscoverItem,
                                        viewModelScope,
                                    )
                                }

                                DiscoverRequestType.TRENDING -> {
                                    DiscoverRequestPager(
                                        api,
                                        TrendingRequestHandler,
                                        seerrService::createDiscoverItem,
                                        viewModelScope,
                                    )
                                }

                                DiscoverRequestType.UPCOMING_TV -> {
                                    DiscoverRequestPager(
                                        api,
                                        UpcomingTvRequestHandler,
                                        seerrService::createDiscoverItem,
                                        viewModelScope,
                                    )
                                }

                                DiscoverRequestType.UPCOMING_MOVIES -> {
                                    DiscoverRequestPager(
                                        api,
                                        UpcomingMovieRequestHandler,
                                        seerrService::createDiscoverItem,
                                        viewModelScope,
                                    )
                                }

                                DiscoverRequestType.UNKNOWN -> {
                                    throw IllegalArgumentException("Cannot display grid for DiscoverRequestType.UNKNOWN")
                                }
                            }.init(startIndex)
                        _state.update {
                            it.copy(
                                loading = DataLoadingState.Success(pager),
                            )
                        }
                    }
            } catch (ex: CancellationException) {
                throw ex
            } catch (ex: Exception) {
                Timber.e(ex, "Error initializing %s", type)
                _state.update {
                    it.copy(
                        loading = DataLoadingState.Error(ex),
                    )
                }
            }
        }

        fun onSortChange(newSort: DiscoverSortAndDirection) {
            viewModelScope.launchDefault {
                _state.update { it.copy(startIndex = 0) }
                fetchData(newSort, state.value.filter)
            }
        }

        fun onFilterChange(newFilter: DiscoverFilter) {
            viewModelScope.launchDefault {
                _state.update { it.copy(startIndex = 0) }
                fetchData(state.value.sortAndDirection, newFilter)
            }
        }

        suspend fun getPossibleFilterValues(filter: DiscoverFilterBy<*>): List<FilterValueOption> =
            filterOptionCache.getFilterOptionValues(null, filter)
    }

data class DiscoverRequestState(
    val loading: DataLoadingState<List<DiscoverItem?>> = DataLoadingState.Pending,
    val startIndex: Int = 0,
    val sortOptions: List<DiscoverSort> = emptyList(),
    val filterOptions: List<DiscoverFilterBy<*>> = emptyList(),
    val filter: DiscoverFilter = DiscoverFilter(),
    val sortAndDirection: DiscoverSortAndDirection = DiscoverSortAndDirection(),
    val viewOptionsOwner: String? = null,
    val viewOptions: ViewOptions = ViewOptions(),
)

internal fun discoverViewOptions(value: String?): ViewOptions =
    runCatching { value?.let { Json.decodeFromString<ViewOptions>(it) } }.getOrNull()?.let {
        ViewOptions(
            columns = it.columns.coerceIn(1, 12),
            spacing = it.spacing.coerceIn(0, 32),
            showTitles = it.showTitles,
            showBackdrop = it.showBackdrop,
            showDetails = it.showDetails,
        )
    } ?: ViewOptions()

private val discoverDisplayOptions =
    listOf(
        ViewOptions.ViewOptionsColumns,
        ViewOptions.ViewOptionsSpacing,
        ViewOptions.ViewOptionsShowTitles,
        ViewOptions.ViewOptionsBackdrop,
        ViewOptions.ViewOptionsDetailHeader,
        ViewOptions.ViewOptionsReset,
    )

@Composable
fun DiscoverRequestGrid(
    destination: Destination.DiscoverMoreResult,
    showTitle: Boolean,
    showLogos: Boolean = false,
    positionCallback: (columns: Int, position: Int) -> Unit,
    modifier: Modifier = Modifier,
    viewModelKey: String? = null,
    viewModel: DiscoverRequestViewModel =
        hiltViewModel<DiscoverRequestViewModel, DiscoverRequestViewModel.Factory>(
            key = viewModelKey,
            creationCallback = {
                it.create(
                    destination.type,
                    destination.startIndex,
                    destination.initialFilter,
                )
            },
        ),
) {
    val quickMovieRequest = LocalQuickMovieRequest.current
    val state by viewModel.state.collectAsState()

    var showHeader by rememberSaveable { mutableStateOf(state.startIndex < 6) }
    var showViewOptions by remember { mutableStateOf(false) }
    var focusedIndex by remember(state.loading) { mutableIntStateOf(state.startIndex) }
    val focusedItem = (state.loading as? DataLoadingState.Success)?.data?.getOrNull(focusedIndex)
    LaunchedEffect(focusedItem?.type, focusedItem?.id, focusedItem?.backDropUrl, state.viewOptions.showBackdrop, state.viewOptionsOwner) {
        if (destination.type == DiscoverRequestType.DISCOVER_MOVIES || destination.type == DiscoverRequestType.DISCOVER_TV) {
            viewModel.updateBackdrop(focusedItem.takeIf { state.viewOptions.showBackdrop && state.viewOptionsOwner != null })
        }
    }
    Column(
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = modifier,
    ) {
        DiscoverGridHeader(
            showHeader = showHeader,
            showTitle = showTitle,
            title =
                destination.titleOverride?.getString()
                    ?: stringResource(destination.type.stringRes),
            sortAndDirection = state.sortAndDirection,
            onSortChange = viewModel::onSortChange,
            sortOptions = state.sortOptions,
            getPossibleFilterValues = viewModel::getPossibleFilterValues,
            onClickShowViewOptions = { showViewOptions = true },
            showViewOptionsButton = state.viewOptionsOwner != null,
            currentFilter = state.filter,
            filterOptions = state.filterOptions,
            onFilterChange = viewModel::onFilterChange,
            modifier = Modifier.fillMaxWidth(),
        )
        val gridFocusRequester = remember { FocusRequester() }
        DiscoverPosterGrid(
            state = state.loading,
            initialPosition = state.startIndex,
            itemForCard = { it },
            onClickItem = { _, item -> viewModel.navigationManager.navigateToSeerrItem(item) },
            onLongClickItem = { _, item ->
                quickMovieRequest.open(item, onOpenDetails = { viewModel.navigationManager.navigateToSeerrItem(item) })
            },
            gridFocusRequester = gridFocusRequester,
            positionCallback = { columns, index ->
                focusedIndex = index
                showHeader = index < columns
                positionCallback.invoke(columns, index)
            },
            modifier = Modifier.fillMaxSize(),
            columns = state.viewOptions.columns,
            spacing = state.viewOptions.spacing.dp,
            showTitles = state.viewOptions.showTitles,
            showDetails = state.viewOptions.showDetails,
            showLogos = showLogos,
        )
    }
    if (showViewOptions) {
        ViewOptionsDialog(
            viewOptions = state.viewOptions,
            defaultViewOptions = ViewOptions(),
            optionsOverride = discoverDisplayOptions,
            onViewOptionsChange = viewModel::saveViewOptions,
            onDismissRequest = { showViewOptions = false },
        )
    }
}

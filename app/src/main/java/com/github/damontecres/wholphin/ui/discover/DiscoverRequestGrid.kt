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
import com.github.damontecres.wholphin.R
import com.github.damontecres.wholphin.data.ServerRepository
import com.github.damontecres.wholphin.data.filter.DiscoverFilter
import com.github.damontecres.wholphin.data.filter.DiscoverFilterBy
import com.github.damontecres.wholphin.data.filter.DiscoverSort
import com.github.damontecres.wholphin.data.filter.DiscoverSortAndDirection
import com.github.damontecres.wholphin.data.filter.FilterValueOption
import com.github.damontecres.wholphin.data.filter.discoverMovieFilters
import com.github.damontecres.wholphin.data.filter.discoverTvFilters
import com.github.damontecres.wholphin.data.model.DiscoverDisplayInfo
import com.github.damontecres.wholphin.data.model.DiscoverItem
import com.github.damontecres.wholphin.data.model.JellyfinUser
import com.github.damontecres.wholphin.data.model.SeerrAuthMethod
import com.github.damontecres.wholphin.preferences.AppPreferences
import com.github.damontecres.wholphin.services.BackdropService
import com.github.damontecres.wholphin.services.CurrentSeerr
import com.github.damontecres.wholphin.services.FilterOptionCache
import com.github.damontecres.wholphin.services.KeyValueService
import com.github.damontecres.wholphin.services.NavigationManager
import com.github.damontecres.wholphin.services.SeerrApi
import com.github.damontecres.wholphin.services.SeerrConnectionStatus
import com.github.damontecres.wholphin.services.SeerrServerRepository
import com.github.damontecres.wholphin.services.SeerrService
import com.github.damontecres.wholphin.ui.components.ErrorMessage
import com.github.damontecres.wholphin.ui.components.LoadingPage
import com.github.damontecres.wholphin.ui.components.ViewOptions
import com.github.damontecres.wholphin.ui.components.ViewOptionsDialog
import com.github.damontecres.wholphin.ui.detail.discover.canManageDiscoverBlocklist
import com.github.damontecres.wholphin.ui.launchDefault
import com.github.damontecres.wholphin.ui.launchIO
import com.github.damontecres.wholphin.ui.nav.Destination
import com.github.damontecres.wholphin.util.DataLoadingState
import com.github.damontecres.wholphin.util.DiscoverMovieRequestHandler
import com.github.damontecres.wholphin.util.DiscoverRequestPager
import com.github.damontecres.wholphin.util.DiscoverRequestType
import com.github.damontecres.wholphin.util.DiscoverTvRequestHandler
import com.github.damontecres.wholphin.util.TrendingRequestHandler
import com.github.damontecres.wholphin.util.UpcomingMovieRequestHandler
import com.github.damontecres.wholphin.util.UpcomingTvRequestHandler
import com.github.damontecres.wholphin.util.successValue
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
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import timber.log.Timber
import java.security.MessageDigest
import java.util.UUID
import java.util.concurrent.atomic.AtomicLong

@HiltViewModel(assistedFactory = DiscoverRequestViewModel.Factory::class)
class DiscoverRequestViewModel
    @AssistedInject
    constructor(
        @param:ApplicationContext private val context: Context,
        private val seerrService: SeerrService,
        private val seerrServerRepository: SeerrServerRepository,
        private val serverRepository: ServerRepository,
        val navigationManager: NavigationManager,
        private val api: SeerrApi,
        private val filterOptionCache: FilterOptionCache,
        private val preferences: DataStore<AppPreferences>,
        private val seerrRepository: SeerrServerRepository,
        private val backdropService: BackdropService,
        private val keyValueService: KeyValueService,
        @Assisted val type: DiscoverRequestType,
        @Assisted startIndex: Int,
        @Assisted private val initialFilter: DiscoverFilter,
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
        private var fetchJob: Job? = null
        private val fetchEpoch = AtomicLong()

        private fun discoverDisplayKey(
            serverUrl: String,
            jellyfinServerId: UUID,
            userId: Int?,
        ) = discoverDisplayStorageKey(type, serverUrl, jellyfinServerId, userId, initialFilter)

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
                val initialUser = serverRepository.currentUser ?: return@launchDefault
                val initialSession = seerrServerRepository.current.firstOrNull() ?: return@launchDefault
                val initialClient = api.api
                if (initialUser.rowId != initialSession.user.jellyfinUserRowId) return@launchDefault
                val displayInfo =
                    if (type == DiscoverRequestType.DISCOVER_TV || type == DiscoverRequestType.DISCOVER_MOVIES) {
                        keyValueService
                            .get(
                                userId = initialUser.id,
                                key = discoverDisplayKey(initialSession.server.url, initialUser.serverId, initialSession.config.id),
                                DiscoverDisplayInfo(
                                    sort = DiscoverSortAndDirection(),
                                    filter = DiscoverFilter(),
                                ),
                            ).firstOrNull()
                    } else {
                        null
                    }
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
                        DiscoverRequestType.DISCOVER_TV,
                        DiscoverRequestType.DISCOVER_MOVIES,
                        -> displayInfo?.sort ?: DiscoverSortAndDirection()

                        DiscoverRequestType.TRENDING,
                        DiscoverRequestType.UPCOMING_TV,
                        DiscoverRequestType.UPCOMING_MOVIES,
                        DiscoverRequestType.UNKNOWN,
                        -> DiscoverSortAndDirection()
                    }
                val filter =
                    when (type) {
                        DiscoverRequestType.DISCOVER_TV,
                        DiscoverRequestType.DISCOVER_MOVIES,
                        -> preserveInitialDiscoverFilters(displayInfo?.filter ?: DiscoverFilter(), initialFilter)

                        DiscoverRequestType.TRENDING,
                        DiscoverRequestType.UPCOMING_TV,
                        DiscoverRequestType.UPCOMING_MOVIES,
                        DiscoverRequestType.UNKNOWN,
                        -> initialFilter
                    }

                if (serverRepository.currentUser?.rowId != initialUser.rowId ||
                    seerrServerRepository.current.firstOrNull() != initialSession || api.api !== initialClient
                ) {
                    return@launchDefault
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
                        filter = filter,
                    )
                }
                fetchData(sortAndDirection, filter, startIndex)
            }
        }

        init {
            viewModelScope.launch {
                combine(serverRepository.currentUserFlow, seerrServerRepository.current) { user, session ->
                    discoverSessionOwner(user, session)
                }.distinctUntilChanged()
                    .drop(1)
                    .collect { owner ->
                        fetchEpoch.incrementAndGet()
                        fetchJob?.cancel()
                        _state.update { state -> state.copy(loading = DataLoadingState.Pending, startIndex = 0) }
                        if (owner != null) {
                            val user = serverRepository.currentUser ?: return@collect
                            val session = seerrServerRepository.current.firstOrNull() ?: return@collect
                            if (discoverSessionOwner(user, session) != owner) return@collect
                            val saved =
                                if (type == DiscoverRequestType.DISCOVER_TV || type == DiscoverRequestType.DISCOVER_MOVIES) {
                                    keyValueService
                                        .get(
                                            user.id,
                                            discoverDisplayKey(session.server.url, user.serverId, session.config.id),
                                            DiscoverDisplayInfo(DiscoverSortAndDirection(), DiscoverFilter()),
                                        ).firstOrNull()
                                } else {
                                    null
                                }
                            if (discoverSessionOwner(serverRepository.currentUser, seerrServerRepository.current.firstOrNull()) != owner) {
                                return@collect
                            }
                            val sort = saved?.sort ?: DiscoverSortAndDirection()
                            val filter = preserveInitialDiscoverFilters(saved?.filter ?: DiscoverFilter(), initialFilter)
                            _state.update { state -> state.copy(sortAndDirection = sort, filter = filter) }
                            fetchData(sort, filter)
                        }
                    }
            }
        }

        private suspend fun fetchData(
            sortAndDirection: DiscoverSortAndDirection,
            filter: DiscoverFilter,
            startIndex: Int = 0,
        ) {
            val epoch = fetchEpoch.incrementAndGet()
            fetchJob?.cancel()
            try {
                seerrServerRepository.refreshSettings()
                val server = seerrServerRepository.current.first() ?: return
                if (epoch != fetchEpoch.get()) return
                val hideBlocklisted =
                    !server.canManageDiscoverBlocklist(serverRepository.currentUser?.rowId) ||
                        server.serverConfig.hideBlocklisted == true
                val owner = discoverSessionOwner(serverRepository.currentUser, server) ?: return
                val client = api.api
                val isCurrentSession = {
                    discoverSessionOwner(
                        serverRepository.currentUser,
                        (seerrServerRepository.connection.value.connection as? SeerrConnectionStatus.Success)?.current,
                    ) == owner && api.api === client
                }
                if (!isCurrentSession()) return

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
                        try {
                            val pager =
                                when (type) {
                                    DiscoverRequestType.DISCOVER_TV -> {
                                        DiscoverRequestPager(
                                            api,
                                            DiscoverTvRequestHandler(filter),
                                            seerrService::createDiscoverItem,
                                            viewModelScope,
                                            hideBlocklistedItems = hideBlocklisted,
                                            isCurrent = isCurrentSession,
                                        )
                                    }

                                    DiscoverRequestType.DISCOVER_MOVIES -> {
                                        DiscoverRequestPager(
                                            api,
                                            DiscoverMovieRequestHandler(filter),
                                            seerrService::createDiscoverItem,
                                            viewModelScope,
                                            hideBlocklistedItems = hideBlocklisted,
                                            isCurrent = isCurrentSession,
                                        )
                                    }

                                    DiscoverRequestType.TRENDING -> {
                                        DiscoverRequestPager(
                                            api,
                                            TrendingRequestHandler,
                                            seerrService::createDiscoverItem,
                                            viewModelScope,
                                            hideBlocklistedItems = hideBlocklisted,
                                            isCurrent = isCurrentSession,
                                        )
                                    }

                                    DiscoverRequestType.UPCOMING_TV -> {
                                        DiscoverRequestPager(
                                            api,
                                            UpcomingTvRequestHandler,
                                            seerrService::createDiscoverItem,
                                            viewModelScope,
                                            hideBlocklistedItems = hideBlocklisted,
                                            isCurrent = isCurrentSession,
                                        )
                                    }

                                    DiscoverRequestType.UPCOMING_MOVIES -> {
                                        DiscoverRequestPager(
                                            api,
                                            UpcomingMovieRequestHandler,
                                            seerrService::createDiscoverItem,
                                            viewModelScope,
                                            hideBlocklistedItems = hideBlocklisted,
                                            isCurrent = isCurrentSession,
                                        )
                                    }

                                    DiscoverRequestType.UNKNOWN -> {
                                        throw IllegalArgumentException("Cannot display grid for DiscoverRequestType.UNKNOWN")
                                    }
                                }.init(startIndex)
                            if (epoch != fetchEpoch.get() || !isCurrentSession()) return@launchDefault
                            _state.update {
                                it.copy(
                                    loading = DataLoadingState.Success(pager),
                                )
                            }
                        } catch (ex: CancellationException) {
                            throw ex
                        } catch (ex: Exception) {
                            if (epoch == fetchEpoch.get() && seerrServerRepository.current.firstOrNull() == server) {
                                Timber.e(ex, "Error initializing %s", type)
                                _state.update { it.copy(loading = DataLoadingState.Error(ex)) }
                            }
                        }
                    }
            } catch (ex: CancellationException) {
                throw ex
            } catch (ex: Exception) {
                Timber.e(ex, "Error initializing %s", type)
                if (epoch == fetchEpoch.get()) _state.update { it.copy(loading = DataLoadingState.Error(ex)) }
            }
        }

        fun retry() {
            viewModelScope.launchDefault { fetchData(state.value.sortAndDirection, state.value.filter, state.value.startIndex) }
        }

        fun onSortChange(newSort: DiscoverSortAndDirection) {
            viewModelScope.launchDefault {
                _state.update { it.copy(startIndex = 0) }
                updateSortAndFilter(newSort, state.value.filter)
                fetchData(newSort, state.value.filter)
            }
        }

        fun onFilterChange(newFilter: DiscoverFilter) {
            viewModelScope.launchDefault {
                _state.update { it.copy(startIndex = 0) }
                updateSortAndFilter(state.value.sortAndDirection, newFilter)
                fetchData(state.value.sortAndDirection, newFilter)
            }
        }

        private fun updateSortAndFilter(
            newSort: DiscoverSortAndDirection,
            newFilter: DiscoverFilter,
        ) {
            val owner = (seerrServerRepository.connection.value.connection as? SeerrConnectionStatus.Success)?.current ?: return
            val jellyfinUser = serverRepository.currentUser ?: return
            if (jellyfinUser.rowId != owner.user.jellyfinUserRowId) return
            viewModelScope.launchIO {
                if (type == DiscoverRequestType.DISCOVER_TV || type == DiscoverRequestType.DISCOVER_MOVIES) {
                    if (seerrServerRepository.current.firstOrNull() != owner ||
                        serverRepository.currentUser?.rowId != jellyfinUser.rowId
                    ) {
                        return@launchIO
                    }
                    val displayInfo = DiscoverDisplayInfo(newSort, newFilter)
                    keyValueService.save(
                        jellyfinUser.id,
                        discoverDisplayKey(owner.server.url, jellyfinUser.serverId, owner.config.id),
                        displayInfo,
                    )
                }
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
        val pager = state.loading.successValue as? DiscoverRequestPager<*>
        val pageFailure = pager?.pageFailure
        DiscoverPosterGrid(
            state = pageFailure?.let { DataLoadingState.Error(it.second) } ?: state.loading,
            totalItems =
                pager?.let {
                    if (it.hasKnownTotal) it.size else -1
                },
            initialPosition = focusedIndex,
            onRetry = { if (pager?.pageFailure != null) pager.retryFailedPage() else viewModel.retry() },
            onRefreshEmpty = viewModel::retry,
            emptyRefreshLabel = R.string.retry,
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

private data class DiscoverSessionOwner(
    val serverUrl: String,
    val jellyfinServerId: UUID,
    val jellyfinUserRowId: Int,
    val seerrUserId: Int,
    val authMethod: SeerrAuthMethod,
    val permissions: Int?,
    val hideBlocklisted: Boolean?,
)

private fun discoverSessionOwner(
    user: JellyfinUser?,
    session: CurrentSeerr?,
): DiscoverSessionOwner? {
    if (user == null || session == null || user.rowId != session.user.jellyfinUserRowId) return null
    return DiscoverSessionOwner(
        session.server.url,
        user.serverId,
        user.rowId,
        session.config.id,
        session.user.authMethod,
        session.config.permissions,
        session.serverConfig.hideBlocklisted,
    )
}

internal fun discoverDisplayStorageKey(
    type: DiscoverRequestType,
    serverUrl: String,
    jellyfinServerId: UUID,
    userId: Int?,
    initial: DiscoverFilter,
): String {
    val serverIdentity =
        MessageDigest
            .getInstance("SHA-256")
            .digest(serverUrl.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it.toInt() and 0xff) }
    return "discover_display_${type.name}_${jellyfinServerId}_${serverIdentity}_${userId}_${Json.encodeToString(initial)}"
}

internal fun preserveInitialDiscoverFilters(
    saved: DiscoverFilter,
    initial: DiscoverFilter,
): DiscoverFilter =
    saved.copy(
        language = initial.language ?: saved.language,
        genreIds = initial.genreIds ?: saved.genreIds,
        networkIds = initial.networkIds ?: saved.networkIds,
        keywordIds = initial.keywordIds ?: saved.keywordIds,
        excludeKeywordIds = initial.excludeKeywordIds ?: saved.excludeKeywordIds,
        sortBy = initial.sortBy ?: saved.sortBy,
        withRuntimeGte = initial.withRuntimeGte ?: saved.withRuntimeGte,
        withRuntimeLte = initial.withRuntimeLte ?: saved.withRuntimeLte,
        voteAverageGte = initial.voteAverageGte ?: saved.voteAverageGte,
        voteAverageLte = initial.voteAverageLte ?: saved.voteAverageLte,
        voteCountGte = initial.voteCountGte ?: saved.voteCountGte,
        voteCountLte = initial.voteCountLte ?: saved.voteCountLte,
        watchRegion = initial.watchRegion ?: saved.watchRegion,
        status = initial.status ?: saved.status,
        certification = initial.certification ?: saved.certification,
    )

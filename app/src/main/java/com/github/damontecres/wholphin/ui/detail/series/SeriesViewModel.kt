package com.github.damontecres.wholphin.ui.detail.series

import android.content.Context
import android.widget.Toast
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.github.damontecres.wholphin.R
import com.github.damontecres.wholphin.api.seerr.TvRequestOutcome
import com.github.damontecres.wholphin.api.seerr.model.TvDetails
import com.github.damontecres.wholphin.data.ChosenStreams
import com.github.damontecres.wholphin.data.ExtrasItem
import com.github.damontecres.wholphin.data.ItemPlaybackRepository
import com.github.damontecres.wholphin.data.ServerRepository
import com.github.damontecres.wholphin.data.model.BaseItem
import com.github.damontecres.wholphin.data.model.CatalogMediaType
import com.github.damontecres.wholphin.data.model.DiscoverItem
import com.github.damontecres.wholphin.data.model.ItemPlayback
import com.github.damontecres.wholphin.data.model.LocalMediaType
import com.github.damontecres.wholphin.data.model.MediaKey
import com.github.damontecres.wholphin.data.model.Person
import com.github.damontecres.wholphin.data.model.SeasonIntegrityExpectation
import com.github.damontecres.wholphin.data.model.Trailer
import com.github.damontecres.wholphin.data.model.toSeerrRequestAcquisition
import com.github.damontecres.wholphin.preferences.AppPreferences
import com.github.damontecres.wholphin.services.BackdropService
import com.github.damontecres.wholphin.services.EnhancedCapability
import com.github.damontecres.wholphin.services.EnhancedFeatureGate
import com.github.damontecres.wholphin.services.ExtrasService
import com.github.damontecres.wholphin.services.FavoriteWatchManager
import com.github.damontecres.wholphin.services.IntegrityState
import com.github.damontecres.wholphin.services.MediaManagementService
import com.github.damontecres.wholphin.services.MediaProductState
import com.github.damontecres.wholphin.services.MediaProductStateCoordinator
import com.github.damontecres.wholphin.services.NavigationManager
import com.github.damontecres.wholphin.services.PeopleFavorites
import com.github.damontecres.wholphin.services.SeasonIntegrityService
import com.github.damontecres.wholphin.services.SeasonMediaAlias
import com.github.damontecres.wholphin.services.SeerrAcquisitionTracker
import com.github.damontecres.wholphin.services.SeerrServerRepository
import com.github.damontecres.wholphin.services.SeerrService
import com.github.damontecres.wholphin.services.ServerReportService
import com.github.damontecres.wholphin.services.StreamChoiceService
import com.github.damontecres.wholphin.services.ThemeSongPlayer
import com.github.damontecres.wholphin.services.TrailerService
import com.github.damontecres.wholphin.services.UserPreferencesService
import com.github.damontecres.wholphin.services.deleteItem
import com.github.damontecres.wholphin.services.permitsRequest
import com.github.damontecres.wholphin.ui.ItemRowFields
import com.github.damontecres.wholphin.ui.SlimItemFields
import com.github.damontecres.wholphin.ui.cards.CardMediaPresentation
import com.github.damontecres.wholphin.ui.cards.tvSeasonCardPresentation
import com.github.damontecres.wholphin.ui.detail.discover.RequestSeason
import com.github.damontecres.wholphin.ui.detail.discover.SeerrRequestData
import com.github.damontecres.wholphin.ui.detail.discover.TvRequest
import com.github.damontecres.wholphin.ui.detail.discover.isRequestable
import com.github.damontecres.wholphin.ui.detail.discover.toRequestSeasons
import com.github.damontecres.wholphin.ui.equalsNotNull
import com.github.damontecres.wholphin.ui.gt
import com.github.damontecres.wholphin.ui.launchDefault
import com.github.damontecres.wholphin.ui.launchIO
import com.github.damontecres.wholphin.ui.letNotEmpty
import com.github.damontecres.wholphin.ui.lt
import com.github.damontecres.wholphin.ui.nav.Destination
import com.github.damontecres.wholphin.ui.showToast
import com.github.damontecres.wholphin.ui.toBaseItems
import com.github.damontecres.wholphin.util.ApiRequestPager
import com.github.damontecres.wholphin.util.BlockingList
import com.github.damontecres.wholphin.util.DataLoadingState
import com.github.damontecres.wholphin.util.ExceptionHandler
import com.github.damontecres.wholphin.util.GetEpisodesRequestHandler
import com.github.damontecres.wholphin.util.GetItemsRequestHandler
import com.github.damontecres.wholphin.util.LoadingState
import com.github.damontecres.wholphin.util.WholphinDispatchers
import com.github.damontecres.wholphin.util.successValue
import com.google.common.cache.CacheBuilder
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.jellyfin.sdk.api.client.ApiClient
import org.jellyfin.sdk.api.client.extensions.libraryApi
import org.jellyfin.sdk.api.client.extensions.showApi
import org.jellyfin.sdk.model.api.BaseItemKind
import org.jellyfin.sdk.model.api.ItemFields
import org.jellyfin.sdk.model.api.ItemSortBy
import org.jellyfin.sdk.model.api.MediaStreamType
import org.jellyfin.sdk.model.api.SortOrder
import org.jellyfin.sdk.model.api.request.GetEpisodesRequest
import org.jellyfin.sdk.model.api.request.GetItemsRequest
import org.jellyfin.sdk.model.api.request.GetSimilarItemsRequest
import timber.log.Timber
import java.time.LocalDate
import java.util.UUID

@HiltViewModel(assistedFactory = SeriesViewModel.Factory::class)
class SeriesViewModel
    @AssistedInject
    constructor(
        private val api: ApiClient,
        @param:ApplicationContext val context: Context,
        val serverRepository: ServerRepository,
        private val navigationManager: NavigationManager,
        private val itemPlaybackRepository: ItemPlaybackRepository,
        private val themeSongPlayer: ThemeSongPlayer,
        private val favoriteWatchManager: FavoriteWatchManager,
        private val peopleFavorites: PeopleFavorites,
        private val trailerService: TrailerService,
        private val extrasService: ExtrasService,
        val streamChoiceService: StreamChoiceService,
        val serverReportService: ServerReportService,
        val subtitleIssueReportService: com.github.damontecres.wholphin.services.SubtitleIssueReportService,
        private val userPreferencesService: UserPreferencesService,
        private val backdropService: BackdropService,
        private val seerrService: SeerrService,
        private val seasonIntegrityService: SeasonIntegrityService,
        private val mediaProductStateCoordinator: MediaProductStateCoordinator,
        private val seerrAcquisitionTracker: SeerrAcquisitionTracker,
        private val enhancedFeatureGate: EnhancedFeatureGate,
        private val seerrServerRepository: SeerrServerRepository,
        private val mediaManagementService: MediaManagementService,
        @Assisted val seriesId: UUID,
        @Assisted val seasonEpisodeIds: SeasonEpisodeIds?,
        @Assisted val seriesPageType: SeriesPageType,
    ) : ViewModel() {
        fun startAcquisitionObservation() {
            seerrAcquisitionTracker.setProgressVisible("series-$seriesId", true)
            seerrAcquisitionTracker.refreshNow()
        }

        fun stopAcquisitionObservation() {
            seerrAcquisitionTracker.setProgressVisible("series-$seriesId", false)
        }

        @AssistedFactory
        interface Factory {
            fun create(
                seriesId: UUID,
                seasonEpisodeIds: SeasonEpisodeIds?,
                seriesPageType: SeriesPageType,
            ): SeriesViewModel
        }

        private val _state = MutableStateFlow(SeriesState())
        val state: StateFlow<SeriesState> = _state
        val seerrActive = seerrService.active

        val position = MutableStateFlow(SeriesOverviewPosition(0, 0))

        val requestEnabled =
            seerrServerRepository.current
                .map { it?.requestTvEnabled ?: false }
                .stateIn(viewModelScope, SharingStarted.Eagerly, false)

        val request4kEnabled =
            seerrServerRepository.current
                .map { it?.request4kTvEnabled ?: false }
                .stateIn(viewModelScope, SharingStarted.Eagerly, false)

        init {
            viewModelScope.launchIO {
                Timber.v("Start")
                addCloseable { themeSongPlayer.stop() }
                val series =
                    try {
                        api.libraryApi
                            .getItem(seriesId)
                            .content
                            .let { BaseItem(it) }
                    } catch (ex: CancellationException) {
                        throw ex
                    } catch (ex: Exception) {
                        Timber.e(ex, "Error fetching series %s", seriesId)
                        _state.update { it.copy(series = DataLoadingState.Error(ex)) }
                        return@launchIO
                    }
                viewModelScope.launchDefault {
                    mediaManagementService.collectCanDelete(flowOf(series)) { canDelete ->
                        _state.update { it.copy(canDeleteSeries = canDelete) }
                    }
                }
                backdropService.submit(series)

                val seasonsDeferred = getSeasons(series, seasonEpisodeIds?.seasonNumber)

                val episodeListDeferred =
                    if (seriesPageType == SeriesPageType.OVERVIEW) {
                        viewModelScope.async(WholphinDispatchers.IO) {
                            if (seasonEpisodeIds != null) {
                                loadEpisodesInternal(
                                    seasonEpisodeIds.seasonId,
                                    seasonEpisodeIds.seasonNumber,
                                    seasonEpisodeIds.episodeId,
                                    seasonEpisodeIds.episodeNumber,
                                )
                            } else {
                                seasonsDeferred.await().firstOrNull()?.let {
                                    loadEpisodesInternal(
                                        it.id,
                                        it.indexNumber,
                                        null,
                                        null,
                                    )
                                } ?: EpisodeList.Error(message = "Could not determine season")
                            }
                        }
                    } else {
                        CompletableDeferred(value = EpisodeList.Loading)
                    }
                val (seasons, episodes) =
                    try {
                        val seasons = seasonsDeferred.await()
                        val episodes = episodeListDeferred.await()
                        seasons to episodes
                    } catch (ex: CancellationException) {
                        throw ex
                    } catch (ex: Exception) {
                        Timber.e(ex, "Exception fetching seasons/episodes for series %s", seriesId)
                        _state.update { it.copy(series = DataLoadingState.Error(ex)) }
                        return@launchIO
                    }
                Timber.v("Done")

                if (seriesPageType == SeriesPageType.OVERVIEW && seasonEpisodeIds != null) {
                    viewModelScope.launchIO {
                        val index =
                            seasons.indexOfFirst { season ->
                                checkNumberOrId(
                                    seasonEpisodeIds.seasonNumber,
                                    seasonEpisodeIds.seasonId,
                                    season?.indexNumber,
                                    season?.id,
                                )
                            }
                        Timber.v("Got initial season index: $index")
                        position.update {
                            it.copy(seasonTabIndex = index.coerceAtLeast(0))
                        }
                    }
                    viewModelScope.launchIO {
                        val extras = extrasService.getExtras(seasonEpisodeIds.seasonId)
                        _state.update { it.copy(extras = extras) }
                    }
                }
                val remoteTrailers = trailerService.getRemoteTrailers(series)
                this@SeriesViewModel.position.update {
                    it.copy(
                        episodeRowIndex =
                            (episodes as? EpisodeList.Success)?.initialEpisodeIndex ?: 0,
                    )
                }
                _state.update {
                    it.copy(
                        series = DataLoadingState.Success(series),
                        seasons = seasons,
                        episodes = episodes,
                        trailers = remoteTrailers,
                    )
                }

                if (seriesPageType == SeriesPageType.DETAILS) {
                    publishBaseDetailsSeasons(seasons)
                    viewModelScope.launchIO {
                        trailerService.getLocalTrailers(series).letNotEmpty { localTrailers ->
                            _state.update { it.copy(trailers = localTrailers + remoteTrailers) }
                        }
                    }
                    viewModelScope.launchIO {
                        val people = peopleFavorites.getPeopleFor(series)
                        _state.update { it.copy(people = people) }
                    }
                    viewModelScope.launchIO {
                        val extras = extrasService.getExtras(series.id)
                        _state.update { it.copy(extras = extras) }
                    }
                    viewModelScope.launchIO {
                        try {
                            val collections =
                                api.libraryApi
                                    .getItemCollections(
                                        itemId = seriesId,
                                        fields = SlimItemFields,
                                    ).toBaseItems()
                            _state.update { it.copy(collections = collections) }
                        } catch (ex: CancellationException) {
                            throw ex
                        } catch (ex: Exception) {
                            Timber.e(ex, "Error fetching collections for series %s", seriesId)
                        }
                    }
                    if (state.value.similar.isEmpty()) {
                        viewModelScope.launchIO {
                            val similar =
                                api.libraryApi
                                    .getSimilarItems(
                                        GetSimilarItemsRequest(
                                            userId = serverRepository.currentUser?.id,
                                            itemId = seriesId,
                                            fields = ItemRowFields,
                                            limit = 25,
                                        ),
                                    ).content.items
                                    .map { BaseItem(it, true) }
                            _state.update { it.copy(similar = similar) }
                        }
                    }
                    viewModelScope.launchIO {
                        val results = seerrService.similar(series).orEmpty()
                        _state.update { it.copy(discovered = results) }
                    }
                    viewModelScope.launchIO {
                        combine(
                            seerrActive,
                            enhancedFeatureGate.observe(EnhancedCapability.MISSING_SEASONS),
                        ) { active, enhanced -> active to enhanced }.collectLatest { (active, enhanced) ->
                            if (!enhanced) {
                                publishBaseDetailsSeasons(state.value.seasons)
                                return@collectLatest
                            }
                            refreshSeerrDetails(series, active)
                        }
                    }
                }
                mediaManagementService.deletedItemFlow
                    .onEach { deletedItem ->
                        if (deletedItem.item.data.seriesId == seriesId) {
                            Timber.d(
                                "Item %s deleted from series %s",
                                deletedItem.item.id,
                                seriesId,
                            )
                            val seasons = getSeasons(series, seasonEpisodeIds?.seasonNumber).await()
                            _state.update { it.copy(seasons = seasons) }
                            updateDetailsProjection(seasons, state.value.seerrTvDetails)
                        }
                    }.catch { ex ->
                        Timber.e(ex, "Error refreshing after deleted item")
                    }.launchIn(viewModelScope)
            }
        }

        internal suspend fun refreshSeerrDetails(
            series: BaseItem,
            active: Boolean,
        ) {
            val tv =
                if (active) {
                    try {
                        seerrService.getTvSeries(series)
                    } catch (ex: CancellationException) {
                        throw ex
                    } catch (ex: Exception) {
                        Timber.e(ex)
                        null
                    }
                } else {
                    null
                }
            updateSeerrDetails(state.value.seasons, tv)
        }

        private suspend fun updateSeerrDetails(
            seasons: List<BaseItem?>,
            seerrDetails: TvDetails?,
            refreshExpectations: Boolean = false,
        ) {
            if (!enhancedFeatureGate.isEnabled(EnhancedCapability.MISSING_SEASONS)) {
                publishBaseDetailsSeasons(seasons)
                return
            }
            val tv = seerrDetails?.takeIf { it.id != null && it.id > 0 && seerrActive.first() }
            if (tv == null) clearRequestState()
            val localSeasons =
                if (seasons is ApiRequestPager<*>) {
                    List(seasons.size) { seasons.getBlocking(it) }
                } else {
                    seasons
                }.filterNotNull()
            val currentUserId = seerrServerRepository.currentUserId.first()
            val requestSeasons = tv?.toRequestSeasons(currentUserId, false).orEmpty()
            val requestSeasons4k =
                if (request4kEnabled.value) tv?.toRequestSeasons(currentUserId, true).orEmpty() else emptyList()
            val localByNumber = localSeasons.associateBy { it.data.indexNumber }
            val seerrByNumber = requestSeasons.associateBy { it.season.seasonNumber }
            val allNumbers =
                (localByNumber.keys.filterNotNull() + seerrByNumber.keys.filterNotNull())
                    .distinct()
                    .sorted()
            val detailsSeasons =
                allNumbers.map { number ->
                    val seerrSeason = seerrByNumber[number]
                    SeriesDetailsSeason(
                        seasonNumber = number,
                        jellyfinItem = localByNumber[number],
                        seerrSeason = seerrSeason,
                        imageUrl =
                            if (localByNumber[number] == null) {
                                seerrService.createImageUrl(
                                    org.jellyfin.sdk.model.api.ImageType.PRIMARY,
                                    seerrSeason?.season?.posterPath,
                                    null,
                                )
                            } else {
                                null
                            },
                        integrity = null,
                    )
                }
            _state.update {
                it.copy(
                    detailsSeasons = detailsSeasons,
                    seerrTvDetails = tv,
                    requestSeasons = requestSeasons,
                    requestSeasons4k = requestSeasons4k,
                    discoverSeries = tv?.let { details -> seerrService.createDiscoverItem(details) },
                    seasonIntegrity = emptyMap(),
                )
            }
            try {
                if (enhancedFeatureGate.isEnabled(EnhancedCapability.SEASON_INTEGRITY)) {
                    val localSeasonNumbers =
                        localByNumber.keys
                            .filterNotNull()
                            .filter { it > 0 }
                            .toSet()
                    val cachedSeasonNumbers = seasonIntegrityService.cachedSeasonNumbers(seriesId)
                    val seasonsToRefresh =
                        if (refreshExpectations) {
                            localSeasonNumbers
                        } else {
                            localSeasonNumbers - cachedSeasonNumbers
                        }
                    val expectations = loadReleasedIntegrityExpectations(tv, seasonsToRefresh)
                    seasonIntegrityService.evaluate(
                        seriesItemId = seriesId,
                        tmdbId = tv?.id,
                        refreshedExpectations = expectations,
                    )
                }
                val localSeriesKey =
                    serverRepository.currentUser?.let { user ->
                        MediaKey.Local(user.serverId, seriesId, LocalMediaType.SERIES)
                    }
                val seasonKeys =
                    localSeriesKey
                        ?.let { seriesKey ->
                            allNumbers.mapTo(mutableSetOf()) { MediaKey.Season(seriesKey, it) }
                        }.orEmpty()
                val catalogSeriesKey =
                    tv?.id?.takeIf { it > 0 }?.let { MediaKey.Catalog(CatalogMediaType.SERIES, it) }
                val aliases =
                    catalogSeriesKey
                        ?.let { catalogKey ->
                            seasonKeys.mapTo(mutableSetOf()) { localKey ->
                                SeasonMediaAlias(localKey, MediaKey.Season(catalogKey, localKey.seasonNumber))
                            }
                        }.orEmpty()
                productStateJob?.cancel()
                productStateJob =
                    mediaProductStateCoordinator
                        .observe(seasonKeys, aliases)
                        .onEach { productState ->
                            val integrity =
                                productState
                                    .mapNotNull { (key, product) ->
                                        val seasonNumber = (key as? MediaKey.Season)?.seasonNumber
                                        val integrityState = product.integrity
                                        if (seasonNumber != null && integrityState != null) {
                                            seasonNumber to integrityState
                                        } else {
                                            null
                                        }
                                    }.toMap()
                            _state.update { current ->
                                current.copy(
                                    seasonIntegrity = integrity,
                                    detailsSeasons = current.detailsSeasons.withProductState(productState, localSeriesKey),
                                )
                            }
                        }.launchIn(viewModelScope)
            } catch (ex: CancellationException) {
                throw ex
            } catch (ex: Exception) {
                Timber.e(ex, "Error evaluating season integrity for %s", seriesId)
            }
        }

        private var productStateJob: Job? = null
        private var requestDataJob: Job? = null

        private fun clearRequestState() {
            requestDataJob?.cancel()
            requestDataJob = null
            _state.update { it.copy(requestData = SeerrRequestData(), profileLoading = LoadingState.Pending) }
        }

        private fun publishBaseDetailsSeasons(seasons: List<BaseItem?>) {
            clearRequestState()
            productStateJob?.cancel()
            productStateJob = null
            val detailsSeasons =
                seasons.filterNotNull().mapNotNull { season ->
                    season.data.indexNumber?.let { number ->
                        SeriesDetailsSeason(
                            seasonNumber = number,
                            jellyfinItem = season,
                            seerrSeason = null,
                            imageUrl = null,
                        )
                    }
                }
            _state.update {
                it.copy(
                    detailsSeasons = detailsSeasons,
                    seerrTvDetails = null,
                    requestSeasons = emptyList(),
                    requestSeasons4k = emptyList(),
                    discoverSeries = null,
                    seasonIntegrity = emptyMap(),
                )
            }
        }

        private suspend fun updateDetailsProjection(
            seasons: List<BaseItem?>,
            tv: TvDetails?,
            refreshExpectations: Boolean = false,
        ) {
            if (enhancedFeatureGate.isEnabled(EnhancedCapability.MISSING_SEASONS)) {
                updateSeerrDetails(seasons, tv, refreshExpectations)
            } else {
                publishBaseDetailsSeasons(seasons)
            }
        }

        private suspend fun loadReleasedIntegrityExpectations(
            tv: TvDetails?,
            seasonNumbers: Set<Int>,
        ): List<SeasonIntegrityExpectation> {
            val tvId = tv?.id ?: return emptyList()
            return coroutineScope {
                tv.seasons
                    .orEmpty()
                    .mapNotNull { it.seasonNumber }
                    .filter { it in seasonNumbers }
                    .distinct()
                    .map { seasonNumber ->
                        async {
                            try {
                                seerrService.api.tvApi
                                    .tvTvIdSeasonSeasonNumberGet(tvId, seasonNumber)
                                    .toReleasedIntegrityExpectation()
                            } catch (ex: CancellationException) {
                                throw ex
                            } catch (ex: Exception) {
                                Timber.e(ex, "Error loading released episodes for season %s", seasonNumber)
                                null
                            }
                        }
                    }.awaitAll()
                    .filterNotNull()
            }
        }

        fun requestOnClick() {
            if (!enhancedFeatureGate.isEnabled(EnhancedCapability.SERIES_REQUEST_ENHANCEMENTS)) return
            requestDataJob?.cancel()
            requestDataJob =
                viewModelScope.launchIO {
                    val mediaId = state.value.requestMediaId(seerrActive.first())
                    if (mediaId == null) {
                        clearRequestState()
                        return@launchIO
                    }
                    _state.update { it.copy(profileLoading = LoadingState.Loading) }
                    try {
                        val data =
                            seerrService.getProfilesAndFolders(
                                com.github.damontecres.wholphin.data.model.SeerrItemType.TV,
                            )
                        currentCoroutineContext().ensureActive()
                        if (state.value.requestMediaId(seerrActive.first()) != mediaId) {
                            clearRequestState()
                            return@launchIO
                        }
                        _state.update { it.copy(profileLoading = LoadingState.Success, requestData = data) }
                    } catch (ex: CancellationException) {
                        throw ex
                    } catch (ex: Exception) {
                        Timber.e(ex, "Error getting profiles & folders")
                        showToast(context, "Error getting profiles & folders: ${ex.localizedMessage}")
                        _state.update { it.copy(profileLoading = LoadingState.Error(ex)) }
                    }
                }
        }

        fun request(request: TvRequest) {
            if (!enhancedFeatureGate.isEnabled(EnhancedCapability.SERIES_REQUEST_ENHANCEMENTS)) return
            viewModelScope.launchIO {
                if (state.value.requestMediaId(seerrActive.first()) != request.tvId) return@launchIO
                if (!seerrServerRepository.current.first().permitsRequest(
                        com.github.damontecres.wholphin.data.model.SeerrItemType.TV,
                        request.is4k,
                    ) ||
                    request.seasons.isEmpty()
                ) {
                    return@launchIO
                }
                val tv = state.value.seerrTvDetails ?: return@launchIO
                val client = seerrService.api
                val ownerId = seerrServerRepository.currentUserId.first()
                try {
                    val submitted = seerrService.requestTv(tv, request)
                    currentCoroutineContext().ensureActive()
                    if (seerrService.api !== client || seerrServerRepository.currentUserId.first() != ownerId ||
                        state.value.requestMediaId(seerrActive.first()) != request.tvId
                    ) {
                        return@launchIO
                    }
                    if (submitted is TvRequestOutcome.Submitted && enhancedFeatureGate.isEnabled(EnhancedCapability.ACQUISITION_TRACKING)) {
                        val queueing = submitted.request.toSeerrRequestAcquisition()
                        val seasonCounts =
                            tv.seasons
                                .orEmpty()
                                .mapNotNull { season ->
                                    val number = season.seasonNumber ?: return@mapNotNull null
                                    val count = season.episodeCount ?: return@mapNotNull null
                                    number to count
                                }.toMap()
                        seerrAcquisitionTracker.registerQueueing(
                            queueing.copy(
                                request =
                                    queueing.request.copy(
                                        discoverItem = state.value.discoverSeries,
                                        requestedSeasonNumbers = request.seasons.toSet(),
                                        seasonEpisodeCounts = seasonCounts,
                                    ),
                            ),
                        )
                    }
                    if (enhancedFeatureGate.isEnabled(EnhancedCapability.ACQUISITION_TRACKING)) seerrAcquisitionTracker.refreshNow()
                    if (submitted == TvRequestOutcome.NoNewRequest) showToast(context, context.getString(R.string.request_no_new_seasons))
                    // The submission is already resolved; a failed read is not a failed request.
                    try {
                        val refreshed = client.tvApi.tvTvIdGet(request.tvId)
                        currentCoroutineContext().ensureActive()
                        if (seerrService.api === client && seerrServerRepository.currentUserId.first() == ownerId &&
                            state.value.requestMediaId(seerrActive.first()) == request.tvId
                        ) {
                            updateSeerrDetails(state.value.seasons, refreshed)
                        }
                    } catch (ex: CancellationException) {
                        throw ex
                    } catch (ex: Exception) {
                        Timber.e(ex, "Error refreshing request state for %s", request.tvId)
                    }
                } catch (ex: CancellationException) {
                    throw ex
                } catch (ex: Exception) {
                    if (seerrService.api !== client || seerrServerRepository.currentUserId.first() != ownerId) return@launchIO
                    Timber.e(ex, "Error requesting %s", request.tvId)
                    showToast(context, "An error occurred")
                }
            }
        }

        fun onResumePage() {
            state.value.series.successValue?.let { item ->
                viewModelScope.launchDefault { backdropService.submit(item) }
                viewModelScope.launchDefault {
                    themeSongPlayer.playThemeFor(seriesId)
                }
            }
        }

        fun refresh() {
            state.value.series.successValue?.let { item ->
                viewModelScope.launchIO {
                    val currentSeasons = state.value.seasons
                    val currentPosition = position.value
                    val selectedSeason = currentSeasons.getOrNull(currentPosition.seasonTabIndex)
                    val refreshed =
                        getSeasons(item, selectedSeason?.indexNumber)
                            .await()
                            .asSeasonRefresh(
                                selectedSeasonId = selectedSeason?.id,
                                itemId = { it.id },
                                seasonNumber = { it.indexNumber },
                            )
                    val refreshedSelection = refreshed.seasons.getOrNull(refreshed.selectedIndex)
                    _state.update { it.copy(seasons = refreshed.seasons) }
                    position.update {
                        it.copy(
                            seasonTabIndex = refreshed.selectedIndex,
                            episodeRowIndex =
                                if (refreshedSelection?.id == selectedSeason?.id) {
                                    it.episodeRowIndex
                                } else {
                                    0
                                },
                        )
                    }
                    if (
                        seriesPageType == SeriesPageType.OVERVIEW &&
                        refreshedSelection?.id != selectedSeason?.id
                    ) {
                        refreshedSelection?.let { loadEpisodes(it.id, it.indexNumber) }
                    }
                    updateDetailsProjection(refreshed.seasons, state.value.seerrTvDetails, refreshExpectations = true)
                }
            }
        }

        fun release() {
            themeSongPlayer.stop()
        }

        private fun getSeasons(
            series: BaseItem,
            seasonNum: Int?,
        ): Deferred<List<BaseItem?>> =
            viewModelScope.async(WholphinDispatchers.IO) {
                Timber.v("getSeasons for %s", series.id)
                val request =
                    GetItemsRequest(
                        parentId = series.id,
                        recursive = false,
                        includeItemTypes = listOf(BaseItemKind.SEASON),
                        sortBy = listOf(ItemSortBy.INDEX_NUMBER),
                        sortOrder = listOf(SortOrder.ASCENDING),
                        enableUserData = seriesPageType == SeriesPageType.DETAILS,
                        fields =
                            if (seriesPageType == SeriesPageType.DETAILS) {
                                listOf(
                                    ItemFields.PRIMARY_IMAGE_ASPECT_RATIO,
                                    ItemFields.CAN_DELETE,
                                )
                            } else {
                                listOf(
                                    ItemFields.CAN_DELETE,
                                )
                            },
                    )
                val pager =
                    ApiRequestPager(
                        api,
                        request,
                        GetItemsRequestHandler,
                        viewModelScope,
                        pageSize = 20,
                    ).init(seasonNum ?: 0)
                List(pager.size) { index -> pager.getBlocking(index) }
                    .inSeasonNumberOrder { it.indexNumber }
            }

        private suspend fun loadEpisodesInternal(
            seasonId: UUID,
            seasonNum: Int?,
            episodeId: UUID?,
            episodeNumber: Int?,
        ): EpisodeList {
            val request =
                GetEpisodesRequest(
                    seriesId = seriesId,
                    seasonId = seasonId,
                    sortBy = ItemSortBy.INDEX_NUMBER,
                    fields =
                        listOf(
                            ItemFields.MEDIA_SOURCES,
                            ItemFields.MEDIA_SOURCE_COUNT,
                            ItemFields.OVERVIEW,
                            ItemFields.CUSTOM_RATING,
                            ItemFields.PRIMARY_IMAGE_ASPECT_RATIO,
                            ItemFields.CAN_DELETE,
                            ItemFields.PARENT_ID,
                        ),
                )
            Timber.v(
                "loadEpisodesInternal: episodeId=%s, episodeNumber=%s",
                episodeId,
                episodeNumber,
            )
            val pager = ApiRequestPager(api, request, GetEpisodesRequestHandler, viewModelScope)
            pager.init(episodeNumber ?: 0)
            val initialIndex =
                if (episodeId != null || episodeNumber != null) {
                    findIndexByNumberOrIdFast(
                        targetNum = episodeNumber,
                        targetId = episodeId,
                        list = pager,
                        parentId = seasonId,
                        parentIndex = seasonNum,
                    ).coerceAtLeast(0)
                } else {
                    // Force the first page to be fetched
                    if (pager.isNotEmpty()) {
                        pager.getBlocking(0)
                    }
                    0
                }
            Timber.v("Loaded ${pager.size} episodes for season $seasonId, initialIndex=$initialIndex")
            return EpisodeList.Success(seasonId, pager, initialIndex)
        }

        fun loadEpisodes(
            seasonId: UUID,
            seasonNum: Int?,
        ) {
            val currentEpisodes = (state.value.episodes as? EpisodeList.Success)
            if (currentEpisodes == null || currentEpisodes.seasonId != seasonId) {
                _state.update {
                    it.copy(
                        peopleInEpisode = PeopleInItem(),
                        episodes = EpisodeList.Loading,
                        extras = emptyList(),
                    )
                }
            }
            viewModelScope.launchIO(ExceptionHandler(true)) {
                val episodes =
                    try {
                        loadEpisodesInternal(seasonId, seasonNum, null, null)
                    } catch (e: Exception) {
                        Timber.e(e, "Error loading episodes for $seriesId for season $seasonId")
                        EpisodeList.Error(e)
                    }
                _state.update { it.copy(episodes = episodes) }
            }
            viewModelScope.launchIO {
                val extras = extrasService.getExtras(seasonId)
                _state.update { it.copy(extras = extras) }
            }
        }

        fun setWatched(
            itemId: UUID,
            played: Boolean,
            listIndex: Int?,
        ) = viewModelScope.launch(WholphinDispatchers.IO + ExceptionHandler()) {
            favoriteWatchManager.setWatched(itemId, played)
            listIndex?.let {
                refreshEpisode(itemId, listIndex)
            }
        }

        private fun updateSeries() {
            viewModelScope.launchIO {
                try {
                    val series =
                        api.libraryApi
                            .getItem(seriesId)
                            .content
                            .let(::BaseItem)
                    _state.update { it.copy(series = DataLoadingState.Success(series)) }
                    viewModelScope.launchIO {
                        val people = peopleFavorites.getPeopleFor(series)
                        _state.update { it.copy(people = people) }
                    }
                    viewModelScope.launchIO {
                        val seasons = getSeasons(series, null).await()
                        _state.update { it.copy(seasons = seasons) }
                        updateDetailsProjection(seasons, state.value.seerrTvDetails)
                    }
                } catch (ex: Exception) {
                    Timber.e(ex, "Error updating series")
                    showToast(context, "Error updating series")
                }
            }
        }

        fun setFavorite(
            itemId: UUID,
            favorite: Boolean,
            listIndex: Int?,
        ) = viewModelScope.launch(ExceptionHandler() + WholphinDispatchers.IO) {
            favoriteWatchManager.setFavorite(itemId, favorite)
            if (listIndex != null) {
                refreshEpisode(itemId, listIndex)
            } else {
                updateSeries()
            }
        }

        fun setSeasonWatched(
            seasonId: UUID,
            played: Boolean,
        ) = viewModelScope.launch(WholphinDispatchers.IO + ExceptionHandler()) {
            setWatched(seasonId, played, null)
            updateSeries()
        }

        fun setWatchedSeries(played: Boolean) =
            viewModelScope.launch(ExceptionHandler() + WholphinDispatchers.IO) {
                favoriteWatchManager.setWatched(seriesId, played)
                updateSeries()
            }

        fun refreshEpisode(
            itemId: UUID,
            listIndex: Int,
        ) = viewModelScope.launch(ExceptionHandler() + WholphinDispatchers.IO) {
            val eps = state.value.episodes
            if (eps is EpisodeList.Success) {
                eps.episodes.refreshItem(listIndex, itemId)
                _state.update { it.copy(episodes = eps) }
            }
            // Kind of hack to ensure the backdrop is reloaded if needed
            state.value.series.successValue
                ?.let { backdropService.submit(it) }
        }

        /**
         * Play whichever episode is next up for series or else the first episode
         */
        fun playNextUp() {
            viewModelScope.launch(ExceptionHandler() + WholphinDispatchers.IO) {
                val result by api.showApi.getNextUp(seriesId = seriesId)
                val nextUp =
                    result.items.firstOrNull() ?: api.showApi
                        .getEpisodes(
                            seriesId,
                            limit = 1,
                        ).content.items
                        .firstOrNull()
                if (nextUp != null) {
                    withContext(WholphinDispatchers.Main) {
                        navigateTo(Destination.Playback(BaseItem(nextUp)))
                    }
                } else {
                    showToast(
                        context,
                        "Could not find an episode to play",
                        Toast.LENGTH_SHORT,
                    )
                }
            }
        }

        fun navigateTo(destination: Destination) {
            release()
            navigationManager.navigateTo(destination)
        }

        fun navigateToSeerrItem(item: com.github.damontecres.wholphin.data.model.DiscoverItem) {
            release()
            navigationManager.navigateToSeerrItem(item)
        }

        private var chosenStreamsJob: Job? = null

        fun lookUpChosenTracks(
            itemId: UUID,
            item: BaseItem,
        ) {
            chosenStreamsJob?.cancel()
            chosenStreamsJob =
                viewModelScope.launchIO {
                    val result =
                        itemPlaybackRepository.getSelectedTracks(
                            itemId,
                            item,
                            userPreferencesService.getCurrent(),
                        )
                    _state.update { it.copy(chosenStreams = result) }
                }
        }

        fun savePlayVersion(
            item: BaseItem,
            sourceId: UUID,
        ) {
            viewModelScope.launchIO {
                val prefs = userPreferencesService.getCurrent()
                val result = itemPlaybackRepository.savePlayVersion(item.id, sourceId)
                val chosen =
                    result?.let {
                        itemPlaybackRepository.getChosenItemFromPlayback(item, result, prefs)
                    }
                _state.update { it.copy(chosenStreams = chosen) }
            }
        }

        fun saveTrackSelection(
            item: BaseItem,
            itemPlayback: ItemPlayback?,
            trackIndex: Int,
            type: MediaStreamType,
        ) {
            viewModelScope.launchIO {
                val prefs = userPreferencesService.getCurrent()
                val result =
                    itemPlaybackRepository.saveTrackSelection(
                        item = item,
                        itemPlayback = itemPlayback,
                        trackIndex = trackIndex,
                        type = type,
                    )
                val chosen = itemPlaybackRepository.getChosenItemFromPlayback(item, result, prefs)
                _state.update { it.copy(chosenStreams = chosen) }
            }
        }

        private var peopleInEpisodeJob: Job? = null
        private val peopleInEpisodeCache =
            CacheBuilder
                .newBuilder()
                .maximumSize(25)
                .build<UUID, Deferred<PeopleInItem>>()

        suspend fun lookupPeopleInEpisode(item: BaseItem) {
            peopleInEpisodeJob?.cancel()
            if (state.value.peopleInEpisode.itemId != item.id) {
                _state.update { it.copy(peopleInEpisode = PeopleInItem()) }
                val result =
                    peopleInEpisodeCache
                        .get(item.id) {
                            viewModelScope.async(WholphinDispatchers.IO) {
                                val list =
                                    api.libraryApi
                                        .getItem(item.id)
                                        .content.people
                                        ?.map { Person.fromDto(context, it, api) }
                                        .orEmpty()

                                PeopleInItem(item.id, list)
                            }
                        }
                peopleInEpisodeJob =
                    viewModelScope.launch(ExceptionHandler()) {
                        delay(250)
                        val peopleInEpisode = result.await()
                        _state.update { it.copy(peopleInEpisode = peopleInEpisode) }
                    }
            }
        }

        fun clearChosenStreams(
            item: BaseItem,
            chosenStreams: ChosenStreams?,
        ) {
            viewModelScope.launchIO {
                itemPlaybackRepository.deleteChosenStreams(chosenStreams)
                lookUpChosenTracks(item.id, item)
            }
        }

        fun deleteItem(item: BaseItem) {
            deleteItem(context, mediaManagementService, item) {
                viewModelScope.launchDefault {
                    if (item.type == BaseItemKind.SERIES) {
                        navigationManager.goBack()
                    } else if (seriesPageType == SeriesPageType.DETAILS) {
                        state.value.series.successValue?.let { series ->
                            val seasons = getSeasons(series, null).await()
                            if (seasons.isEmpty()) {
                                navigationManager.goBack()
                            } else {
                                _state.update { it.copy(seasons = seasons) }
                            }
                        }
                    } else {
                        position.value.let { (_, episodeIndex) ->
                            val eps = state.value.episodes as? EpisodeList.Success
                            if (eps != null) {
                                val pager = eps.episodes
                                val lastIndex = pager.lastIndex
                                pager.refreshPagesAfter(episodeIndex)
                                if (pager.isEmpty()) {
                                    navigationManager.goBack()
                                } else {
                                    if (episodeIndex == lastIndex) {
                                        // Deleted last episode, so need to move left
                                        _state.update {
                                            it.copy(
                                                episodes =
                                                    EpisodeList.Success(
                                                        eps.seasonId,
                                                        pager,
                                                        episodeIndex - 1,
                                                    ),
                                            )
                                        }
                                        position.update { it.copy(episodeRowIndex = episodeIndex - 1) }
                                    } else {
                                        _state.update {
                                            it.copy(
                                                episodes =
                                                    EpisodeList.Success(
                                                        eps.seasonId,
                                                        pager,
                                                        episodeIndex,
                                                    ),
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        suspend fun canDelete(item: BaseItem): Boolean = mediaManagementService.canDelete(item)

        fun canDelete(
            item: BaseItem,
            appPreferences: AppPreferences,
        ): Boolean = mediaManagementService.canDelete(item, appPreferences)
    }

sealed interface EpisodeList {
    data object Loading : EpisodeList

    data class Error(
        val message: String? = null,
        val exception: Throwable? = null,
    ) : EpisodeList {
        constructor(exception: Throwable) : this(null, exception)
    }

    data class Success(
        val seasonId: UUID,
        val episodes: ApiRequestPager<GetEpisodesRequest>,
        val initialEpisodeIndex: Int,
    ) : EpisodeList
}

data class PeopleInItem(
    val itemId: UUID? = null,
    val people: List<Person> = listOf(),
)

enum class SeriesPageType {
    DETAILS,
    OVERVIEW,
}

private fun checkNumberOrId(
    targetNum: Int?,
    targetId: UUID?,
    indexNumber: Int?,
    id: UUID?,
): Boolean = equalsNotNull(targetId, id) || equalsNotNull(indexNumber, targetNum)

private fun checkParent(
    parentId: UUID?,
    parentIndex: Int?,
    item: BaseItem?,
): Boolean =
    if (parentId != null || parentIndex != null) {
        equalsNotNull(parentId, item?.data?.parentId) ||
            equalsNotNull(parentIndex, item?.data?.parentIndexNumber)
    } else {
        true
    }

/**
 * Find the index in the [list] where the item's `indexNumber`==[targetNum] or `id`==[targetId]
 *
 * If the list is smaller than its page size, then the entire dataset is cached and
 * [BlockingList.indexOfBlocking] is used, otherwise this function calls [findIndexByNumberOrId]
 */
suspend fun findIndexByNumberOrIdFast(
    targetNum: Int?,
    targetId: UUID?,
    list: ApiRequestPager<*>,
    parentId: UUID?,
    parentIndex: Int?,
): Int =
    if (list.size <= list.pageSize) {
        Timber.v("Using findIndexByNumberOrIdFast indexOfBlocking method")
        list.indexOfBlocking {
            checkNumberOrId(targetNum, targetId, it?.indexNumber, it?.id) &&
                checkParent(parentId, parentIndex, it)
        }
    } else {
        findIndexByNumberOrId(
            targetNum,
            targetId,
            list as BlockingList<BaseItem?>,
            parentId,
            parentIndex,
        )
    }

/**
 * Find the index in the [list] where the item's `indexNumber`==[targetNum] or `id`==[targetId]
 *
 * This is necessary in cases where items are missing. E.g. if looking for episode 4 but
 * episodes 2 & 3 is missing, then the index in the list for episode 4 will be `1`.
 *
 * @param targetNum the 1-index season or episode number
 * @param targetId the season or episode ID
 *
 * @return the index within [list] that matches, or zero if no match is found
 */
suspend fun findIndexByNumberOrId(
    targetNum: Int?,
    targetId: UUID?,
    list: BlockingList<BaseItem?>,
    parentId: UUID? = null,
    parentIndex: Int? = null,
): Int {
    Timber.v("Using findIndexByNumberOrId")
    // Adjust for 1-based numbers
    val listIndex = targetNum?.minus(1)?.coerceAtLeast(0)
    val index =
        if (targetId != null && (targetNum == null || listIndex !in list.indices)) {
            // No hint info, so have to check everything
            list
                .indexOfBlocking {
                    checkNumberOrId(targetNum, targetId, it?.indexNumber, it?.id)
                }.coerceAtLeast(0)
        } else if (listIndex != null && listIndex in list.indices) {
            searchList(listIndex, targetNum, targetId, list, parentId, parentIndex)
        } else {
            0
        }
    return index
}

private suspend fun searchList(
    listIndex: Int,
    targetNum: Int,
    targetId: UUID?,
    list: BlockingList<BaseItem?>,
    parentId: UUID?,
    parentIndex: Int?,
): Int {
    var index = listIndex
    var item = list.getBlocking(index)
    if ((parentId != null || parentIndex != null) && !checkParent(parentId, parentIndex, item)) {
        var leftIndex = listIndex - 1
        var rightIndex = listIndex + 1
        while (leftIndex in list.indices || rightIndex in list.indices) {
            if (leftIndex in list.indices) {
                val left = list.getBlocking(leftIndex)
                if (checkParent(parentId, parentIndex, left)) {
                    index = leftIndex
                    break
                }
            }
            if (rightIndex in list.indices) {
                val right = list.getBlocking(rightIndex)
                if (checkParent(parentId, parentIndex, right)) {
                    index = rightIndex
                    break
                }
            }
            leftIndex--
            rightIndex++
        }
        item = list.getBlocking(index)
    }
    val num = item?.indexNumber
    if (num.lt(targetNum)) {
        for (i in index + 1 until list.size) {
            val item = list.getBlocking(i)
            if (checkNumberOrId(targetNum, targetId, item?.indexNumber, item?.id) &&
                checkParent(parentId, parentIndex, item)
            ) {
                return i
            }
        }
        return 0
    } else if (num.gt(targetNum)) {
        for (i in index - 1 downTo 0) {
            val item = list.getBlocking(i)
            if (checkNumberOrId(targetNum, targetId, item?.indexNumber, item?.id) &&
                checkParent(parentId, parentIndex, item)
            ) {
                return i
            }
        }
        return 0
    } else if (
        checkNumberOrId(targetNum, targetId, item?.indexNumber, item?.id) &&
        checkParent(parentId, parentIndex, item)
    ) {
        return index
    } else {
        return list
            .indexOfBlocking {
                checkNumberOrId(targetNum, targetId, it?.indexNumber, it?.id) &&
                    checkParent(parentId, parentIndex, it)
            }.coerceAtLeast(0)
    }
}

data class SeriesState(
    val series: DataLoadingState<BaseItem> = DataLoadingState.Pending,
    val seasons: List<BaseItem?> = emptyList(),
    val episodes: EpisodeList = EpisodeList.Loading,
    val trailers: List<Trailer> = emptyList(),
    val extras: List<ExtrasItem> = emptyList(),
    val people: List<Person> = emptyList(),
    val similar: List<BaseItem> = emptyList(),
    val collections: List<BaseItem> = emptyList(),
    val canDeleteSeries: Boolean = false,
    val peopleInEpisode: PeopleInItem = PeopleInItem(),
    val discovered: List<DiscoverItem> = emptyList(),
    val discoverSeries: DiscoverItem? = null,
    val detailsSeasons: List<SeriesDetailsSeason> = emptyList(),
    val seerrTvDetails: TvDetails? = null,
    val requestSeasons: List<RequestSeason> = emptyList(),
    val requestSeasons4k: List<RequestSeason> = emptyList(),
    val profileLoading: LoadingState = LoadingState.Pending,
    val requestData: SeerrRequestData = SeerrRequestData(),
    val chosenStreams: ChosenStreams? = null,
    val seasonIntegrity: Map<Int, IntegrityState> = emptyMap(),
)

data class SeriesDetailsSeason(
    val seasonNumber: Int,
    val jellyfinItem: BaseItem?,
    val seerrSeason: RequestSeason?,
    val imageUrl: String?,
    val integrity: IntegrityState? = null,
    val mediaPresentation: CardMediaPresentation? = null,
) {
    fun canRequest(): Boolean = jellyfinItem == null && seerrSeason?.isRequestable() == true
}

internal fun SeriesState.requestMediaId(seerrActive: Boolean): Int? = seerrTvDetails?.id?.takeIf { seerrActive && it > 0 }

internal fun List<SeriesDetailsSeason>.withProductState(
    productState: Map<MediaKey, MediaProductState>,
    localSeriesKey: MediaKey.Local?,
): List<SeriesDetailsSeason> =
    map { season ->
        val integrity =
            localSeriesKey?.let { seriesKey ->
                productState[MediaKey.Season(seriesKey, season.seasonNumber)]?.integrity
            }
        val mediaPresentation =
            localSeriesKey?.let { seriesKey ->
                productState[MediaKey.Season(seriesKey, season.seasonNumber)]?.seasonCardPresentation()
            }
        season.copy(integrity = integrity, mediaPresentation = mediaPresentation)
    }

internal fun MediaProductState.seasonCardPresentation(): CardMediaPresentation? = acquisitions.singleOrNull()?.tvSeasonCardPresentation()

internal fun MediaProductState.seasonCardAcquisitionProgress(): Float? = seasonCardPresentation()?.acquisitionProgress

internal fun <T> List<T?>.inSeasonNumberOrder(seasonNumber: (T) -> Int?): List<T?> =
    sortedWith(
        compareBy<T?>(
            { item -> item?.let(seasonNumber) == null },
            { item -> item?.let(seasonNumber) ?: 0 },
        ),
    )

internal data class SeasonRefresh<T>(
    val seasons: List<T?>,
    val selectedIndex: Int,
)

internal fun <T> List<T?>.asSeasonRefresh(
    selectedSeasonId: UUID?,
    itemId: (T) -> UUID,
    seasonNumber: (T) -> Int?,
): SeasonRefresh<T> {
    val ordered = inSeasonNumberOrder(seasonNumber)
    val selectedIndex =
        selectedSeasonId
            ?.let { id -> ordered.indexOfFirst { item -> item?.let(itemId) == id } }
            ?.takeIf { it >= 0 }
            ?: 0
    return SeasonRefresh(ordered, selectedIndex)
}

internal fun com.github.damontecres.wholphin.api.seerr.model.Season.toReleasedIntegrityExpectation(
    today: LocalDate = LocalDate.now(),
): SeasonIntegrityExpectation? {
    val number = seasonNumber ?: return null
    if (number == 0) return null
    val releasedNumbers =
        episodes
            .orEmpty()
            .mapNotNull { episode ->
                val episodeNumber = episode.episodeNumber?.takeIf { it > 0 } ?: return@mapNotNull null
                val airDate =
                    episode.airDate?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
                        ?: return@mapNotNull null
                episodeNumber.takeIf { !airDate.isAfter(today) }
            }.toSet()
    return releasedNumbers.takeIf { it.isNotEmpty() }?.let {
        SeasonIntegrityExpectation(number, it)
    }
}

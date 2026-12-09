package com.github.damontecres.wholphin.services

import com.github.damontecres.wholphin.api.seerr.RequestApi
import com.github.damontecres.wholphin.api.seerr.SeerrApiClient
import com.github.damontecres.wholphin.api.seerr.infrastructure.ClientException
import com.github.damontecres.wholphin.api.seerr.model.CreditCast
import com.github.damontecres.wholphin.api.seerr.model.CreditCrew
import com.github.damontecres.wholphin.api.seerr.model.MediaInfo
import com.github.damontecres.wholphin.api.seerr.model.MediaRequest
import com.github.damontecres.wholphin.api.seerr.model.MovieDetails
import com.github.damontecres.wholphin.api.seerr.model.MovieResult
import com.github.damontecres.wholphin.api.seerr.model.RequestPostRequest
import com.github.damontecres.wholphin.api.seerr.model.RequestRequestIdPutRequest
import com.github.damontecres.wholphin.api.seerr.model.RootFolder
import com.github.damontecres.wholphin.api.seerr.model.SearchGet200ResponseResultsInner
import com.github.damontecres.wholphin.api.seerr.model.ServiceProfile
import com.github.damontecres.wholphin.api.seerr.model.TvDetails
import com.github.damontecres.wholphin.api.seerr.model.TvResult
import com.github.damontecres.wholphin.data.model.BaseItem
import com.github.damontecres.wholphin.data.model.DiscoverItem
import com.github.damontecres.wholphin.data.model.RequestStatus
import com.github.damontecres.wholphin.data.model.SeerrAvailability
import com.github.damontecres.wholphin.data.model.SeerrItemType
import com.github.damontecres.wholphin.data.model.SeerrPermission
import com.github.damontecres.wholphin.data.model.SeerrRequestAcquisition
import com.github.damontecres.wholphin.data.model.hasPermission
import com.github.damontecres.wholphin.data.model.toSeerrRequestAcquisition
import com.github.damontecres.wholphin.ui.detail.discover.SeerrProfile
import com.github.damontecres.wholphin.ui.detail.discover.SeerrRequestData
import com.github.damontecres.wholphin.ui.detail.discover.SeerrRootFolder
import com.github.damontecres.wholphin.ui.detail.discover.TvRequest
import com.github.damontecres.wholphin.ui.formatBytes
import com.github.damontecres.wholphin.ui.isNotNullOrBlank
import com.github.damontecres.wholphin.ui.toLocalDate
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import org.jellyfin.sdk.model.api.BaseItemKind
import org.jellyfin.sdk.model.api.ImageType
import org.jellyfin.sdk.model.serializer.toUUIDOrNull
import timber.log.Timber
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

typealias SeerrSearchResult = SearchGet200ResponseResultsInner

/**
 * Main access for the current Seerr server (if any)
 *
 * Exposes a [SeerrApiClient] for queries
 */
@Singleton
class SeerrService
    @Inject
    constructor(
        private val seerApi: SeerrApi,
        private val seerrServerRepository: SeerrServerRepository,
        private val imageUrlService: ImageUrlService,
    ) {
        private val acquisitionItemCache = mutableMapOf<Triple<Int, SeerrItemType, Int>, DiscoverItem>()
        private val acquisitionSeasonCountCache = mutableMapOf<Triple<Int, SeerrItemType, Int>, Map<Int, Int>>()
        private val acquisitionItemCacheMutex = Mutex()
        val api: SeerrApiClient get() = seerApi.api

        val active get() = seerrServerRepository.active

        /** Discovery is intentionally bounded; older known requests are polled by ID. */
        suspend fun getRequestAcquisitions(): List<SeerrRequestAcquisition> =
            api.requestApi
                .requestGet(
                    take = ACQUISITION_DISCOVERY_WINDOW,
                    skip = 0,
                    filter = RequestApi.FilterRequestGet.ALL,
                    sort = RequestApi.SortRequestGet.ADDED,
                    sortDirection = RequestApi.SortDirectionRequestGet.DESC,
                ).results
                .orEmpty()
                .map { it.toSeerrRequestAcquisition() }

        suspend fun getTrackedRequestAcquisition(requestId: Int): SeerrRequestAcquisition? =
            try {
                api.requestApi.requestRequestIdGet(requestId.toString()).toSeerrRequestAcquisition()
            } catch (error: ClientException) {
                // A request deleted or no longer visible to this user must not stay in the
                // account-scoped snapshot. Other failures preserve the last good cycle.
                if (error.statusCode == 403 || error.statusCode == 404) null else throw error
            }

        private companion object {
            const val ACQUISITION_DISCOVERY_WINDOW = 25
        }

        /** Resolve display/navigation metadata after the tracker has trimmed request history. */
        suspend fun enrichRequestAcquisitions(requests: List<SeerrRequestAcquisition>): List<SeerrRequestAcquisition> =
            coroutineScope {
                val serverId =
                    seerrServerRepository.current
                        .firstOrNull()
                        ?.server
                        ?.id ?: return@coroutineScope requests
                val semaphore = Semaphore(3)
                requests
                    .map { acquisition ->
                        async {
                            val tmdbId = acquisition.request.tmdbId ?: return@async acquisition
                            val type = acquisition.request.mediaType
                            val key = Triple(serverId, type, tmdbId)
                            val cached =
                                acquisitionItemCacheMutex
                                    .withLock { acquisitionItemCache[key] }
                                    ?.takeIf { it.availability == acquisition.request.availability }
                            var seasonCounts =
                                acquisitionItemCacheMutex.withLock { acquisitionSeasonCountCache[key] }.orEmpty()
                            val item =
                                cached ?: semaphore.withPermit {
                                    try {
                                        when (type) {
                                            SeerrItemType.MOVIE -> {
                                                api.moviesApi.movieMovieIdGet(tmdbId).let { createDiscoverItem(it) }
                                            }

                                            SeerrItemType.TV -> {
                                                api.tvApi.tvTvIdGet(tmdbId).let { details ->
                                                    seasonCounts =
                                                        details.seasons
                                                            .orEmpty()
                                                            .mapNotNull { season ->
                                                                val number = season.seasonNumber ?: return@mapNotNull null
                                                                val count = season.episodeCount ?: return@mapNotNull null
                                                                number to count
                                                            }.toMap()
                                                    createDiscoverItem(details)
                                                }
                                            }

                                            else -> {
                                                null
                                            }
                                        }?.also { resolved ->
                                            acquisitionItemCacheMutex.withLock {
                                                acquisitionItemCache[key] = resolved
                                                acquisitionSeasonCountCache[key] = seasonCounts
                                            }
                                        }
                                    } catch (ex: Exception) {
                                        Timber.w(ex, "Unable to resolve acquisition metadata for %s", tmdbId)
                                        null
                                    }
                                }
                            acquisition.copy(
                                request =
                                    acquisition.request.copy(
                                        discoverItem = item?.copy(availability = acquisition.request.availability),
                                        seasonEpisodeCounts = seasonCounts,
                                    ),
                            )
                        }
                    }.awaitAll()
            }

        suspend fun search(
            query: String,
            page: Int = 1,
        ): List<SeerrSearchResult> =
            api.searchApi
                .searchGet(query = query, page = page)
                .results
                .orEmpty()

        suspend fun discoverTv(page: Int = 1): List<DiscoverItem> =
            api.searchApi
                .discoverTvGet(page = page)
                .results
                ?.map { createDiscoverItem(it) }
                .orEmpty()

        suspend fun discoverMovies(page: Int = 1): List<DiscoverItem> =
            api.searchApi
                .discoverMoviesGet(page = page)
                .results
                ?.map { createDiscoverItem(it) }
                .orEmpty()

        suspend fun trending(page: Int = 1): List<DiscoverItem> =
            api.searchApi
                .discoverTrendingGet(page = page)
                .results
                ?.map { createDiscoverItem(it) }
                .orEmpty()

        suspend fun upcomingMovies(page: Int = 1): List<DiscoverItem> =
            api.searchApi
                .discoverMoviesUpcomingGet(page = page)
                .results
                ?.map { createDiscoverItem(it) }
                .orEmpty()

        suspend fun upcomingTv(page: Int = 1): List<DiscoverItem> =
            api.searchApi
                .discoverTvUpcomingGet(page = page)
                .results
                ?.map { createDiscoverItem(it) }
                .orEmpty()

        /**
         * Get [DiscoverItem]s similar to the JF items such as movies, series, or people
         *
         * If Seerr integration is not active, this short circuits to return null
         *
         * @return the discovered items or null if no Seerr server configured
         */
        suspend fun similar(item: BaseItem): List<DiscoverItem>? =
            if (active.first()) {
                item.data.providerIds
                    ?.get("Tmdb")
                    ?.toIntOrNull()
                    ?.let {
                        when (item.type) {
                            BaseItemKind.MOVIE -> {
                                api.moviesApi
                                    .movieMovieIdSimilarGet(movieId = it)
                                    .results
                                    ?.map { createDiscoverItem(it) }
                            }

                            BaseItemKind.SERIES, BaseItemKind.SEASON, BaseItemKind.EPISODE -> {
                                api.tvApi
                                    .tvTvIdSimilarGet(tvId = it)
                                    .results
                                    ?.map { createDiscoverItem(it) }
                            }

                            BaseItemKind.PERSON -> {
                                personCredits(it)
                            }

                            else -> {
                                null
                            }
                        }
                    }.orEmpty()
            } else {
                null
            }

        /**
         * Get the combined movie & TV credits of a person as [DiscoverItem]s
         *
         * The two lists returned by the API are merged, de-duplicated by id since a person can be
         * both cast and crew on the same title, and sorted by release date descending with undated
         * entries last
         */
        suspend fun personCredits(personId: Int): List<DiscoverItem> =
            api.personApi
                .personPersonIdCombinedCreditsGet(personId = personId)
                .let { credits ->
                    val cast = credits.cast?.map { createDiscoverItem(it) }.orEmpty()
                    val crew = credits.crew?.map { createDiscoverItem(it) }.orEmpty()
                    (cast + crew)
                        .distinctBy { it.id }
                        .sortedByDescending { it.releaseDate }
                }

        /**
         * Create a [DiscoverItem] for a person in the library so that the full grid of their
         * credits can be opened from their page
         *
         * @return the item or null if the person has no TMDB id
         */
        fun discoverPerson(item: BaseItem): DiscoverItem? =
            item.data.providerIds
                ?.get("Tmdb")
                ?.toIntOrNull()
                ?.let {
                    DiscoverItem(
                        id = it,
                        type = SeerrItemType.PERSON,
                        title = item.name,
                        subtitle = null,
                        overview = item.data.overview,
                        availability = SeerrAvailability.UNKNOWN,
                        releaseDate = null,
                        posterUrl = null,
                        backDropUrl = null,
                        logoUrl = null,
                        jellyfinItemId = null,
                    )
                }

        suspend fun getTvSeries(item: BaseItem): TvDetails? =
            if (active.first()) {
                item.data.providerIds
                    ?.get("Tmdb")
                    ?.toIntOrNull()
                    ?.let { tvId ->
                        api.tvApi.tvTvIdGet(tvId = tvId)
                    }
            } else {
                null
            }

        suspend fun requestTv(
            tv: TvDetails,
            request: TvRequest,
        ): com.github.damontecres.wholphin.api.seerr.TvRequestOutcome {
            val client = api
            val current = seerrServerRepository.current.firstOrNull()
            check(current.permitsRequest(SeerrItemType.TV, request.is4k)) { "TV request quality is not permitted" }
            check(tv.id == request.tvId && request.tvId > 0 && request.seasons.isNotEmpty()) { "Invalid TV request identity or selection" }
            check(tv.mediaInfo?.tmdbId == null || tv.mediaInfo?.tmdbId == request.tvId) { "Mismatched TV media identity" }
            check(tv.mediaInfo?.status != 6) { "This media is blocklisted" }
            val currentUserId = seerrServerRepository.currentUserId.first()
            val currentRequest = tv.pendingRequestFor(currentUserId, request.is4k, request.seasons)
            val serverId =
                when {
                    request.profileId == null && request.folder == null -> null
                    request.is4k -> request.data.server4kId
                    else -> request.data.serverId
                }
            currentCoroutineContext().ensureActive()
            if (api !== client || current?.config?.id != currentUserId) throw CancellationException("Seerr session changed")
            val outcome =
                if (currentRequest != null) {
                    client.tvRequestSubmission.update(
                        id = currentRequest.id.toString(),
                        body =
                            RequestRequestIdPutRequest(
                                is4k = request.is4k,
                                mediaType = RequestRequestIdPutRequest.MediaType.TV,
                                seasons = request.seasons,
                                serverId = serverId,
                                profileId = request.profileId,
                                rootFolder = request.folder,
                            ),
                    )
                } else {
                    client.tvRequestSubmission.create(
                        RequestPostRequest(
                            is4k = request.is4k,
                            mediaId = request.tvId,
                            mediaType = RequestPostRequest.MediaType.TV,
                            seasons = request.seasons,
                            serverId = serverId,
                            profileId = request.profileId,
                            rootFolder = request.folder,
                            tags = emptyList(),
                        ),
                    )
                }
            currentCoroutineContext().ensureActive()
            if (api !== client || seerrServerRepository.currentUserId.first() != currentUserId) {
                throw CancellationException("Seerr session changed")
            }
            return outcome
        }

        suspend fun cancelRequest(
            media: MediaInfo?,
            type: SeerrItemType,
            tmdbId: Int,
            requestId: Int,
            is4k: Boolean,
            expectedClient: SeerrApiClient = api,
        ) {
            val client = expectedClient
            if (api !== client) throw CancellationException("Seerr session changed")
            val owner = seerrServerRepository.current.firstOrNull()?.config
            val target = media.singleCancellationTarget(owner, type, tmdbId)
            check(target?.id == requestId && (target.is4k == true) == is4k) { "No unambiguous authorized cancellation target" }
            currentCoroutineContext().ensureActive()
            if (api !== client ||
                seerrServerRepository.currentUserId.first() != owner?.id
            ) {
                throw CancellationException("Seerr session changed")
            }
            client.requestApi.requestRequestIdDelete(requestId.toString())
            currentCoroutineContext().ensureActive()
            if (api !== client ||
                seerrServerRepository.currentUserId.first() != owner?.id
            ) {
                throw CancellationException("Seerr session changed")
            }
        }

        suspend fun createImageUrl(
            imageType: ImageType,
            path: String?,
            mediaInfo: MediaInfo?,
            backdropHeight: Int = 1080,
            backdropWidth: Int = 1920,
        ): String? {
            if (mediaInfo != null) {
                val itemId = mediaInfo.jellyfinId
                if (itemId != null) {
                    return imageUrlService.getItemImageUrl(
                        itemId = itemId,
                        imageType = imageType,
                    )
                }
            }
            return path?.takeIf { it.isNotNullOrBlank() }?.let {
                val current = seerrServerRepository.current.firstOrNull() ?: return null
                val cacheImages = current.serverConfig.cacheImages == true
                val base =
                    if (cacheImages) {
                        current.server.url.removeSuffix("/") + "/imageproxy/tmdb"
                    } else {
                        "https://image.tmdb.org"
                    }
                val prefix =
                    when (imageType) {
                        ImageType.PRIMARY -> "/t/p/w500"
                        ImageType.BACKDROP -> "/t/p/w${backdropWidth}_and_h${backdropHeight}_multi_faces"
                        else -> throw IllegalArgumentException("Image type not supported: $imageType")
                    }
                return "${base}${prefix}$path"
            }
        }

        suspend fun getProfilesAndFolders(
            type: SeerrItemType,
            include4k: Boolean = true,
        ): SeerrRequestData {
            var result = SeerrRequestData()
            val current = seerrServerRepository.current.firstOrNull()
            if (current != null && current.config.hasPermission(SeerrPermission.REQUEST_ADVANCED)) {
                if (type == SeerrItemType.MOVIE) {
                    val radarrs = api.serviceApi.serviceRadarrGet()
                    val radarr =
                        radarrs.firstOrNull { it.isDefault && !it.is4k }
                            ?: radarrs.firstOrNull { !it.is4k }
                    val radarr4k =
                        radarrs.firstOrNull { it.isDefault && it.is4k }
                            ?: radarrs.firstOrNull { it.is4k }

                    if (radarr != null && radarr.id != null) {
                        val settings = api.serviceApi.serviceRadarrRadarrIdGet(radarr.id)

                        setProfilesAndFolder(
                            settings.profiles,
                            settings.rootFolders,
                            settings.server?.activeProfileId,
                            settings.server?.activeDirectory,
                        ) { profiles, rootFolders ->
                            result =
                                result.copy(
                                    serverId = radarr.id,
                                    profiles = profiles,
                                    rootFolders = rootFolders,
                                )
                        }
                    }
                    if (include4k && radarr4k != null && radarr4k.id != null) {
                        val settings = api.serviceApi.serviceRadarrRadarrIdGet(radarr4k.id)
                        setProfilesAndFolder(
                            settings.profiles,
                            settings.rootFolders,
                            settings.server?.activeProfileId,
                            settings.server?.activeDirectory,
                        ) { profiles, rootFolders ->
                            result =
                                result.copy(
                                    server4kId = radarr4k.id,
                                    profiles4k = profiles,
                                    rootFolders4k = rootFolders,
                                )
                        }
                    }
                } else {
                    val sonarrs = api.serviceApi.serviceSonarrGet()
                    val sonarr =
                        sonarrs.firstOrNull { it.isDefault && !it.is4k }
                            ?: sonarrs.firstOrNull { !it.is4k }
                    val sonarr4k =
                        sonarrs.firstOrNull { it.isDefault && it.is4k }
                            ?: sonarrs.firstOrNull { it.is4k }

                    if (sonarr != null && sonarr.id != null) {
                        val settings = api.serviceApi.serviceSonarrSonarrIdGet(sonarr.id)

                        setProfilesAndFolder(
                            settings.profiles,
                            settings.rootFolders,
                            settings.server?.activeProfileId,
                            settings.server?.activeDirectory,
                        ) { profiles, rootFolders ->
                            result =
                                result.copy(
                                    serverId = sonarr.id,
                                    profiles = profiles,
                                    rootFolders = rootFolders,
                                )
                        }
                    }
                    if (include4k && sonarr4k != null && sonarr4k.id != null) {
                        val settings = api.serviceApi.serviceSonarrSonarrIdGet(sonarr4k.id)
                        setProfilesAndFolder(
                            settings.profiles,
                            settings.rootFolders,
                            settings.server?.activeProfileId,
                            settings.server?.activeDirectory,
                        ) { profiles, rootFolders ->
                            result =
                                result.copy(
                                    server4kId = sonarr4k.id,
                                    profiles4k = profiles,
                                    rootFolders4k = rootFolders,
                                )
                        }
                    }
                }
            }
            return result
        }

        private fun setProfilesAndFolder(
            profiles: List<ServiceProfile>?,
            rootFolders: List<RootFolder>?,
            activeProfileId: Int?,
            activeDirectory: String?,
            setter: (List<SeerrProfile>, List<SeerrRootFolder>) -> Unit,
        ) {
            val profiles =
                profiles.orEmpty().mapNotNull {
                    if (it.id != null && it.name != null) {
                        SeerrProfile(it.id, it.name, activeProfileId == it.id)
                    } else {
                        null
                    }
                }
            val rootFolders =
                rootFolders.orEmpty().mapNotNull {
                    if (it.id != null && it.path != null) {
                        val freeSpace = it.freeSpace?.let { formatBytes(it) } ?: ""
                        SeerrRootFolder(it.id, it.path, freeSpace, activeDirectory == it.path)
                    } else {
                        null
                    }
                }
            setter.invoke(profiles, rootFolders)
        }

        suspend fun createDiscoverItem(item: Any): DiscoverItem =
            when (item) {
                is MovieResult -> createDiscoverItem(item)
                is MovieDetails -> createDiscoverItem(item)
                is TvResult -> createDiscoverItem(item)
                is TvDetails -> createDiscoverItem(item)
                is SeerrSearchResult -> createDiscoverItem(item)
                is CreditCast -> createDiscoverItem(item)
                is CreditCrew -> createDiscoverItem(item)
                else -> throw IllegalArgumentException("Unsupported type ${item::class.qualifiedName}")
            }

        suspend fun createDiscoverItem(movie: MovieResult): DiscoverItem =
            DiscoverItem(
                id = movie.id,
                type = SeerrItemType.MOVIE,
                title = movie.title,
                subtitle = null,
                overview = movie.overview,
                availability =
                    SeerrAvailability.from(movie.mediaInfo?.status)
                        ?: SeerrAvailability.UNKNOWN,
                releaseDate = toLocalDate(movie.releaseDate),
                posterUrl = createImageUrl(ImageType.PRIMARY, movie.posterPath, movie.mediaInfo),
                backDropUrl = createImageUrl(ImageType.BACKDROP, movie.backdropPath, movie.mediaInfo),
                logoUrl = createImageUrl(ImageType.LOGO, null, movie.mediaInfo),
                jellyfinItemId = movie.mediaInfo?.jellyfinId,
                genreIds = movie.genreIds,
                voteAverage = movie.voteAverage?.toDouble(),
                voteCount = movie.voteCount,
                popularity = movie.popularity?.toDouble(),
            )

        suspend fun createDiscoverItem(movie: MovieDetails): DiscoverItem =
            DiscoverItem(
                id = movie.id ?: -1,
                type = SeerrItemType.MOVIE,
                title = movie.title,
                subtitle = null,
                overview = movie.overview,
                availability =
                    SeerrAvailability.from(movie.mediaInfo?.status)
                        ?: SeerrAvailability.UNKNOWN,
                releaseDate = toLocalDate(movie.releaseDate),
                posterUrl = createImageUrl(ImageType.PRIMARY, movie.posterPath, movie.mediaInfo),
                backDropUrl = createImageUrl(ImageType.BACKDROP, movie.backdropPath, movie.mediaInfo),
                logoUrl = createImageUrl(ImageType.LOGO, null, movie.mediaInfo),
                jellyfinItemId = movie.mediaInfo?.jellyfinId,
            )

        suspend fun createDiscoverItem(tv: TvResult): DiscoverItem =
            DiscoverItem(
                id = tv.id!!,
                type = SeerrItemType.TV,
                title = tv.name,
                subtitle = null,
                overview = tv.overview,
                availability =
                    SeerrAvailability.from(tv.mediaInfo?.status)
                        ?: SeerrAvailability.UNKNOWN,
                releaseDate = toLocalDate(tv.firstAirDate),
                posterUrl = createImageUrl(ImageType.PRIMARY, tv.posterPath, tv.mediaInfo),
                backDropUrl = createImageUrl(ImageType.BACKDROP, tv.backdropPath, tv.mediaInfo),
                logoUrl = createImageUrl(ImageType.LOGO, null, tv.mediaInfo),
                jellyfinItemId = tv.mediaInfo?.jellyfinId,
                genreIds = tv.genreIds,
                voteAverage = tv.voteAverage?.toDouble(),
                voteCount = tv.voteCount,
                popularity = tv.popularity?.toDouble(),
            )

        suspend fun createDiscoverItem(tv: TvDetails): DiscoverItem =
            DiscoverItem(
                id = tv.id!!,
                type = SeerrItemType.TV,
                title = tv.name,
                subtitle = null,
                overview = tv.overview,
                availability =
                    SeerrAvailability.from(tv.mediaInfo?.status)
                        ?: SeerrAvailability.UNKNOWN,
                releaseDate = toLocalDate(tv.firstAirDate),
                posterUrl = createImageUrl(ImageType.PRIMARY, tv.posterPath, tv.mediaInfo),
                backDropUrl = createImageUrl(ImageType.BACKDROP, tv.backdropPath, tv.mediaInfo),
                logoUrl = createImageUrl(ImageType.LOGO, null, tv.mediaInfo),
                jellyfinItemId = tv.mediaInfo?.jellyfinId,
            )

        suspend fun createDiscoverItem(search: SeerrSearchResult): DiscoverItem =
            DiscoverItem(
                id = search.id,
                type = SeerrItemType.fromString(search.mediaType),
                title = search.title ?: search.name,
                subtitle = null,
                overview = search.overview,
                availability =
                    SeerrAvailability.from(search.mediaInfo?.status)
                        ?: SeerrAvailability.UNKNOWN,
                releaseDate = toLocalDate(search.releaseDate ?: search.firstAirDate),
                posterUrl = createImageUrl(ImageType.PRIMARY, search.posterPath, search.mediaInfo),
                backDropUrl = createImageUrl(ImageType.BACKDROP, search.backdropPath, search.mediaInfo),
                logoUrl = createImageUrl(ImageType.LOGO, null, search.mediaInfo),
                jellyfinItemId = search.mediaInfo?.jellyfinId,
            )

        suspend fun createDiscoverItem(credit: CreditCast): DiscoverItem =
            DiscoverItem(
                id = credit.id!!,
                type = SeerrItemType.fromString(credit.mediaType, SeerrItemType.PERSON),
                title = credit.name ?: credit.title,
                subtitle = credit.character,
                overview = credit.overview,
                availability =
                    SeerrAvailability.from(credit.mediaInfo?.status)
                        ?: SeerrAvailability.UNKNOWN,
                releaseDate = toLocalDate(credit.releaseDate ?: credit.firstAirDate),
                posterUrl =
                    createImageUrl(
                        ImageType.PRIMARY,
                        credit.posterPath ?: credit.profilePath,
                        credit.mediaInfo,
                    ),
                backDropUrl =
                    createImageUrl(
                        ImageType.BACKDROP,
                        credit.backdropPath,
                        credit.mediaInfo,
                    ),
                logoUrl = createImageUrl(ImageType.LOGO, null, credit.mediaInfo),
                jellyfinItemId = credit.mediaInfo?.jellyfinId,
            )

        suspend fun createDiscoverItem(credit: CreditCrew): DiscoverItem =
            DiscoverItem(
                id = credit.id!!,
                type = SeerrItemType.fromString(credit.mediaType, SeerrItemType.PERSON),
                title = credit.name ?: credit.title,
                subtitle = credit.job,
                overview = credit.overview,
                availability =
                    SeerrAvailability.from(credit.mediaInfo?.status)
                        ?: SeerrAvailability.UNKNOWN,
                releaseDate = toLocalDate(credit.releaseDate ?: credit.firstAirDate),
                posterUrl =
                    createImageUrl(
                        ImageType.PRIMARY,
                        credit.posterPath ?: credit.profilePath,
                        credit.mediaInfo,
                    ),
                backDropUrl =
                    createImageUrl(
                        ImageType.BACKDROP,
                        credit.backdropPath,
                        credit.mediaInfo,
                    ),
                logoUrl = createImageUrl(ImageType.LOGO, null, credit.mediaInfo),
                jellyfinItemId = credit.mediaInfo?.jellyfinId,
            )
    }

val MediaInfo.jellyfinId: UUID?
    get() = jellyfinMediaId4k?.toUUIDOrNull() ?: jellyfinMediaId?.toUUIDOrNull()

val MediaInfo.jellyfinIdAsString: String?
    get() = jellyfinMediaId4k ?: jellyfinMediaId

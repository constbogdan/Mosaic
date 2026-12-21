package com.github.damontecres.wholphin.util

import androidx.annotation.StringRes
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.github.damontecres.wholphin.R
import com.github.damontecres.wholphin.api.seerr.SeerrApiClient
import com.github.damontecres.wholphin.api.seerr.model.MovieResult
import com.github.damontecres.wholphin.api.seerr.model.TvResult
import com.github.damontecres.wholphin.data.filter.DiscoverFilter
import com.github.damontecres.wholphin.data.model.DiscoverItem
import com.github.damontecres.wholphin.data.model.SeerrAvailability
import com.github.damontecres.wholphin.data.model.SeerrItemType
import com.github.damontecres.wholphin.services.SeerrApi
import com.github.damontecres.wholphin.services.SeerrSearchResult
import com.github.damontecres.wholphin.ui.discover.discoverGenreTitle
import com.github.damontecres.wholphin.ui.util.ResStringProvider
import com.github.damontecres.wholphin.ui.util.StringProvider
import com.google.common.cache.CacheBuilder
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.Serializable
import java.util.concurrent.atomic.AtomicBoolean
import java.util.function.Predicate

/**
 * A [RequestPager] for Seerr server queries
 */
class DiscoverRequestPager<T>(
    private val api: SeerrApi,
    val requestHandler: DiscoverRequestHandler<T>,
    val transform: suspend (T) -> DiscoverItem,
    private val scope: CoroutineScope,
    private val pageSize: Int = SEERR_PAGE_SIZE,
    cacheSize: Long = 16,
    private val hideBlocklistedItems: Boolean = false,
    private val isCurrent: () -> Boolean = { true },
) : AbstractList<DiscoverItem?>(),
    BlockingList<DiscoverItem?> {
    private val client = api.api

    private data class Key(
        val type: SeerrItemType,
        val id: Int,
    )

    private data class Location(
        val key: Key,
        val page: Int,
    )

    private val mutex = Mutex()
    private val pending = AtomicBoolean(false)
    var pageFailure by mutableStateOf<Pair<Int, Exception>?>(null)
        private set
    private var locations by mutableStateOf<List<Location>>(emptyList())
    private val seen = mutableSetOf<Key>()
    private val pages = CacheBuilder.newBuilder().maximumSize(cacheSize).build<Int, Map<Key, DiscoverItem>>()
    private var nextPage = 1
    private var exhausted by mutableStateOf(false)
    private var publishedSize by mutableIntStateOf(0)
    override val size: Int get() = publishedSize
    val hasKnownTotal: Boolean get() = exhausted
    internal val cachedPageCount: Long get() = pages.size()

    suspend fun init(initialPosition: Int = 0): DiscoverRequestPager<T> {
        loadThrough(initialPosition.coerceAtLeast(0))
        return this
    }

    override fun get(index: Int): DiscoverItem? {
        if (index !in 0 until size) throw IndexOutOfBoundsException("$index of $size")
        if (!isCurrent() || api.api !== client) return null
        val location = locations.getOrNull(index)
        val item = location?.let { pages.getIfPresent(it.page)?.get(it.key) }
        if (item == null) requestPage(index)
        return item
    }

    private fun requestPage(index: Int) {
        if (pageFailure != null || !pending.compareAndSet(false, true)) return
        scope.launch(WholphinDispatchers.IO) {
            try {
                loadThrough(index, stopOnFailure = true)
            } catch (ex: CancellationException) {
                throw ex
            } catch (ex: Exception) {
                if (isCurrent() && api.api === client) {
                    pending.set(false)
                    pageFailure = index to ex
                }
            } finally {
                pending.set(false)
            }
        }
    }

    fun retryFailedPage() {
        val failed = pageFailure ?: return
        pageFailure = null
        requestPage(failed.first)
    }

    override suspend fun getBlocking(index: Int): DiscoverItem? {
        if (index !in 0 until size) throw IndexOutOfBoundsException("$index of $size")
        loadThrough(index)
        return locations.getOrNull(index)?.let { pages.getIfPresent(it.page)?.get(it.key) }
    }

    override suspend fun indexOfBlocking(predicate: Predicate<DiscoverItem?>): Int {
        var index = 0
        while (index < size) {
            val item = getBlocking(index)
            if (item != null && predicate.test(item)) return index
            index++
        }
        return -1
    }

    private suspend fun loadThrough(
        position: Int,
        stopOnFailure: Boolean = false,
    ) = mutex.withLock {
        if (!isCurrent() || api.api !== client) throw CancellationException("Discover session changed")
        if (stopOnFailure && pageFailure != null) return@withLock
        var rebuilt = false
        while (true) {
            while (!exhausted && position >= locations.size) {
                if (!isCurrent() || api.api !== client) throw CancellationException("Discover session changed")
                val page = nextPage
                val result = requestHandler.execute(client, page)
                val visible =
                    result.items.map { transform(it) }.filter {
                        !hideBlocklistedItems || it.availability != SeerrAvailability.BLOCKLISTED
                    }
                if (!isCurrent() || api.api !== client) throw CancellationException("Discover session changed")
                val pageItems = mutableMapOf<Key, DiscoverItem>()
                val additions = mutableListOf<Location>()
                visible.forEach { item ->
                    val key = Key(item.type, item.id)
                    if (seen.add(key)) {
                        additions.add(Location(key, page))
                        pageItems[key] = item
                    }
                }
                pages.put(page, pageItems)
                locations = locations + additions
                nextPage++
                exhausted = result.totalCount?.let { page.toLong() * pageSize >= it.toLong() } ?: result.items.isEmpty()
                publishedSize = locations.size + if (exhausted) 0 else 1
            }
            val location = locations.getOrNull(position)
            if (location != null) {
                if (pages.getIfPresent(location.page) == null) {
                    if (!isCurrent() || api.api !== client) throw CancellationException("Discover session changed")
                    val result = requestHandler.execute(client, location.page)
                    val restored = result.items.map { transform(it) }.associateBy { Key(it.type, it.id) }
                    if (!isCurrent() || api.api !== client) throw CancellationException("Discover session changed")
                    pages.put(location.page, restored)
                }
                if (pages.getIfPresent(location.page)?.containsKey(location.key) == false && !rebuilt) {
                    // A reloaded server page changed. Rebuild the compact index rather than leave
                    // a permanent placeholder at the old virtual position.
                    pages.invalidateAll()
                    seen.clear()
                    locations = emptyList()
                    nextPage = 1
                    exhausted = false
                    publishedSize = 1
                    rebuilt = true
                    continue
                }
                if (pages.getIfPresent(location.page)?.containsKey(location.key) == false) {
                    throw IllegalStateException("Discover results changed while restoring a page")
                }
            }
            break
        }
    }
}

const val SEERR_PAGE_SIZE = 20

enum class DiscoverRequestType(
    @param:StringRes val stringRes: Int,
) {
    DISCOVER_TV(R.string.discover_tv),
    DISCOVER_MOVIES(R.string.discover_movies),
    TRENDING(R.string.trending),
    UPCOMING_TV(R.string.upcoming_tv),
    UPCOMING_MOVIES(R.string.upcoming_movies),
    UNKNOWN(R.string.unknown),
}

@Serializable
sealed interface DiscoverPagerType {
    val title: StringProvider

    @Serializable
    data class RequestType(
        val type: DiscoverRequestType,
    ) : DiscoverPagerType {
        override val title: StringProvider = ResStringProvider(type.stringRes)
    }

    @Serializable
    data class Genre(
        val genreId: Int,
        val name: String,
        val type: SeerrItemType,
    ) : DiscoverPagerType {
        override val title: StringProvider = discoverGenreTitle(name, type)
    }
}

/**
 * Specifies how a [RequestPager] should prepare and execute API calls
 */
interface DiscoverRequestHandler<T> {
    suspend fun execute(
        api: SeerrApiClient,
        pageNumber: Int,
    ): QueryResult<T>
}

class DiscoverTvRequestHandler(
    val filter: DiscoverFilter = DiscoverFilter(),
) : DiscoverRequestHandler<TvResult> {
    override suspend fun execute(
        api: SeerrApiClient,
        pageNumber: Int,
    ): QueryResult<TvResult> =
        filter.discoverTv(api.searchApi, pageNumber).let {
            QueryResult(it.results.orEmpty(), it.totalResults)
        }
}

class DiscoverMovieRequestHandler(
    val filter: DiscoverFilter = DiscoverFilter(),
) : DiscoverRequestHandler<MovieResult> {
    override suspend fun execute(
        api: SeerrApiClient,
        pageNumber: Int,
    ): QueryResult<MovieResult> =
        filter.discoverMovies(api.searchApi, pageNumber).let {
            QueryResult(it.results.orEmpty(), it.totalResults)
        }
}

val TrendingRequestHandler =
    object : DiscoverRequestHandler<SeerrSearchResult> {
        override suspend fun execute(
            api: SeerrApiClient,
            pageNumber: Int,
        ): QueryResult<SeerrSearchResult> =
            api.searchApi.discoverTrendingGet(page = pageNumber).let {
                QueryResult(it.results.orEmpty(), it.totalResults)
            }
    }

val UpcomingTvRequestHandler =
    object : DiscoverRequestHandler<TvResult> {
        override suspend fun execute(
            api: SeerrApiClient,
            pageNumber: Int,
        ): QueryResult<TvResult> =
            api.searchApi.discoverTvUpcomingGet(page = pageNumber).let {
                QueryResult(it.results.orEmpty(), it.totalResults)
            }
    }

val UpcomingMovieRequestHandler =
    object : DiscoverRequestHandler<MovieResult> {
        override suspend fun execute(
            api: SeerrApiClient,
            pageNumber: Int,
        ): QueryResult<MovieResult> =
            api.searchApi.discoverMoviesUpcomingGet(page = pageNumber).let {
                QueryResult(it.results.orEmpty(), it.totalResults)
            }
    }

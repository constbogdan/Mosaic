package com.github.damontecres.wholphin.data.model

import com.github.damontecres.wholphin.ui.detail.CardGridItem
import java.time.Instant

enum class WatchlistCategory(
    val query: String,
) {
    ALL("all"),
    MOVIES("movies"),
    SHOWS("series"),
    ANIMATION("animation"),
    DOCUMENTARY("documentary"),
}

enum class WatchlistMembership { UNKNOWN, MEMBER, NOT_MEMBER }

enum class WatchlistFilter { ALL, YES, NO }

enum class WatchlistSort(
    val query: String,
) {
    ADDED_DESC("added_desc"),
    ADDED_ASC("added_asc"),
    TITLE_ASC("title_asc"),
    TITLE_DESC("title_desc"),
}

data class WatchlistFilters(
    val owned: WatchlistFilter = WatchlistFilter.ALL,
    val watched: WatchlistFilter = WatchlistFilter.ALL,
    // V2 keeps sort in destination state; persisted filters remain backward-compatible.
    val sort: WatchlistSort = WatchlistSort.ADDED_DESC,
    val genreIds: List<Int>? = null,
    val mediaType: CatalogMediaType? = null,
) {
    val libraryStatus: String get() =
        when (owned) {
            WatchlistFilter.ALL -> "any"

            WatchlistFilter.YES -> "active"

            // Seerr's absent excludes archived titles; this is deliberately not !active.
            WatchlistFilter.NO -> "absent"
        }
    val watchedQuery: String get() =
        when (watched) {
            WatchlistFilter.ALL -> "all"

            WatchlistFilter.YES -> "watched"

            // Preserve Seerr's accepted inclusion of Unknown playback state.
            WatchlistFilter.NO -> "not_watched"
        }

    fun encode(): String =
        if (genreIds == null && mediaType == null) {
            "${owned.name}:${watched.name}"
        } else {
            "${owned.name}:${watched.name}:${genreIds.orEmpty().joinToString(",")}:${mediaType?.name.orEmpty()}"
        }

    companion object {
        fun decode(value: String?): WatchlistFilters {
            val parts = value.orEmpty().split(':')

            fun selection(index: Int) = WatchlistFilter.entries.firstOrNull { it.name == parts.getOrNull(index) } ?: WatchlistFilter.ALL
            val savedGenres = parts.getOrNull(2).orEmpty()
            val genres =
                savedGenres
                    .takeIf { it.matches(Regex("[1-9][0-9]*(,[1-9][0-9]*)*")) }
                    ?.split(',')
                    ?.takeIf { it.size <= 32 }
                    ?.map { it.toIntOrNull() }
                    ?.takeIf { ids -> ids.all { it != null } }
                    ?.filterNotNull()
                    ?.distinct()
                    ?.sorted()
                    ?.takeIf { it.isNotEmpty() }
            val mediaType = CatalogMediaType.entries.firstOrNull { it.name == parts.getOrNull(3) }
            return WatchlistFilters(selection(0), selection(1), genreIds = genres, mediaType = mediaType)
        }
    }
}

data class WatchlistEntry(
    val key: MediaKey.Catalog,
    val title: String,
    val addedAt: Instant,
    val posterPath: String?,
    val backdropPath: String?,
    val genreIds: List<Int>?,
    val item: DiscoverItem,
) : CardGridItem {
    override val gridId: String get() = "${key.mediaType}:${key.tmdbId}"
    override val playable: Boolean = false
    override val sortName: String get() = addedAt.toString()
}

data class WatchlistPage(
    val page: Int,
    val totalPages: Int,
    val totalResults: Int,
    val entries: List<WatchlistEntry>,
)

internal fun watchlistFocusAfterRemoval(
    index: Int,
    remaining: Int,
): Int = index.coerceIn(0, (remaining - 1).coerceAtLeast(0))

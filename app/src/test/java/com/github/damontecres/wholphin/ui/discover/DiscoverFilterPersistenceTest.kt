package com.github.damontecres.wholphin.ui.discover

import com.github.damontecres.wholphin.data.filter.DiscoverFilter
import com.github.damontecres.wholphin.util.DiscoverRequestType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Test
import java.util.UUID

class DiscoverFilterPersistenceTest {
    @Test
    fun `persisted filters are isolated by server user route and media type`() {
        val filter = DiscoverFilter()
        val jellyfin = UUID.fromString("00000000-0000-0000-0000-000000000001")
        val otherJellyfin = UUID.fromString("00000000-0000-0000-0000-000000000002")
        val server = "https://example.invalid"
        val key = discoverDisplayStorageKey(DiscoverRequestType.DISCOVER_MOVIES, server, jellyfin, 2, filter)
        assertNotEquals(key, discoverDisplayStorageKey(DiscoverRequestType.DISCOVER_MOVIES, "https://other.invalid", jellyfin, 2, filter))
        assertNotEquals(key, discoverDisplayStorageKey(DiscoverRequestType.DISCOVER_MOVIES, server, otherJellyfin, 2, filter))
        assertNotEquals(key, discoverDisplayStorageKey(DiscoverRequestType.DISCOVER_MOVIES, server, jellyfin, 3, filter))
        assertNotEquals(key, discoverDisplayStorageKey(DiscoverRequestType.DISCOVER_TV, server, jellyfin, 2, filter))
        assertNotEquals(
            key,
            discoverDisplayStorageKey(DiscoverRequestType.DISCOVER_MOVIES, server, jellyfin, 2, DiscoverFilter(genreIds = listOf(99))),
        )
        assertFalse(key.contains(server))
    }

    @Test
    fun `navigation constraints override saved filters without losing unrelated choices`() {
        val saved = DiscoverFilter(genreIds = listOf(1), language = "en", voteAverageGte = 7)
        val initial = DiscoverFilter(genreIds = listOf(99))
        val result = preserveInitialDiscoverFilters(saved, initial)
        assertEquals(listOf(99), result.genreIds)
        assertEquals("en", result.language)
        assertEquals(7, result.voteAverageGte)
    }
}

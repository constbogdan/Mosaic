package com.github.damontecres.wholphin.services

import com.github.damontecres.wholphin.ui.nav.NavDrawerItem
import org.junit.Assert.assertEquals
import org.junit.Test

class NavDrawerServiceTest {
    @Test
    fun watchlistV2AndOriginalAreVisibleWhenSeerrIsActive() {
        assertEquals(
            listOf(
                NavDrawerItem.Favorites,
                NavDrawerItem.Discover,
                NavDrawerItem.Fresh,
                NavDrawerItem.LeavingSoon,
                NavDrawerItem.Collections,
                NavDrawerItem.Watchlist,
                NavDrawerItem.WatchlistV2,
            ),
            builtInNavItems(discoverActive = true),
        )
    }

    @Test
    fun enhancedDestinationsRemainHiddenWhenSeerrIsInactive() {
        assertEquals(listOf(NavDrawerItem.Favorites), builtInNavItems(discoverActive = false))
    }
}

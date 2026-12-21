package com.github.damontecres.wholphin.util

import com.github.damontecres.wholphin.api.seerr.SeerrApiClient
import com.github.damontecres.wholphin.data.model.DiscoverItem
import com.github.damontecres.wholphin.data.model.SeerrAvailability
import com.github.damontecres.wholphin.data.model.SeerrItemType
import com.github.damontecres.wholphin.services.SeerrApi
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DiscoverRequestPagerTest {
    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    @Test
    fun `asynchronous page failure waits for explicit retry`() =
        runTest {
            val previousDispatcher = WholphinDispatchers.IO
            WholphinDispatchers.IO = StandardTestDispatcher(testScheduler)
            try {
                val api = mockk<SeerrApi>()
                every { api.api } returns mockk<SeerrApiClient>()
                val calls = mutableListOf<Int>()
                var fail = true
                val handler =
                    object : DiscoverRequestHandler<DiscoverItem> {
                        override suspend fun execute(
                            api: SeerrApiClient,
                            pageNumber: Int,
                        ): QueryResult<DiscoverItem> {
                            calls.add(pageNumber)
                            if (pageNumber == 2 && fail) {
                                fail = false
                                error("fixture failure")
                            }
                            return QueryResult(listOf(item(pageNumber, SeerrItemType.MOVIE)), 2)
                        }
                    }
                val pager = DiscoverRequestPager(api, handler, { it }, this, pageSize = 1).init()
                assertNull(pager[1])
                advanceUntilIdle()
                assertTrue(pager.pageFailure != null)
                assertNull(pager[1])
                advanceUntilIdle()
                assertEquals(listOf(1, 2), calls)
                pager.retryFailedPage()
                advanceUntilIdle()
                assertNull(pager.pageFailure)
                assertEquals(2, pager[1]?.id)
                assertEquals(listOf(1, 2, 2), calls)
            } finally {
                WholphinDispatchers.IO = previousDispatcher
            }
        }

    private fun item(
        id: Int,
        type: SeerrItemType,
        availability: SeerrAvailability = SeerrAvailability.UNKNOWN,
    ) = DiscoverItem(id, type, null, null, null, availability, null, null, null, null, null)

    @Test
    fun `deep restoration scans sparse pages without retaining every page`() =
        runTest {
            val api = mockk<SeerrApi>()
            every { api.api } returns mockk<SeerrApiClient>()
            val calls = mutableListOf<Int>()
            val handler =
                object : DiscoverRequestHandler<DiscoverItem> {
                    override suspend fun execute(
                        api: SeerrApiClient,
                        pageNumber: Int,
                    ): QueryResult<DiscoverItem> {
                        calls.add(pageNumber)
                        val value =
                            item(
                                pageNumber,
                                SeerrItemType.MOVIE,
                                if (pageNumber == 2) SeerrAvailability.BLOCKLISTED else SeerrAvailability.UNKNOWN,
                            )
                        return QueryResult(listOf(value), 4)
                    }
                }
            val pager = DiscoverRequestPager(api, handler, { it }, this, pageSize = 1, cacheSize = 1, hideBlocklistedItems = true).init(2)
            assertEquals(4, pager.getBlocking(2)?.id)
            assertTrue(pager.hasKnownTotal)
            assertEquals(3, pager.size)
            assertEquals(listOf(1, 2, 3, 4), calls)
            assertTrue(pager.cachedPageCount <= 1)
        }

    @Test
    fun `empty result is a known empty list`() =
        runTest {
            val api = mockk<SeerrApi>()
            every { api.api } returns mockk<SeerrApiClient>()
            val handler =
                object : DiscoverRequestHandler<DiscoverItem> {
                    override suspend fun execute(
                        api: SeerrApiClient,
                        pageNumber: Int,
                    ) = QueryResult<DiscoverItem>(emptyList(), 0)
                }
            val pager = DiscoverRequestPager(api, handler, { it }, this).init()
            assertEquals(0, pager.size)
            assertTrue(pager.hasKnownTotal)
        }

    @Test
    fun `changed evicted page rebuilds its index instead of leaving a placeholder`() =
        runTest {
            val api = mockk<SeerrApi>()
            every { api.api } returns mockk<SeerrApiClient>()
            var firstId = 1
            val handler =
                object : DiscoverRequestHandler<DiscoverItem> {
                    override suspend fun execute(
                        api: SeerrApiClient,
                        pageNumber: Int,
                    ) = QueryResult(listOf(item(if (pageNumber == 1) firstId else 2, SeerrItemType.MOVIE)), 2)
                }
            val pager = DiscoverRequestPager(api, handler, { it }, this, pageSize = 1, cacheSize = 1).init()
            assertEquals(2, pager.getBlocking(1)?.id)
            firstId = 3
            assertEquals(3, pager.getBlocking(0)?.id)
            assertTrue(pager.cachedPageCount <= 1)
        }

    @Test
    fun `session change during fetch rejects old results`() =
        runTest {
            val api = mockk<SeerrApi>()
            every { api.api } returns mockk<SeerrApiClient>()
            var current = true
            val handler =
                object : DiscoverRequestHandler<DiscoverItem> {
                    override suspend fun execute(
                        api: SeerrApiClient,
                        pageNumber: Int,
                    ): QueryResult<DiscoverItem> {
                        current = false
                        return QueryResult(listOf(item(1, SeerrItemType.MOVIE)), 1)
                    }
                }
            val pager = DiscoverRequestPager(api, handler, { it }, this, isCurrent = { current })
            assertTrue(runCatching { pager.init() }.exceptionOrNull() is CancellationException)
            assertEquals(0, pager.size)
        }

    @Test
    fun `concurrent reads of a new page share one fetch`() =
        runTest {
            val api = mockk<SeerrApi>()
            every { api.api } returns mockk<SeerrApiClient>()
            val calls = mutableListOf<Int>()
            val handler =
                object : DiscoverRequestHandler<DiscoverItem> {
                    override suspend fun execute(
                        api: SeerrApiClient,
                        pageNumber: Int,
                    ): QueryResult<DiscoverItem> {
                        calls.add(pageNumber)
                        return QueryResult(listOf(item(pageNumber, SeerrItemType.MOVIE)), 2)
                    }
                }
            val pager = DiscoverRequestPager(api, handler, { it }, this, pageSize = 1).init()
            val first = async { pager.getBlocking(1) }
            val second = async { pager.getBlocking(1) }
            assertEquals(first.await(), second.await())
            assertEquals(listOf(1, 2), calls)
        }

    @Test
    fun `typed duplicates and blocked items compact without inventing totals and reload evicted pages`() =
        runTest {
            val api = mockk<SeerrApi>()
            every { api.api } returns mockk<SeerrApiClient>()
            val calls = mutableListOf<Int>()
            val movie = item(7, SeerrItemType.MOVIE)
            val tv = item(7, SeerrItemType.TV)
            val blocked = item(8, SeerrItemType.MOVIE, SeerrAvailability.BLOCKLISTED)
            val raw = mapOf(1 to listOf(movie, blocked), 2 to listOf(movie, tv), 3 to listOf(tv, blocked))
            val handler =
                object : DiscoverRequestHandler<DiscoverItem> {
                    override suspend fun execute(
                        api: SeerrApiClient,
                        pageNumber: Int,
                    ): QueryResult<DiscoverItem> {
                        calls.add(pageNumber)
                        return QueryResult(raw[pageNumber].orEmpty(), 6)
                    }
                }
            val pager = DiscoverRequestPager(api, handler, { it }, this, pageSize = 2, cacheSize = 1, hideBlocklistedItems = true).init()
            assertEquals(2, pager.size)
            assertFalse(pager.hasKnownTotal)
            assertEquals(movie, pager.getBlocking(0))
            assertEquals(tv, pager.getBlocking(1))
            assertNull(pager.getBlocking(2))
            assertTrue(pager.hasKnownTotal)
            assertEquals(2, pager.size)
            assertEquals(movie, pager.getBlocking(0))
            assertEquals(listOf(1, 2, 3, 1), calls)
            assertTrue(pager.cachedPageCount <= 1)
        }

    @Test
    fun `failed page can retry and session invalidation rejects further reads`() =
        runTest {
            val api = mockk<SeerrApi>()
            every { api.api } returns mockk<SeerrApiClient>()
            var fail = true
            var current = true
            val handler =
                object : DiscoverRequestHandler<DiscoverItem> {
                    override suspend fun execute(
                        api: SeerrApiClient,
                        pageNumber: Int,
                    ): QueryResult<DiscoverItem> {
                        if (pageNumber == 2 && fail) {
                            fail = false
                            error("fixture failure")
                        }
                        return QueryResult(listOf(item(pageNumber, SeerrItemType.MOVIE)), 2)
                    }
                }
            val pager = DiscoverRequestPager(api, handler, { it }, this, pageSize = 1, isCurrent = { current }).init()
            val failure = runCatching { pager.getBlocking(1) }.exceptionOrNull()
            assertTrue(failure is IllegalStateException && failure.message == "fixture failure")
            assertEquals(2, pager.getBlocking(1)?.id)
            current = false
            assertNull(pager[0])
            assertTrue(runCatching { pager.getBlocking(0) }.exceptionOrNull() is CancellationException)
            // A newly initialized stale request must fail closed.
            val cancelled =
                runCatching {
                    DiscoverRequestPager(api, handler, { it }, this, isCurrent = { current }).init()
                }.exceptionOrNull()
            assertTrue(cancelled is CancellationException)
        }
}

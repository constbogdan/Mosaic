package com.github.damontecres.wholphin.services

import com.github.damontecres.wholphin.api.seerr.SeerrApiClient
import com.github.damontecres.wholphin.api.seerr.infrastructure.Serializer
import com.github.damontecres.wholphin.api.seerr.model.MediaMembershipResponse
import com.github.damontecres.wholphin.api.seerr.model.PublicSettings
import com.github.damontecres.wholphin.api.seerr.model.User
import com.github.damontecres.wholphin.data.CurrentUser
import com.github.damontecres.wholphin.data.model.CatalogMediaType
import com.github.damontecres.wholphin.data.model.JellyfinServer
import com.github.damontecres.wholphin.data.model.JellyfinUser
import com.github.damontecres.wholphin.data.model.MediaKey
import com.github.damontecres.wholphin.data.model.SeerrAuthMethod
import com.github.damontecres.wholphin.data.model.SeerrAvailability
import com.github.damontecres.wholphin.data.model.SeerrServer
import com.github.damontecres.wholphin.data.model.SeerrUser
import com.github.damontecres.wholphin.data.model.WatchlistCategory
import com.github.damontecres.wholphin.data.model.WatchlistFilter
import com.github.damontecres.wholphin.data.model.WatchlistFilters
import com.github.damontecres.wholphin.data.model.WatchlistMembership
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.decodeFromString
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.UUID

class WatchlistContractTest {
    @Test fun generatedMediaMembershipResponseSupportsSelectedDimensions() {
        val result =
            Serializer.kotlinxSerializationJson.decodeFromString<MediaMembershipResponse>(
                """{"results":[{"mediaType":"movie","tmdbId":42,"membership":{"watchlist":"member","fresh":"unknown","leavingSoon":"absent","collections":{"state":"member","collectionIds":[7]}}}]}""",
            )
        val membership = result.results.single().membership
        assertEquals("member", membership.watchlist?.value)
        assertEquals("unknown", membership.fresh?.value)
        assertEquals("absent", membership.leavingSoon?.value)
        assertEquals(listOf(7), membership.collections?.collectionIds)
    }

    private val id = UUID.fromString("00000000-0000-0000-0000-000000000001")
    private val local = CurrentUser(JellyfinServer(id, null, "http://jellyfin.invalid", null), JellyfinUser(1, id, "viewer", id, null))
    private val current =
        CurrentSeerr(
            SeerrServer(1, "http://seerr.invalid"),
            SeerrUser(1, 1, SeerrAuthMethod.JELLYFIN, "viewer", null, null),
            User(id = 7, jellyfinUserId = id.toString()),
            PublicSettings(),
        )

    private fun backend(handler: (Request) -> Pair<Int, String>): WatchlistBackend {
        val http =
            OkHttpClient
                .Builder()
                .addInterceptor { chain ->
                    val (status, body) = handler(chain.request())
                    Response
                        .Builder()
                        .request(chain.request())
                        .protocol(Protocol.HTTP_1_1)
                        .code(status)
                        .message("fixture")
                        .body(body.toResponseBody("application/json".toMediaType()))
                        .build()
                }.build()
        return PersonalWatchlistBackend(SeerrApiClient("http://seerr.invalid/api/v1", null, http), current)
    }

    @Test fun personalIdentityRejectsSharedKeysUnlinkedAndWrongJellyfinUsers() {
        assertNotNull(personalWatchlistIdentity(current, local))
        assertNull(personalWatchlistIdentity(current.copy(user = current.user.copy(authMethod = SeerrAuthMethod.API_KEY)), local))
        assertNull(personalWatchlistIdentity(current.copy(config = User(id = 7)), local))
        assertNull(personalWatchlistIdentity(current.copy(config = User(id = 7, jellyfinUserId = UUID.randomUUID().toString())), local))
        assertNull(personalWatchlistIdentity(current, local.copy(user = local.user.copy(rowId = 2))))
        assertNull(personalWatchlistIdentity(null, local))
        assertNotEquals(
            personalWatchlistIdentity(current, local),
            personalWatchlistIdentity(current.copy(server = current.server.copy(url = "http://other.invalid")), local),
        )
        assertNotEquals(
            personalWatchlistIdentity(current, local),
            personalWatchlistIdentity(current.copy(config = current.config.copy(id = 8)), local),
        )
        assertEquals(
            personalWatchlistIdentity(current, local),
            personalWatchlistIdentity(current, local.copy(server = local.server.copy(lastUsed = java.time.ZonedDateTime.now()))),
        )
    }

    @Test fun everyCategoryAndPageExplicitlyIncludesWatchedAndOwnedItems() =
        runTest {
            val requests = mutableListOf<Request>()
            val backend =
                backend { request ->
                    requests += request
                    200 to
                        """{"page":2,"totalPages":3,"totalResults":45,"source":"local","results":[
                            {"tmdbId":7,"mediaType":"movie","title":"Saved watched title","createdAt":"2026-11-10T00:00:00Z"}
                        ]}"""
                }
            WatchlistCategory.entries.forEach { category ->
                val page = backend.page(category, 2)
                assertEquals(45, page.totalResults)
                assertEquals("Saved watched title", page.entries.single().title)
                assertNull(page.entries.single().posterPath)
                assertNull(
                    page.entries
                        .single()
                        .item.posterUrl,
                )
                assertNull(page.entries.single().genreIds)
            }
            assertEquals(listOf("all", "movies", "series", "animation", "documentary"), requests.map { it.url.queryParameter("category") })
            requests.forEach { request ->
                assertEquals("/api/v1/discover/watchlist", request.url.encodedPath)
                mapOf(
                    "owner" to "me",
                    "sort" to "added_desc",
                    "watched" to "all",
                    "libraryStatus" to "any",
                    "includeArtwork" to "true",
                    "page" to "2",
                ).forEach { (key, value) ->
                    assertEquals(value, request.url.queryParameter(key))
                }
            }
        }

    @Test fun identityOnlyPagePreservesPersonalFiltersAndTypedIdsWithoutArtwork() =
        runTest {
            val requests = mutableListOf<Request>()
            val backend =
                backend { request ->
                    requests += request
                    200 to """{"page":3,"totalPages":3,"totalResults":41,"source":"local","results":[
                        {"tmdbId":645,"mediaType":"movie","title":"Movie","createdAt":"2026-11-10T00:00:00Z"}
                    ]}"""
                }
            val filters = WatchlistFilters(WatchlistFilter.YES, WatchlistFilter.NO)
            val page = backend.pageWithoutArtwork(WatchlistCategory.MOVIES, 3, filters)
            assertEquals(41, page.totalResults)
            assertEquals(MediaKey.Catalog(CatalogMediaType.MOVIE, 645), page.entries.single().key)
            assertNull(page.entries.single().posterPath)
            val request = requests.single()
            assertEquals("me", request.url.queryParameter("owner"))
            assertEquals("movies", request.url.queryParameter("category"))
            assertEquals("added_desc", request.url.queryParameter("sort"))
            assertEquals("not_watched", request.url.queryParameter("watched"))
            assertEquals("active", request.url.queryParameter("libraryStatus"))
            assertEquals("false", request.url.queryParameter("includeArtwork"))
            assertEquals("3", request.url.queryParameter("page"))
        }

    @Test fun everyCombinedFilterUsesServerPaginationTotalsAndNoPerCardMetadataRequests() =
        runTest {
            val requests = mutableListOf<Request>()
            val backend =
                backend { request ->
                    requests += request
                    200 to """{"page":2,"totalPages":3,"totalResults":47,"source":"local","results":[
                    {"tmdbId":7,"mediaType":"movie","title":"Movie","createdAt":"2026-11-10T00:00:00Z"},
                    {"tmdbId":7,"mediaType":"tv","title":"Series","createdAt":"2026-11-10T00:00:00Z","watchState":"unknown"}
                ]}"""
                }
            for (category in WatchlistCategory.entries) {
                for (owned in WatchlistFilter.entries) {
                    for (watched in WatchlistFilter.entries) {
                        val result = backend.page(category, 2, WatchlistFilters(owned, watched))
                        assertEquals(47, result.totalResults)
                        assertEquals(3, result.totalPages)
                        assertEquals(2, result.entries.size)
                        assertTrue(result.entries.all { it.item.releaseDate == null })
                        assertEquals(category.query, requests.last().url.queryParameter("category"))
                        assertEquals(listOf("any", "active", "absent")[owned.ordinal], requests.last().url.queryParameter("libraryStatus"))
                        assertEquals(
                            listOf("all", "watched", "not_watched")[watched.ordinal],
                            requests.last().url.queryParameter("watched"),
                        )
                    }
                }
            }
            assertEquals(45, requests.size)
            assertTrue(requests.all { it.url.encodedPath == "/api/v1/discover/watchlist" && it.url.queryParameter("page") == "2" })
        }

    @Test fun optionalCatalogDatesUseTypedIdentityAndExistingArtworkWithoutExtraRequests() =
        runTest {
            var requests = 0
            val page =
                backend {
                    requests++
                    200 to """{"page":1,"totalPages":1,"totalResults":2,"source":"local","results":[
                    {"tmdbId":7,"mediaType":"movie","title":"Movie","createdAt":"2026-11-10T00:00:00Z",
                     "artwork":{"posterPath":"/movie.jpg","backdropPath":"/backdrop.jpg","releaseDate":"1999-03-31","firstAirDate":"2020-01-01"}},
                    {"tmdbId":7,"mediaType":"tv","title":"Series","createdAt":"2026-11-10T00:00:00Z",
                     "artwork":{"posterPath":"/series.jpg","firstAirDate":"2024-02-29","releaseDate":"2000-01-01"}}
                ]}"""
                }.page(WatchlistCategory.ALL, 1)
            assertEquals(1, requests)
            assertEquals(listOf(1999, 2024), page.entries.map { it.item.releaseDate?.year })
            assertEquals(listOf("/movie.jpg", "/series.jpg"), page.entries.map { it.posterPath })
            assertTrue(page.entries.all { it.item.posterUrl != null })
            assertNotNull(
                page.entries
                    .first()
                    .item.backDropUrl,
            )
            assertNotEquals(page.entries.first().key, page.entries.last().key)
        }

    @Test fun optionalWatchlistMediaStatusUsesExistingPayloadOnly() =
        runTest {
            var requests = 0
            val page =
                backend {
                    requests++
                    200 to """{"page":1,"totalPages":1,"totalResults":9,"source":"local","results":[
                    {"tmdbId":1,"mediaType":"movie","title":"Pending","createdAt":"2026-11-10T00:00:00Z","media":{"status":2}},
                    {"tmdbId":2,"mediaType":"movie","title":"Processing","createdAt":"2026-11-10T00:00:00Z","media":{"status":3}},
                    {"tmdbId":3,"mediaType":"movie","title":"Partial","createdAt":"2026-11-10T00:00:00Z","media":{"status":4}},
                    {"tmdbId":4,"mediaType":"movie","title":"Available","createdAt":"2026-11-10T00:00:00Z","media":{"status":5}},
                    {"tmdbId":5,"mediaType":"movie","title":"Blocked","createdAt":"2026-11-10T00:00:00Z","media":{"status":6}},
                    {"tmdbId":6,"mediaType":"movie","title":"Deleted","createdAt":"2026-11-10T00:00:00Z","media":{"status":7}},
                    {"tmdbId":7,"mediaType":"movie","title":"Unlinked","createdAt":"2026-11-10T00:00:00Z","media":null},
                    {"tmdbId":8,"mediaType":"tv","title":"Unknown","createdAt":"2026-11-10T00:00:00Z","media":{"status":99}},
                    {"tmdbId":9,"mediaType":"movie","title":"No media field","createdAt":"2026-11-10T00:00:00Z"}
                ]}"""
                }.page(WatchlistCategory.ALL, 1)
            assertEquals(1, requests)
            assertEquals(
                listOf(
                    SeerrAvailability.PENDING,
                    SeerrAvailability.PROCESSING,
                    SeerrAvailability.PARTIALLY_AVAILABLE,
                    SeerrAvailability.AVAILABLE,
                    SeerrAvailability.BLOCKLISTED,
                    SeerrAvailability.DELETED,
                    SeerrAvailability.UNKNOWN,
                    SeerrAvailability.UNKNOWN,
                    SeerrAvailability.UNKNOWN,
                ),
                page.entries.map { it.item.availability },
            )
        }

    @Test fun missingMalformedAndWrongMediaDatesNeverPreventWatchlistLoading() =
        runTest {
            val artwork =
                listOf(
                    "null",
                    "{}",
                    """{"releaseDate":null,"firstAirDate":null}""",
                    """{"releaseDate":"","firstAirDate":""}""",
                    """{"releaseDate":"2023-02-29","firstAirDate":"2024-02-30"}""",
                    """{"releaseDate":"not a date","firstAirDate":"2024-01-01T00:00:00Z"}""",
                    """{"releaseDate":"0000-01-01","firstAirDate":"0000-01-01"}""",
                )
            for (value in artwork) {
                val page =
                    backend {
                        200 to """{"page":1,"totalPages":1,"totalResults":2,"source":"local","results":[
                        {"tmdbId":7,"mediaType":"movie","title":"Movie","createdAt":"2026-11-10T00:00:00Z","artwork":$value},
                        {"tmdbId":7,"mediaType":"tv","title":"Series","createdAt":"2026-11-10T00:00:00Z","artwork":$value}
                    ]}"""
                    }.page(WatchlistCategory.ALL, 1)
                assertEquals(2, page.entries.size)
                assertTrue(page.entries.all { it.item.releaseDate == null })
            }
            for ((type, wrongDate) in listOf("movie" to "firstAirDate", "tv" to "releaseDate")) {
                val page =
                    backend {
                        200 to """{"page":1,"totalPages":1,"totalResults":1,"source":"local","results":[
                        {"tmdbId":7,"mediaType":"$type","title":"Saved","createdAt":"2026-11-10T00:00:00Z",
                         "artwork":{"$wrongDate":"2024-01-01"}}
                    ]}"""
                    }.page(WatchlistCategory.ALL, 1)
                assertNull(
                    page.entries
                        .single()
                        .item.releaseDate,
                )
            }
        }

    @Test fun membershipRequiresExactTypedResponseAndUnsupportedIsNotEmpty() =
        runTest {
            val keys = linkedSetOf(MediaKey.Catalog(CatalogMediaType.MOVIE, 7), MediaKey.Catalog(CatalogMediaType.SERIES, 7))
            val backend =
                backend { request ->
                    assertEquals("movie:7,tv:7", request.url.queryParameter("items"))
                    assertEquals("/api/v1/media/membership", request.url.encodedPath)
                    assertEquals("watchlist", request.url.queryParameter("types"))
                    assertNull(request.url.queryParameter("owner"))
                    200 to
                        """{"results":[{"tmdbId":7,"mediaType":"movie","membership":{"watchlist":"member"}},
                            {"tmdbId":7,"mediaType":"tv","membership":{"watchlist":"absent"}}]}"""
                }
            assertEquals(listOf(WatchlistMembership.MEMBER, WatchlistMembership.NOT_MEMBER), backend.membership(keys).values.toList())
            assertEquals(
                WatchlistMembership.UNKNOWN,
                backend { 200 to """{"results":[{"tmdbId":7,"mediaType":"movie","membership":{"watchlist":"unknown"}}]}""" }
                    .membership(setOf(keys.first()))
                    .values
                    .single(),
            )
            assertTrue(
                runCatching {
                    backend { 200 to """{"results":[{"tmdbId":7,"mediaType":"movie","membership":{}}]}""" }
                        .membership(setOf(keys.first()))
                }.isFailure,
            )
            assertTrue(runCatching { backend { 200 to """{"results":[]}""" }.membership(keys) }.isFailure)
            assertTrue(runCatching { backend { 404 to "{}" }.membership(keys) }.exceptionOrNull() is WatchlistUnavailable)
        }

    @Test fun ownMutationsUseTypedBodyAndDeleteQueryWithoutOwnerOverrides() =
        runTest {
            val requests = mutableListOf<Request>()
            val backend =
                backend { request ->
                    requests += request
                    if (request.method == "POST") {
                        val body = okio.Buffer().also { request.body!!.writeTo(it) }.readUtf8()
                        assertTrue(body.contains("\"mediaType\":\"tv\""))
                        assertTrue(body.contains("\"tmdbId\":7"))
                        assertFalse(body.contains("userId"))
                        assertFalse(body.contains("requestedBy"))
                        201 to """{"tmdbId":7,"mediaType":"tv","title":"Saved show",
                            "createdAt":"2026-11-10T00:00:00Z"}"""
                    } else {
                        204 to ""
                    }
                }
            val key = MediaKey.Catalog(CatalogMediaType.SERIES, 7)
            backend.add(key, "Saved show")
            backend.remove(key)
            assertEquals(listOf("POST", "DELETE"), requests.map { it.method })
            assertEquals("/api/v1/watchlist/7", requests.last().url.encodedPath)
            assertEquals("tv", requests.last().url.queryParameter("mediaType"))
            assertNull(requests.last().url.queryParameter("owner"))
        }
}

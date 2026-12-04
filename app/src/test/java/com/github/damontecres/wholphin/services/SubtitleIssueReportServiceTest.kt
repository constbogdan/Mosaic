package com.github.damontecres.wholphin.services

import com.github.damontecres.wholphin.R
import com.github.damontecres.wholphin.api.seerr.SeerrApiClient
import com.github.damontecres.wholphin.api.seerr.SubtitleIssueOutcome
import com.github.damontecres.wholphin.api.seerr.model.IssuePostRequest
import com.github.damontecres.wholphin.api.seerr.model.PublicSettings
import com.github.damontecres.wholphin.data.CurrentUser
import com.github.damontecres.wholphin.data.ServerRepository
import com.github.damontecres.wholphin.data.model.BaseItem
import com.github.damontecres.wholphin.data.model.JellyfinServer
import com.github.damontecres.wholphin.data.model.JellyfinUser
import com.github.damontecres.wholphin.data.model.SeerrAuthMethod
import com.github.damontecres.wholphin.data.model.SeerrServer
import com.github.damontecres.wholphin.data.model.SeerrUser
import com.github.damontecres.wholphin.ui.components.subtitleIssueActionPresentation
import com.github.damontecres.wholphin.ui.components.subtitleIssueMessage
import com.sun.net.httpserver.HttpServer
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import okio.Buffer
import org.jellyfin.sdk.api.client.ApiClient
import org.jellyfin.sdk.model.api.BaseItemDto
import org.jellyfin.sdk.model.api.BaseItemKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.InetSocketAddress
import java.util.UUID

class SubtitleIssueReportServiceTest {
    private val itemId = UUID.fromString("12345678-1234-1234-1234-123456789abc")
    private val seriesId = UUID.fromString("12345678-1234-1234-1234-123456789abd")

    @Test
    fun `Jellyfin identity accepts Seerr compact GUID but rejects other identities`() {
        assertTrue(matchesJellyfinIdentity(itemId, itemId.toString()))
        assertTrue(matchesJellyfinIdentity(itemId, "12345678123412341234123456789ABC"))
        assertTrue(matchesJellyfinIdentity(itemId, null))
        assertFalse(matchesJellyfinIdentity(itemId, seriesId.toString().replace("-", "")))
        assertFalse(matchesJellyfinIdentity(itemId, "12345678"))
        assertFalse(matchesJellyfinIdentity(itemId, "not-a-guid"))
    }

    @Test
    fun `session mismatch and other failures have user feedback`() {
        assertEquals(R.string.subtitle_report_session_changed, subtitleIssueMessage(SubtitleIssueReportResult.SESSION_CHANGED))
        assertEquals(R.string.subtitle_report_unavailable, subtitleIssueMessage(SubtitleIssueReportResult.INTEGRATION_UNAVAILABLE))
        assertEquals(R.string.subtitle_report_server_error, subtitleIssueMessage(SubtitleIssueReportResult.SERVER_ERROR))
        assertEquals(R.string.subtitle_report_status_error, subtitleIssueMessage(SubtitleIssueReportResult.STATUS_UNAVAILABLE))
        assertNull(subtitleIssueMessage(SubtitleIssueReportResult.ALREADY_PENDING))
    }

    @Test
    fun `both reasons retain the exact approved subtitle descriptions`() {
        assertEquals("Subtitles are missing. Reported via Mosaic.", SubtitleIssueReason.MISSING.description)
        assertEquals("Subtitles are out of sync. Reported via Mosaic.", SubtitleIssueReason.OUT_OF_SYNC.description)
    }

    @Test
    fun `action labels distinguish exact and aggregate states without coupling to pending work`() {
        val none = SubtitleIssueStatusValue(SubtitleIssueStatus.NONE, SubtitleIssueStatus.NONE)
        val exactOpen = SubtitleIssueStatusValue(SubtitleIssueStatus.OPEN, SubtitleIssueStatus.OPEN)
        val descendantOpen = SubtitleIssueStatusValue(SubtitleIssueStatus.NONE, SubtitleIssueStatus.OPEN)
        val resolved = SubtitleIssueStatusValue(SubtitleIssueStatus.RESOLVED, SubtitleIssueStatus.RESOLVED)
        val descendantResolved = SubtitleIssueStatusValue(SubtitleIssueStatus.NONE, SubtitleIssueStatus.RESOLVED)
        assertEquals(R.string.report_subtitle_issue, subtitleIssueActionPresentation(BaseItemKind.MOVIE, none).label)
        assertEquals(R.string.subtitle_reported_action, subtitleIssueActionPresentation(BaseItemKind.MOVIE, exactOpen).label)
        assertEquals(R.string.subtitle_resolved_action, subtitleIssueActionPresentation(BaseItemKind.MOVIE, resolved).label)
        assertEquals(R.string.subtitle_issues_in_series, subtitleIssueActionPresentation(BaseItemKind.SERIES, descendantOpen).label)
        assertEquals(R.string.subtitle_issues_in_season, subtitleIssueActionPresentation(BaseItemKind.SEASON, descendantOpen).label)
        assertEquals(R.string.subtitle_reported_action, subtitleIssueActionPresentation(BaseItemKind.SERIES, exactOpen).label)
        assertEquals(R.string.subtitle_issues_resolved, subtitleIssueActionPresentation(BaseItemKind.SERIES, descendantResolved).label)
        assertEquals(R.string.subtitle_resolved_action, subtitleIssueActionPresentation(BaseItemKind.SEASON, resolved).label)
        assertEquals(R.string.report_subtitle_issue, subtitleIssueActionPresentation(BaseItemKind.EPISODE, null).label)
        assertEquals(R.string.report_subtitle_issue, subtitleIssueActionPresentation(BaseItemKind.SERIES, null).label)
        assertEquals(R.string.report_subtitle_issue, subtitleIssueActionPresentation(BaseItemKind.EPISODE, descendantOpen).label)
    }

    private fun item(
        type: BaseItemKind,
        season: Int? = null,
        episode: Int? = null,
        parent: UUID? = if (type == BaseItemKind.SEASON || type == BaseItemKind.EPISODE) seriesId else null,
        tmdb: String? = if (type == BaseItemKind.MOVIE || type == BaseItemKind.SERIES) "123" else null,
        id: UUID = itemId,
    ) = BaseItem(
        BaseItemDto(
            id = id,
            type = type,
            seriesId = parent,
            indexNumber = episode ?: season,
            parentIndexNumber = season,
            providerIds = tmdb?.let { mapOf("Tmdb" to it) },
        ),
    )

    @Test
    fun `selected movie series season episode and special preserve exact scope`() =
        runBlocking {
            val series = item(BaseItemKind.SERIES, id = seriesId)
            val parentRead: suspend (UUID) -> BaseItem = { id ->
                assertEquals(seriesId, id)
                series
            }
            assertEquals(NativeSubtitleTarget(123, true, 0, 0), resolveNativeSubtitleTarget(item(BaseItemKind.MOVIE), parentRead))
            assertEquals(NativeSubtitleTarget(123, false, 0, 0), resolveNativeSubtitleTarget(series, parentRead))
            assertEquals(
                NativeSubtitleTarget(123, false, 2, 0),
                resolveNativeSubtitleTarget(item(BaseItemKind.SEASON, season = 2), parentRead),
            )
            assertEquals(
                NativeSubtitleTarget(123, false, 2, 5),
                resolveNativeSubtitleTarget(item(BaseItemKind.EPISODE, season = 2, episode = 5), parentRead),
            )
            assertEquals(
                NativeSubtitleTarget(123, false, 0, 5),
                resolveNativeSubtitleTarget(item(BaseItemKind.EPISODE, season = 0, episode = 5), parentRead),
            )
        }

    @Test
    fun `missing or ambiguous child identity never broadens scope`() =
        runBlocking {
            val series = item(BaseItemKind.SERIES, id = seriesId)
            assertFalse(supportsSubtitleIssueReport(item(BaseItemKind.SEASON, season = 0)))
            assertFalse(supportsSubtitleIssueReport(item(BaseItemKind.EPISODE, season = 1, episode = 0)))
            assertFalse(supportsSubtitleIssueReport(item(BaseItemKind.EPISODE, season = 1, episode = 2, parent = null)))
            assertNull(resolveNativeSubtitleTarget(item(BaseItemKind.SEASON, season = 2), { item(BaseItemKind.MOVIE, id = seriesId) }))
            assertNull(
                resolveNativeSubtitleTarget(item(BaseItemKind.SEASON, season = 2), {
                    series.copy(data = series.data.copy(providerIds = emptyMap()))
                }),
            )
            assertNull(resolveNativeSubtitleTarget(item(BaseItemKind.MOVIE, tmdb = "not-an-id"), { series }))
        }

    @Test
    fun `generated request serializes native field names and exact special scope`() {
        val json =
            Json.encodeToString(
                IssuePostRequest(
                    mediaId = 42,
                    issueType = 3,
                    message = "Subtitle issue reported from Mosaic.",
                    problemSeason = 0,
                    problemEpisode = 5,
                    idempotentSubtitle = true,
                ),
            )
        assertTrue(json.contains("\"mediaId\":42"))
        assertTrue(json.contains("\"problemSeason\":0"))
        assertTrue(json.contains("\"problemEpisode\":5"))
        assertTrue(json.contains("\"idempotentSubtitle\":true"))
        assertFalse(json.contains("\"mediaid\""))
    }

    @Test
    fun `public settings capability deserializes and absent or false fails closed`() {
        assertEquals(
            true,
            Json.decodeFromString<PublicSettings>("""{"nativeSubtitleIssueIdempotency":true}""").nativeSubtitleIssueIdempotency,
        )
        assertEquals(
            false,
            Json.decodeFromString<PublicSettings>("""{"nativeSubtitleIssueIdempotency":false}""").nativeSubtitleIssueIdempotency,
        )
        assertNull(Json.decodeFromString<PublicSettings>("{}").nativeSubtitleIssueIdempotency)
    }

    @Test
    fun `generated Seerr transport posts to native route without Jellyfin Bearer token`() =
        runBlocking {
            val requests = mutableListOf<okhttp3.Request>()
            val client = fixtureClient(201, """{"status":"created"}""") { requests += it }
            assertEquals(
                SubtitleIssueOutcome.CREATED,
                client.subtitleIssueSubmission.submit(
                    IssuePostRequest(
                        mediaId = 42,
                        issueType = 3,
                        message = "Subtitle issue reported from Mosaic.",
                        idempotentSubtitle = true,
                    ),
                ),
            )
            val request = requests.single()
            assertEquals("POST", request.method)
            assertEquals("/api/v1/issue", request.url.encodedPath)
            assertNull(request.header("Authorization"))
            assertTrue(Buffer().also { request.body!!.writeTo(it) }.readUtf8().contains("\"mediaId\":42"))
        }

    @Test
    fun `existing Seerr client carries CSRF cookies and header on native POST`() =
        runBlocking {
            val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
            var csrfHeader: String? = null
            var cookies: String? = null
            var authorization: String? = null
            server.createContext("/api/v1/settings/public") { exchange ->
                exchange.responseHeaders.add("Set-Cookie", "_csrf=secret; Path=/; HttpOnly")
                exchange.responseHeaders.add("Set-Cookie", "XSRF-TOKEN=csrf-token; Path=/")
                exchange.responseHeaders.add("Set-Cookie", "connect.sid=session; Path=/; HttpOnly")
                val body = """{"nativeSubtitleIssueIdempotency":true}""".toByteArray()
                exchange.sendResponseHeaders(200, body.size.toLong())
                exchange.responseBody.use { it.write(body) }
            }
            server.createContext("/api/v1/issue") { exchange ->
                csrfHeader = exchange.requestHeaders.getFirst("X-XSRF-TOKEN")
                cookies = exchange.requestHeaders.getFirst("Cookie")
                authorization = exchange.requestHeaders.getFirst("Authorization")
                val body = """{"status":"created"}""".toByteArray()
                exchange.sendResponseHeaders(201, body.size.toLong())
                exchange.responseBody.use { it.write(body) }
            }
            server.start()
            try {
                val client = SeerrApiClient("http://127.0.0.1:${server.address.port}/api/v1", null, OkHttpClient())
                client.settingsApi.settingsPublicGet()
                assertTrue(client.hasValidCredentials)
                assertEquals(
                    SubtitleIssueOutcome.CREATED,
                    client.subtitleIssueSubmission.submit(
                        IssuePostRequest(
                            mediaId = 42,
                            issueType = 3,
                            message = "Subtitle issue reported from Mosaic.",
                            idempotentSubtitle = true,
                        ),
                    ),
                )
                assertEquals("csrf-token", csrfHeader)
                assertTrue(cookies.orEmpty().contains("_csrf=secret"))
                assertTrue(cookies.orEmpty().contains("connect.sid=session"))
                assertNull(authorization)
            } finally {
                server.stop(0)
            }
        }

    @Test
    fun `created and duplicate responses are distinct and malformed success fails closed`() =
        runBlocking {
            val body =
                IssuePostRequest(mediaId = 42, issueType = 3, message = "Subtitle issue reported from Mosaic.", idempotentSubtitle = true)
            assertEquals(
                SubtitleIssueOutcome.ALREADY_REPORTED,
                fixtureClient(200, """{"status":"already-reported"}""").subtitleIssueSubmission.submit(body),
            )
            try {
                fixtureClient(201, """{"id":1,"issueType":3}""").subtitleIssueSubmission.submit(body)
                throw AssertionError("old server response was accepted")
            } catch (_: java.io.IOException) {
                // An old server can create the issue, so the public-settings gate must precede POST.
            }
        }

    @Test
    fun `shared key and missing capability fail before any submission`() =
        runBlocking {
            val fixture = fixtureService(SeerrAuthMethod.API_KEY, true)
            assertEquals(SubtitleIssueReportResult.AUTHENTICATION_REQUIRED, fixture.service.report(item(BaseItemKind.MOVIE)))
            fixture.setMode(SeerrAuthMethod.LOCAL, false)
            assertEquals(SubtitleIssueReportResult.INTEGRATION_UNAVAILABLE, fixture.service.report(item(BaseItemKind.MOVIE)))
            assertEquals(
                SubtitleIssuePreflight.Rejected(SubtitleIssueReportResult.INTEGRATION_UNAVAILABLE),
                fixture.service.preflight(item(BaseItemKind.MOVIE)),
            )
        }

    @Test
    fun `logout and user switching fail before native issue submission`() =
        runBlocking {
            val fixture = fixtureService(SeerrAuthMethod.LOCAL, true)
            val seerrConfig = (fixture.connection.value.connection as SeerrConnectionStatus.Success).current.config
            every { seerrConfig.jellyfinUserId } returns seriesId.toString().replace("-", "")
            assertEquals(SubtitleIssueReportResult.SESSION_CHANGED, fixture.service.report(item(BaseItemKind.MOVIE)))
            every { seerrConfig.jellyfinUserId } returns
                fixture.jellyfin.user.id
                    .toString()
            fixture.jellyfinCurrent.value = null
            assertEquals(SubtitleIssueReportResult.AUTHENTICATION_REQUIRED, fixture.service.report(item(BaseItemKind.MOVIE)))
            fixture.jellyfinCurrent.value = fixture.jellyfin.copy(user = fixture.jellyfin.user.copy(rowId = 14))
            assertEquals(SubtitleIssueReportResult.SESSION_CHANGED, fixture.service.report(item(BaseItemKind.MOVIE)))
        }

    @Test
    fun `report resolves Seerr media and submits under the current cookie session`() =
        runBlocking {
            val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
            var issueBody: String? = null
            var issueCookie: String? = null
            var issueApiKey: String? = null
            var issueAuthorization: String? = null
            server.createContext("/api/v1/settings/public") { exchange ->
                exchange.responseHeaders.add("Set-Cookie", "connect.sid=current-session; Path=/; HttpOnly")
                val body = """{"nativeSubtitleIssueIdempotency":true}""".toByteArray()
                exchange.sendResponseHeaders(200, body.size.toLong())
                exchange.responseBody.use { it.write(body) }
            }
            server.createContext("/api/v1/movie/123") { exchange ->
                val body = """{"id":123,"mediaInfo":{"id":42,"tmdbId":123}}""".toByteArray()
                exchange.sendResponseHeaders(200, body.size.toLong())
                exchange.responseBody.use { it.write(body) }
            }
            server.createContext("/api/v1/issue") { exchange ->
                issueBody = exchange.requestBody.bufferedReader().readText()
                issueCookie = exchange.requestHeaders.getFirst("Cookie")
                issueApiKey = exchange.requestHeaders.getFirst("X-API-Key")
                issueAuthorization = exchange.requestHeaders.getFirst("Authorization")
                val body = """{"status":"created"}""".toByteArray()
                exchange.sendResponseHeaders(201, body.size.toLong())
                exchange.responseBody.use { it.write(body) }
            }
            server.start()
            try {
                val client = SeerrApiClient("http://127.0.0.1:${server.address.port}/api/v1", null, OkHttpClient())
                client.settingsApi.settingsPublicGet()
                val fixture = fixtureService(SeerrAuthMethod.LOCAL, true, client, compactJellyfinId = true)
                assertEquals(SubtitleIssueReportResult.CREATED, fixture.service.report(item(BaseItemKind.MOVIE)))
                assertTrue(issueBody.orEmpty().contains("\"mediaId\":42"))
                assertTrue(issueBody.orEmpty().contains("\"idempotentSubtitle\":true"))
                assertTrue(issueCookie.orEmpty().contains("connect.sid=current-session"))
                assertNull(issueApiKey)
                assertNull(issueAuthorization)
            } finally {
                server.stop(0)
            }
        }

    @Test
    fun `fresh exact preflight blocks open and submits chosen reason for none or resolved`() =
        runBlocking {
            val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
            var status = "open"
            var aggregateStatus = "open"
            var statusCode = 200
            var submittedBody = ""
            var submissions = 0
            var submissionCode = 201
            var submissionStatus = "created"
            server.createContext("/api/v1/settings/public") { exchange ->
                exchange.responseHeaders.add("Set-Cookie", "connect.sid=current-session; Path=/; HttpOnly")
                val body = """{"nativeSubtitleIssueIdempotency":true,"nativeSubtitleIssueStatus":true}""".toByteArray()
                exchange.sendResponseHeaders(200, body.size.toLong())
                exchange.responseBody.use { it.write(body) }
            }
            server.createContext("/api/v1/movie/123") { exchange ->
                val body = """{"id":123,"mediaInfo":{"id":42,"tmdbId":123}}""".toByteArray()
                exchange.sendResponseHeaders(200, body.size.toLong())
                exchange.responseBody.use { it.write(body) }
            }
            server.createContext("/api/v1/issue/subtitle-status") { exchange ->
                val body =
                    """{"results":[{"mediaId":42,"problemSeason":0,"problemEpisode":0,"exactStatus":"$status","aggregateStatus":"$aggregateStatus"}]}"""
                        .toByteArray()
                exchange.sendResponseHeaders(statusCode, body.size.toLong())
                exchange.responseBody.use { it.write(body) }
            }
            server.createContext("/api/v1/issue") { exchange ->
                submittedBody = exchange.requestBody.bufferedReader().readText()
                submissions++
                val body = """{"status":"$submissionStatus"}""".toByteArray()
                exchange.sendResponseHeaders(submissionCode, body.size.toLong())
                exchange.responseBody.use { it.write(body) }
            }
            server.start()
            try {
                val client = SeerrApiClient("http://127.0.0.1:${server.address.port}/api/v1", null, OkHttpClient())
                client.settingsApi.settingsPublicGet()
                val fixture = fixtureService(SeerrAuthMethod.LOCAL, true, client)
                val movie = item(BaseItemKind.MOVIE)
                assertEquals(
                    SubtitleIssuePreflight.Rejected(SubtitleIssueReportResult.ALREADY_REPORTED),
                    fixture.service.preflight(movie),
                )
                assertEquals(0, submissions)
                status = "none"
                aggregateStatus = "open"
                val ready = fixture.service.preflight(movie) as SubtitleIssuePreflight.Ready
                assertEquals(SubtitleIssueReportResult.CREATED, fixture.service.submit(movie, ready.prepared, SubtitleIssueReason.MISSING))
                assertEquals(ready.prepared.scope, fixture.service.statusScopes.value[movie.id])
                assertEquals(
                    SubtitleIssueStatus.OPEN,
                    fixture.service.statuses.value[ready.prepared.scope]
                        ?.exact,
                )
                assertTrue(submittedBody.contains(SubtitleIssueReason.MISSING.description))
                assertTrue(submittedBody.contains("\"idempotentSubtitle\":true"))
                assertEquals(1, submissions)
                status = "resolved"
                aggregateStatus = "resolved"
                val resolved = fixture.service.preflight(movie) as SubtitleIssuePreflight.Ready
                assertEquals(
                    SubtitleIssueReportResult.CREATED,
                    fixture.service.submit(movie, resolved.prepared, SubtitleIssueReason.OUT_OF_SYNC),
                )
                assertEquals(
                    SubtitleIssueStatus.OPEN,
                    fixture.service.statuses.value[resolved.prepared.scope]
                        ?.exact,
                )
                assertTrue(submittedBody.contains(SubtitleIssueReason.OUT_OF_SYNC.description))
                assertEquals(2, submissions)
                status = "none"
                aggregateStatus = "none"
                submissionCode = 200
                submissionStatus = "already-reported"
                val duplicate = fixture.service.preflight(movie) as SubtitleIssuePreflight.Ready
                assertEquals(
                    SubtitleIssueReportResult.ALREADY_REPORTED,
                    fixture.service.submit(movie, duplicate.prepared, SubtitleIssueReason.MISSING),
                )
                assertEquals(
                    SubtitleIssueStatus.OPEN,
                    fixture.service.statuses.value[duplicate.prepared.scope]
                        ?.exact,
                )
                assertEquals(3, submissions)
                status = "unavailable"
                assertEquals(
                    SubtitleIssuePreflight.Rejected(SubtitleIssueReportResult.STATUS_UNAVAILABLE),
                    fixture.service.preflight(movie),
                )
                assertEquals(3, submissions)
                statusCode = 503
                assertEquals(
                    SubtitleIssuePreflight.Rejected(SubtitleIssueReportResult.STATUS_UNAVAILABLE),
                    fixture.service.preflight(movie),
                )
                assertEquals(3, submissions)
                statusCode = 200
                status = "none"
                val stalePopup = fixture.service.preflight(movie) as SubtitleIssuePreflight.Ready
                fixture.jellyfinCurrent.value = null
                assertEquals(
                    SubtitleIssueReportResult.SESSION_CHANGED,
                    fixture.service.submit(movie, stalePopup.prepared, SubtitleIssueReason.MISSING),
                )
                assertEquals(3, submissions)
            } finally {
                server.stop(0)
            }
        }

    private fun fixtureClient(
        status: Int,
        body: String,
        onRequest: (okhttp3.Request) -> Unit = {},
    ) = SeerrApiClient(
        "https://seerr.example/api/v1",
        null,
        OkHttpClient
            .Builder()
            .addInterceptor(
                Interceptor { chain ->
                    onRequest(chain.request())
                    Response
                        .Builder()
                        .request(
                            chain.request(),
                        ).protocol(Protocol.HTTP_1_1)
                        .code(status)
                        .message("fixture")
                        .body(body.toResponseBody())
                        .build()
                },
            ).build(),
    )

    private data class ServiceFixture(
        val service: SubtitleIssueReportService,
        val connection: MutableStateFlow<SeerrState>,
        val current: MutableStateFlow<CurrentSeerr?>,
        val jellyfinCurrent: MutableStateFlow<CurrentUser?>,
        val jellyfin: CurrentUser,
    ) {
        fun setMode(
            mode: SeerrAuthMethod,
            capability: Boolean,
        ) {
            val current = (connection.value.connection as SeerrConnectionStatus.Success).current
            val config = mockk<com.github.damontecres.wholphin.api.seerr.model.PublicSettings>()
            every { config.nativeSubtitleIssueIdempotency } returns capability
            every { config.nativeSubtitleIssueStatus } returns capability
            val updated = current.copy(user = current.user.copy(authMethod = mode), serverConfig = config)
            connection.value = SeerrState(SeerrConnectionStatus.Success(updated))
            this.current.value = updated
        }
    }

    private fun fixtureService(
        mode: SeerrAuthMethod,
        capability: Boolean,
        client: SeerrApiClient? = null,
        compactJellyfinId: Boolean = false,
    ): ServiceFixture {
        val serverId = UUID.randomUUID()
        val jellyfin =
            CurrentUser(
                JellyfinServer(serverId, "Jellyfin", "https://jellyfin.example", null),
                JellyfinUser(rowId = 13, id = UUID.randomUUID(), name = "User", serverId = serverId, accessToken = "unused-token"),
            )
        val session = MutableStateFlow<CurrentUser?>(jellyfin)
        val connection = MutableStateFlow<SeerrState>(SeerrState())
        val userConfig = mockk<com.github.damontecres.wholphin.api.seerr.model.User>()
        every { userConfig.permissions } returns 4194304
        every { userConfig.jellyfinUserId } returns
            jellyfin.user.id
                .toString()
                .let { if (compactJellyfinId) it.replace("-", "") else it }
        val serverConfig = mockk<com.github.damontecres.wholphin.api.seerr.model.PublicSettings>()
        every { serverConfig.nativeSubtitleIssueIdempotency } returns capability
        every { serverConfig.nativeSubtitleIssueStatus } returns capability
        val seerr =
            CurrentSeerr(
                SeerrServer(id = 1, url = "https://seerr.example"),
                SeerrUser(13, 1, mode, "user", "password", null),
                userConfig,
                serverConfig,
            )
        connection.value = SeerrState(SeerrConnectionStatus.Success(seerr))
        val current = MutableStateFlow<CurrentSeerr?>(seerr)
        val serverRepository = mockk<ServerRepository>()
        val seerrRepository = mockk<SeerrServerRepository>()
        val seerrService = mockk<SeerrService>()
        every { serverRepository.current } returns session
        every { seerrRepository.connection } returns connection
        every { seerrRepository.current } returns current
        every { seerrService.api } returns (client ?: mockk<SeerrApiClient> { every { hasValidCredentials } returns true })
        return ServiceFixture(
            SubtitleIssueReportService(mockk<ApiClient>(), serverRepository, seerrRepository, seerrService),
            connection,
            current,
            session,
            jellyfin,
        )
    }
}

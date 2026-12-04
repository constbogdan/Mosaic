package com.github.damontecres.wholphin.services

import com.github.damontecres.wholphin.api.seerr.SeerrApiClient
import com.github.damontecres.wholphin.api.seerr.model.IssueSubtitleStatusPostRequest
import com.github.damontecres.wholphin.api.seerr.model.IssueSubtitleStatusPostRequestScopesInner
import com.github.damontecres.wholphin.api.seerr.model.PublicSettings
import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.InetSocketAddress
import java.util.UUID
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

class SubtitleIssueStatusStoreTest {
    private val movie = SubtitleIssueScope(42, 0, 0)

    @Test
    fun `capabilities are independent and absent status is not none`() {
        val old = Json.decodeFromString<PublicSettings>("""{"nativeSubtitleIssueIdempotency":true}""")
        assertEquals(true, old.nativeSubtitleIssueIdempotency)
        assertEquals(null, old.nativeSubtitleIssueStatus)
        val current = Json.decodeFromString<PublicSettings>("""{"nativeSubtitleIssueIdempotency":true,"nativeSubtitleIssueStatus":true}""")
        assertEquals(true, current.nativeSubtitleIssueStatus)
    }

    @Test
    fun `generated batch uses exact documented field names`() {
        val encoded =
            Json.encodeToString(
                IssueSubtitleStatusPostRequest(listOf(IssueSubtitleStatusPostRequestScopesInner(42, 0, 3))),
            )
        assertTrue(encoded.contains("\"scopes\""))
        assertTrue(encoded.contains("\"mediaId\":42"))
        assertTrue(encoded.contains("\"problemSeason\":0"))
        assertTrue(encoded.contains("\"problemEpisode\":3"))
        assertFalse(encoded.contains("mediaid"))
    }

    @Test
    fun `presentation cache is bounded by time and fresh preflight bypasses it`() =
        withServer { count, server, setBody ->
            var time = 0L
            val store = SubtitleIssueStatusStore { time }
            val session = Any()
            val client = SeerrApiClient("http://127.0.0.1:${server.address.port}/api/v1", null, OkHttpClient())
            runBlocking {
                assertEquals(SubtitleIssueStatus.OPEN, store.read(client, session, movie, false).exact)
                assertEquals(1, count.get())
                assertEquals(SubtitleIssueStatus.OPEN, store.read(client, session, movie, false).exact)
                assertEquals(1, count.get())
                setBody(result(movie, "resolved"))
                assertEquals(SubtitleIssueStatus.RESOLVED, store.read(client, session, movie, true).exact)
                assertEquals(2, count.get())
                time = 120_001L
                assertEquals(SubtitleIssueStatus.RESOLVED, store.read(client, session, movie, false).exact)
                assertEquals(3, count.get())
            }
        }

    @Test
    fun `confirmed open remains visible while a later authoritative read reconciles resolution and deletion`() =
        withServer { count, server, setBody ->
            val store = SubtitleIssueStatusStore()
            val session = Any()
            val client = SeerrApiClient("http://127.0.0.1:${server.address.port}/api/v1", null, OkHttpClient())
            runBlocking {
                store.use(client, session)
                store.submitted(client, session, movie)
                assertEquals(SubtitleIssueStatus.OPEN, store.values.value[movie]?.exact)
                assertEquals(SubtitleIssueStatus.OPEN, store.read(client, session, movie, false).exact)
                assertEquals(0, count.get())
                setBody(result(movie, "resolved"))
                assertEquals(SubtitleIssueStatus.RESOLVED, store.read(client, session, movie, true).exact)
                assertEquals(SubtitleIssueStatus.RESOLVED, store.values.value[movie]?.exact)
                setBody(result(movie, "none"))
                assertEquals(SubtitleIssueStatus.NONE, store.read(client, session, movie, true).exact)
                assertEquals(SubtitleIssueStatus.NONE, store.values.value[movie]?.exact)
                assertEquals(2, count.get())
            }
        }

    @Test
    fun `malformed and mismatched response remains unknown`() =
        withServer { _, server, setBody ->
            setBody(result(SubtitleIssueScope(99, 0, 0), "none"))
            val store = SubtitleIssueStatusStore()
            val client = SeerrApiClient("http://127.0.0.1:${server.address.port}/api/v1", null, OkHttpClient())
            runBlocking {
                assertEquals(SubtitleIssueStatus.UNKNOWN, store.read(client, Any(), movie, true).exact)
                setBody("""{"results":[]}""")
                assertEquals(SubtitleIssueStatus.UNKNOWN, store.read(client, Any(), movie, true).exact)
                setBody(result(movie, "open", "none"))
                assertEquals(SubtitleIssueStatus.UNKNOWN, store.read(client, Any(), movie, true).exact)
            }
        }

    @Test
    fun `exact and aggregate status remain separate`() =
        withServer { _, server, setBody ->
            setBody(
                """{"results":[{"mediaId":42,"problemSeason":0,"problemEpisode":0,"exactStatus":"none","aggregateStatus":"open"}]}""",
            )
            val store = SubtitleIssueStatusStore()
            val client = SeerrApiClient("http://127.0.0.1:${server.address.port}/api/v1", null, OkHttpClient())
            runBlocking {
                val value = store.read(client, Any(), movie, true)
                assertEquals(SubtitleIssueStatus.NONE, value.exact)
                assertEquals(SubtitleIssueStatus.OPEN, value.aggregate)
            }
        }

    @Test
    fun `submission opens exact status and known parent aggregates without changing parent exact`() =
        withServer { _, server, setBody ->
            val store = SubtitleIssueStatusStore()
            val session = Any()
            val client = SeerrApiClient("http://127.0.0.1:${server.address.port}/api/v1", null, OkHttpClient())
            val season = SubtitleIssueScope(42, 2, 0)
            val episode = SubtitleIssueScope(42, 2, 3)
            runBlocking {
                setBody(result(movie, "none", "resolved"))
                store.read(client, session, movie, true)
                setBody(result(season, "resolved", "resolved"))
                store.read(client, session, season, true)
                store.submitted(client, session, episode)
                assertEquals(SubtitleIssueStatus.OPEN, store.values.value[episode]?.exact)
                assertEquals(SubtitleIssueStatus.NONE, store.values.value[movie]?.exact)
                assertEquals(SubtitleIssueStatus.OPEN, store.values.value[movie]?.aggregate)
                assertEquals(SubtitleIssueStatus.RESOLVED, store.values.value[season]?.exact)
                assertEquals(SubtitleIssueStatus.OPEN, store.values.value[season]?.aggregate)
                assertFalse(store.values.value.containsKey(SubtitleIssueScope(42, 3, 0)))
                store.use(client, Any())
                assertTrue(store.values.value.isEmpty())
            }
        }

    @Test
    fun `item scope is observable for immediate status update and remains session isolated`() {
        val store = SubtitleIssueStatusStore()
        val first = Any()
        val second = Any()
        val client = SeerrApiClient("https://example.invalid/api/v1", null, OkHttpClient())
        val item = UUID.randomUUID()
        store.use(client, first)
        store.rememberScope(client, first, item, movie)
        store.submitted(client, first, movie)
        assertEquals(movie, store.scopes.value[item])
        assertEquals(SubtitleIssueStatus.OPEN, store.values.value[store.scopes.value[item]]?.exact)
        store.use(client, second)
        assertEquals(second, store.session.value)
        assertTrue(store.scopes.value.isEmpty())
        assertTrue(store.values.value.isEmpty())
        store.submitted(client, first, movie)
        assertTrue(store.values.value.isEmpty())
    }

    @Test
    fun `season submission opens series aggregate without changing sibling episode`() =
        withServer { _, server, setBody ->
            val store = SubtitleIssueStatusStore()
            val session = Any()
            val client = SeerrApiClient("http://127.0.0.1:${server.address.port}/api/v1", null, OkHttpClient())
            val season = SubtitleIssueScope(42, 2, 0)
            val sibling = SubtitleIssueScope(42, 3, 5)
            runBlocking {
                setBody(result(movie, "resolved"))
                store.read(client, session, movie, true)
                setBody(result(sibling, "none"))
                store.read(client, session, sibling, true)
                store.submitted(client, session, season)
                assertEquals(SubtitleIssueStatus.RESOLVED, store.values.value[movie]?.exact)
                assertEquals(SubtitleIssueStatus.OPEN, store.values.value[movie]?.aggregate)
                assertEquals(SubtitleIssueStatus.OPEN, store.values.value[season]?.exact)
                assertEquals(SubtitleIssueStatus.NONE, store.values.value[sibling]?.exact)
                assertEquals(SubtitleIssueStatus.NONE, store.values.value[sibling]?.aggregate)
            }
        }

    @Test
    fun `old in flight response cannot overwrite confirmed submission`() {
        val started = CountDownLatch(1)
        val release = CountDownLatch(1)
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/api/v1/issue/subtitle-status") { exchange ->
            started.countDown()
            release.await(5, TimeUnit.SECONDS)
            val bytes = result(movie, "none").toByteArray()
            exchange.sendResponseHeaders(200, bytes.size.toLong())
            exchange.responseBody.use { it.write(bytes) }
        }
        server.start()
        try {
            val store = SubtitleIssueStatusStore()
            val session = Any()
            val client = SeerrApiClient("http://127.0.0.1:${server.address.port}/api/v1", null, OkHttpClient())
            runBlocking {
                val stale = async(Dispatchers.IO) { store.read(client, session, movie, true) }
                assertTrue(started.await(5, TimeUnit.SECONDS))
                store.submitted(client, session, movie)
                release.countDown()
                assertEquals(SubtitleIssueStatus.UNKNOWN, stale.await().exact)
                assertEquals(SubtitleIssueStatus.OPEN, store.values.value[movie]?.exact)
            }
        } finally {
            release.countDown()
            server.stop(0)
        }
    }

    @Test
    fun `expired status remains visible during failed refresh but fresh read fails closed`() =
        withServer { _, server, setBody ->
            var time = 0L
            val store = SubtitleIssueStatusStore { time }
            val client = SeerrApiClient("http://127.0.0.1:${server.address.port}/api/v1", null, OkHttpClient())
            val session = Any()
            runBlocking {
                setBody(result(movie, "resolved"))
                assertEquals(SubtitleIssueStatus.RESOLVED, store.read(client, session, movie, false).exact)
                time = 120_001L
                setBody("""{"results":[]}""")
                assertEquals(SubtitleIssueStatus.UNKNOWN, store.read(client, session, movie, true).exact)
                assertEquals(SubtitleIssueStatus.RESOLVED, store.values.value[movie]?.exact)
                setBody(result(movie, "none"))
                assertEquals(SubtitleIssueStatus.NONE, store.read(client, session, movie, true).exact)
                assertEquals(SubtitleIssueStatus.NONE, store.values.value[movie]?.exact)
            }
        }

    @Test
    fun `cache has a finite entry limit`() {
        val store = SubtitleIssueStatusStore()
        val session = Any()
        val client = SeerrApiClient("https://example.invalid/api/v1", null, OkHttpClient())
        store.use(client, session)
        repeat(150) { index -> store.submitted(client, session, SubtitleIssueScope(index + 1, 0, 0)) }
        assertEquals(100, store.values.value.size)
    }

    @Test
    fun `unauthorized status read fails closed`() {
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/api/v1/issue/subtitle-status") { exchange ->
            exchange.sendResponseHeaders(403, -1)
            exchange.close()
        }
        server.start()
        try {
            val client = SeerrApiClient("http://127.0.0.1:${server.address.port}/api/v1", null, OkHttpClient())
            val store = SubtitleIssueStatusStore()
            runBlocking {
                assertEquals(SubtitleIssueStatus.UNKNOWN, store.read(client, Any(), movie, true).exact)
                assertTrue(store.values.value.isEmpty())
            }
        } finally {
            server.stop(0)
        }
    }

    @Test
    fun `concurrent reads of one scope share one request`() {
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        val count = AtomicInteger()
        server.createContext("/api/v1/issue/subtitle-status") { exchange ->
            count.incrementAndGet()
            Thread.sleep(100)
            val bytes = result(movie, "open").toByteArray()
            exchange.sendResponseHeaders(200, bytes.size.toLong())
            exchange.responseBody.use { it.write(bytes) }
        }
        server.start()
        try {
            val client = SeerrApiClient("http://127.0.0.1:${server.address.port}/api/v1", null, OkHttpClient())
            val store = SubtitleIssueStatusStore()
            val session = Any()
            runBlocking {
                val first = async { store.read(client, session, movie, true) }
                val second = async { store.read(client, session, movie, true) }
                assertEquals(SubtitleIssueStatus.OPEN, first.await().exact)
                assertEquals(SubtitleIssueStatus.OPEN, second.await().exact)
            }
            assertEquals(1, count.get())
        } finally {
            server.stop(0)
        }
    }

    private fun result(
        scope: SubtitleIssueScope,
        status: String,
        aggregate: String = status,
    ) =
        """{"results":[{"mediaId":${scope.mediaId},"problemSeason":${scope.problemSeason},"problemEpisode":${scope.problemEpisode},"exactStatus":"$status","aggregateStatus":"$aggregate"}]}"""

    private fun withServer(block: (AtomicInteger, HttpServer, (String) -> Unit) -> Unit) {
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        val count = AtomicInteger()
        var body = result(movie, "open")
        server.createContext("/api/v1/issue/subtitle-status") { exchange ->
            count.incrementAndGet()
            val bytes = body.toByteArray()
            exchange.sendResponseHeaders(200, bytes.size.toLong())
            exchange.responseBody.use { it.write(bytes) }
        }
        server.start()
        try {
            block(count, server) { body = it }
        } finally {
            server.stop(0)
        }
    }
}

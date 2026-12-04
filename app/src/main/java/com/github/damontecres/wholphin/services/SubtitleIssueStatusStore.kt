package com.github.damontecres.wholphin.services

import com.github.damontecres.wholphin.api.seerr.SeerrApiClient
import com.github.damontecres.wholphin.api.seerr.model.IssueSubtitleStatusPost200ResponseResultsInner
import com.github.damontecres.wholphin.api.seerr.model.IssueSubtitleStatusPostRequest
import com.github.damontecres.wholphin.api.seerr.model.IssueSubtitleStatusPostRequestScopesInner
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.LinkedHashMap
import java.util.UUID

internal data class SubtitleIssueScope(
    val mediaId: Int,
    val problemSeason: Int,
    val problemEpisode: Int,
)

internal enum class SubtitleIssueStatus { NONE, OPEN, RESOLVED, UNKNOWN }

internal data class SubtitleIssueStatusValue(
    val exact: SubtitleIssueStatus,
    val aggregate: SubtitleIssueStatus,
)

/** Presentation cache only. A reporting preflight always bypasses its TTL. */
internal class SubtitleIssueStatusStore(
    private val now: () -> Long = System::currentTimeMillis,
) {
    private data class Entry(
        val value: SubtitleIssueStatusValue,
        val expiresAt: Long,
    )

    private val entries = LinkedHashMap<SubtitleIssueScope, Entry>(32, .75f, true)
    private val itemScopes = LinkedHashMap<UUID, SubtitleIssueScope>(32, .75f, true)
    private val pending = mutableMapOf<SubtitleIssueScope, CompletableDeferred<SubtitleIssueStatusValue>>()
    private var owner: SeerrApiClient? = null
    private var ownerSession: Any? = null
    private var revision = 0L
    private val _values = MutableStateFlow<Map<SubtitleIssueScope, SubtitleIssueStatusValue>>(emptyMap())
    val values = _values.asStateFlow()
    private val _scopes = MutableStateFlow<Map<UUID, SubtitleIssueScope>>(emptyMap())
    val scopes = _scopes.asStateFlow()
    private val _session = MutableStateFlow<Any?>(null)
    val session = _session.asStateFlow()

    @Synchronized
    fun use(
        client: SeerrApiClient,
        session: Any,
    ) {
        if (owner !== client || ownerSession !== session) {
            owner = client
            ownerSession = session
            revision++
            entries.clear()
            itemScopes.clear()
            pending.clear()
            _values.value = emptyMap()
            _scopes.value = emptyMap()
            _session.value = session
        }
    }

    @Synchronized
    fun clear() {
        owner = null
        ownerSession = null
        revision++
        entries.clear()
        itemScopes.clear()
        pending.clear()
        _values.value = emptyMap()
        _scopes.value = emptyMap()
        _session.value = null
    }

    @Synchronized
    fun scopeFor(
        client: SeerrApiClient,
        session: Any,
        itemId: UUID,
    ): SubtitleIssueScope? = if (owner === client && ownerSession === session) itemScopes[itemId] else null

    @Synchronized
    fun rememberScope(
        client: SeerrApiClient,
        session: Any,
        itemId: UUID,
        scope: SubtitleIssueScope,
    ) {
        if (owner !== client || ownerSession !== session) return
        itemScopes[itemId] = scope
        while (itemScopes.size > 100) itemScopes.remove(itemScopes.keys.first())
        _scopes.value = itemScopes.toMap()
    }

    @Synchronized
    fun cached(
        client: SeerrApiClient,
        session: Any,
        scope: SubtitleIssueScope,
    ): SubtitleIssueStatusValue? =
        if (owner === client && ownerSession === session) entries[scope]?.takeIf { it.expiresAt > now() }?.value else null

    suspend fun read(
        client: SeerrApiClient,
        session: Any,
        scope: SubtitleIssueScope,
        fresh: Boolean,
    ): SubtitleIssueStatusValue {
        use(client, session)
        val work: CompletableDeferred<SubtitleIssueStatusValue>
        val leader: Boolean
        val startedAtRevision: Long
        synchronized(this) {
            val cached = entries[scope]
            if (!fresh && cached != null && cached.expiresAt > now()) return cached.value
            val existing = pending[scope]
            leader = existing == null
            work = existing ?: CompletableDeferred<SubtitleIssueStatusValue>().also { pending[scope] = it }
            startedAtRevision = revision
        }
        if (!leader) return work.await()
        val value =
            try {
                val response =
                    client.issueApi.issueSubtitleStatusPost(
                        IssueSubtitleStatusPostRequest(
                            listOf(IssueSubtitleStatusPostRequestScopesInner(scope.mediaId, scope.problemSeason, scope.problemEpisode)),
                        ),
                    )
                val result = response.results.singleOrNull()
                if (result == null || result.mediaId != scope.mediaId ||
                    result.problemSeason != scope.problemSeason || result.problemEpisode != scope.problemEpisode
                ) {
                    SubtitleIssueStatusValue(SubtitleIssueStatus.UNKNOWN, SubtitleIssueStatus.UNKNOWN)
                } else {
                    result.toStatusValue()
                }
            } catch (error: CancellationException) {
                synchronized(this) { if (pending[scope] === work) pending.remove(scope) }
                // A cancelled presentation observer must not silently cancel a waiting preflight.
                work.complete(SubtitleIssueStatusValue(SubtitleIssueStatus.UNKNOWN, SubtitleIssueStatus.UNKNOWN))
                throw error
            } catch (_: Exception) {
                SubtitleIssueStatusValue(SubtitleIssueStatus.UNKNOWN, SubtitleIssueStatus.UNKNOWN)
            }
        synchronized(this) {
            val stillCurrent = owner === client && ownerSession === session && revision == startedAtRevision
            if (pending[scope] === work) pending.remove(scope)
            if (stillCurrent) {
                if (value.exact != SubtitleIssueStatus.UNKNOWN) {
                    put(scope, value)
                }
            }
            work.complete(if (stillCurrent) value else SubtitleIssueStatusValue(SubtitleIssueStatus.UNKNOWN, SubtitleIssueStatus.UNKNOWN))
        }
        return work.await()
    }

    @Synchronized
    fun submitted(
        client: SeerrApiClient,
        session: Any,
        scope: SubtitleIssueScope,
    ) {
        if (owner !== client || ownerSession !== session) return
        revision++
        // A later authoritative read must not join an older pre-submission request.
        pending.clear()
        val parents =
            buildList {
                if (scope.problemSeason != 0 || scope.problemEpisode != 0) add(SubtitleIssueScope(scope.mediaId, 0, 0))
                if (scope.problemEpisode != 0 && scope.problemSeason > 0) add(SubtitleIssueScope(scope.mediaId, scope.problemSeason, 0))
            }
        parents.forEach { parent ->
            entries[parent]?.let { previous ->
                entries[parent] = Entry(previous.value.copy(aggregate = SubtitleIssueStatus.OPEN), now() + 120_000L)
            }
        }
        put(scope, SubtitleIssueStatusValue(SubtitleIssueStatus.OPEN, SubtitleIssueStatus.OPEN))
    }

    private fun put(
        scope: SubtitleIssueScope,
        value: SubtitleIssueStatusValue,
    ) {
        entries[scope] = Entry(value, now() + 120_000L)
        while (entries.size > 100) entries.remove(entries.keys.first())
        _values.value = entries.mapValues { it.value.value }
    }
}

private fun IssueSubtitleStatusPost200ResponseResultsInner.toStatusValue(): SubtitleIssueStatusValue {
    val value =
        SubtitleIssueStatusValue(
            exact =
                when (exactStatus) {
                    IssueSubtitleStatusPost200ResponseResultsInner.ExactStatus.NONE -> SubtitleIssueStatus.NONE
                    IssueSubtitleStatusPost200ResponseResultsInner.ExactStatus.OPEN -> SubtitleIssueStatus.OPEN
                    IssueSubtitleStatusPost200ResponseResultsInner.ExactStatus.RESOLVED -> SubtitleIssueStatus.RESOLVED
                },
            aggregate =
                when (aggregateStatus) {
                    IssueSubtitleStatusPost200ResponseResultsInner.AggregateStatus.NONE -> SubtitleIssueStatus.NONE
                    IssueSubtitleStatusPost200ResponseResultsInner.AggregateStatus.OPEN -> SubtitleIssueStatus.OPEN
                    IssueSubtitleStatusPost200ResponseResultsInner.AggregateStatus.RESOLVED -> SubtitleIssueStatus.RESOLVED
                },
        )
    return if ((value.exact == SubtitleIssueStatus.OPEN && value.aggregate != SubtitleIssueStatus.OPEN) ||
        (value.exact == SubtitleIssueStatus.RESOLVED && value.aggregate == SubtitleIssueStatus.NONE)
    ) {
        SubtitleIssueStatusValue(SubtitleIssueStatus.UNKNOWN, SubtitleIssueStatus.UNKNOWN)
    } else {
        value
    }
}

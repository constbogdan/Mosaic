package com.github.damontecres.wholphin.services

import com.github.damontecres.wholphin.api.seerr.SeerrApiClient
import com.github.damontecres.wholphin.api.seerr.SubtitleIssueOutcome
import com.github.damontecres.wholphin.api.seerr.infrastructure.ClientException
import com.github.damontecres.wholphin.api.seerr.model.IssuePostRequest
import com.github.damontecres.wholphin.data.ServerRepository
import com.github.damontecres.wholphin.data.model.BaseItem
import com.github.damontecres.wholphin.data.model.SeerrAuthMethod
import com.github.damontecres.wholphin.data.model.SeerrPermission
import com.github.damontecres.wholphin.data.model.hasPermission
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.firstOrNull
import org.jellyfin.sdk.api.client.ApiClient
import org.jellyfin.sdk.api.client.extensions.userLibraryApi
import org.jellyfin.sdk.model.api.BaseItemKind
import java.io.IOException
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton

enum class SubtitleIssueReportResult {
    CREATED,
    ALREADY_REPORTED,
    AUTHENTICATION_REQUIRED,
    PERMISSION_DENIED,
    INTEGRATION_UNAVAILABLE,
    INVALID_ITEM,
    RATE_LIMITED,
    NETWORK_ERROR,
    SERVER_ERROR,
    STATUS_UNAVAILABLE,
    SESSION_CHANGED,
    ALREADY_PENDING,
}

enum class SubtitleIssueReason(
    val description: String,
) {
    MISSING("Subtitles are missing. Reported via Mosaic."),
    OUT_OF_SYNC("Subtitles are out of sync. Reported via Mosaic."),
}

internal data class PreparedSubtitleIssue(
    val itemId: UUID,
    val scope: SubtitleIssueScope,
    val jellyfinSession: Any,
    val seerrSession: Any,
    val client: SeerrApiClient,
)

internal sealed interface SubtitleIssuePreflight {
    data class Ready(
        val prepared: PreparedSubtitleIssue,
    ) : SubtitleIssuePreflight

    data class Rejected(
        val result: SubtitleIssueReportResult,
    ) : SubtitleIssuePreflight
}

internal data class NativeSubtitleTarget(
    val tmdbId: Int,
    val movie: Boolean,
    val season: Int,
    val episode: Int,
)

/** Seerr may return Jellyfin's 32-digit GUID without UUID separators. Reject malformed or different identities. */
internal fun matchesJellyfinIdentity(
    expected: UUID,
    actual: String?,
): Boolean {
    if (actual == null) return true
    val normalized = actual.trim().replace("-", "")
    return normalized.matches(Regex("[0-9a-fA-F]{32}")) &&
        normalized.equals(expected.toString().replace("-", ""), ignoreCase = true)
}

internal fun supportsSubtitleIssueReport(item: BaseItem): Boolean =
    when (item.type) {
        BaseItemKind.MOVIE, BaseItemKind.SERIES -> {
            true
        }

        BaseItemKind.SEASON -> {
            item.data.seriesId != null && item.indexNumber?.let { it in 1..Int.MAX_VALUE } == true
        }

        BaseItemKind.EPISODE -> {
            item.data.seriesId != null &&
                item.indexNumber?.let { it in 1..Int.MAX_VALUE } == true &&
                item.data.parentIndexNumber?.let { it >= 0 } == true &&
                (item.data.indexNumberEnd == null || item.data.indexNumberEnd == item.indexNumber)
        }

        else -> {
            false
        }
    }

/** Resolve the selected item, never a broader fallback scope. Parent reads supply only TMDb identity. */
internal suspend fun resolveNativeSubtitleTarget(
    item: BaseItem,
    getSeries: suspend (UUID) -> BaseItem,
): NativeSubtitleTarget? {
    if (!supportsSubtitleIssueReport(item)) return null
    val (parent, season, episode) =
        when (item.type) {
            BaseItemKind.MOVIE, BaseItemKind.SERIES -> {
                Triple(item, 0, 0)
            }

            BaseItemKind.SEASON, BaseItemKind.EPISODE -> {
                val parentId = item.data.seriesId ?: return null
                val series = getSeries(parentId)
                if (series.id != parentId || series.type != BaseItemKind.SERIES) return null
                Triple(
                    series,
                    if (item.type == BaseItemKind.SEASON) item.indexNumber!! else item.data.parentIndexNumber!!,
                    if (item.type == BaseItemKind.EPISODE) item.indexNumber!! else 0,
                )
            }

            else -> {
                return null
            }
        }
    val ids = listOfNotNull(parent.data.providerIds?.get("Tmdb"), parent.data.providerIds?.get("TheMovieDb"))
    val tmdbId = ids.firstOrNull()?.toIntOrNull()?.takeIf { it > 0 } ?: return null
    if (ids.any { it.toIntOrNull() != tmdbId }) return null
    return NativeSubtitleTarget(tmdbId, parent.type == BaseItemKind.MOVIE, season, episode)
}

@Singleton
class SubtitleIssueReportService
    @Inject
    constructor(
        private val jellyfinApi: ApiClient,
        private val serverRepository: ServerRepository,
        private val seerrServerRepository: SeerrServerRepository,
        private val seerrService: SeerrService,
    ) {
        private val pending = ConcurrentHashMap.newKeySet<Pair<Int, UUID>>()
        private val statusStore = SubtitleIssueStatusStore()
        internal val statuses = statusStore.values
        internal val statusScopes = statusStore.scopes
        internal val statusSession = statusStore.session
        internal val currentSession = seerrServerRepository.current

        internal fun clearStatus() = statusStore.clear()

        /** A presentation lookup; callers trigger it on page entry/resume, never on card focus. */
        internal suspend fun status(
            item: BaseItem,
            fresh: Boolean = false,
        ): Pair<SubtitleIssueScope, SubtitleIssueStatusValue>? {
            if (!supportsSubtitleIssueReport(item)) return null
            val jellyfin = serverRepository.current.value ?: return null
            val seerr = seerrServerRepository.current.firstOrNull() ?: return null
            if (seerr.user.jellyfinUserRowId != jellyfin.user.rowId ||
                !matchesJellyfinIdentity(jellyfin.user.id, seerr.config.jellyfinUserId) ||
                seerr.user.authMethod == SeerrAuthMethod.API_KEY ||
                !seerr.config.hasPermission(SeerrPermission.CREATE_ISSUES) ||
                seerr.serverConfig.nativeSubtitleIssueStatus != true ||
                seerr.serverConfig.nativeSubtitleIssueIdempotency != true
            ) {
                return null
            }
            val client = seerrService.api
            if (!client.hasValidCredentials) return null
            statusStore.use(client, seerr)
            val scope =
                statusStore.scopeFor(client, seerr, item.id)
                    ?: try {
                        resolveScope(item, client)
                    } catch (error: CancellationException) {
                        throw error
                    } catch (_: Exception) {
                        null
                    } ?: return null
            if (!isCurrent(jellyfin, seerr, client)) return null
            statusStore.rememberScope(client, seerr, item.id, scope)
            if (!fresh) statusStore.cached(client, seerr, scope)?.let { return scope to it }
            val value = statusStore.read(client, seerr, scope, fresh)
            if (!isCurrent(jellyfin, seerr, client)) return null
            return scope to value
        }

        internal suspend fun preflight(item: BaseItem): SubtitleIssuePreflight {
            if (!supportsSubtitleIssueReport(item)) return SubtitleIssuePreflight.Rejected(SubtitleIssueReportResult.INVALID_ITEM)
            val jellyfin =
                serverRepository.current.value ?: return SubtitleIssuePreflight.Rejected(SubtitleIssueReportResult.AUTHENTICATION_REQUIRED)
            val seerr =
                seerrServerRepository.current.firstOrNull()
                    ?: return SubtitleIssuePreflight.Rejected(SubtitleIssueReportResult.AUTHENTICATION_REQUIRED)
            if (seerr.user.jellyfinUserRowId != jellyfin.user.rowId ||
                !matchesJellyfinIdentity(jellyfin.user.id, seerr.config.jellyfinUserId)
            ) {
                return SubtitleIssuePreflight.Rejected(SubtitleIssueReportResult.SESSION_CHANGED)
            }
            if (seerr.user.authMethod == SeerrAuthMethod.API_KEY) {
                return SubtitleIssuePreflight.Rejected(SubtitleIssueReportResult.AUTHENTICATION_REQUIRED)
            }
            if (!seerr.config.hasPermission(SeerrPermission.CREATE_ISSUES)) {
                return SubtitleIssuePreflight.Rejected(SubtitleIssueReportResult.PERMISSION_DENIED)
            }
            if (seerr.serverConfig.nativeSubtitleIssueIdempotency != true || seerr.serverConfig.nativeSubtitleIssueStatus != true) {
                return SubtitleIssuePreflight.Rejected(SubtitleIssueReportResult.INTEGRATION_UNAVAILABLE)
            }
            val client = seerrService.api
            if (!client.hasValidCredentials) return SubtitleIssuePreflight.Rejected(SubtitleIssueReportResult.AUTHENTICATION_REQUIRED)
            statusStore.use(client, seerr)
            val scope =
                statusStore.scopeFor(client, seerr, item.id)
                    ?: try {
                        resolveScope(item, client)
                    } catch (error: CancellationException) {
                        throw error
                    } catch (_: IOException) {
                        return SubtitleIssuePreflight.Rejected(SubtitleIssueReportResult.NETWORK_ERROR)
                    } catch (error: ClientException) {
                        return SubtitleIssuePreflight.Rejected(
                            if (error.statusCode == 404) SubtitleIssueReportResult.INVALID_ITEM else SubtitleIssueReportResult.SERVER_ERROR,
                        )
                    } catch (_: Exception) {
                        return SubtitleIssuePreflight.Rejected(SubtitleIssueReportResult.SERVER_ERROR)
                    } ?: return SubtitleIssuePreflight.Rejected(SubtitleIssueReportResult.INVALID_ITEM)
            if (!isCurrent(jellyfin, seerr, client)) return SubtitleIssuePreflight.Rejected(SubtitleIssueReportResult.SESSION_CHANGED)
            statusStore.rememberScope(client, seerr, item.id, scope)
            val value = statusStore.read(client, seerr, scope, fresh = true)
            if (!isCurrent(jellyfin, seerr, client)) return SubtitleIssuePreflight.Rejected(SubtitleIssueReportResult.SESSION_CHANGED)
            return when (value.exact) {
                SubtitleIssueStatus.OPEN -> {
                    SubtitleIssuePreflight.Rejected(SubtitleIssueReportResult.ALREADY_REPORTED)
                }

                SubtitleIssueStatus.UNKNOWN -> {
                    SubtitleIssuePreflight.Rejected(SubtitleIssueReportResult.STATUS_UNAVAILABLE)
                }

                SubtitleIssueStatus.NONE, SubtitleIssueStatus.RESOLVED -> {
                    SubtitleIssuePreflight.Ready(PreparedSubtitleIssue(item.id, scope, jellyfin, seerr, client))
                }
            }
        }

        internal suspend fun submit(
            item: BaseItem,
            prepared: PreparedSubtitleIssue,
            reason: SubtitleIssueReason,
        ): SubtitleIssueReportResult {
            if (item.id != prepared.itemId || !isCurrent(prepared.jellyfinSession, prepared.seerrSession, prepared.client)) {
                return SubtitleIssueReportResult.SESSION_CHANGED
            }
            val result = report(item, reason.description, prepared)
            if (result == SubtitleIssueReportResult.CREATED || result == SubtitleIssueReportResult.ALREADY_REPORTED) {
                statusStore.submitted(prepared.client, prepared.seerrSession, prepared.scope)
            }
            return result
        }

        private fun isCurrent(
            jellyfin: Any,
            seerr: Any,
            client: SeerrApiClient,
        ): Boolean =
            serverRepository.current.value === jellyfin &&
                seerrService.api === client &&
                (seerrServerRepository.connection.value.connection as? SeerrConnectionStatus.Success)?.current === seerr

        private suspend fun resolveScope(
            item: BaseItem,
            client: SeerrApiClient,
        ): SubtitleIssueScope? {
            val target =
                resolveNativeSubtitleTarget(item) { id -> BaseItem(jellyfinApi.userLibraryApi.getItem(id).content) }
                    ?: return null
            val mediaId = resolveSeerrMediaId(client, target) ?: return null
            return SubtitleIssueScope(mediaId, target.season, target.episode)
        }

        internal suspend fun report(
            item: BaseItem,
            message: String = "Subtitle issue reported from Mosaic.",
            prepared: PreparedSubtitleIssue? = null,
        ): SubtitleIssueReportResult {
            if (!supportsSubtitleIssueReport(item)) return SubtitleIssueReportResult.INVALID_ITEM
            val jellyfin = serverRepository.current.value ?: return SubtitleIssueReportResult.AUTHENTICATION_REQUIRED
            val seerr = seerrServerRepository.current.firstOrNull() ?: return SubtitleIssueReportResult.AUTHENTICATION_REQUIRED
            if (seerr.user.jellyfinUserRowId != jellyfin.user.rowId ||
                !matchesJellyfinIdentity(jellyfin.user.id, seerr.config.jellyfinUserId)
            ) {
                return SubtitleIssueReportResult.SESSION_CHANGED
            }
            if (seerr.user.authMethod == SeerrAuthMethod.API_KEY) return SubtitleIssueReportResult.AUTHENTICATION_REQUIRED
            if (!seerr.config.hasPermission(SeerrPermission.CREATE_ISSUES)) return SubtitleIssueReportResult.PERMISSION_DENIED
            // Old servers ignore unknown POST fields and would create non-idempotent issues.
            if (seerr.serverConfig.nativeSubtitleIssueIdempotency != true) return SubtitleIssueReportResult.INTEGRATION_UNAVAILABLE
            val client = seerrService.api
            if (!client.hasValidCredentials) return SubtitleIssueReportResult.AUTHENTICATION_REQUIRED
            val key = jellyfin.user.rowId to item.id
            if (!pending.add(key)) return SubtitleIssueReportResult.ALREADY_PENDING
            try {
                fun sessionCurrent(): Boolean =
                    serverRepository.current.value === jellyfin &&
                        seerrService.api === client &&
                        (seerrServerRepository.connection.value.connection as? SeerrConnectionStatus.Success)?.current === seerr

                fun onlyForCurrent(result: SubtitleIssueReportResult): SubtitleIssueReportResult =
                    if (sessionCurrent()) result else SubtitleIssueReportResult.SESSION_CHANGED
                if (!sessionCurrent()) return SubtitleIssueReportResult.SESSION_CHANGED
                val issueScope =
                    if (prepared != null) {
                        if (prepared.itemId != item.id || prepared.jellyfinSession !== jellyfin ||
                            prepared.seerrSession !== seerr || prepared.client !== client
                        ) {
                            return SubtitleIssueReportResult.SESSION_CHANGED
                        }
                        prepared.scope
                    } else {
                        val target =
                            try {
                                resolveNativeSubtitleTarget(item) { id -> BaseItem(jellyfinApi.userLibraryApi.getItem(id).content) }
                            } catch (error: CancellationException) {
                                throw error
                            } catch (_: IOException) {
                                return onlyForCurrent(SubtitleIssueReportResult.NETWORK_ERROR)
                            } catch (_: Exception) {
                                return onlyForCurrent(SubtitleIssueReportResult.SERVER_ERROR)
                            } ?: return SubtitleIssueReportResult.INVALID_ITEM
                        if (!sessionCurrent()) return SubtitleIssueReportResult.SESSION_CHANGED
                        val mediaId =
                            try {
                                resolveSeerrMediaId(client, target)
                            } catch (error: CancellationException) {
                                throw error
                            } catch (error: ClientException) {
                                return onlyForCurrent(
                                    if (error.statusCode ==
                                        404
                                    ) {
                                        SubtitleIssueReportResult.INVALID_ITEM
                                    } else {
                                        SubtitleIssueReportResult.SERVER_ERROR
                                    },
                                )
                            } catch (_: IOException) {
                                return onlyForCurrent(SubtitleIssueReportResult.NETWORK_ERROR)
                            } catch (_: Exception) {
                                return onlyForCurrent(SubtitleIssueReportResult.SERVER_ERROR)
                            } ?: return SubtitleIssueReportResult.INVALID_ITEM
                        SubtitleIssueScope(mediaId, target.season, target.episode)
                    }
                if (!sessionCurrent()) return SubtitleIssueReportResult.SESSION_CHANGED
                val outcome =
                    try {
                        client.subtitleIssueSubmission.submit(
                            IssuePostRequest(
                                mediaId = issueScope.mediaId,
                                issueType = 3,
                                message = message,
                                problemSeason = issueScope.problemSeason,
                                problemEpisode = issueScope.problemEpisode,
                                idempotentSubtitle = true,
                            ),
                        )
                    } catch (error: CancellationException) {
                        throw error
                    } catch (error: ClientException) {
                        return onlyForCurrent(
                            when (error.statusCode) {
                                400, 404, 422 -> SubtitleIssueReportResult.INVALID_ITEM
                                401 -> SubtitleIssueReportResult.AUTHENTICATION_REQUIRED
                                403 -> SubtitleIssueReportResult.PERMISSION_DENIED
                                429 -> SubtitleIssueReportResult.RATE_LIMITED
                                else -> SubtitleIssueReportResult.SERVER_ERROR
                            },
                        )
                    } catch (_: IOException) {
                        return onlyForCurrent(SubtitleIssueReportResult.NETWORK_ERROR)
                    } catch (_: Exception) {
                        return onlyForCurrent(SubtitleIssueReportResult.SERVER_ERROR)
                    }
                currentCoroutineContext().ensureActive()
                if (!sessionCurrent()) return SubtitleIssueReportResult.SESSION_CHANGED
                return when (outcome) {
                    SubtitleIssueOutcome.CREATED -> SubtitleIssueReportResult.CREATED
                    SubtitleIssueOutcome.ALREADY_REPORTED -> SubtitleIssueReportResult.ALREADY_REPORTED
                }
            } finally {
                pending.remove(key)
            }
        }
    }

internal suspend fun resolveSeerrMediaId(
    client: SeerrApiClient,
    target: NativeSubtitleTarget,
): Int? {
    val details =
        if (target.movie) {
            client.moviesApi.movieMovieIdGet(target.tmdbId).let { it.id to it.mediaInfo }
        } else {
            client.tvApi.tvTvIdGet(target.tmdbId).let { it.id to it.mediaInfo }
        }
    if (details.first != target.tmdbId || details.second?.tmdbId?.let { it != target.tmdbId } == true) return null
    return details.second?.id?.takeIf { it > 0 }
}

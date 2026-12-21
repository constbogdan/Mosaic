package com.github.damontecres.wholphin.ui.detail.discover

import android.content.Context
import com.github.damontecres.wholphin.api.seerr.BlocklistApi.MediaTypeBlocklistTmdbIdDelete
import com.github.damontecres.wholphin.api.seerr.infrastructure.ClientException
import com.github.damontecres.wholphin.api.seerr.model.Blocklist
import com.github.damontecres.wholphin.data.ServerRepository
import com.github.damontecres.wholphin.data.model.DiscoverItem
import com.github.damontecres.wholphin.data.model.DiscoverRating
import com.github.damontecres.wholphin.data.model.SeerrAuthMethod
import com.github.damontecres.wholphin.data.model.SeerrAvailability
import com.github.damontecres.wholphin.data.model.SeerrItemType
import com.github.damontecres.wholphin.data.model.SeerrPermission
import com.github.damontecres.wholphin.data.model.hasPermission
import com.github.damontecres.wholphin.services.CurrentSeerr
import com.github.damontecres.wholphin.services.NavigationManager
import com.github.damontecres.wholphin.services.SeerrServerRepository
import com.github.damontecres.wholphin.services.SeerrService
import com.github.damontecres.wholphin.ui.showToast
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.firstOrNull
import timber.log.Timber

suspend fun getDiscoverRating(
    id: Int,
    func: suspend () -> DiscoverRating,
): DiscoverRating? =
    try {
        func.invoke()
    } catch (ex: CancellationException) {
        throw ex
    } catch (ex: ClientException) {
        if (ex.statusCode == 404) {
            Timber.w("No rating for %s", id)
        } else {
            Timber.e(ex, "Error fetching rating for %s", id)
        }
        null
    } catch (ex: Exception) {
        Timber.e(ex, "Error fetching rating for %s", id)
        null
    }

/**
 * Go To uses the same current-user verification as Seerr card selection.
 * A Seerr-supplied Jellyfin ID is never a navigation target.
 */
fun goToButtonDiscover(
    item: DiscoverItem,
    context: Context,
    navigationManager: NavigationManager,
) {
    navigationManager.navigateToSeerrItem(item, onUnresolved = { showToast(context, "No accessible Jellyfin item found") })
}

/**
 * Marker interface for a [androidx.lifecycle.ViewModel] used for Discover features
 */
interface DiscoverViewModel {
    val seerrService: SeerrService
    val seerrServerRepository: SeerrServerRepository
    val serverRepository: ServerRepository
}

internal fun CurrentSeerr?.canManageDiscoverBlocklist(jellyfinUserRowId: Int?): Boolean =
    this != null && jellyfinUserRowId != null && user.jellyfinUserRowId == jellyfinUserRowId &&
        user.authMethod != SeerrAuthMethod.API_KEY && config.hasPermission(SeerrPermission.MANAGE_BLOCKLIST)

/**
 * Toggle the blocklist status of an item
 */
suspend fun DiscoverViewModel.toggleBlocklist(
    itemId: Int,
    type: SeerrItemType,
    availability: SeerrAvailability,
) {
    if (type != SeerrItemType.MOVIE && type != SeerrItemType.TV) return
    val session = seerrServerRepository.current.firstOrNull() ?: return
    if (!session.canManageDiscoverBlocklist(serverRepository.currentUser?.rowId)) return
    val client = seerrService.api
    if (seerrServerRepository.current.firstOrNull() != session || seerrService.api !== client ||
        serverRepository.currentUser?.rowId != session.user.jellyfinUserRowId
    ) {
        return
    }
    if (availability == SeerrAvailability.BLOCKLISTED) {
        client.blocklistApi.blocklistTmdbIdDelete(
            tmdbId = itemId.toString(),
            mediaType = if (type == SeerrItemType.MOVIE) MediaTypeBlocklistTmdbIdDelete.MOVIE else MediaTypeBlocklistTmdbIdDelete.TV,
        )
    } else {
        client.blocklistApi.blocklistPost(
            Blocklist(
                tmdbId = itemId,
                mediaType = if (type == SeerrItemType.MOVIE) Blocklist.MediaType.MOVIE else Blocklist.MediaType.TV,
                user = session.config.id,
            ),
        )
    }
}

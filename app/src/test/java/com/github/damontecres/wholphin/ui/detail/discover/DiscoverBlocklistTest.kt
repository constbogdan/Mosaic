package com.github.damontecres.wholphin.ui.detail.discover

import com.github.damontecres.wholphin.api.seerr.BlocklistApi
import com.github.damontecres.wholphin.api.seerr.SeerrApiClient
import com.github.damontecres.wholphin.api.seerr.model.Blocklist
import com.github.damontecres.wholphin.api.seerr.model.PublicSettings
import com.github.damontecres.wholphin.api.seerr.model.User
import com.github.damontecres.wholphin.data.ServerRepository
import com.github.damontecres.wholphin.data.model.JellyfinUser
import com.github.damontecres.wholphin.data.model.SeerrAuthMethod
import com.github.damontecres.wholphin.data.model.SeerrAvailability
import com.github.damontecres.wholphin.data.model.SeerrItemType
import com.github.damontecres.wholphin.data.model.SeerrServer
import com.github.damontecres.wholphin.data.model.SeerrUser
import com.github.damontecres.wholphin.services.CurrentSeerr
import com.github.damontecres.wholphin.services.SeerrServerRepository
import com.github.damontecres.wholphin.services.SeerrService
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import org.junit.Test

class DiscoverBlocklistTest {
    private fun jellyfinRepository(rowId: Int): ServerRepository =
        mockk {
            every { currentUser } returns mockk<JellyfinUser> { every { this@mockk.rowId } returns rowId }
        }

    @Test
    fun `movie and tv mutations use typed identifiers and current user`() =
        runTest {
            val api = mockk<BlocklistApi>()
            coEvery { api.blocklistPost(any()) } returns Unit
            coEvery { api.blocklistTmdbIdDelete(any(), any()) } returns Unit
            val client = mockk<SeerrApiClient>()
            every { client.blocklistApi } returns api
            val service = mockk<SeerrService>()
            every { service.api } returns client
            val config = mockk<User>()
            every { config.id } returns 12
            every { config.permissions } returns 268435456
            val session =
                CurrentSeerr(
                    SeerrServer(id = 1, url = "https://example.invalid"),
                    SeerrUser(1, 1, SeerrAuthMethod.JELLYFIN, null, null, null),
                    config,
                    mockk<PublicSettings>(),
                )
            val repository = mockk<SeerrServerRepository>()
            every { repository.current } returns flowOf(session)
            val model =
                object : DiscoverViewModel {
                    override val seerrService = service
                    override val seerrServerRepository = repository
                    override val serverRepository = jellyfinRepository(1)
                }
            model.toggleBlocklist(7, SeerrItemType.MOVIE, SeerrAvailability.UNKNOWN)
            model.toggleBlocklist(7, SeerrItemType.TV, SeerrAvailability.BLOCKLISTED)
            coVerify(exactly = 1) {
                api.blocklistPost(
                    match { it.tmdbId == 7 && it.mediaType == Blocklist.MediaType.MOVIE && it.user == 12 },
                )
            }
            coVerify(exactly = 1) { api.blocklistTmdbIdDelete("7", BlocklistApi.MediaTypeBlocklistTmdbIdDelete.TV) }
        }

    @Test
    fun `missing permission prevents mutations`() =
        runTest {
            val service = mockk<SeerrService>()
            val config = mockk<User>()
            every { config.permissions } returns 0
            val session =
                CurrentSeerr(
                    SeerrServer(id = 1, url = "https://example.invalid"),
                    SeerrUser(1, 1, SeerrAuthMethod.JELLYFIN, null, null, null),
                    config,
                    mockk<PublicSettings>(),
                )
            val repository = mockk<SeerrServerRepository>()
            every { repository.current } returns flowOf(session)
            val model =
                object : DiscoverViewModel {
                    override val seerrService = service
                    override val seerrServerRepository = repository
                    override val serverRepository = jellyfinRepository(1)
                }
            model.toggleBlocklist(7, SeerrItemType.MOVIE, SeerrAvailability.UNKNOWN)
            io.mockk.verify(exactly = 0) { service.api }
        }

    @Test
    fun `mismatched Jellyfin user prevents mutations`() =
        runTest {
            val service = mockk<SeerrService>()
            val config = mockk<User>()
            val session =
                CurrentSeerr(
                    SeerrServer(id = 1, url = "https://example.invalid"),
                    SeerrUser(1, 1, SeerrAuthMethod.JELLYFIN, null, null, null),
                    config,
                    mockk<PublicSettings>(),
                )
            val repository = mockk<SeerrServerRepository>()
            every { repository.current } returns flowOf(session)
            val model =
                object : DiscoverViewModel {
                    override val seerrService = service
                    override val seerrServerRepository = repository
                    override val serverRepository = jellyfinRepository(2)
                }
            model.toggleBlocklist(7, SeerrItemType.TV, SeerrAvailability.UNKNOWN)
            io.mockk.verify(exactly = 0) { service.api }
        }

    @Test
    fun `shared api key cannot supply personal blocklist authority`() =
        runTest {
            val service = mockk<SeerrService>()
            val config = mockk<User>()
            val session =
                CurrentSeerr(
                    SeerrServer(id = 1, url = "https://example.invalid"),
                    SeerrUser(1, 1, SeerrAuthMethod.API_KEY, null, null, null),
                    config,
                    mockk<PublicSettings>(),
                )
            val repository = mockk<SeerrServerRepository>()
            every { repository.current } returns flowOf(session)
            val model =
                object : DiscoverViewModel {
                    override val seerrService = service
                    override val seerrServerRepository = repository
                    override val serverRepository = jellyfinRepository(1)
                }
            model.toggleBlocklist(7, SeerrItemType.MOVIE, SeerrAvailability.UNKNOWN)
            io.mockk.verify(exactly = 0) { service.api }
        }
}

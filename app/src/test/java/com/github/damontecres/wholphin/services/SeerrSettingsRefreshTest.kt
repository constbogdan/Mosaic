package com.github.damontecres.wholphin.services

import com.github.damontecres.wholphin.api.seerr.AuthApi
import com.github.damontecres.wholphin.api.seerr.SeerrApiClient
import com.github.damontecres.wholphin.api.seerr.SettingsApi
import com.github.damontecres.wholphin.api.seerr.model.PublicSettings
import com.github.damontecres.wholphin.api.seerr.model.User
import com.github.damontecres.wholphin.data.ServerRepository
import com.github.damontecres.wholphin.data.model.JellyfinUser
import com.github.damontecres.wholphin.data.model.SeerrAuthMethod
import com.github.damontecres.wholphin.data.model.SeerrServer
import com.github.damontecres.wholphin.data.model.SeerrUser
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertSame
import org.junit.Test

class SeerrSettingsRefreshTest {
    @Test
    fun `old session refresh cannot replace new user configuration`() =
        runTest {
            val api = mockk<SeerrApi>()
            val clientA = mockk<SeerrApiClient>()
            val clientB = mockk<SeerrApiClient>()
            val authA = mockk<AuthApi>()
            val settingsA = mockk<SettingsApi>()
            val settingsB = mockk<SettingsApi>()
            val configA = mockk<User>()
            val configB = mockk<User>()
            val publicA = mockk<PublicSettings>()
            val publicB = mockk<PublicSettings>()
            var client = clientA
            every { api.api } answers { client }
            every { clientA.authApi } returns authA
            every { clientA.settingsApi } returns settingsA
            every { clientB.settingsApi } returns settingsB
            coEvery { settingsA.settingsPublicGet() } returns publicA
            coEvery { settingsB.settingsPublicGet() } returns publicB
            val entered = CompletableDeferred<Unit>()
            val resume = CompletableDeferred<Unit>()
            coEvery { authA.authMeGet() } coAnswers {
                entered.complete(Unit)
                resume.await()
                configA
            }
            val jellyfin = mockk<ServerRepository>()
            val jellyfinA = mockk<JellyfinUser> { every { rowId } returns 1 }
            val jellyfinB = mockk<JellyfinUser> { every { rowId } returns 2 }
            var currentJellyfin = jellyfinA
            every { jellyfin.currentUser } answers { currentJellyfin }
            val repository = SeerrServerRepository(api, mockk(), jellyfin, mockk())
            val server = SeerrServer(id = 1, url = "https://example.invalid")
            val userA = SeerrUser(1, 1, SeerrAuthMethod.JELLYFIN, null, null, null)
            val userB = SeerrUser(2, 1, SeerrAuthMethod.JELLYFIN, null, null, null)
            repository.set(server, userA, configA)
            val refresh = async { repository.refreshSettings() }
            entered.await()
            client = clientB
            currentJellyfin = jellyfinB
            repository.set(server, userB, configB)
            resume.complete(Unit)
            refresh.await()
            val current = repository.current.first()!!
            assertSame(userB, current.user)
            assertSame(configB, current.config)
            assertSame(publicB, current.serverConfig)
        }
}

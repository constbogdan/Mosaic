package com.github.damontecres.wholphin.api.seerr

import com.github.damontecres.wholphin.api.seerr.infrastructure.ApiClient
import com.github.damontecres.wholphin.ui.isNotNullOrBlank
import okhttp3.Call
import okhttp3.Cookie
import okhttp3.CookieJar
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import timber.log.Timber

class SeerrApiClient(
    val baseUrl: String,
    private val apiKey: String?,
    okHttpClient: OkHttpClient,
) {
    private val cookieJar = SeerrCookieJar()

    private val client =
        okHttpClient
            .newBuilder()
            .cookieJar(cookieJar)
            .addInterceptor {
                Timber.d("SeerrApiClient: ${it.request().method} ${it.request().url}")
                it.proceed(
                    it
                        .request()
                        .newBuilder()
                        .apply {
                            if (apiKey.isNotNullOrBlank()) header("X-Api-Key", apiKey)
                            if (it.request().method !in setOf("GET", "HEAD", "OPTIONS")) {
                                cookieJar.csrfToken(it.request().url)?.let { token -> header("X-XSRF-TOKEN", token) }
                            }
                        }.build(),
                )
            }.build()

    val hasValidCredentials: Boolean
        get() =
            apiKey.isNotNullOrBlank() ||
                cookieJar.hasValidCredentials(baseUrl)

    private fun <T : ApiClient> create(initializer: (String, Call.Factory) -> T): Lazy<T> =
        lazy {
            initializer.invoke(baseUrl, client)
        }

    val authApi by create(::AuthApi)
    val blacklistApi by create(::BlacklistApi)
    val blocklistApi by create(::BlocklistApi)
    val collectionApi by create(::CollectionApi)
    val issueApi by create(::IssueApi)
    internal val subtitleIssueSubmission by lazy { SubtitleIssueSubmission(baseUrl, client, issueApi) }
    val libraryApi by create(::LibraryApi)
    val mediaApi by create(::MediaApi)
    val moviesApi by create(::MoviesApi)
    val otherApi by create(::OtherApi)
    val overrideruleApi by create(::OverrideruleApi)
    val personApi by create(::PersonApi)
    val publicApi by create(::PublicApi)
    val requestApi by create(::RequestApi)
    internal val tvRequestSubmission by lazy { TvRequestSubmission(baseUrl, client, requestApi) }
    val searchApi by create(::SearchApi)
    val serviceApi by create(::ServiceApi)
    val settingsApi by create(::SettingsApi)
    val tmdbApi by create(::TmdbApi)
    val tvApi by create(::TvApi)
    val usersApi by create(::UsersApi)
    val watchlistApi by create(::WatchlistApi)
}

private class SeerrCookieJar : CookieJar {
    private val cookies = mutableMapOf<String, List<Cookie>>()

    override fun saveFromResponse(
        url: HttpUrl,
        cookies: List<Cookie>,
    ) {
        val retained =
            this.cookies[url.host]
                .orEmpty()
                .filter { it.expiresAt > System.currentTimeMillis() }
                .toMutableList()
        cookies.filter { it.name in setOf("connect.sid", "_csrf", "XSRF-TOKEN") }.forEach { cookie ->
            retained.removeAll { it.name == cookie.name && it.domain == cookie.domain && it.path == cookie.path }
            if (cookie.expiresAt > System.currentTimeMillis()) retained.add(cookie)
        }
        this.cookies[url.host] = retained
    }

    override fun loadForRequest(url: HttpUrl): List<Cookie> =
        this.cookies[url.host].orEmpty().filter {
            it.matches(url) &&
                it.expiresAt > System.currentTimeMillis()
        }

    fun csrfToken(url: HttpUrl): String? = loadForRequest(url).firstOrNull { it.name == "XSRF-TOKEN" }?.value

    fun hasValidCredentials(baseUrl: String): Boolean =
        baseUrl.toHttpUrlOrNull()?.host?.let { domain ->
            cookies[domain]?.any { it.name == "connect.sid" && it.expiresAt > System.currentTimeMillis() }
        } == true
}

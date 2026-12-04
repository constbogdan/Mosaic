package com.github.damontecres.wholphin.api.seerr

import com.github.damontecres.wholphin.api.seerr.infrastructure.ApiClient
import com.github.damontecres.wholphin.api.seerr.infrastructure.ClientError
import com.github.damontecres.wholphin.api.seerr.infrastructure.ClientException
import com.github.damontecres.wholphin.api.seerr.infrastructure.ServerError
import com.github.damontecres.wholphin.api.seerr.infrastructure.ServerException
import com.github.damontecres.wholphin.api.seerr.infrastructure.Success
import com.github.damontecres.wholphin.api.seerr.model.IssuePostRequest
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import okhttp3.Call
import java.io.IOException

enum class SubtitleIssueOutcome {
    CREATED,
    ALREADY_REPORTED,
}

class SubtitleIssueResponseException(
    message: String,
    cause: Throwable? = null,
) : IOException(message, cause)

/** Uses the generated request config and the same authenticated Seerr transport as other actions. */
internal class SubtitleIssueSubmission(
    baseUrl: String,
    client: Call.Factory,
    private val issues: IssueApi,
) : ApiClient(baseUrl, client) {
    suspend fun submit(body: IssuePostRequest): SubtitleIssueOutcome {
        require(body.idempotentSubtitle == true && body.issueType == 3)
        val response =
            try {
                request<IssuePostRequest, JsonObject>(issues.issuePostRequestConfig(body))
            } catch (error: SerializationException) {
                throw SubtitleIssueResponseException("Malformed subtitle issue response", error)
            }
        currentCoroutineContext().ensureActive()
        return when (response) {
            is ClientError -> {
                throw ClientException("Subtitle issue request failed: ${response.statusCode}", response.statusCode, response)
            }

            is ServerError -> {
                throw ServerException("Subtitle issue request failed: ${response.statusCode}", response.statusCode, response)
            }

            is Success -> {
                val value = response.data ?: throw SubtitleIssueResponseException("Empty subtitle issue response")
                when {
                    response.statusCode == 201 && value == JsonObject(mapOf("status" to JsonPrimitive("created"))) -> {
                        SubtitleIssueOutcome.CREATED
                    }

                    response.statusCode == 200 && value == JsonObject(mapOf("status" to JsonPrimitive("already-reported"))) -> {
                        SubtitleIssueOutcome.ALREADY_REPORTED
                    }

                    else -> {
                        throw SubtitleIssueResponseException("Unexpected subtitle issue response: ${response.statusCode}")
                    }
                }
            }

            else -> {
                throw SubtitleIssueResponseException("Unexpected subtitle issue response: ${response.statusCode}")
            }
        }
    }
}

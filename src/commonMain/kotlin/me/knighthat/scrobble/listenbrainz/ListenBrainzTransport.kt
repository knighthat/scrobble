/*
 * Copyright (C) 2026 KnightHat
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package me.knighthat.scrobble.listenbrainz

import io.ktor.client.HttpClient
import io.ktor.client.request.HttpRequestBuilder
import io.ktor.client.request.header
import io.ktor.client.request.parameter
import io.ktor.client.request.request
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsBytes
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.content.TextContent
import io.ktor.http.contentType
import io.ktor.http.encodeURLPathPart
import io.ktor.http.isSuccess
import io.ktor.util.logging.KtorSimpleLogger
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import me.knighthat.scrobble.ClientInfo
import me.knighthat.scrobble.ExperimentalScrobbleApi
import me.knighthat.scrobble.RequestLimiter
import me.knighthat.scrobble.answered
import me.knighthat.scrobble.identify

private val LOGGER = KtorSimpleLogger("ListenBrainz")

private const val API_URL = "https://api.listenbrainz.org"

/** How long to stay away after being told there were too many requests, with no time given. */
private val DEFAULT_BLOCK = 60.seconds

/**
 * ListenBrainz's API. A `token` that may be left out only changes what can be seen. Every request waits its turn in
 * [limiter].
 *
 * @param client sends the requests, set up as the app wants it
 * @param clientInfo the app, named in every request
 */
@OptIn(ExperimentalScrobbleApi::class)
internal class ListenBrainzTransport(
    private val client: HttpClient,
    internal val clientInfo: ClientInfo,
    private val limiter: RequestLimiter = RequestLimiter(),
) {

    fun requireRecording(mbid: String?, msid: String?) =
        require(mbid != null || msid != null) { "Neither an MBID nor an MSID" }

    /** A value as one part of a path, a `/` in it included. */
    fun segment(value: Any) = value.toString().encodeURLPathPart()

    /** A JSON object of those of [values] that aren't `null`. */
    fun json(vararg values: Pair<String, Any?>): JsonObject = buildJsonObject {
        values.forEach { [name, value] ->
            if (value != null) put(name, element(value))
        }
    }

    private fun element(value: Any): JsonElement = when (value) {
        is JsonElement -> value
        is Number -> JsonPrimitive(value)
        is Boolean -> JsonPrimitive(value)
        is Instant -> JsonPrimitive(value.epochSeconds)
        is List<*> -> JsonArray(value.map { element(requireNotNull(it)) })
        is ListenBrainzLookup -> json(
            "artist_name" to value.artist,
            "recording_name" to value.recording,
            "release_name" to value.release,
        )

        else -> JsonPrimitive(value.toString())
    }

    /**
     * Sends one request. Of [query], what is `null` is left out, and a list is joined with commas,
     * except for `tag`, which is repeated.
     *
     * @param isPage whether a web page is what was asked for, else one is taken for a page
     * answering in the server's place, like a Wi-Fi sign in
     */
    suspend fun ask(
        method: HttpMethod,
        path: String,
        token: String?,
        query: List<Pair<String, Any?>> = emptyList(),
        body: JsonObject? = null,
        isPage: Boolean = false,
    ): ListenBrainzAnswer<ListenBrainzBody> {
        if (token != null && !token.isToken())
            return ListenBrainzAnswer.Refused(HttpStatusCode.Unauthorized.value)

        return try {
            val response = send(method, path, token) {
                query.forEach { [name, value] ->
                    when {
                        value == null -> {}
                        value is Instant -> parameter(name, value.epochSeconds)
                        value is List<*> && name == "tag" -> value.forEach { parameter(name, it) }
                        value is List<*> -> parameter(name, value.joinToString(","))
                        else -> parameter(name, value)
                    }
                }
                if (body != null)
                    setBody(TextContent(body.toString(), ContentType.Application.Json))
            }
            when {
                response.status == HttpStatusCode.TooManyRequests ->
                    ListenBrainzAnswer.RateLimited(response.waitAsked())

                !response.status.isSuccess() -> ListenBrainzAnswer.Refused(
                    response.status.value,
                    response.json()?.get("error")
                        ?.let { runCatching { it.jsonPrimitive.contentOrNull }.getOrNull() },
                )

                !isPage && response.contentType()?.match(ContentType.Text.Html) == true ->
                    ListenBrainzAnswer.Refused(response.status.value)

                else ->
                    ListenBrainzAnswer.Success(
                        response.status.value,
                        ListenBrainzBody(response.bodyAsBytes()),
                    )
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            LOGGER.warn("Couldn't call $path", e)
            ListenBrainzAnswer.Unreachable
        }
    }

    /** One request, in its turn, sent again while the server says there were too many. */
    private suspend fun send(
        method: HttpMethod,
        path: String,
        token: String?,
        block: HttpRequestBuilder.() -> Unit = {},
    ): HttpResponse {
        // A path from the root is outside the versioned API
        val url = if (path.startsWith("/")) "$API_URL$path" else "$API_URL/1/$path"
        val response = limiter.run<HttpResponse>(
            refusedFor = { if (it.status == HttpStatusCode.TooManyRequests) it.waitAsked() else null },
        ) {
            answered {
                client.request(url) {
                    this.method = method
                    token?.let { header(HttpHeaders.Authorization, "Token $it") }
                    // ListenBrainz may block clients that don't name themselves
                    identify(clientInfo)
                    block()
                }
            }
        }
        // None left in this window, the next ones would only be refused
        if (response.headers["X-RateLimit-Remaining"]?.toIntOrNull() == 0)
            response.resetIn()?.let { limiter.hold(it) }
        return response
    }

    private fun HttpResponse.resetIn(): Duration? =
        headers["X-RateLimit-Reset-In"]?.toLongOrNull()?.seconds

    private fun HttpResponse.waitAsked(): Duration = resetIn() ?: DEFAULT_BLOCK

    private suspend fun HttpResponse.json(): JsonObject? {
        val text = bodyAsText()
        return runCatching { Json.parseToJsonElement(text).jsonObject }.getOrNull()
    }

    /** Whether it can be a token at all: printable text a header can carry. */
    private fun String.isToken() = isNotEmpty() && all { it in '!'..'~' }

    companion object {

        /** Most listens one submission takes. */
        const val MAX_LISTENS = 1000
    }
}

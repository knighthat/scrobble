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

package me.knighthat.scrobble.lastfm

import io.ktor.client.HttpClient
import io.ktor.client.request.forms.FormDataContent
import io.ktor.client.request.get
import io.ktor.client.request.parameter
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.URLBuilder
import io.ktor.http.isSuccess
import io.ktor.http.parameters
import io.ktor.util.logging.KtorSimpleLogger
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import me.knighthat.scrobble.ClientInfo
import me.knighthat.scrobble.ExperimentalScrobbleApi
import me.knighthat.scrobble.RequestLimiter
import me.knighthat.scrobble.answered
import me.knighthat.scrobble.identify

private val LOGGER = KtorSimpleLogger("LastFm")

private const val API_URL = "https://ws.audioscrobbler.com/2.0/"

/** Last.fm's page where the user lets the app in. */
private const val AUTHORIZE_URL = "https://www.last.fm/api/auth/"

// Error codes of the API, https://www.last.fm/api/errorcodes
private const val INVALID_PARAMETERS = 6
private const val INVALID_RESOURCE = 7
private const val INVALID_SESSION = 9
private const val RATE_LIMIT_EXCEEDED = 29

/** How long to stay away after being told there were too many requests, with no time given. */
private val DEFAULT_BLOCK = 10.seconds

/**
 * Last.fm's API. What anyone may read is asked with an unsigned `GET`, as Last.fm answers some of
 * it wrongly to a `POST`. The rest is a signed `POST`, so no session key, password or token is in
 * an address. Every request waits its turn in [limiter].
 *
 * @param client sends the requests, set up as the app wants it
 * @param apiKey the app's API account, with [secret]
 * @param clientInfo the app, named in every request
 */
@OptIn(ExperimentalScrobbleApi::class)
internal class LastFmTransport(
    private val client: HttpClient,
    private val apiKey: String,
    private val secret: String,
    internal val clientInfo: ClientInfo,
    private val limiter: RequestLimiter = RequestLimiter(requests = 5),
) {

    /**
     * The page where the user lets the app in, which then sends the browser to [callback] with a
     * `token` for a session.
     */
    fun authorizeUrl(callback: String): String =
        URLBuilder(AUTHORIZE_URL).apply {
            parameters.append("api_key", apiKey)
            parameters.append("cb", callback)
        }.buildString()

    suspend fun newSession(method: String, values: Map<String, String>): SessionResult =
        try {
            val answer = call(method, values)
            val session = answer.body?.get("session")?.jsonObject
            val name = session?.get("name")?.jsonPrimitive?.contentOrNull
            val key = session?.get("key")?.jsonPrimitive?.contentOrNull
            if (!name.isNullOrEmpty() && !key.isNullOrEmpty())
                SessionResult.Signed(name, key)
            else
                SessionResult.Refused(answer.errorCode ?: answer.status)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            LOGGER.warn("Couldn't get a session", e)
            SessionResult.Unreachable
        }

    fun requireNamed(named: Boolean, mbid: String?) =
        require(named || mbid != null) { "Neither a name nor an MBID" }

    fun joinTags(tags: List<String>): String {
        require(tags.size in 1..MAX_TAGS) { "${tags.size} tags can't be added at once" }
        return tags.joinToString(",")
    }

    /**
     * Calls [method] with those of [values] that aren't `null`, written the way Last.fm reads
     * them.
     */
    suspend fun ask(method: String, vararg values: Pair<String, Any?>): LastFmAnswer<JsonObject> =
        try {
            val given = buildMap {
                values.forEach { [name, value] ->
                    when (value) {
                        null -> {}
                        is Boolean -> put(name, if (value) "1" else "0")
                        is Instant -> put(name, value.epochSeconds.toString())
                        else -> put(name, value.toString())
                    }
                }
            }
            val isPublic = !method.startsWith("auth.") && "sk" !in given &&
                    (".get" in method || method.endsWith(".search"))
            val answer = call(method, given, isPublic)
            val body = answer.body
            if (answer.errorCode == null && answer.isSuccess && body != null)
                LastFmAnswer.Success(body)
            else
                LastFmAnswer.Refused(answer.errorCode ?: answer.status)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            LOGGER.warn("Couldn't call $method", e)
            LastFmAnswer.Unreachable
        }

    private class Answer(
        val status: Int,
        val isSuccess: Boolean,
        val body: JsonObject?,
        private val retryAfter: Duration?,
    ) {

        val errorCode: Int? =
            body?.get("error")?.let { runCatching { it.jsonPrimitive.intOrNull }.getOrNull() }

        /** How long to wait, when there were too many requests. */
        val waitAsked: Duration?
            get() =
                if (errorCode == RATE_LIMIT_EXCEEDED || status == HttpStatusCode.TooManyRequests.value)
                    retryAfter ?: DEFAULT_BLOCK
                else
                    null
    }

    private suspend fun call(
        method: String,
        values: Map<String, String>,
        isPublic: Boolean = false,
    ): Answer {
        val signed = values + mapOf("method" to method, "api_key" to apiKey)
        return limiter.run<Answer>(refusedFor = { it.waitAsked }) {
            val response = answered {
                if (isPublic)
                    client.get(API_URL) {
                        identify(clientInfo)
                        signed.forEach { [name, value] -> parameter(name, value) }
                        parameter("format", "json")
                    }
                else
                    client.post(API_URL) {
                        identify(clientInfo)
                        setBody(
                            FormDataContent(
                                parameters {
                                    signed.forEach { [name, value] -> append(name, value) }
                                    append("api_sig", signature(signed))
                                    // Not part of the signature
                                    append("format", "json")
                                }
                            )
                        )
                    }
            }
            val text = response.bodyAsText()
            Answer(
                status = response.status.value,
                isSuccess = response.status.isSuccess(),
                body = runCatching { Json.parseToJsonElement(text).jsonObject }.getOrNull(),
                retryAfter = response.headers[HttpHeaders.RetryAfter]?.toLongOrNull()?.seconds,
            )
        }
    }

    /** Every value after its name, the names in order, then the secret, hashed. */
    private fun signature(values: Map<String, String>): String =
        values.keys.sorted()
            .joinToString(separator = "", postfix = secret) { it + values.getValue(it) }
            .encodeToByteArray()
            .md5Hex()

    fun MutableMap<String, String>.putTrack(scrobble: LastFmScrobble, suffix: String) {
        put("artist$suffix", scrobble.artist)
        put("track$suffix", scrobble.title)
        scrobble.album?.takeIf { it.isNotBlank() }?.let { put("album$suffix", it) }
        scrobble.duration?.takeIf { it.isPositive() }
            ?.let { put("duration$suffix", it.inWholeSeconds.toString()) }
    }

    companion object {

        /** Most songs one request scrobbles. */
        const val MAX_SCROBBLES = 50

        /** Most tags one request adds. */
        const val MAX_TAGS = 10
    }
}

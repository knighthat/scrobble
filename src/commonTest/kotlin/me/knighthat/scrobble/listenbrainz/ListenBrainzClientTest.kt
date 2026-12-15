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
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.MockRequestHandleScope
import io.ktor.client.engine.mock.respond
import io.ktor.client.plugins.HttpRequestRetry
import io.ktor.client.request.HttpRequestData
import io.ktor.client.request.HttpResponseData
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.content.TextContent
import io.ktor.http.headersOf
import io.ktor.util.PlatformUtils
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import me.knighthat.scrobble.ClientInfo
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.test.Test
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

private val CLIENT_INFO = ClientInfo("Player", "1.0", "dev@example.com")

class ListenBrainzClientTest {

    private val requests = mutableListOf<HttpRequestData>()

    private fun client(
        answer: MockRequestHandleScope.() -> HttpResponseData,
    ): ListenBrainzClient {
        val engine = MockEngine { request ->
            requests += request
            answer()
        }
        // Retries like the app's client, which the requests turn off
        val http = HttpClient(engine) {
            install(HttpRequestRetry) {
                retryOnServerErrors(3)
                constantDelay(1)
            }
        }
        return ListenBrainzClient(http, CLIENT_INFO, minInterval = Duration.ZERO)
    }

    private val listen = Listen(
        artist = "Neon Coast",
        track = "Aurora",
        release = "Tides",
        duration = 200.seconds,
        listenedAt = Instant.fromEpochSeconds(1_700_000_000),
    )

    private fun body(request: HttpRequestData) =
        Json.parseToJsonElement((request.body as TextContent).text)

    @Test
    fun aValidTokenSaysWhoseItIs() = runTest {
        val client = client { respond("""{"code":200,"valid":true,"user_name":"coast"}""") }

        assertEquals(TokenCheck.Valid("coast"), client.validateToken("abc-123"))
        val request = requests.single()
        assertEquals(HttpMethod.Get, request.method)
        assertEquals("https://api.listenbrainz.org/1/validate-token", request.url.toString())
        assertEquals("Token abc-123", request.headers[HttpHeaders.Authorization])
        // A browser names itself, see identify
        val userAgent = request.headers[HttpHeaders.UserAgent]
        if (PlatformUtils.IS_BROWSER)
            assertNull(userAgent)
        else
            assertTrue(userAgent.orEmpty().startsWith("Player/1.0 "))
    }

    @Test
    fun anUnknownTokenIsInvalid() = runTest {
        val client = client { respond("""{"code":200,"valid":false}""") }

        assertEquals(TokenCheck.Invalid, client.validateToken("abc"))
    }

    @Test
    fun textNoHeaderCanCarryIsInvalidWithoutAsking() = runTest {
        val client = client { respond("") }

        assertEquals(TokenCheck.Invalid, client.validateToken("two words"))
        assertEquals(TokenCheck.Invalid, client.validateToken(""))
        assertTrue(requests.isEmpty())
    }

    @Test
    fun aServerErrorSaysNothingAboutTheToken() = runTest {
        val client = client { respond("oops", HttpStatusCode.BadGateway) }

        assertEquals(TokenCheck.Refused(502), client.validateToken("abc"))
        assertEquals(1, requests.size)
    }

    @Test
    fun aSingleListenCarriesItsTimeAndDetails() = runTest {
        val client = client { respond("""{"status":"ok"}""") }

        assertEquals(SubmitResult.Accepted, client.submit("abc", ListenType.SINGLE, listOf(listen)))
        val expected = """
            {"listen_type":"single","payload":[{"listened_at":1700000000,"track_metadata":{
            "artist_name":"Neon Coast","track_name":"Aurora","release_name":"Tides",
            "additional_info":{"media_player":"Player","submission_client":"Player",
            "submission_client_version":"1.0","duration_ms":200000}}}]}
            """.trimIndent()
        assertEquals(Json.parseToJsonElement(expected), body(requests.single()))
    }

    @Test
    fun theSongPlayingNowCarriesNoTime() = runTest {
        val client = client { respond("""{"status":"ok"}""") }

        client.submit("abc", ListenType.PLAYING_NOW, listOf(listen))

        assertTrue("listened_at" !in (requests.single().body as TextContent).text)
    }

    @Test
    fun eachRefusalHasItsResult() = runTest {
        val answers = mapOf(
            HttpStatusCode.Unauthorized to SubmitResult.InvalidToken,
            HttpStatusCode.BadRequest to SubmitResult.Rejected,
            HttpStatusCode.InternalServerError to SubmitResult.Refused(500),
        )
        for ((status, result) in answers) {
            requests.clear()
            val client = client { respond("", status) }

            assertEquals(result, client.submit("abc", ListenType.SINGLE, listOf(listen)))
            assertEquals(1, requests.size)
        }
    }

    @Test
    fun anAccountWithoutAVerifiedEmailIsNotABadToken() = runTest {
        // As the server answered on 2026-11-30, for a token it calls valid
        val client = client {
            respond(
                """{"code":401,"error":"The listens were rejected because your MetaBrainz account does not have a verified email address."}""",
                HttpStatusCode.Unauthorized,
            )
        }

        assertEquals(
            SubmitResult.EmailNotVerified,
            client.submit("abc", ListenType.SINGLE, listOf(listen))
        )
    }

    @Test
    fun aPageInTheServersPlaceIsNotAccepted() = runTest {
        val client = client { respond("<html>Sign in to the Wi-Fi</html>") }

        assertEquals(
            SubmitResult.Refused(200),
            client.submit("abc", ListenType.SINGLE, listOf(listen))
        )
    }

    @Test
    fun noRequestIsMadeWhileTheServerAsksToBeLeftAlone() = runTest {
        val client = client {
            respond(
                "",
                HttpStatusCode.TooManyRequests,
                headersOf("X-RateLimit-Reset-In", "30"),
            )
        }

        repeat(2) {
            val result = client.submit("abc", ListenType.SINGLE, listOf(listen))
            assertTrue(result is SubmitResult.RateLimited)
        }
        assertEquals(1, requests.size)
    }

    @Test
    fun severalListensNeedAnImport() = runTest {
        assertFailsWith<IllegalArgumentException> {
            client { respond("") }.submit("abc", ListenType.SINGLE, listOf(listen, listen))
        }
    }
}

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

@file:OptIn(me.knighthat.scrobble.ExperimentalScrobbleApi::class)

package me.knighthat.scrobble.listenbrainz

import me.knighthat.scrobble.ListenBrainz
import me.knighthat.scrobble.RequestLimiter
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.MockRequestHandleScope
import io.ktor.client.engine.mock.respond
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
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

private val CLIENT_INFO = ClientInfo("Player", "1.0", "dev@example.com")

class ListenBrainzRequestTest {

    private val requests = mutableListOf<HttpRequestData>()

    private fun client(
        limiter: RequestLimiter = RequestLimiter(window = Duration.ZERO, attempts = 1),
        answer: MockRequestHandleScope.() -> HttpResponseData,
    ): ListenBrainz {
        val engine = MockEngine { request ->
            requests += request
            answer()
        }
        return ListenBrainz(CLIENT_INFO) {
            httpClient = HttpClient(engine)
            this.limiter = limiter
        }
    }

    private val listen = ListenBrainzSubmission(
        artist = "Neon Coast",
        track = "Aurora",
        release = "Tides",
        duration = 200.seconds,
        listenedAt = Instant.fromEpochSeconds(1_700_000_000),
    )

    private fun body(request: HttpRequestData) =
        Json.parseToJsonElement((request.body as TextContent).text)

    @Test
    fun aTokenIsSentInItsHeader() = runTest {
        val client = client { respond("""{"code":200,"valid":true,"user_name":"coast"}""") }

        val answer = client.users.validateToken("abc-123")

        assertIs<ListenBrainzAnswer.Success<ListenBrainzTokenInfo>>(answer)
        assertEquals("coast", answer.body.userName)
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
    fun textNoHeaderCanCarryIsRefusedWithoutAsking() = runTest {
        val client = client { respond("") }

        assertEquals(ListenBrainzAnswer.Refused(401), client.users.validateToken("two words"))
        assertEquals(ListenBrainzAnswer.Refused(401), client.users.validateToken(""))
        assertTrue(requests.isEmpty())
    }

    @Test
    fun aSingleListenCarriesItsTimeAndDetails() = runTest {
        val client = client { respond("""{"status":"ok"}""") }

        assertEquals(ListenBrainzAnswer.Success(200, Unit), client.users.submitListens("abc", ListenBrainzListenType.Single, listOf(listen)))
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

        client.users.submitListens("abc", ListenBrainzListenType.PlayingNow, listOf(listen))

        assertTrue("listened_at" !in (requests.single().body as TextContent).text)
    }

    @Test
    fun aRefusalCarriesItsStatusAndTextAndIsNotSentAgain() = runTest {
        val client = client {
            respond("""{"code":401,"error":"Invalid authorization token."}""", HttpStatusCode.Unauthorized)
        }

        assertEquals(
            ListenBrainzAnswer.Refused(401, "Invalid authorization token."),
            client.users.submitListens("abc", ListenBrainzListenType.Single, listOf(listen)),
        )
        assertEquals(1, requests.size)
    }

    @Test
    fun aPageInTheServersPlaceIsNotAccepted() = runTest {
        val client = client { respond("<html>Sign in to the Wi-Fi</html>") }

        assertEquals(
            ListenBrainzAnswer.Refused(200),
            client.users.submitListens("abc", ListenBrainzListenType.Single, listOf(listen)),
        )
    }

    @Test
    fun nothingIsSentWhileTheServerAsksToBeLeftAlone() = runTest {
        val limiter = RequestLimiter(1, Duration.ZERO, 1, testScheduler.timeSource)
        val client = client(limiter) {
            respond("", HttpStatusCode.TooManyRequests, headersOf("X-RateLimit-Reset-In", "30"))
        }

        repeat(2) {
            val result = client.users.submitListens("abc", ListenBrainzListenType.Single, listOf(listen))
            assertEquals(ListenBrainzAnswer.RateLimited(30.seconds), result)
        }

        assertEquals(30_000, testScheduler.currentTime)
        assertEquals(2, requests.size)
    }

    @Test
    fun severalListensNeedAnImport() = runTest {
        assertFailsWith<IllegalArgumentException> {
            client { respond("") }.users.submitListens("abc", ListenBrainzListenType.Single, listOf(listen, listen))
        }
    }
}

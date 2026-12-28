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

package me.knighthat.scrobble

import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.plugins.HttpRequestRetry
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.pluginOrNull
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import me.knighthat.scrobble.lastfm.LastFm
import me.knighthat.scrobble.lastfm.LastFmAnswer
import me.knighthat.scrobble.listenbrainz.ListenBrainz
import me.knighthat.scrobble.listenbrainz.ListenBrainzAnswer

/** How the services take an app's own client, and being told there were too many requests. */
@OptIn(ExperimentalScrobbleApi::class)
class HttpClientTest {

    private val info = ClientInfo("Player", "1.0", "dev@example.com")
    private var requests = 0

    private fun TestScope.limiter() = RequestLimiter(1, Duration.ZERO, 3, testScheduler.timeSource)

    /** Answers [refusals] times that there were too many requests, then with [body]. */
    private fun engine(refusals: Int, body: String = "{}") = MockEngine {
        if (++requests <= refusals)
            respond("", HttpStatusCode.TooManyRequests, headersOf("X-RateLimit-Reset-In", "5"))
        else
            respond(body)
    }

    @Test
    fun aClientThatThrowsOnErrorStatusesStillHasItsRequestsSentAgain() = runTest {
        val http = HttpClient(engine(refusals = 1)) { expectSuccess = true }

        val answer = ListenBrainz(info) {
            httpClient = http
            limiter = limiter()
        }.explore.serviceStatus()

        assertIs<ListenBrainzAnswer.Success<*>>(answer)
        assertEquals(2, requests)
        assertEquals(5_000, testScheduler.currentTime)
    }

    @Test
    fun anErrorAClientThrowsIsReadAsTheServicesAnswer() = runTest {
        val engine = MockEngine { respond("""{"error":"Not yours"}""", HttpStatusCode.Forbidden) }
        val http = HttpClient(engine) { expectSuccess = true }

        val answer = ListenBrainz(info) {
            httpClient = http
            limiter = limiter()
        }.explore.serviceStatus()

        assertEquals(ListenBrainzAnswer.Refused(403, "Not yours"), answer)
    }

    @Test
    fun lastFmsRateLimitErrorIsSentAgain() = runTest {
        val engine = MockEngine {
            respond(if (++requests == 1) """{"error":29}""" else """{"artists":{}}""")
        }

        val answer = LastFm("key", "secret", info) {
            httpClient = HttpClient(engine)
            limiter = limiter()
        }.chart.getTopArtists()

        assertIs<LastFmAnswer.Success<*>>(answer)
        assertEquals(10_000, testScheduler.currentTime)
    }

    @Test
    fun theCallGetsTheRefusalOnceTheAttemptsRunOut() = runTest {
        val answer = ListenBrainz(info) {
            httpClient = HttpClient(engine(refusals = 9))
            limiter = limiter()
        }
            .explore.serviceStatus()

        assertEquals(ListenBrainzAnswer.RateLimited(5.seconds), answer)
        assertEquals(3, requests)
    }

    @Test
    fun theRetriesOfAnAppsClientAreLeftOn() = runTest {
        val engine = MockEngine { respond("", HttpStatusCode.InternalServerError).also { requests++ } }
        val http = HttpClient(engine) {
            install(HttpRequestRetry) {
                retryOnServerErrors(2)
                constantDelay(1)
            }
        }

        ListenBrainz(info) {
            httpClient = http
            limiter = limiter()
        }.explore.serviceStatus()

        assertEquals(3, requests)
    }

    @Test
    fun theLibrarysClientWaitsLongerForSlowAnswers() {
        assertNotNull(defaultHttpClient.pluginOrNull(HttpTimeout))
    }
}

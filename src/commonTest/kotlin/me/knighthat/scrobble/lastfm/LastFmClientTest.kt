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
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.request.HttpRequestData
import io.ktor.client.request.forms.FormDataContent
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.test.runTest
import me.knighthat.scrobble.ClientInfo
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.test.Test
import kotlin.test.assertFailsWith
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

class LastFmClientTest {

    private val requests = mutableListOf<HttpRequestData>()

    private fun client(
        answer: String = "",
        status: HttpStatusCode = HttpStatusCode.OK,
    ): LastFmClient {
        val engine = MockEngine { request ->
            requests += request
            respond(answer, status)
        }
        return LastFmClient(HttpClient(engine), "key", "secret", ClientInfo("Player", "1.0", "dev@example.com"), Duration.ZERO)
    }

    private val track = LastFmTrack(
        artist = "Neon Coast",
        title = "Aurora",
        album = "Tides",
        duration = 200.seconds,
        startedAt = Instant.fromEpochSeconds(1_700_000_000),
    )

    private fun form(request: HttpRequestData) = (request.body as FormDataContent).formData

    @Test
    fun theSignInPageCarriesTheKeyAndTheCallback() {
        assertEquals(
            "https://www.last.fm/api/auth/?api_key=key&cb=player%3A%2F%2Flastfm%2Fcallback",
            client().authorizeUrl("player://lastfm/callback"),
        )
    }

    @Test
    fun aTokenIsTradedForASessionWithASignedPost() = runTest {
        val client = client("""{"session":{"name":"coast","key":"abc","subscriber":0}}""")

        val result = client.session("token") as SessionResult.Signed

        assertEquals("coast", result.userName)
        assertEquals("abc", result.key)
        val request = requests.single()
        assertEquals(HttpMethod.Post, request.method)
        assertEquals("https://ws.audioscrobbler.com/2.0/", request.url.toString())
        val signature = "api_keykeymethodauth.getSessiontokentokensecret".encodeToByteArray().md5Hex()
        assertEquals(signature, form(request)["api_sig"])
        assertEquals("json", form(request)["format"])
    }

    @Test
    fun aRefusedTokenSaysWhy() = runTest {
        val client = client(
            """{"message":"Unauthorized Token - This token has not been issued","error":4}""",
            HttpStatusCode.Forbidden,
        )

        assertEquals(SessionResult.Refused(4), client.session("token"))
    }

    @Test
    fun scrobblesAreNumberedAndSignedInTheOrderOfTheirNames() = runTest {
        val client = client("""{"scrobbles":{"@attr":{"accepted":2,"ignored":0}}}""")

        assertEquals(
            LastFmResult.Accepted,
            client.scrobble("sk", listOf(track, track.copy(album = null, duration = null))),
        )
        val form = form(requests.single())
        assertEquals("Neon Coast", form["artist[1]"])
        assertEquals("1700000000", form["timestamp[0]"])
        assertEquals("200", form["duration[0]"])
        assertEquals(null, form["album[1]"])
        val signed = form.names().filter { it != "api_sig" && it != "format" }.sorted()
            .joinToString("") { it + form[it] }
        assertEquals((signed + "secret").encodeToByteArray().md5Hex(), form["api_sig"])
    }

    @Test
    fun theSongPlayingNowCarriesNoTime() = runTest {
        val client = client("""{"nowplaying":{}}""")

        assertEquals(LastFmResult.Accepted, client.updateNowPlaying("sk", track))
        assertTrue(form(requests.single()).names().none { it.startsWith("timestamp") })
    }

    @Test
    fun eachErrorHasItsResult() = runTest {
        val results = mapOf(
            9 to LastFmResult.SessionRejected,
            6 to LastFmResult.Rejected,
            29 to LastFmResult.RateLimited,
            // A suspended API key says nothing against the songs, they are kept
            26 to LastFmResult.Refused(26),
        )
        for ([code, result] in results) {
            val client = client("""{"error":$code,"message":""}""", HttpStatusCode.Forbidden)

            assertEquals(result, client.scrobble("sk", listOf(track)))
        }
    }

    @Test
    fun aPageInLastFmsPlaceIsNotAccepted() = runTest {
        val client = client("<html>Sign in to the Wi-Fi</html>")

        assertEquals(LastFmResult.Refused(200), client.scrobble("sk", listOf(track)))
    }

    @Test
    fun fiftyOneSongsAreTooMany() = runTest {
        assertFailsWith<IllegalArgumentException> { client().scrobble("sk", List(51) { track }) }
    }
}

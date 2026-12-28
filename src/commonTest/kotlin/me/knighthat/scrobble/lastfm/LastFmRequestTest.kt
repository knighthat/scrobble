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

package me.knighthat.scrobble.lastfm

import me.knighthat.scrobble.LastFm
import me.knighthat.scrobble.RequestLimiter
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.request.HttpRequestData
import io.ktor.client.request.forms.FormDataContent
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.test.runTest
import me.knighthat.scrobble.ClientInfo
import me.knighthat.scrobble.ExperimentalScrobbleApi
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.test.Test
import kotlin.test.assertFailsWith
import kotlin.test.assertIs
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

@OptIn(ExperimentalScrobbleApi::class)
class LastFmRequestTest {

    private val requests = mutableListOf<HttpRequestData>()

    private fun client(
        answer: String = "",
        status: HttpStatusCode = HttpStatusCode.OK,
    ): LastFm {
        val engine = MockEngine { request ->
            requests += request
            respond(answer, status)
        }
        return LastFm("key", "secret", ClientInfo("Player", "1.0", "dev@example.com")) {
            httpClient = HttpClient(engine)
            limiter = RequestLimiter(window = Duration.ZERO, attempts = 1)
        }
    }

    private val track = LastFmScrobble(
        artist = "Neon Coast",
        title = "Aurora",
        album = "Tides",
        duration = 200.seconds,
        startedAt = Instant.fromEpochSeconds(1_700_000_000),
    )

    private fun form(request: HttpRequestData) = (request.body as FormDataContent).formData

    /** What was sent, in the address of a `GET` or the form of a `POST`. */
    private fun sent(request: HttpRequestData) =
        if (request.method == HttpMethod.Get) request.url.parameters else form(request)

    @Test
    fun theSignInPageCarriesTheKeyAndTheCallback() {
        assertEquals(
            "https://www.last.fm/api/auth/?api_key=key&cb=player%3A%2F%2Flastfm%2Fcallback",
            client().auth.authorizeUrl("player://lastfm/callback"),
        )
    }

    @Test
    fun aTokenIsTradedForASessionWithASignedPost() = runTest {
        val client = client("""{"session":{"name":"coast","key":"abc","subscriber":0}}""")

        val result = client.auth.getSession("token") as SessionResult.Signed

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

        assertEquals(SessionResult.Refused(4), client.auth.getSession("token"))
    }

    @Test
    fun scrobblesAreNumberedAndSignedInTheOrderOfTheirNames() = runTest {
        val client = client("""{"scrobbles":{"@attr":{"accepted":2,"ignored":0}}}""")

        assertIs<LastFmAnswer.Success<*>>(
            client.track.scrobble("sk", listOf(track, track.copy(album = null, duration = null))),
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

        assertIs<LastFmAnswer.Success<*>>(client.track.updateNowPlaying("sk", "Neon Coast", "Aurora"))
        assertTrue(form(requests.single()).names().none { it.startsWith("timestamp") })
    }

    @Test
    fun aPageInLastFmsPlaceIsNotASuccess() = runTest {
        val client = client("<html>Sign in to the Wi-Fi</html>")

        assertEquals(LastFmAnswer.Refused(200), client.track.scrobble("sk", listOf(track)))
    }

    @Test
    fun everyMethodIsCalledByItsName() = runTest {
        val client = client("{}")
        val calls = listOf(
            "auth.getToken" to suspend { client.auth.getToken() },
            "album.getInfo" to suspend { client.album.getInfo(artist = "artist", album = "album") },
            "album.getTags" to suspend { client.album.getTags(artist = "artist", album = "album", user = "user") },
            "album.getTopTags" to suspend { client.album.getTopTags(artist = "artist", album = "album") },
            "album.search" to suspend { client.album.search(album = "album") },
            "album.addTags" to suspend { client.album.addTags(sessionKey = "sessionKey", artist = "artist", album = "album", tags = listOf("a", "b")) },
            "album.removeTag" to suspend { client.album.removeTag(sessionKey = "sessionKey", artist = "artist", album = "album", tag = "tag") },
            "artist.getInfo" to suspend { client.artist.getInfo(artist = "artist") },
            "artist.getCorrection" to suspend { client.artist.getCorrection(artist = "artist") },
            "artist.getSimilar" to suspend { client.artist.getSimilar(artist = "artist") },
            "artist.getTags" to suspend { client.artist.getTags(artist = "artist", user = "user") },
            "artist.getTopTags" to suspend { client.artist.getTopTags(artist = "artist") },
            "artist.getTopAlbums" to suspend { client.artist.getTopAlbums(artist = "artist") },
            "artist.getTopTracks" to suspend { client.artist.getTopTracks(artist = "artist") },
            "artist.search" to suspend { client.artist.search(artist = "artist") },
            "artist.addTags" to suspend { client.artist.addTags(sessionKey = "sessionKey", artist = "artist", tags = listOf("a", "b")) },
            "artist.removeTag" to suspend { client.artist.removeTag(sessionKey = "sessionKey", artist = "artist", tag = "tag") },
            "chart.getTopArtists" to suspend { client.chart.getTopArtists() },
            "chart.getTopTracks" to suspend { client.chart.getTopTracks() },
            "chart.getTopTags" to suspend { client.chart.getTopTags() },
            "geo.getTopArtists" to suspend { client.geo.getTopArtists(country = "country") },
            "geo.getTopTracks" to suspend { client.geo.getTopTracks(country = "country") },
            "library.getArtists" to suspend { client.library.getArtists(user = "user") },
            "tag.getInfo" to suspend { client.tag.getInfo(tag = "tag") },
            "tag.getSimilar" to suspend { client.tag.getSimilar(tag = "tag") },
            "tag.getTopAlbums" to suspend { client.tag.getTopAlbums(tag = "tag") },
            "tag.getTopArtists" to suspend { client.tag.getTopArtists(tag = "tag") },
            "tag.getTopTracks" to suspend { client.tag.getTopTracks(tag = "tag") },
            "tag.getTopTags" to suspend { client.tag.getTopTags() },
            "tag.getWeeklyChartList" to suspend { client.tag.getWeeklyChartList(tag = "tag") },
            "track.getInfo" to suspend { client.track.getInfo(artist = "artist", track = "track") },
            "track.getCorrection" to suspend { client.track.getCorrection(artist = "artist", track = "track") },
            "track.getSimilar" to suspend { client.track.getSimilar(artist = "artist", track = "track") },
            "track.getTags" to suspend { client.track.getTags(artist = "artist", track = "track", user = "user") },
            "track.getTopTags" to suspend { client.track.getTopTags(artist = "artist", track = "track") },
            "track.search" to suspend { client.track.search(track = "track") },
            "track.love" to suspend { client.track.love(sessionKey = "sessionKey", artist = "artist", track = "track") },
            "track.unlove" to suspend { client.track.unlove(sessionKey = "sessionKey", artist = "artist", track = "track") },
            "track.addTags" to suspend { client.track.addTags(sessionKey = "sessionKey", artist = "artist", track = "track", tags = listOf("a", "b")) },
            "track.removeTag" to suspend { client.track.removeTag(sessionKey = "sessionKey", artist = "artist", track = "track", tag = "tag") },
            "user.getInfo" to suspend { client.user.getInfo(user = "user") },
            "user.getFriends" to suspend { client.user.getFriends(user = "user") },
            "user.getLovedTracks" to suspend { client.user.getLovedTracks(user = "user") },
            "user.getPersonalTags" to suspend { client.user.getPersonalTags(user = "user", tag = "tag", type = LastFmTaggingType.Artist) },
            "user.getRecentTracks" to suspend { client.user.getRecentTracks(user = "user") },
            "user.getTopArtists" to suspend { client.user.getTopArtists(user = "user") },
            "user.getTopAlbums" to suspend { client.user.getTopAlbums(user = "user") },
            "user.getTopTracks" to suspend { client.user.getTopTracks(user = "user") },
            "user.getTopTags" to suspend { client.user.getTopTags(user = "user") },
            "user.getWeeklyChartList" to suspend { client.user.getWeeklyChartList(user = "user") },
            "user.getWeeklyArtistChart" to suspend { client.user.getWeeklyArtistChart(user = "user") },
            "user.getWeeklyAlbumChart" to suspend { client.user.getWeeklyAlbumChart(user = "user") },
            "user.getWeeklyTrackChart" to suspend { client.user.getWeeklyTrackChart(user = "user") },
        )

        for ([method, call] in calls) {
            requests.clear()
            call()
            assertEquals(method, sent(requests.single())["method"])
        }
    }

    @Test
    fun whatAnyoneMayReadIsAGetWithOnlyWhatIsGiven() = runTest {
        val client = client("{}")

        client.user.getRecentTracks("coast", from = Instant.fromEpochSeconds(1_700_000_000), extended = true)

        val request = requests.single()
        assertEquals(HttpMethod.Get, request.method)
        val sent = request.url.parameters
        assertEquals("1700000000", sent["from"])
        assertEquals("1", sent["extended"])
        assertEquals(null, sent["to"])
        assertEquals(null, sent["api_sig"])
    }

    @Test
    fun aSessionKeyIsNeverInAnAddress() = runTest {
        val client = client("{}")

        client.track.getTags("Neon Coast", "Aurora", sessionKey = "sk")
        client.track.love("sk", "Neon Coast", "Aurora")

        for (request in requests) {
            assertEquals(HttpMethod.Post, request.method)
            assertEquals(null, request.url.parameters["sk"])
            assertEquals("sk", form(request)["sk"])
        }
    }

    @Test
    fun tagsGoAsOneText() = runTest {
        val client = client("{}")

        client.track.addTags("sk", "Neon Coast", "Aurora", listOf("pop", "night"))

        assertEquals("pop,night", form(requests.single())["tags"])
        assertFailsWith<IllegalArgumentException> {
            client.track.addTags("sk", "Neon Coast", "Aurora", List(11) { "pop" })
        }
    }

    @Test
    fun anErrorToAMethodSaysItsCode() = runTest {
        val client = client("""{"error":10,"message":""}""", HttpStatusCode.Forbidden)

        assertEquals(LastFmAnswer.Refused(10), client.tag.getTopTags())
    }

    @Test
    fun aPasswordIsTradedForASession() = runTest {
        val client = client("""{"session":{"name":"coast","key":"abc"}}""")

        val result = client.auth.getMobileSession("coast", "password") as SessionResult.Signed

        assertEquals("abc", result.key)
        assertEquals("auth.getMobileSession", form(requests.single())["method"])
    }

    @Test
    fun fiftyOneSongsAreTooMany() = runTest {
        assertFailsWith<IllegalArgumentException> { client().track.scrobble("sk", List(51) { track }) }
    }
}

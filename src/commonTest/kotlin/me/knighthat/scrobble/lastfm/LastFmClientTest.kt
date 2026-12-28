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
import me.knighthat.scrobble.ExperimentalScrobbleApi
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.test.Test
import kotlin.test.assertFailsWith
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

@OptIn(ExperimentalScrobbleApi::class)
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

    /** What was sent, in the address of a `GET` or the form of a `POST`. */
    private fun sent(request: HttpRequestData) =
        if (request.method == HttpMethod.Get) request.url.parameters else form(request)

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
    fun everyMethodIsCalledByItsName() = runTest {
        val client = client("{}")
        val calls = listOf(
            "auth.getToken" to suspend { client.token() },
            "album.getInfo" to suspend { client.albumInfo(artist = "artist", album = "album") },
            "album.getTags" to suspend { client.albumTags(artist = "artist", album = "album", user = "user") },
            "album.getTopTags" to suspend { client.albumTopTags(artist = "artist", album = "album") },
            "album.search" to suspend { client.searchAlbums(album = "album") },
            "album.addTags" to suspend { client.albumAddTags(sessionKey = "sessionKey", artist = "artist", album = "album", tags = listOf("a", "b")) },
            "album.removeTag" to suspend { client.albumRemoveTag(sessionKey = "sessionKey", artist = "artist", album = "album", tag = "tag") },
            "artist.getInfo" to suspend { client.artistInfo(artist = "artist") },
            "artist.getCorrection" to suspend { client.artistCorrection(artist = "artist") },
            "artist.getSimilar" to suspend { client.similarArtists(artist = "artist") },
            "artist.getTags" to suspend { client.artistTags(artist = "artist", user = "user") },
            "artist.getTopTags" to suspend { client.artistTopTags(artist = "artist") },
            "artist.getTopAlbums" to suspend { client.artistTopAlbums(artist = "artist") },
            "artist.getTopTracks" to suspend { client.artistTopTracks(artist = "artist") },
            "artist.search" to suspend { client.searchArtists(artist = "artist") },
            "artist.addTags" to suspend { client.artistAddTags(sessionKey = "sessionKey", artist = "artist", tags = listOf("a", "b")) },
            "artist.removeTag" to suspend { client.artistRemoveTag(sessionKey = "sessionKey", artist = "artist", tag = "tag") },
            "chart.getTopArtists" to suspend { client.chartTopArtists() },
            "chart.getTopTracks" to suspend { client.chartTopTracks() },
            "chart.getTopTags" to suspend { client.chartTopTags() },
            "geo.getTopArtists" to suspend { client.countryTopArtists(country = "country") },
            "geo.getTopTracks" to suspend { client.countryTopTracks(country = "country") },
            "library.getArtists" to suspend { client.libraryArtists(user = "user") },
            "tag.getInfo" to suspend { client.tagInfo(tag = "tag") },
            "tag.getSimilar" to suspend { client.similarTags(tag = "tag") },
            "tag.getTopAlbums" to suspend { client.tagTopAlbums(tag = "tag") },
            "tag.getTopArtists" to suspend { client.tagTopArtists(tag = "tag") },
            "tag.getTopTracks" to suspend { client.tagTopTracks(tag = "tag") },
            "tag.getTopTags" to suspend { client.topTags() },
            "tag.getWeeklyChartList" to suspend { client.tagWeeklyChartList(tag = "tag") },
            "track.getInfo" to suspend { client.trackInfo(artist = "artist", track = "track") },
            "track.getCorrection" to suspend { client.trackCorrection(artist = "artist", track = "track") },
            "track.getSimilar" to suspend { client.similarTracks(artist = "artist", track = "track") },
            "track.getTags" to suspend { client.trackTags(artist = "artist", track = "track", user = "user") },
            "track.getTopTags" to suspend { client.trackTopTags(artist = "artist", track = "track") },
            "track.search" to suspend { client.searchTracks(track = "track") },
            "track.love" to suspend { client.love(sessionKey = "sessionKey", artist = "artist", track = "track") },
            "track.unlove" to suspend { client.unlove(sessionKey = "sessionKey", artist = "artist", track = "track") },
            "track.addTags" to suspend { client.trackAddTags(sessionKey = "sessionKey", artist = "artist", track = "track", tags = listOf("a", "b")) },
            "track.removeTag" to suspend { client.trackRemoveTag(sessionKey = "sessionKey", artist = "artist", track = "track", tag = "tag") },
            "user.getInfo" to suspend { client.userInfo(user = "user") },
            "user.getFriends" to suspend { client.friends(user = "user") },
            "user.getLovedTracks" to suspend { client.lovedTracks(user = "user") },
            "user.getPersonalTags" to suspend { client.personalTags(user = "user", tag = "tag", type = LastFmTaggingType.Artist) },
            "user.getRecentTracks" to suspend { client.recentTracks(user = "user") },
            "user.getTopArtists" to suspend { client.userTopArtists(user = "user") },
            "user.getTopAlbums" to suspend { client.userTopAlbums(user = "user") },
            "user.getTopTracks" to suspend { client.userTopTracks(user = "user") },
            "user.getTopTags" to suspend { client.userTopTags(user = "user") },
            "user.getWeeklyChartList" to suspend { client.weeklyChartList(user = "user") },
            "user.getWeeklyArtistChart" to suspend { client.weeklyArtistChart(user = "user") },
            "user.getWeeklyAlbumChart" to suspend { client.weeklyAlbumChart(user = "user") },
            "user.getWeeklyTrackChart" to suspend { client.weeklyTrackChart(user = "user") },
        )

        for ([method, call] in calls) {
            assertTrue(call() is LastFmAnswer.Success, method)
            assertEquals(method, sent(requests.last())["method"])
        }
    }

    @Test
    fun whatAnyoneMayReadIsAGetWithOnlyWhatIsGiven() = runTest {
        val client = client("{}")

        client.recentTracks("coast", from = Instant.fromEpochSeconds(1_700_000_000), extended = true)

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

        client.trackTags("Neon Coast", "Aurora", sessionKey = "sk")
        client.love("sk", "Neon Coast", "Aurora")

        for (request in requests) {
            assertEquals(HttpMethod.Post, request.method)
            assertEquals(null, request.url.parameters["sk"])
            assertEquals("sk", form(request)["sk"])
        }
    }

    @Test
    fun tagsGoAsOneText() = runTest {
        val client = client("{}")

        client.trackAddTags("sk", "Neon Coast", "Aurora", listOf("pop", "night"))

        assertEquals("pop,night", form(requests.single())["tags"])
        assertFailsWith<IllegalArgumentException> {
            client.trackAddTags("sk", "Neon Coast", "Aurora", List(11) { "pop" })
        }
    }

    @Test
    fun anErrorToAMethodSaysItsCode() = runTest {
        val client = client("""{"error":10,"message":""}""", HttpStatusCode.Forbidden)

        assertEquals(LastFmAnswer.Refused(10), client.topTags())
    }

    @Test
    fun aPasswordIsTradedForASession() = runTest {
        val client = client("""{"session":{"name":"coast","key":"abc"}}""")

        val result = client.mobileSession("coast", "password") as SessionResult.Signed

        assertEquals("abc", result.key)
        assertEquals("auth.getMobileSession", form(requests.single())["method"])
    }

    @Test
    fun fiftyOneSongsAreTooMany() = runTest {
        assertFailsWith<IllegalArgumentException> { client().scrobble("sk", List(51) { track }) }
    }
}

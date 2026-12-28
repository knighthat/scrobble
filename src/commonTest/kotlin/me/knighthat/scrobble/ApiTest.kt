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

import me.knighthat.scrobble.RequestLimiter
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.toByteArray
import io.ktor.client.request.HttpRequestData
import io.ktor.client.request.forms.FormDataContent
import kotlin.time.Instant
import me.knighthat.scrobble.listenbrainz.ListenBrainzCoverGrid
import me.knighthat.scrobble.listenbrainz.ListenBrainzExport
import me.knighthat.scrobble.listenbrainz.ListenBrainzRadioPlaylist
import me.knighthat.scrobble.listenbrainz.ListenBrainzFeed
import me.knighthat.scrobble.listenbrainz.ListenBrainzFeedEvent
import me.knighthat.scrobble.listenbrainz.ListenBrainzPostedEvent
import me.knighthat.scrobble.listenbrainz.ListenBrainzPostedNotification
import me.knighthat.scrobble.lastfm.LastFmScrobble
import me.knighthat.scrobble.lastfm.LastFmScrobbles
import me.knighthat.scrobble.lastfm.LastFmTagList
import me.knighthat.scrobble.listenbrainz.ListenBrainzListenType
import me.knighthat.scrobble.listenbrainz.ListenBrainzPlaylist
import me.knighthat.scrobble.listenbrainz.ListenBrainzPlaylistDetails
import me.knighthat.scrobble.listenbrainz.ListenBrainzPlaylistExtension
import me.knighthat.scrobble.listenbrainz.ListenBrainzSubmission
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.test.runTest
import me.knighthat.scrobble.lastfm.LastFmAnswer
import me.knighthat.scrobble.listenbrainz.ListenBrainzAnswer
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue
import kotlin.time.Duration

@OptIn(ExperimentalScrobbleApi::class)
class ApiTest {

    private val info = ClientInfo("Player", "1.0", "dev@example.com")

    private fun http(answer: String, status: HttpStatusCode = HttpStatusCode.OK) =
        HttpClient(MockEngine { respond(answer, status) })

    private fun lastFm(answer: String) =
        LastFm("key", "secret", info) {
            httpClient = http(answer)
            limiter = RequestLimiter(window = Duration.ZERO)
        }

    private fun listenBrainz(answer: String, status: HttpStatusCode = HttpStatusCode.OK) =
        ListenBrainz(info) {
            httpClient = http(answer, status)
            limiter = RequestLimiter(window = Duration.ZERO)
        }

    @Test
    fun theSongPlayingNowHasNoDate() = runTest {
        val api = lastFm(
            """{"recenttracks":{"track":[
                {"name":"Aurora","artist":{"mbid":"","#text":"Neon Coast"},"@attr":{"nowplaying":"true"}},
                {"name":"Tides","artist":{"name":"Neon Coast"},"date":{"uts":"1700000000","#text":""}}
            ],"@attr":{"page":"1","perPage":"2","totalPages":"3","total":"6"}}}"""
        )

        val body = assertIs<LastFmAnswer.Success<*>>(api.user.getRecentTracks("coast")).body
        val recent = body as me.knighthat.scrobble.lastfm.LastFmRecentTracks

        val [playing, played] = recent.tracks
        assertTrue(playing.isNowPlaying)
        assertEquals("Neon Coast", playing.artist.name)
        assertEquals("Neon Coast", played.artist.name)
        assertEquals(1_700_000_000, played.date?.uts)
        assertEquals(6, recent.page.total)
    }

    @Test
    fun aListOfOneIsStillAList() = runTest {
        val api = lastFm("""{"topartists":{"artist":{"name":"Neon Coast","playcount":"7"}}}""")

        val answer = assertIs<LastFmAnswer.Success<me.knighthat.scrobble.lastfm.LastFmTopArtists>>(
            api.user.getTopArtists("coast")
        )

        assertEquals(7, answer.body.artists.single().playcount)
    }

    @Test
    fun anAnswerThatCantBeReadIsRefused() = runTest {
        assertEquals(LastFmAnswer.Refused(200), lastFm("{}").user.getLovedTracks("coast"))
        assertEquals(ListenBrainzAnswer.Refused(200), listenBrainz("{}").users.listens("coast"))
    }

    @Test
    fun noStatisticsYetIsAnEmptyList() = runTest {
        val api = listenBrainz("", HttpStatusCode.NoContent)

        val answer = assertIs<ListenBrainzAnswer.Success<me.knighthat.scrobble.listenbrainz.ListenBrainzTopArtists>>(
            api.statistics.userTopArtists("coast")
        )

        assertTrue(answer.body.artists.isEmpty())
    }

    private val requests = mutableListOf<HttpRequestData>()

    private fun recording(answer: String) = HttpClient(
        MockEngine { request ->
            requests += request
            respond(answer)
        }
    )

    @Test
    fun aBlankTextWhereAnObjectBelongsReadsAsNothing() = runTest {
        val api = lastFm("""{"tags":" "}""")

        val answer = assertIs<LastFmAnswer.Success<LastFmTagList>>(api.artist.getTags("Neon Coast", user = "coast"))

        assertTrue(answer.body.tag.isEmpty())
    }

    @Test
    fun scrobblesAreSentThroughTheApi() = runTest {
        val api = LastFm("key", "secret", info) {
            httpClient = recording("""{"scrobbles":{"@attr":{"accepted":1,"ignored":0},"scrobble":{}}}""")
            limiter = RequestLimiter(window = Duration.ZERO)
        }

        val answer = api.track.scrobble("sk", listOf(LastFmScrobble("Neon Coast", "Aurora", Instant.fromEpochSeconds(1_700_000_000))))

        assertEquals(1, assertIs<LastFmAnswer.Success<LastFmScrobbles>>(answer).body.attributes?.accepted)
        val form = (requests.single().body as FormDataContent).formData
        assertEquals("1700000000", form["timestamp[0]"])
    }

    @Test
    fun listensAndPlaylistsAreSentAsListenBrainzReadsThem() = runTest {
        val api = ListenBrainz(info) {
            httpClient = recording("""{"status":"ok","playlist_mbid":"id"}""")
            limiter = RequestLimiter(window = Duration.ZERO)
        }

        val sent = api.users.submitListens(
            "token",
            ListenBrainzListenType.PlayingNow,
            listOf(ListenBrainzSubmission("Neon Coast", "Aurora")),
        )
        api.playlists.createPlaylist(
            "token",
            ListenBrainzPlaylist(
                title = "Road",
                extension = ListenBrainzPlaylistExtension(ListenBrainzPlaylistDetails(isPublic = false)),
            ),
        )
        api.playlists.exportJspf("token", "spotify", ListenBrainzPlaylist(title = "Road"))

        assertEquals(ListenBrainzAnswer.Success(200, Unit), sent)
        val [listen, created, exported] = requests.map { it.body.toByteArray().decodeToString() }
        assertTrue(listen.startsWith("""{"listen_type":"playing_now","payload":[{"track_metadata":{"artist_name":"Neon Coast""""))
        assertEquals(
            """{"playlist":{"title":"Road","extension":{"https://musicbrainz.org/doc/jspf#playlist":{"public":false}}}}""",
            created,
        )
        assertEquals("""{"title":"Road"}""", exported)
    }

    @Test
    fun feedEventsAreReadByTheirKind() = runTest {
        val api = ListenBrainz(info) {
            httpClient = recording("""{"payload":{"count":3,"user_id":"coast","events":[
            {"event_type":"follow","user_name":"coast","created":1,"hidden":false,
             "metadata":{"user_name_0":"coast","user_name_1":"aurora","relationship_type":"follow","created":1}},
            {"event_type":"recording_pin","id":7,"user_name":"aurora","created":2,"hidden":false,
             "metadata":{"blurb_content":"on repeat","track_metadata":{"artist_name":"Neon Coast","track_name":"Aurora"}}},
            {"event_type":"something_new","id":8,"metadata":{"anything":1}}
        ]}}""")
            limiter = RequestLimiter(window = Duration.ZERO)
        }

        val answer = api.social.feed("token", "coast")

        val [follow, pin, unknown] = assertIs<ListenBrainzAnswer.Success<ListenBrainzFeed>>(answer).body.events
        assertEquals("aurora", assertIs<ListenBrainzFeedEvent.Follow>(follow).metadata?.followed)
        assertEquals("Aurora", assertIs<ListenBrainzFeedEvent.Pin>(pin).metadata?.track?.trackName)
        assertEquals("something_new", assertIs<ListenBrainzFeedEvent.Unknown>(unknown).eventType)
    }

    @Test
    fun aPostedEventIsReadWithWhatWasPosted() = runTest {
        val api = ListenBrainz(info) {
            httpClient = recording("""{"id":3,"user_id":1,"event_type":"notification",
            "created":5,"metadata":{"creator":"coast","message":"hello"}}""")
            limiter = RequestLimiter(window = Duration.ZERO)
        }

        val answer = api.social.postNotification("token", "coast", "hello")

        val event = assertIs<ListenBrainzAnswer.Success<ListenBrainzPostedEvent<ListenBrainzPostedNotification>>>(answer).body
        assertEquals("hello", event.metadata?.message)
    }

    @Test
    fun answersAreReadUnderTheNamesListenBrainzUses() = runTest {
        val exports = ListenBrainz(info) {
            httpClient = recording("""{"export_id":7,"status":"waiting"}""")
            limiter = RequestLimiter(window = Duration.ZERO)
        }
        val radio = ListenBrainz(info) {
            httpClient = recording("""{"payload":{"jspf":{"playlist":{"title":"Radio"}}}}""")
            limiter = RequestLimiter(window = Duration.ZERO)
        }

        val export = exports.exports.createExport("token")
        val playlist = radio.explore.radioPlaylist("artist:(Neon Coast)", "easy", "token")

        assertEquals(7, assertIs<ListenBrainzAnswer.Success<ListenBrainzExport>>(export).body.id)
        assertEquals("Radio", assertIs<ListenBrainzAnswer.Success<ListenBrainzRadioPlaylist>>(playlist).body.jspf?.playlist?.title)
    }

    @Test
    fun aCoverGridAlwaysSaysWhatTheServerWants() = runTest {
        val api = ListenBrainz(info) {
            httpClient = recording("<svg/>")
            limiter = RequestLimiter(window = Duration.ZERO)
        }

        api.art.coverGrid(ListenBrainzCoverGrid("black", 250, 2, listOf("id")))

        val sent = requests.single().body.toByteArray().decodeToString()
        assertTrue(""""skip-missing":true,"show-caa":true""" in sent)
    }

    @Test
    fun eachServiceCanBeHadWithNothingElse() = runTest {
        val http = recording("{}")

        LastFm("key", "secret", info) {
            httpClient = http
        }.chart.getTopArtists()
        ListenBrainz(info) {
            httpClient = http
        }.explore.serviceStatus()

        assertEquals(listOf("ws.audioscrobbler.com", "api.listenbrainz.org"), requests.map { it.url.host })
    }
}

package me.knighthat.scrobble.listenbrainz

import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.engine.mock.toByteArray
import io.ktor.client.request.HttpRequestData
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.JsonObject
import me.knighthat.scrobble.ClientInfo
import me.knighthat.scrobble.ExperimentalScrobbleApi
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.time.Duration
import kotlin.time.Instant

@OptIn(ExperimentalScrobbleApi::class)
class ListenBrainzApiTest {

    private val requests = mutableListOf<HttpRequestData>()

    private fun client(
        answer: String = "{}",
        status: HttpStatusCode = HttpStatusCode.OK,
        type: String = "application/json",
    ): ListenBrainzClient {
        val engine = MockEngine { request ->
            requests += request
            respond(answer, status, headersOf(HttpHeaders.ContentType, type))
        }
        return ListenBrainzClient(HttpClient(engine), ClientInfo("Player", "1.0", "dev@example.com"), Duration.ZERO)
    }

    @Test
    fun everyEndpointHasItsMethodAndPath() = runTest {
        val client = client()
        val time = Instant.fromEpochSeconds(1_700_000_000)
        val calls = listOf(
            "GET /1/search/users/" to suspend { client.searchUsers(term = "term") },
            "GET /1/user/user/listens" to suspend { client.listens(user = "user") },
            "GET /1/user/user/listen-count" to suspend { client.listenCount(user = "user") },
            "GET /1/user/user/playing-now" to suspend { client.playingNow(user = "user") },
            "POST /1/playing-now/delete" to suspend { client.clearPlayingNow(token = "token") },
            "GET /1/user/user/similar-users" to suspend { client.similarUsers(user = "user") },
            "GET /1/user/user/similar-to/other" to suspend { client.similarity(user = "user", other = "other") },
            "POST /1/delete-listen" to suspend { client.deleteListen(listenedAt = time, recordingMsid = "recordingMsid", token = "token") },
            "GET /1/user/user/playlists/recommendations" to suspend { client.userPlaylistRecommendations(user = "user") },
            "GET /1/user/user/playlists/search" to suspend { client.searchUserPlaylists(user = "user", query = "query") },
            "GET /1/user/user/playlists/tags" to suspend { client.userPlaylistTags(user = "user") },
            "GET /1/user/user/services" to suspend { client.userServices(user = "user", token = "token") },
            "GET /1/lb-radio/tags" to suspend { client.radioByTags(tags = listOf("a")) },
            "GET /1/lb-radio/artist/artistMbid" to suspend { client.radioByArtist(artistMbid = "artistMbid", mode = "mode", maxSimilarArtists = 1, maxRecordingsPerArtist = 1, popBegin = 1, popEnd = 1) },
            "GET /1/latest-import" to suspend { client.latestImport(user = "user") },
            "POST /1/latest-import" to suspend { client.setLatestImport(newest = time, token = "token") },
            "POST /1/export/" to suspend { client.createExport(token = "token") },
            "GET /1/export/list" to suspend { client.exports(token = "token") },
            "GET /1/export/1" to suspend { client.export(exportId = 1, token = "token") },
            "GET /1/export/1/download" to suspend { client.downloadExport(exportId = 1, token = "token") },
            "POST /1/export/1/delete" to suspend { client.deleteExport(exportId = 1, token = "token") },
            "POST /player/" to suspend { client.instantPlaylist(recordingMbids = listOf("a")) },
            "POST /player/release/releaseMbid/" to suspend { client.releasePlaylist(releaseMbid = "releaseMbid") },
            "GET /player/" to suspend { client.playerPage() },
            "GET /player/path/" to suspend { client.playerSubPage(path = "path") },
            "GET /1/user/user/playlists" to suspend { client.userPlaylists(user = "user") },
            "GET /1/user/user/playlists/createdfor" to suspend { client.playlistsCreatedFor(user = "user") },
            "GET /1/user/user/playlists/collaborator" to suspend { client.collaboratorPlaylists(user = "user") },
            "POST /1/playlist/create" to suspend { client.createPlaylist(jspf = JsonObject(emptyMap()), token = "token") },
            "GET /1/playlist/search" to suspend { client.searchPlaylists(query = "query") },
            "POST /1/playlist/edit/playlistMbid" to suspend { client.editPlaylist(playlistMbid = "playlistMbid", jspf = JsonObject(emptyMap()), token = "token") },
            "GET /1/playlist/playlistMbid" to suspend { client.playlist(playlistMbid = "playlistMbid") },
            "GET /1/playlist/playlistMbid/xspf" to suspend { client.playlistXspf(playlistMbid = "playlistMbid") },
            "POST /1/playlist/playlistMbid/item/add" to suspend { client.addPlaylistItems(playlistMbid = "playlistMbid", jspf = JsonObject(emptyMap()), token = "token") },
            "POST /1/playlist/playlistMbid/item/add/1" to suspend { client.insertPlaylistItems(playlistMbid = "playlistMbid", offset = 1, jspf = JsonObject(emptyMap()), token = "token") },
            "POST /1/playlist/playlistMbid/item/move" to suspend { client.movePlaylistItems(playlistMbid = "playlistMbid", recordingMbid = "recordingMbid", from = 1, to = 1, count = 1, token = "token") },
            "POST /1/playlist/playlistMbid/item/delete" to suspend { client.deletePlaylistItems(playlistMbid = "playlistMbid", index = 1, count = 1, token = "token") },
            "POST /1/playlist/playlistMbid/delete" to suspend { client.deletePlaylist(playlistMbid = "playlistMbid", token = "token") },
            "POST /1/playlist/playlistMbid/copy" to suspend { client.copyPlaylist(playlistMbid = "playlistMbid", token = "token") },
            "POST /1/playlist/playlistMbid/tags" to suspend { client.addPlaylistTags(playlistMbid = "playlistMbid", tags = listOf("a"), token = "token") },
            "DELETE /1/playlist/playlistMbid/tags/tag" to suspend { client.removePlaylistTag(playlistMbid = "playlistMbid", tag = "tag", token = "token") },
            "POST /1/playlist/playlistMbid/export/service" to suspend { client.exportPlaylist(playlistMbid = "playlistMbid", service = "service", token = "token") },
            "GET /1/playlist/import/service" to suspend { client.servicePlaylists(service = "service", token = "token") },
            "GET /1/playlist/import/musicbrainz/collections" to suspend { client.musicBrainzCollections(token = "token") },
            "GET /1/playlist/spotify/playlistId/tracks" to suspend { client.spotifyTracks(playlistId = "playlistId", token = "token") },
            "GET /1/playlist/apple_music/playlistId/tracks" to suspend { client.appleMusicTracks(playlistId = "playlistId", token = "token") },
            "GET /1/playlist/soundcloud/playlistId/tracks" to suspend { client.soundCloudTracks(playlistId = "playlistId", token = "token") },
            "POST /1/playlist/export-jspf/service" to suspend { client.exportJspf(service = "service", jspf = JsonObject(emptyMap()), token = "token") },
            "POST /1/feedback/recording-feedback" to suspend { client.submitFeedback(score = 1, recordingMbid = "recordingMbid", token = "token") },
            "GET /1/feedback/user/user/get-feedback" to suspend { client.userFeedback(user = "user") },
            "GET /1/feedback/recording/recordingMbid/get-feedback-mbid" to suspend { client.recordingFeedbackByMbid(recordingMbid = "recordingMbid") },
            "GET /1/feedback/recording/recordingMsid/get-feedback" to suspend { client.recordingFeedbackByMsid(recordingMsid = "recordingMsid") },
            "POST /1/feedback/user/user/get-feedback-for-recordings" to suspend { client.feedbackForRecordings(user = "user") },
            "GET /1/feedback/user/user/get-feedback-for-recordings" to suspend { client.feedbackForFewRecordings(user = "user") },
            "POST /1/feedback/import" to suspend { client.importFeedback(service = "service", token = "token") },
            "POST /1/pin" to suspend { client.pin(recordingMbid = "recordingMbid", token = "token") },
            "POST /1/pin/unpin" to suspend { client.unpin(token = "token") },
            "POST /1/pin/delete/1" to suspend { client.deletePin(rowId = 1, token = "token") },
            "GET /1/pin/1" to suspend { client.pinById(rowId = 1) },
            "GET /1/user/pins" to suspend { client.userPins(user = "user") },
            "GET /1/user/pins/following" to suspend { client.followingPins(user = "user") },
            "GET /1/user/pins/current" to suspend { client.currentPin(user = "user") },
            "POST /1/pin/update/1" to suspend { client.updatePin(rowId = 1, blurb = "blurb", token = "token") },
            "GET /1/stats/user/user/artists" to suspend { client.userTopArtists(user = "user") },
            "GET /1/stats/user/user/releases" to suspend { client.userTopReleases(user = "user") },
            "GET /1/stats/user/user/release-groups" to suspend { client.userTopReleaseGroups(user = "user") },
            "GET /1/stats/user/user/recordings" to suspend { client.userTopRecordings(user = "user") },
            "GET /1/stats/user/user/listening-activity" to suspend { client.userListeningActivity(user = "user") },
            "GET /1/stats/user/user/artist-activity" to suspend { client.userArtistActivity(user = "user") },
            "GET /1/stats/user/user/era-activity" to suspend { client.userEraActivity(user = "user") },
            "GET /1/stats/user/user/genre-activity" to suspend { client.userGenreActivity(user = "user") },
            "GET /1/stats/user/user/artist-evolution-activity" to suspend { client.userArtistEvolution(user = "user") },
            "GET /1/stats/user/user/daily-activity" to suspend { client.userDailyActivity(user = "user") },
            "GET /1/stats/user/user/artist-map" to suspend { client.userArtistMap(user = "user") },
            "GET /1/stats/artist/artistMbid/listeners" to suspend { client.artistListeners(artistMbid = "artistMbid") },
            "GET /1/stats/release-group/releaseGroupMbid/listeners" to suspend { client.releaseGroupListeners(releaseGroupMbid = "releaseGroupMbid") },
            "GET /1/stats/sitewide/artists" to suspend { client.topArtists() },
            "GET /1/stats/sitewide/releases" to suspend { client.topReleases() },
            "GET /1/stats/sitewide/release-groups" to suspend { client.topReleaseGroups() },
            "GET /1/stats/sitewide/recordings" to suspend { client.topRecordings() },
            "GET /1/stats/sitewide/listening-activity" to suspend { client.listeningActivity() },
            "GET /1/stats/sitewide/artist-activity" to suspend { client.artistActivity() },
            "GET /1/stats/sitewide/era-activity" to suspend { client.eraActivity() },
            "GET /1/stats/sitewide/artist-evolution-activity" to suspend { client.artistEvolution() },
            "GET /1/stats/sitewide/artist-map" to suspend { client.artistMap() },
            "GET /1/stats/user/user/year-in-music/1" to suspend { client.yearInMusicOf(user = "user", year = 1) },
            "GET /1/stats/user/user/year-in-music" to suspend { client.yearInMusic(user = "user") },
            "GET /1/stats/user/user/year-in-music/legacy/1" to suspend { client.legacyYearInMusic(user = "user", year = 1) },
            "GET /1/popularity/top-recordings-for-artist/artistMbid" to suspend { client.topRecordingsOfArtist(artistMbid = "artistMbid") },
            "GET /1/popularity/top-release-groups-for-artist/artistMbid" to suspend { client.topReleaseGroupsOfArtist(artistMbid = "artistMbid") },
            "POST /1/popularity/recording" to suspend { client.recordingPopularity(recordingMbids = listOf("a")) },
            "POST /1/popularity/artist" to suspend { client.artistPopularity(artistMbids = listOf("a")) },
            "POST /1/popularity/release" to suspend { client.releasePopularity(releaseMbids = listOf("a")) },
            "POST /1/popularity/release-group" to suspend { client.releaseGroupPopularity(releaseGroupMbids = listOf("a")) },
            "GET /1/metadata/recording/" to suspend { client.recordingMetadata(recordingMbids = listOf("a")) },
            "POST /1/metadata/recording/" to suspend { client.manyRecordingMetadata(recordingMbids = listOf("a")) },
            "GET /1/metadata/release_group/" to suspend { client.releaseGroupMetadata(releaseGroupMbids = listOf("a")) },
            "GET /1/metadata/lookup/" to suspend { client.lookup(artist = "artist", recording = "recording", token = "token") },
            "POST /1/metadata/lookup/" to suspend { client.lookupMany(recordings = listOf(ListenBrainzLookup("a", "b")), token = "token") },
            "POST /1/metadata/submit_manual_mapping/" to suspend { client.submitManualMapping(recordingMsid = "recordingMsid", recordingMbid = "recordingMbid", token = "token") },
            "GET /1/metadata/get_manual_mapping/" to suspend { client.manualMapping(recordingMsid = "recordingMsid", token = "token") },
            "GET /1/metadata/artist/" to suspend { client.artistMetadata(artistMbids = listOf("a")) },
            "POST /1/user/user/timeline-event/create/recording" to suspend { client.recommendRecording(user = "user", recordingMbid = "recordingMbid", token = "token") },
            "POST /1/user/user/timeline-event/create/notification" to suspend { client.postNotification(user = "user", message = "message", token = "token") },
            "POST /1/user/user/timeline-event/create/review" to suspend { client.postReview(user = "user", entityName = "entityName", entityId = "entityId", entityType = "entityType", text = "text", language = "language", token = "token") },
            "GET /1/user/user/feed/events" to suspend { client.feed(user = "user", token = "token") },
            "GET /1/user/user/feed/events/1" to suspend { client.feedEvent(user = "user", eventId = 1, token = "token") },
            "GET /1/user/user/feed/events/listens/following" to suspend { client.followingListens(user = "user", token = "token") },
            "GET /1/user/user/feed/events/listens/similar" to suspend { client.similarListens(user = "user", token = "token") },
            "POST /1/user/user/feed/events/delete" to suspend { client.deleteFeedEvent(user = "user", eventType = "eventType", eventId = 1, token = "token") },
            "POST /1/user/user/feed/events/hide" to suspend { client.hideFeedEvent(user = "user", eventType = "eventType", eventId = 1, token = "token") },
            "POST /1/user/user/feed/events/unhide" to suspend { client.unhideFeedEvent(user = "user", eventType = "eventType", eventId = 1, token = "token") },
            "POST /1/user/user/timeline-event/create/recommend-personal" to suspend { client.recommendTo(user = "user", recordingMbid = "recordingMbid", users = listOf("a"), token = "token") },
            "POST /1/user/user/timeline-event/create/thanks" to suspend { client.thank(user = "user", eventType = "eventType", eventId = 1, token = "token") },
            "GET /1/user/user/followers" to suspend { client.followers(user = "user") },
            "GET /1/user/user/following" to suspend { client.following(user = "user") },
            "POST /1/user/user/follow" to suspend { client.follow(user = "user", token = "token") },
            "POST /1/user/user/unfollow" to suspend { client.unfollow(user = "user", token = "token") },
            "GET /1/cf/recommendation/user/user/recording" to suspend { client.recommendedRecordings(user = "user") },
            "POST /1/recommendation/feedback/submit" to suspend { client.submitRecommendationFeedback(recordingMbid = "recordingMbid", rating = "rating", token = "token") },
            "POST /1/recommendation/feedback/delete" to suspend { client.deleteRecommendationFeedback(recordingMbid = "recordingMbid", token = "token") },
            "GET /1/recommendation/feedback/user/user" to suspend { client.recommendationFeedback(user = "user") },
            "GET /1/recommendation/feedback/user/user/recordings" to suspend { client.recommendationFeedbackFor(user = "user", recordingMbids = listOf("a")) },
            "POST /1/art/grid/" to suspend { client.coverGrid(grid = JsonObject(emptyMap())) },
            "GET /1/art/grid-stats/user/timeRange/1/1/1" to suspend { client.statsCoverGrid(user = "user", timeRange = "timeRange", dimension = 1, layout = 1, imageSize = 1) },
            "GET /1/art/artist-grid/artistMbid/1/1/1" to suspend { client.artistCoverGrid(artistMbid = "artistMbid", dimension = 1, layout = 1, imageSize = 1) },
            "GET /1/art/customName/user/timeRange/1" to suspend { client.customCover(customName = "customName", user = "user", timeRange = "timeRange", imageSize = 1) },
            "GET /1/art/year-in-music/1/user" to suspend { client.yearInMusicCover(year = 1, user = "user", image = "image") },
            "POST /1/art/playlist/playlistMbid/1/1" to suspend { client.playlistCoverGrid(playlistMbid = "playlistMbid", dimension = 1, layout = 1) },
            "GET /1/art/playlist/playlistMbid/opengraph/" to suspend { client.playlistOpenGraphImage(playlistMbid = "playlistMbid") },
            "POST /1/settings/flair" to suspend { client.setFlair(flair = null, token = "token") },
            "POST /1/settings/timezone" to suspend { client.setTimezone(zoneName = "zoneName", token = "token") },
            "POST /1/settings/troi" to suspend { client.setTroiPreferences(exportToSpotify = true, token = "token") },
            "POST /1/settings/brainzplayer" to suspend { client.setPlayerPreferences(preferences = JsonObject(emptyMap()), token = "token") },
            "GET /1/user/user/fresh_releases" to suspend { client.userFreshReleases(user = "user") },
            "GET /1/explore/fresh-releases/" to suspend { client.freshReleases() },
            "GET /1/explore/color/color" to suspend { client.releasesByColor(color = "color") },
            "GET /1/explore/lb-radio" to suspend { client.radioPlaylist(prompt = "prompt", mode = "mode", token = "token") },
            "GET /1/donors/recent" to suspend { client.recentDonors() },
            "GET /1/donors/biggest" to suspend { client.biggestDonors() },
            "GET /1/donors/all-flairs" to suspend { client.donorFlairs() },
            "GET /1/status/get-dump-info" to suspend { client.dumpInfo() },
            "GET /1/status/service-status" to suspend { client.serviceStatus() },
            "GET /1/status/playlist-status" to suspend { client.playlistStatus() },
        )

        for ([endpoint, call] in calls) {
            assertIs<ListenBrainzAnswer.Success<*>>(call(), endpoint)
            val request = requests.last()
            assertEquals(endpoint, "${request.method.value} ${request.url.encodedPath}")
        }
    }

    @Test
    fun aValueStaysOnePartOfThePath() = runTest {
        client().removePlaylistTag("token", "id", "rock/pop live")

        assertEquals("/1/playlist/id/tags/rock%2Fpop%20live", requests.single().url.encodedPath)
    }

    @Test
    fun onlyWhatIsGivenIsSent() = runTest {
        val client = client()

        client.userPlaylists("coast", count = 2, tags = listOf("rock", "live"))
        client.pin("token", recordingMbid = "id")

        val [get, post] = requests
        assertEquals(listOf("rock", "live"), get.url.parameters.getAll("tag"))
        assertEquals("2", get.url.parameters["count"])
        assertNull(get.url.parameters["offset"])
        assertNull(get.headers[HttpHeaders.Authorization])
        assertEquals("Token token", post.headers[HttpHeaders.Authorization])
        assertEquals("""{"recording_mbid":"id"}""", post.body.toByteArray().decodeToString())
    }

    @Test
    fun anErrorSaysWhatIsWrong() = runTest {
        val client = client("""{"code":404,"error":"No such user"}""", HttpStatusCode.NotFound)

        assertEquals(ListenBrainzAnswer.Refused(404, "No such user"), client.followers("nobody"))
    }

    @Test
    fun aPageInTheServersPlaceIsNotASuccess() = runTest {
        val client = client("<html></html>", type = "text/html")

        assertEquals(ListenBrainzAnswer.Refused(200), client.serviceStatus())
    }
}

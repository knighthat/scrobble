@file:OptIn(me.knighthat.scrobble.ExperimentalScrobbleApi::class)

package me.knighthat.scrobble.listenbrainz

import me.knighthat.scrobble.listenbrainz.ListenBrainzPlaylist
import me.knighthat.scrobble.listenbrainz.ListenBrainzCoverGrid
import me.knighthat.scrobble.listenbrainz.ListenBrainzPlayerPreferences
import me.knighthat.scrobble.ListenBrainz
import me.knighthat.scrobble.RequestLimiter
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.engine.mock.toByteArray
import io.ktor.client.request.HttpRequestData
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.test.runTest
import me.knighthat.scrobble.ClientInfo
import me.knighthat.scrobble.ExperimentalScrobbleApi
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.time.Duration
import kotlin.time.Instant

@OptIn(ExperimentalScrobbleApi::class)
class ListenBrainzEndpointTest {

    private val requests = mutableListOf<HttpRequestData>()

    private fun client(
        answer: String = "{}",
        status: HttpStatusCode = HttpStatusCode.OK,
        type: String = "application/json",
    ): ListenBrainz {
        val engine = MockEngine { request ->
            requests += request
            respond(answer, status, headersOf(HttpHeaders.ContentType, type))
        }
        return ListenBrainz(ClientInfo("Player", "1.0", "dev@example.com")) {
            httpClient = HttpClient(engine)
            limiter = RequestLimiter(window = Duration.ZERO)
        }
    }

    @Test
    fun everyEndpointHasItsMethodAndPath() = runTest {
        val client = client()
        val time = Instant.fromEpochSeconds(1_700_000_000)
        val calls = listOf(
            "GET /1/search/users/" to suspend { client.users.searchUsers(term = "term") },
            "GET /1/user/user/listens" to suspend { client.users.listens(user = "user") },
            "GET /1/user/user/listen-count" to suspend { client.users.listenCount(user = "user") },
            "GET /1/user/user/playing-now" to suspend { client.users.playingNow(user = "user") },
            "POST /1/playing-now/delete" to suspend { client.users.clearPlayingNow(token = "token") },
            "GET /1/user/user/similar-users" to suspend { client.users.similarUsers(user = "user") },
            "GET /1/user/user/similar-to/other" to suspend { client.users.similarity(user = "user", other = "other") },
            "POST /1/delete-listen" to suspend { client.users.deleteListen(listenedAt = time, recordingMsid = "recordingMsid", token = "token") },
            "GET /1/user/user/playlists/recommendations" to suspend { client.users.userPlaylistRecommendations(user = "user") },
            "GET /1/user/user/playlists/search" to suspend { client.users.searchUserPlaylists(user = "user", query = "query") },
            "GET /1/user/user/playlists/tags" to suspend { client.users.userPlaylistTags(user = "user") },
            "GET /1/user/user/services" to suspend { client.users.userServices(user = "user", token = "token") },
            "GET /1/lb-radio/tags" to suspend { client.users.radioByTags(tags = listOf("a")) },
            "GET /1/lb-radio/artist/artistMbid" to suspend { client.users.radioByArtist(artistMbid = "artistMbid", mode = "mode", maxSimilarArtists = 1, maxRecordingsPerArtist = 1, popBegin = 1, popEnd = 1) },
            "GET /1/latest-import" to suspend { client.users.latestImport(user = "user") },
            "POST /1/latest-import" to suspend { client.users.setLatestImport(newest = time, token = "token") },
            "POST /1/export/" to suspend { client.exports.createExport(token = "token") },
            "GET /1/export/list" to suspend { client.exports.exports(token = "token") },
            "GET /1/export/1" to suspend { client.exports.export(exportId = 1, token = "token") },
            "GET /1/export/1/download" to suspend { client.exports.downloadExport(exportId = 1, token = "token") },
            "POST /1/export/1/delete" to suspend { client.exports.deleteExport(exportId = 1, token = "token") },
            "GET /1/user/user/playlists" to suspend { client.playlists.userPlaylists(user = "user") },
            "GET /1/user/user/playlists/createdfor" to suspend { client.playlists.playlistsCreatedFor(user = "user") },
            "GET /1/user/user/playlists/collaborator" to suspend { client.playlists.collaboratorPlaylists(user = "user") },
            "POST /1/playlist/create" to suspend { client.playlists.createPlaylist(playlist = ListenBrainzPlaylist(), token = "token") },
            "GET /1/playlist/search" to suspend { client.playlists.searchPlaylists(query = "query") },
            "POST /1/playlist/edit/playlistMbid" to suspend { client.playlists.editPlaylist(playlistMbid = "playlistMbid", playlist = ListenBrainzPlaylist(), token = "token") },
            "GET /1/playlist/playlistMbid" to suspend { client.playlists.playlist(playlistMbid = "playlistMbid") },
            "GET /1/playlist/playlistMbid/xspf" to suspend { client.playlists.playlistXspf(playlistMbid = "playlistMbid") },
            "POST /1/playlist/playlistMbid/item/add" to suspend { client.playlists.addPlaylistItems(playlistMbid = "playlistMbid", playlist = ListenBrainzPlaylist(), token = "token") },
            "POST /1/playlist/playlistMbid/item/add/1" to suspend { client.playlists.insertPlaylistItems(playlistMbid = "playlistMbid", offset = 1, playlist = ListenBrainzPlaylist(), token = "token") },
            "POST /1/playlist/playlistMbid/item/move" to suspend { client.playlists.movePlaylistItems(playlistMbid = "playlistMbid", recordingMbid = "recordingMbid", from = 1, to = 1, count = 1, token = "token") },
            "POST /1/playlist/playlistMbid/item/delete" to suspend { client.playlists.deletePlaylistItems(playlistMbid = "playlistMbid", index = 1, count = 1, token = "token") },
            "POST /1/playlist/playlistMbid/delete" to suspend { client.playlists.deletePlaylist(playlistMbid = "playlistMbid", token = "token") },
            "POST /1/playlist/playlistMbid/copy" to suspend { client.playlists.copyPlaylist(playlistMbid = "playlistMbid", token = "token") },
            "POST /1/playlist/playlistMbid/tags" to suspend { client.playlists.addPlaylistTags(playlistMbid = "playlistMbid", tags = listOf("a"), token = "token") },
            "DELETE /1/playlist/playlistMbid/tags/tag" to suspend { client.playlists.removePlaylistTag(playlistMbid = "playlistMbid", tag = "tag", token = "token") },
            "POST /1/playlist/playlistMbid/export/service" to suspend { client.playlists.exportPlaylist(playlistMbid = "playlistMbid", service = "service", token = "token") },
            "GET /1/playlist/import/service" to suspend { client.playlists.servicePlaylists(service = "service", token = "token") },
            "GET /1/playlist/import/musicbrainz/collections" to suspend { client.playlists.musicBrainzCollections(token = "token") },
            "GET /1/playlist/spotify/playlistId/tracks" to suspend { client.playlists.spotifyTracks(playlistId = "playlistId", token = "token") },
            "GET /1/playlist/apple_music/playlistId/tracks" to suspend { client.playlists.appleMusicTracks(playlistId = "playlistId", token = "token") },
            "GET /1/playlist/soundcloud/playlistId/tracks" to suspend { client.playlists.soundCloudTracks(playlistId = "playlistId", token = "token") },
            "POST /1/playlist/export-jspf/service" to suspend { client.playlists.exportJspf(service = "service", playlist = ListenBrainzPlaylist(), token = "token") },
            "POST /1/feedback/recording-feedback" to suspend { client.feedback.submitFeedback(score = 1, recordingMbid = "recordingMbid", token = "token") },
            "GET /1/feedback/user/user/get-feedback" to suspend { client.feedback.userFeedback(user = "user") },
            "GET /1/feedback/recording/recordingMbid/get-feedback-mbid" to suspend { client.feedback.recordingFeedbackByMbid(recordingMbid = "recordingMbid") },
            "GET /1/feedback/recording/recordingMsid/get-feedback" to suspend { client.feedback.recordingFeedbackByMsid(recordingMsid = "recordingMsid") },
            "POST /1/feedback/user/user/get-feedback-for-recordings" to suspend { client.feedback.feedbackForRecordings(user = "user") },
            "GET /1/feedback/user/user/get-feedback-for-recordings" to suspend { client.feedback.feedbackForFewRecordings(user = "user") },
            "POST /1/feedback/import" to suspend { client.feedback.importFeedback(service = "service", token = "token") },
            "POST /1/pin" to suspend { client.feedback.pin(recordingMbid = "recordingMbid", token = "token") },
            "POST /1/pin/unpin" to suspend { client.feedback.unpin(token = "token") },
            "POST /1/pin/delete/1" to suspend { client.feedback.deletePin(rowId = 1, token = "token") },
            "GET /1/pin/1" to suspend { client.feedback.pinById(rowId = 1) },
            "GET /1/user/pins" to suspend { client.feedback.userPins(user = "user") },
            "GET /1/user/pins/following" to suspend { client.feedback.followingPins(user = "user") },
            "GET /1/user/pins/current" to suspend { client.feedback.currentPin(user = "user") },
            "POST /1/pin/update/1" to suspend { client.feedback.updatePin(rowId = 1, blurb = "blurb", token = "token") },
            "GET /1/stats/user/user/artists" to suspend { client.statistics.userTopArtists(user = "user") },
            "GET /1/stats/user/user/releases" to suspend { client.statistics.userTopReleases(user = "user") },
            "GET /1/stats/user/user/release-groups" to suspend { client.statistics.userTopReleaseGroups(user = "user") },
            "GET /1/stats/user/user/recordings" to suspend { client.statistics.userTopRecordings(user = "user") },
            "GET /1/stats/user/user/listening-activity" to suspend { client.statistics.userListeningActivity(user = "user") },
            "GET /1/stats/user/user/artist-activity" to suspend { client.statistics.userArtistActivity(user = "user") },
            "GET /1/stats/user/user/era-activity" to suspend { client.statistics.userEraActivity(user = "user") },
            "GET /1/stats/user/user/genre-activity" to suspend { client.statistics.userGenreActivity(user = "user") },
            "GET /1/stats/user/user/artist-evolution-activity" to suspend { client.statistics.userArtistEvolution(user = "user") },
            "GET /1/stats/user/user/daily-activity" to suspend { client.statistics.userDailyActivity(user = "user") },
            "GET /1/stats/user/user/artist-map" to suspend { client.statistics.userArtistMap(user = "user") },
            "GET /1/stats/artist/artistMbid/listeners" to suspend { client.statistics.artistListeners(artistMbid = "artistMbid") },
            "GET /1/stats/release-group/releaseGroupMbid/listeners" to suspend { client.statistics.releaseGroupListeners(releaseGroupMbid = "releaseGroupMbid") },
            "GET /1/stats/sitewide/artists" to suspend { client.statistics.topArtists() },
            "GET /1/stats/sitewide/releases" to suspend { client.statistics.topReleases() },
            "GET /1/stats/sitewide/release-groups" to suspend { client.statistics.topReleaseGroups() },
            "GET /1/stats/sitewide/recordings" to suspend { client.statistics.topRecordings() },
            "GET /1/stats/sitewide/listening-activity" to suspend { client.statistics.listeningActivity() },
            "GET /1/stats/sitewide/artist-activity" to suspend { client.statistics.artistActivity() },
            "GET /1/stats/sitewide/era-activity" to suspend { client.statistics.eraActivity() },
            "GET /1/stats/sitewide/artist-evolution-activity" to suspend { client.statistics.artistEvolution() },
            "GET /1/stats/sitewide/artist-map" to suspend { client.statistics.artistMap() },
            "GET /1/stats/user/user/year-in-music/1" to suspend { client.statistics.yearInMusicOf(user = "user", year = 1) },
            "GET /1/stats/user/user/year-in-music" to suspend { client.statistics.yearInMusic(user = "user") },
            "GET /1/stats/user/user/year-in-music/legacy/1" to suspend { client.statistics.legacyYearInMusic(user = "user", year = 1) },
            "GET /1/popularity/top-recordings-for-artist/artistMbid" to suspend { client.metadata.topRecordingsOfArtist(artistMbid = "artistMbid") },
            "GET /1/popularity/top-release-groups-for-artist/artistMbid" to suspend { client.metadata.topReleaseGroupsOfArtist(artistMbid = "artistMbid") },
            "POST /1/popularity/recording" to suspend { client.metadata.recordingPopularity(recordingMbids = listOf("a")) },
            "POST /1/popularity/artist" to suspend { client.metadata.artistPopularity(artistMbids = listOf("a")) },
            "POST /1/popularity/release" to suspend { client.metadata.releasePopularity(releaseMbids = listOf("a")) },
            "POST /1/popularity/release-group" to suspend { client.metadata.releaseGroupPopularity(releaseGroupMbids = listOf("a")) },
            "GET /1/metadata/recording/" to suspend { client.metadata.recordingMetadata(recordingMbids = listOf("a")) },
            "POST /1/metadata/recording/" to suspend { client.metadata.manyRecordingMetadata(recordingMbids = listOf("a")) },
            "GET /1/metadata/release_group/" to suspend { client.metadata.releaseGroupMetadata(releaseGroupMbids = listOf("a")) },
            "GET /1/metadata/lookup/" to suspend { client.metadata.lookup(artist = "artist", recording = "recording", token = "token") },
            "POST /1/metadata/lookup/" to suspend { client.metadata.lookupMany(recordings = listOf(ListenBrainzLookup("a", "b")), token = "token") },
            "POST /1/metadata/submit_manual_mapping/" to suspend { client.metadata.submitManualMapping(recordingMsid = "recordingMsid", recordingMbid = "recordingMbid", token = "token") },
            "GET /1/metadata/get_manual_mapping/" to suspend { client.metadata.manualMapping(recordingMsid = "recordingMsid", token = "token") },
            "GET /1/metadata/artist/" to suspend { client.metadata.artistMetadata(artistMbids = listOf("a")) },
            "POST /1/user/user/timeline-event/create/recording" to suspend { client.social.recommendRecording(user = "user", recordingMbid = "recordingMbid", token = "token") },
            "POST /1/user/user/timeline-event/create/notification" to suspend { client.social.postNotification(user = "user", message = "message", token = "token") },
            "POST /1/user/user/timeline-event/create/review" to suspend { client.social.postReview(user = "user", entityName = "entityName", entityId = "entityId", entityType = "entityType", text = "text", language = "language", token = "token") },
            "GET /1/user/user/feed/events" to suspend { client.social.feed(user = "user", token = "token") },
            "GET /1/user/user/feed/events/1" to suspend { client.social.feedEvent(user = "user", eventId = 1, token = "token") },
            "GET /1/user/user/feed/events/listens/following" to suspend { client.social.followingListens(user = "user", token = "token") },
            "GET /1/user/user/feed/events/listens/similar" to suspend { client.social.similarListens(user = "user", token = "token") },
            "POST /1/user/user/feed/events/delete" to suspend { client.social.deleteFeedEvent(user = "user", eventType = "eventType", eventId = 1, token = "token") },
            "POST /1/user/user/feed/events/hide" to suspend { client.social.hideFeedEvent(user = "user", eventType = "eventType", eventId = 1, token = "token") },
            "POST /1/user/user/feed/events/unhide" to suspend { client.social.unhideFeedEvent(user = "user", eventType = "eventType", eventId = 1, token = "token") },
            "POST /1/user/user/timeline-event/create/recommend-personal" to suspend { client.social.recommendTo(user = "user", recordingMbid = "recordingMbid", users = listOf("a"), token = "token") },
            "POST /1/user/user/timeline-event/create/thanks" to suspend { client.social.thank(user = "user", eventType = "eventType", eventId = 1, token = "token") },
            "GET /1/user/user/followers" to suspend { client.social.followers(user = "user") },
            "GET /1/user/user/following" to suspend { client.social.following(user = "user") },
            "POST /1/user/user/follow" to suspend { client.social.follow(user = "user", token = "token") },
            "POST /1/user/user/unfollow" to suspend { client.social.unfollow(user = "user", token = "token") },
            "GET /1/cf/recommendation/user/user/recording" to suspend { client.recommendations.recommendedRecordings(user = "user") },
            "POST /1/recommendation/feedback/submit" to suspend { client.recommendations.submitRecommendationFeedback(recordingMbid = "recordingMbid", rating = "rating", token = "token") },
            "POST /1/recommendation/feedback/delete" to suspend { client.recommendations.deleteRecommendationFeedback(recordingMbid = "recordingMbid", token = "token") },
            "GET /1/recommendation/feedback/user/user" to suspend { client.recommendations.recommendationFeedback(user = "user") },
            "GET /1/recommendation/feedback/user/user/recordings" to suspend { client.recommendations.recommendationFeedbackFor(user = "user", recordingMbids = listOf("a")) },
            "POST /1/art/grid/" to suspend { client.art.coverGrid(grid = ListenBrainzCoverGrid("black", 250, 2, listOf("id"))) },
            "GET /1/art/grid-stats/user/timeRange/1/1/1" to suspend { client.art.statsCoverGrid(user = "user", timeRange = "timeRange", dimension = 1, layout = 1, imageSize = 1) },
            "GET /1/art/artist-grid/artistMbid/1/1/1" to suspend { client.art.artistCoverGrid(artistMbid = "artistMbid", dimension = 1, layout = 1, imageSize = 1) },
            "GET /1/art/customName/user/timeRange/1" to suspend { client.art.customCover(customName = "customName", user = "user", timeRange = "timeRange", imageSize = 1) },
            "GET /1/art/year-in-music/1/user" to suspend { client.art.yearInMusicCover(year = 1, user = "user", image = "image") },
            "POST /1/art/playlist/playlistMbid/1/1" to suspend { client.art.playlistCoverGrid(playlistMbid = "playlistMbid", dimension = 1, layout = 1) },
            "GET /1/art/playlist/playlistMbid/opengraph/" to suspend { client.art.playlistOpenGraphImage(playlistMbid = "playlistMbid") },
            "POST /1/settings/flair" to suspend { client.settings.setFlair(flair = null, token = "token") },
            "POST /1/settings/timezone" to suspend { client.settings.setTimezone(zoneName = "zoneName", token = "token") },
            "POST /1/settings/troi" to suspend { client.settings.setTroiPreferences(exportToSpotify = true, token = "token") },
            "POST /1/settings/brainzplayer" to suspend { client.settings.setPlayerPreferences(preferences = ListenBrainzPlayerPreferences(), token = "token") },
            "GET /1/user/user/fresh_releases" to suspend { client.explore.userFreshReleases(user = "user") },
            "GET /1/explore/fresh-releases/" to suspend { client.explore.freshReleases() },
            "GET /1/explore/color/color" to suspend { client.explore.releasesByColor(color = "color") },
            "GET /1/explore/lb-radio" to suspend { client.explore.radioPlaylist(prompt = "prompt", mode = "mode", token = "token") },
            "GET /1/donors/recent" to suspend { client.explore.recentDonors() },
            "GET /1/donors/biggest" to suspend { client.explore.biggestDonors() },
            "GET /1/donors/all-flairs" to suspend { client.explore.donorFlairs() },
            "GET /1/status/get-dump-info" to suspend { client.explore.dumpInfo() },
            "GET /1/status/service-status" to suspend { client.explore.serviceStatus() },
            "GET /1/status/playlist-status" to suspend { client.explore.playlistStatus() },
        )

        for ([endpoint, call] in calls) {
            requests.clear()
            call()
            // What "{}" reads as doesn't matter here, only what was asked for
            val request = requests.last()
            assertEquals(endpoint, "${request.method.value} ${request.url.encodedPath}")
        }
    }

    @Test
    fun aValueStaysOnePartOfThePath() = runTest {
        client().playlists.removePlaylistTag("token", "id", "rock/pop live")

        assertEquals("/1/playlist/id/tags/rock%2Fpop%20live", requests.single().url.encodedPath)
    }

    @Test
    fun onlyWhatIsGivenIsSent() = runTest {
        val client = client()

        client.playlists.userPlaylists("coast", count = 2, tags = listOf("rock", "live"))
        client.feedback.pin("token", recordingMbid = "id")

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

        assertEquals(ListenBrainzAnswer.Refused(404, "No such user"), client.social.followers("nobody"))
    }

    @Test
    fun aPageInTheServersPlaceIsNotASuccess() = runTest {
        val client = client("<html></html>", type = "text/html")

        assertEquals(ListenBrainzAnswer.Refused(200), client.explore.serviceStatus())
    }
}
